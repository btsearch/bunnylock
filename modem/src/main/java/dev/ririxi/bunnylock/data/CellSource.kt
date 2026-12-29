package dev.ririxi.bunnylock.data

import kotlin.time.Duration

/** [carriers] replaces the list the module otherwise builds from Android's physical channels and the modem. Null keeps that list. */
data class CellReading(
    val cells: List<Cell> = emptyList(),
    val signals: List<Signal> = emptyList(),
    val carriers: List<Carrier>? = null,
)

interface CellSource {
    /** The newest reading there is, waiting at most [wait] for a newer one. Empty when nothing is known. */
    suspend fun latest(
        subId: Int,
        wait: Duration,
    ): CellReading

    /**
     * A reading taken after this call, or null if none came. Locks are checked against it, so an older reading passed off as new,
     * or an empty one that only means "not known yet", gives a wrong result.
     */
    suspend fun fresh(subId: Int): CellReading?
}
