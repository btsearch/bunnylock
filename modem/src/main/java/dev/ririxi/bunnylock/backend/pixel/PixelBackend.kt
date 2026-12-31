package dev.ririxi.bunnylock.backend.pixel

import dev.ririxi.bunnylock.backend.BackendProfile
import dev.ririxi.bunnylock.backend.BackendReadout
import dev.ririxi.bunnylock.backend.CellLock
import dev.ririxi.bunnylock.backend.HalLocks
import dev.ririxi.bunnylock.backend.ModemBackend
import dev.ririxi.bunnylock.backend.ModemSession
import dev.ririxi.bunnylock.backend.bandGroupState
import dev.ririxi.bunnylock.backend.bandsToSend
import dev.ririxi.bunnylock.core.Ran
import dev.ririxi.bunnylock.core.intList
import dev.ririxi.bunnylock.core.intOrNull
import dev.ririxi.bunnylock.modem.BackendFeatures
import dev.ririxi.bunnylock.modem.Chipset
import dev.ririxi.bunnylock.modem.DeviceInfo
import dev.ririxi.bunnylock.modem.Group
import dev.ririxi.bunnylock.modem.ModemState
import dev.ririxi.bunnylock.modem.NrMode
import dev.ririxi.bunnylock.modem.R
import dev.ririxi.bunnylock.modem.Text
import dev.ririxi.bunnylock.modem.asClause
import dev.ririxi.bunnylock.modem.followedBy
import dev.ririxi.bunnylock.modem.optText
import dev.ririxi.bunnylock.modem.orList
import dev.ririxi.bunnylock.modem.runSuspendCatching
import dev.ririxi.bunnylock.root.fail
import org.json.JSONArray
import org.json.JSONObject
import kotlin.time.Duration.Companion.seconds

private val NR_MODE_VALUES = mapOf(NrMode.BOTH to "11", NrMode.NSA to "01", NrMode.SA to "10")

private val CELL_LOCK_TIMEOUT = 60.seconds
private val BAND_WRITE_TIMEOUT = 60.seconds

// A silent modem makes each NV read wait out its own timeout.
private val STATE_TIMEOUT = 40.seconds
private const val MAX_LTE_PCI = 503
private const val MAX_NR_PCI = 1007

private class FixedCells(
    val lteEarfcns: List<Int>,
    val ltePci: Int?,
    val nrArfcn: Int?,
    val nrPci: Int?,
) {
    val held get() = lteEarfcns.isNotEmpty() || nrArfcn !== null

    companion object {
        val NONE = FixedCells(emptyList(), null, null, null)

        fun from(json: JSONObject) = FixedCells(json.intList("lteEarfcns").orEmpty(), json.intOrNull("ltePci"), json.intOrNull("nrArfcn"), json.intOrNull("nrPci"))
    }
}

