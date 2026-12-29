package dev.ririxi.bunnylock.backend

import dev.ririxi.bunnylock.data.CellReading
import dev.ririxi.bunnylock.modem.runSuspendCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val HAL_LOCK_SETTLE = 8.seconds
private val HAL_LOCK_RECHECK = 6.seconds
private const val HAL_LOCK_RECHECKS = 2
internal const val BLIND_LOCK_RECHECKS = 8
private const val MAX_MISSED_SCANS = 2

internal class HalSettling(
    private val session: ModemSession,
    private val movesOnlyAfterRestart: () -> Boolean,
) {
    private val current get() = session.current
    private val waitStopped = MutableStateFlow(false)

    fun stopWaiting() {
        waitStopped.value = true
    }

    suspend fun settledReading(
        rechecks: Int = HAL_LOCK_RECHECKS,
        hasStray: suspend (CellReading) -> Boolean,
    ): CellReading? {
        waitStopped.value = false
        session.update { copy(settling = true) }
        try {
            val reading = settledReadingAfterRestart(rechecks, hasStray)
            when {
                waitStopped.value -> {
                    session.log("Waiting for SIM ${current.sim} after the lock was stopped, so the lock stays unchecked.")
                    return null
                }

                reading === null -> session.log("SIM ${current.sim} sent no new cell list after the lock.")
            }
            return reading
        } finally {
            session.update { copy(settling = false) }
        }
    }

    private suspend fun stoppedDuring(wait: Duration): Boolean = withTimeoutOrNull(wait) { waitStopped.first { it } } !== null

    // A source may take long to answer, so stopping ends that wait too.
    private suspend fun freshReading(): CellReading? =
        merge(flow<CellReading?> { emit(session.cellSource.fresh(session.subId())) }, waitStopped.filter { it }.map { null }).first()

    private suspend fun settledReadingAfterRestart(
        rechecks: Int,
        hasStray: suspend (CellReading) -> Boolean,
    ): CellReading? {
        val reading = scanUntilSettled(if (movesOnlyAfterRestart()) HAL_LOCK_RECHECKS else rechecks, hasStray)
        if (waitStopped.value || !movesOnlyAfterRestart() || (reading !== null && !hasStray(reading))) return reading
        session.log("The phone didn't move to the locked bands, so SIM ${current.sim}'s radio is restarted to make it move.")
        runSuspendCatching { session.restartSimRadio() }
        return scanUntilSettled(rechecks, hasStray) ?: reading
    }

    // A modem that follows a HAL lock leaves the old cell within seconds, so the wait only grows while hasStray still finds one.
    private suspend fun scanUntilSettled(
        rechecks: Int,
        hasStray: suspend (CellReading) -> Boolean,
    ): CellReading? {
        if (stoppedDuring(HAL_LOCK_SETTLE)) return null
        var reading = freshReading()
        var missedScans = if (reading === null) 1 else 0
        repeat(rechecks) {
            if (reading !== null && !hasStray(reading)) return reading
            if (missedScans == MAX_MISSED_SCANS) return reading
            if (stoppedDuring(HAL_LOCK_RECHECK)) return null
            val scanned = freshReading()
            if (scanned === null) {
                missedScans++
            } else {
                missedScans = 0
                reading = scanned
            }
        }
        return reading
    }
}
