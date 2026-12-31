package dev.ririxi.bunnylock.backend.pixel

import dev.ririxi.bunnylock.core.Bands
import dev.ririxi.bunnylock.modem.R
import dev.ririxi.bunnylock.modem.Text
import dev.ririxi.bunnylock.root.At
import dev.ririxi.bunnylock.root.Failure
import dev.ririxi.bunnylock.root.LittleEndian
import dev.ririxi.bunnylock.root.Reader
import dev.ririxi.bunnylock.root.toTextJson
import dev.ririxi.bunnylock.root.unhex
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tensor (Shannon modem) band locking via the NV items Google's ACTS power tests use, and cell locking via the modem's fixed EARFCN, ARFCN and PCI items.
 * Band changes apply after a radio restart, and cell locks after a modem reset.
 */
object Pixel {
    const val NODE = "/dev/umts_router"

    // Every 5G band Google lists for a Tensor Pixel. Bands.NR doesn't fit in the modem's list, which has 35 slots on a Pixel 6a.
    val NR_BANDS =
        listOf(1, 2, 3, 5, 7, 8, 12, 13, 14, 20, 25, 26, 28, 29, 30, 38, 40, 41, 48, 66, 70, 71, 75, 76, 77, 78, 79, 257, 258, 260, 261)

    // Each SIM has its own 5G band list, but this switch looks shared.
    private const val NR_ENABLE = "!NRRRC.SIM_BASED_BAND_LIST_SUPPORT"

    private const val LTE_FIXED_ONLY = "!LTEL3.Use Only Fixed Earfcn List"
    private const val LTE_FIXED_EARFCNS = "!LTEL3.Fixed Earfcn List"
    private const val LTE_FIXED_PCI = "!LTEL3.Fixed PCI"
    private const val NR_FIXED_ARFCN = "!NRRRC.NR_FIXED_ARFCN"
    private const val NR_FIXED_SCS = "!NRRRC.NR_FIXED_SCS"
    private const val NR_FIXED_PCI = "!NRRRM.NR_FIXED_PCID"
    private const val NR_SKIP_SCELL_MR = "!NRRRM.NR_FIXED_ARFCN_PCID_SKIP_SCELL_MR"

    private const val LTE_FIXED_EARFCN_SLOTS = 10

    // Unused slots read as zero, and other tools fill them with 0xFFFF or 0xFFFFFFFF.
    private val UNUSED_EARFCN_SLOT_VALUES = setOf(0L, 0xFFFFL, 0xFFFFFFFFL)
    private const val LTE_PCI_OFF = 0xFFFF
    private const val NR_PCI_OFF = 0xFFFFFFFFL
    private const val NR_ANY_SCS = 0xFF.toByte()

    private const val NV_TIMEOUT_MS = 5000
    private const val RESET_TIMEOUT_MS = 5000
    private const val RESET_SETTLE_MS = 3000L
    private const val RESET_WAIT_MS = 30_000L
    private const val PROBE_TIMEOUT_MS = 1000
    private const val PROBE_INTERVAL_MS = 1000L

    // The LTE band mask is stored as four NV entries of eight bytes each.
    private const val LTE_BITMAP_ENTRIES = 4
    private const val LTE_BITMAP_ENTRY_BYTES = 8
    private const val LTE_MASK_BYTES = LTE_BITMAP_ENTRIES * LTE_BITMAP_ENTRY_BYTES

    fun available() = At.exists(NODE)

    private fun nrModeItem(sim: Int) = if (sim == 2) "DS.NR.CONFIG.MODE" else "NR.CONFIG.MODE"

    private fun lteEnableItem(sim: Int) = if (sim == 2) "!DS_SAEL3.Manual.Band.Select Enb/ Dis" else "!SAEL3.Manual.Band.Select Enb/ Dis"

    private fun lteBitmapItem(sim: Int) = if (sim == 2) "!DS_SAEL3.Manual.Enabled.RFBands.BitMap" else "!SAEL3.Manual.Enabled.RFBands.BitMap"

    private fun nrListItem(sim: Int) = if (sim == 2) "!NRRRC.SIM_OPERATOR_BAND_LIST_DS" else "!NRRRC.SIM_OPERATOR_BAND_LIST"

    /** index -> hex string without separators. */
    fun getNv(name: String): Map<Int, String> {
        val command = "AT+GOOGGETNV=\"$name\""
        val reply = At.send(NODE, command, NV_TIMEOUT_MS)
        if ("Invalid NV id or NV name" in reply) throw MissingNvItem(name)
        val lines = reply.lines()
        if (lines.any { it == "ERROR" || it.startsWith("+CME ERROR") }) throw RefusedNvRead(command, lines.joinToString(" "))
        At.requireOk(command, reply)
        // Each entry reads "<name>",<index>,"<hex bytes>", with the bytes separated by commas or spaces.
        val entry = Regex("\"" + Regex.escape(name) + "\",\\s*(\\d+),\\s*\"([^\"]*)\"")
        return entry.findAll(reply).associate { match ->
            val (index, hexBytes) = match.destructured
            index.toInt() to hexBytes.replace(",", "").replace(" ", "")
        }
    }