internal class PixelBackend(
    session: ModemSession,
    hal: HalLocks,
) : ModemBackend(session, hal) {
    private val current get() = session.current
    private var readProblems: List<String> = emptyList()

    override suspend fun read(
        sim: Int,
        aospState: JSONObject?,
    ): BackendReadout {
        val pixelState = session.call("pixel.state", STATE_TIMEOUT, sim = sim)
        val specs = hal.channelSpecs(aospState, sim)
        val lteBands = if (pixelState.optBoolean("lteLocked")) pixelState.intList("lte") else null
        val nrBands = if (pixelState.optBoolean("nrSwitch")) pixelState.intList("nr")?.ifEmpty { null } else null
        val fixedCells = pixelState.optJSONObject("cellLock")?.let(FixedCells::from)
        val nvMissing = pixelState.has("cellLockMissing")
        readProblems =
            listOf(
                "LTE band settings" to pixelState.optText("lteError"),
                "5G band settings" to pixelState.optText("nrError"),
                "fixed-cell settings" to (pixelState.optText("cellLockMissing") ?: pixelState.optText("cellLockError")),
            ).mapNotNull { (what, reason) -> reason?.let { "Pixel $what couldn't be read: ${session.inEnglish(it)}" } }
        // A modem that is still resetting doesn't answer, which says nothing about whether it has the settings.
        val unanswered = fixedCells === null && !nvMissing
        // A lock left in the radio HAL still shows, so it can be lifted.
        val lteLock = if (unanswered) current.lteLock else fixedCells?.let { lockLabel("EARFCN", it.lteEarfcns, it.ltePci) } ?: hal.channelLock(specs, Ran.EUTRAN)
        val nrLock = if (unanswered) current.nrLock else fixedCells?.let { lockLabel("ARFCN", listOfNotNull(it.nrArfcn), it.nrPci) } ?: hal.channelLock(specs, Ran.NGRAN)
        return BackendReadout(
            groups =
                listOf(
                    bandGroupState(Group.LTE, supportedBands = null, currentBands = lteBands),
                    bandGroupState(Group.NR, supportedBands = Pixel.NR_BANDS, currentBands = nrBands),
                ),
            nrMode = NR_MODE_VALUES.entries.firstOrNull { it.value == pixelState.optString("nrMode") }?.key,
            lteLock = lteLock,
            nrLock = nrLock,
            cellLocksThroughHal = if (unanswered) current.cellLocksThroughHal else nvMissing,
        )
    }

    private fun lockLabel(
        channelName: String,
        channels: List<Int>,
        pci: Int?,
    ): String? {
        if (channels.isEmpty()) return null
        val context = session.context
        val channelList = context.orList(channels.map(Int::toString))
        if (pci === null) return context.getString(R.string.modem_lock_channel_frequency_only, channelName, channelList)
        return context.getString(R.string.modem_lock_channel_pci, channelName, channelList, pci.toString())
    }

    override fun diagnostics() = readProblems

    override suspend fun setBands(
        group: Group,
        bands: List<Int>,
        liftsLock: Boolean,
        done: Text,
    ): Text {
        session.call(if (group == Group.LTE) "pixel.setLte" else "pixel.setNr", BAND_WRITE_TIMEOUT) { put("bands", JSONArray(bandsToSend(bands, liftsLock))) }
        session.restartRadio()
        return done.followedBy(Text(R.string.modem_note_radio_restarted))
    }

    override suspend fun setNrMode(mode: NrMode) {
        session.call("pixel.setNrMode") { put("value", NR_MODE_VALUES.getValue(mode)) }
        session.restartRadio()
    }

    override suspend fun lockCells(lock: CellLock): Text? {
        if (current.cellLocksThroughHal) return hal.lockCells(lock)
        val ltePci = lock.ltePcis.firstOrNull().takeIf { lock.lte }
        val nrPci = lock.nrPcis.firstOrNull().takeIf { lock.nr }
        if (ltePci !== null && ltePci !in 0..MAX_LTE_PCI) fail(R.string.modem_cell_id_range, "PCI", MAX_LTE_PCI)
        if (nrPci !== null && nrPci !in 0..MAX_NR_PCI) fail(R.string.modem_cell_id_range, "PCI", MAX_NR_PCI)
        // The modem takes the whole fixed-cell configuration at once, so the other network keeps what it holds now.
        val held = readFixedCells()
        liftHalCellLocks()
        setFixedCells(
            FixedCells(
                lteEarfcns = if (lock.lte) listOf(lock.earfcn.toInt()) else held.lteEarfcns,
                ltePci = if (lock.lte) ltePci else held.ltePci,
                nrArfcn = if (lock.nr) lock.arfcn.toInt() else held.nrArfcn,
                nrPci = if (lock.nr) nrPci else held.nrPci,
            ),
        )
        val onePciNotes =
            listOfNotNull(
                ltePci?.takeIf { lock.ltePcis.size > 1 }?.let { Text(R.string.modem_note_pixel_one_pci, "LTE", it) },
                nrPci?.takeIf { lock.nrPcis.size > 1 }?.let { Text(R.string.modem_note_pixel_one_pci, "NR", it) },
            )
        return onePciNotes.fold(Text(R.string.modem_cell_locked), Text::followedBy).followedBy(Text(R.string.modem_rebooting))
    }

    override suspend fun unlockCells(): Text? {
        if (current.cellLocksThroughHal) return hal.unlockCells()
        liftHalCellLocks()
        if (!readFixedCells().held) return null
        setFixedCells(FixedCells.NONE)
        return Text(R.string.modem_cell_unlocked).followedBy(Text(R.string.modem_rebooting))
    }

    // Every step runs even when an earlier one fails, and the radio always restarts, so what was written still applies.
    // The first failure is reported afterwards.
    override suspend fun unlockAll(): Text? {
        val bandFailures =
            listOf("pixel.setLte", "pixel.setNr").mapNotNull { command ->
                runSuspendCatching { session.call(command, BAND_WRITE_TIMEOUT) { put("bands", JSONArray()) } }.exceptionOrNull()
            }
        val halCleared = runSuspendCatching { hal.clear() }
        val nvCellLockHeld = !current.cellLocksThroughHal && runSuspendCatching { readFixedCells().held }.getOrDefault(true)
        // The modem reset that lifts the cell lock also applies the band changes.
        val modemReset = if (nvCellLockHeld) runSuspendCatching { setFixedCells(FixedCells.NONE) } else null
        if (modemReset?.isSuccess != true) session.restartRadio()
        bandFailures.firstOrNull()?.let { throw it }
        modemReset?.getOrThrow()
        if (nvCellLockHeld) {
            halCleared.onFailure { session.log("The radio HAL didn't clear its locks (${session.englishReason(it).asClause()}).") }
            return Text(R.string.modem_all_unlocked).followedBy(Text(R.string.modem_rebooting))
        }
        halCleared.getOrThrow()
        return null
    }

    private suspend fun readFixedCells() = FixedCells.from(session.call("pixel.cellLock"))

    private suspend fun setFixedCells(cells: FixedCells) {
        val reply =
            session.call("pixel.setCellLock", CELL_LOCK_TIMEOUT) {
                put("earfcns", JSONArray(cells.lteEarfcns))
                putOpt("ltePci", cells.ltePci)
                putOpt("arfcn", cells.nrArfcn)
                putOpt("nrPci", cells.nrPci)
            }
        if (!reply.optBoolean("modemBack")) session.log("The modem didn't answer on ${Pixel.NODE} after its reset.")
    }

    private suspend fun liftHalCellLocks() {
        val specs = hal.channelSpecs(aospState = null, sim = current.sim)
        if (hal.channelLock(specs, Ran.EUTRAN) === null && hal.channelLock(specs, Ran.NGRAN) === null) return
        runSuspendCatching { hal.unlockCells() }.onFailure { session.log("The radio HAL's cell lock wasn't lifted (${session.englishReason(it).asClause()}).") }
    }

    companion object : BackendProfile {
        override val chipset = Chipset.TENSOR

        override fun suits(device: DeviceInfo) = device.chipset == Chipset.TENSOR && device.pixelRouter

        override fun reaches(
            device: DeviceInfo,
            shellOnly: Boolean,
        ) = !shellOnly

        override fun features(state: ModemState) =
            BackendFeatures(
                cellHint = Text(if (state.cellLocksThroughHal) R.string.cell_hint_hal else R.string.cell_hint_pixel_nv),
                plmnHint = Text(R.string.cell_plmn_hint_android),
                nrMode = true,
                pciLock = !state.cellLocksThroughHal,
            )
    }
}