    fun setNv(
        name: String,
        index: Int,
        bytes: ByteArray,
    ) {
        val hexBytes = bytes.joinToString(",") { "%02X".format(it) }
        At.ok(NODE, "AT+GOOGSETNV=\"$name\",$index,\"$hexBytes\"", NV_TIMEOUT_MS)
    }

    private fun nvFlag(name: String): Boolean = getNv(name)[0]?.toIntOrNull(16) == 1

    fun state(sim: Int): JSONObject {
        val out = JSONObject()
        runCatching {
            val enabled = nvFlag(lteEnableItem(sim))
            val mask = ByteArray(LTE_MASK_BYTES)
            for ((index, hexBytes) in getNv(lteBitmapItem(sim))) {
                val byteCount = minOf(LTE_BITMAP_ENTRY_BYTES, hexBytes.length / 2)
                if (index in 0 until LTE_BITMAP_ENTRIES) hexBytes.unhex().copyInto(mask, index * LTE_BITMAP_ENTRY_BYTES, 0, byteCount)
            }
            out.put("lteLocked", enabled).put("lte", JSONArray(Bands.fromMask(mask)))
        }.onFailure { out.put("lteError", it.toTextJson()) }
        runCatching {
            out.put("nrSwitch", nvFlag(NR_ENABLE)).put("nr", JSONArray(nrSlots(sim).filter { it != 0 }))
        }.onFailure { out.put("nrError", it.toTextJson()) }
        runCatching {
            getNv(nrModeItem(sim))[0]?.let { out.put("nrMode", it) }
        }
        // A modem that refuses the read is taken not to have the settings. One that doesn't answer may still be resetting.
        runCatching { out.put("cellLock", cellLock()) }.onFailure {
            out.put(if (it is MissingNvItem || it is RefusedNvRead) "cellLockMissing" else "cellLockError", it.toTextJson())
        }
        return out
    }

    private class MissingNvItem(
        name: String,
    ) : Exception("The modem has no $name setting")

    private class RefusedNvRead(
        command: String,
        reply: String,
    ) : Failure(Text(R.string.at_not_accepted, command, reply))

    private fun nvNumber(name: String): Long {
        val hexBytes = getNv(name)[0] ?: throw MissingNvItem(name)
        return littleEndian(hexBytes)
    }

    // The items are 1, 2 or 4 bytes wide.
    private fun littleEndian(hexBytes: String): Long = hexBytes.unhex().foldIndexed(0L) { index, value, byte -> value or ((byte.toLong() and 0xFF) shl (8 * index)) }

    fun cellLock(): JSONObject {
        val earfcns =
            if (nvNumber(LTE_FIXED_ONLY) == 0L) {
                emptyList()
            } else {
                getNv(LTE_FIXED_EARFCNS).toSortedMap().values.map(::littleEndian).filter { it !in UNUSED_EARFCN_SLOT_VALUES }
            }
        val ltePci = nvNumber(LTE_FIXED_PCI).takeIf { it != LTE_PCI_OFF.toLong() }
        val nrArfcn = nvNumber(NR_FIXED_ARFCN).takeIf { it != 0L }
        val nrPci = nvNumber(NR_FIXED_PCI).takeIf { it != NR_PCI_OFF }
        return JSONObject()
            .put("lteEarfcns", JSONArray(earfcns))
            .putOpt("ltePci", ltePci)
            .putOpt("nrArfcn", nrArfcn)
            .putOpt("nrPci", nrPci)
    }

    // A network left out is unlocked. The modem only reads these settings when it starts, so it's reset afterwards.
    fun setCellLock(
        lteEarfcns: List<Int>,
        ltePci: Int?,
        nrArfcn: Int?,
        nrPci: Int?,
    ): JSONObject {
        // Nothing is written on a modem that can't be reset to apply it.
        At.ok(NODE, "AT+GOOGCPRESET?", NV_TIMEOUT_MS)
        // The modem rejects the whole list if an unused slot holds anything but zero, so the list is switched off while it's rewritten.
        setNv(LTE_FIXED_ONLY, 0, byteArrayOf(0))
        for (slot in 0 until LTE_FIXED_EARFCN_SLOTS) setNv(LTE_FIXED_EARFCNS, slot, LittleEndian.u32(lteEarfcns.getOrNull(slot)?.toLong() ?: 0L))
        setNv(LTE_FIXED_PCI, 0, LittleEndian.u16(ltePci ?: LTE_PCI_OFF))
        setNv(NR_FIXED_ARFCN, 0, LittleEndian.u32(nrArfcn?.toLong() ?: 0L))
        setNv(NR_FIXED_SCS, 0, byteArrayOf(NR_ANY_SCS))
        setNv(NR_FIXED_PCI, 0, LittleEndian.u32(nrPci?.toLong() ?: NR_PCI_OFF))
        setNv(NR_SKIP_SCELL_MR, 0, byteArrayOf(0))
        if (lteEarfcns.isNotEmpty()) setNv(LTE_FIXED_ONLY, 0, byteArrayOf(1))
        At.ok(NODE, "AT+GOOGCPRESET", RESET_TIMEOUT_MS)
        return JSONObject().put("modemBack", awaitModem())
    }

    private fun awaitModem(): Boolean {
        // The modem can still answer for a moment before it goes down.
        Thread.sleep(RESET_SETTLE_MS)
        val deadline = System.currentTimeMillis() + RESET_WAIT_MS
        while (System.currentTimeMillis() < deadline) {
            if (runCatching { At.ok(NODE, "AT", PROBE_TIMEOUT_MS) }.isSuccess) return true
            Thread.sleep(PROBE_INTERVAL_MS)
        }
        return false
    }

    /** An empty list turns the lock off and leaves the stored bitmap as it is. */
    fun setLte(
        sim: Int,
        bands: List<Int>,
    ): JSONObject {
        if (bands.isEmpty()) {
            setNv(lteEnableItem(sim), 0, byteArrayOf(0))
        } else {
            val mask = Bands.toMask(bands, LTE_MASK_BYTES)
            for (index in 0 until LTE_BITMAP_ENTRIES) {
                val start = index * LTE_BITMAP_ENTRY_BYTES
                setNv(lteBitmapItem(sim), index, mask.copyOfRange(start, start + LTE_BITMAP_ENTRY_BYTES))
            }
            setNv(lteEnableItem(sim), 0, byteArrayOf(1))
        }
        return JSONObject().put("lte", JSONArray(bands))
    }

    // Each slot holds one band number as a little-endian u16, and 0 marks an unused slot.
    private fun nrSlots(sim: Int): List<Int> =
        getNv(nrListItem(sim)).toSortedMap().values.map { hexBytes -> if (hexBytes.length < 4) 0 else Reader(hexBytes.unhex()).u16() }

    private fun nrLimited(slots: List<Int>) = slots.any { it != 0 } && !slots.containsAll(NR_BANDS)

    private fun requireRoom(
        sim: Int,
        slots: List<Int>,
        bands: List<Int>,
    ) {
        if (bands.size > slots.size) error("${nrListItem(sim)} holds ${slots.size} bands, not ${bands.size}")
    }

    // Slots past the end of the new list are zeroed, so bands from a longer earlier list don't stay in.
    private fun writeNrList(
        sim: Int,
        slots: List<Int>,
        bands: List<Int>,
    ) {
        for ((slot, band) in slots.withIndex()) {
            val wanted = bands.getOrNull(slot) ?: 0
            if (band != wanted) setNv(nrListItem(sim), slot, LittleEndian.u16(wanted))
        }
    }

    private fun allowEveryNrBand(
        sim: Int,
        slots: List<Int>,
    ) {
        requireRoom(sim, slots, NR_BANDS)
        writeNrList(sim, slots, NR_BANDS)
    }

    // While the switch is on, an unlocked SIM gets every Pixel band, because the modem may read an empty list as no bands.
    // Sizes are checked first and the switch goes on last, so a failed write is less likely to leave a SIM held to half a list.
    fun setNr(
        sim: Int,
        bands: List<Int>,
    ): JSONObject {
        val slots = nrSlots(sim)
        val otherSim = if (sim == 2) 1 else 2
        val otherSlots =
            try {
                nrSlots(otherSim)
            } catch (_: MissingNvItem) {
                null
            }
        val otherLocked = otherSlots !== null && nvFlag(NR_ENABLE) && nrLimited(otherSlots)
        if (bands.isEmpty()) {
            if (otherLocked) allowEveryNrBand(sim, slots) else setNv(NR_ENABLE, 0, byteArrayOf(0))
        } else {
            requireRoom(sim, slots, bands)
            if (otherSlots !== null && !otherLocked) allowEveryNrBand(otherSim, otherSlots)
            writeNrList(sim, slots, bands)
            setNv(NR_ENABLE, 0, byteArrayOf(1))
        }
        return JSONObject().put("nr", JSONArray(bands))
    }

    /** "11" SA+NSA, "01" NSA only, "10" SA only, "00" NR off. */
    fun setNrMode(
        sim: Int,
        value: String,
    ): JSONObject {
        setNv(nrModeItem(sim), 0, value.unhex())
        return JSONObject().put("nrMode", value)
    }
}
