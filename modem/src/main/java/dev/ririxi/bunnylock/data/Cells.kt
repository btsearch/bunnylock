package dev.ririxi.bunnylock.data

import dev.ririxi.bunnylock.core.Bands

/** Declared oldest first: the cell list relies on this order to put newer technologies on top. */
enum class Rat { GSM, WCDMA, LTE, NR }

fun Rat.bandLabel(band: Int?): String =
    when {
        band === null -> "?"
        this == Rat.NR -> "n$band"
        this == Rat.LTE || this == Rat.WCDMA -> "B$band"
        else -> "$band"
    }

fun Rat.frequencyName(band: Int?): String? =
    band?.let { number ->
        when (this) {
            Rat.LTE -> Bands.LTE_FREQUENCY_NAMES[number]
            Rat.NR -> Bands.NR_FREQUENCY_NAMES[number]
            Rat.WCDMA -> Bands.WCDMA_FREQUENCY_NAMES[number]
            Rat.GSM -> null
        }
    }

data class Cell(
    val rat: Rat,
    val arfcn: Long,
    /** Physical cell id for LTE and NR. For WCDMA it is the PSC and for GSM the BSIC. -1 when unknown. */
    val pci: Int,
    val band: Int?,
    val registered: Boolean,
    /** In dBm. For WCDMA and GSM it is the plain signal strength Android reports rather than an RSRP. */
    val rsrp: Int?,
    /** Only for diagnostics: "modem" for a QMI report, which includes the NSA SCG, or whatever a [CellSource] calls itself. */
    val source: String,
    val note: String = "",
    /** MCC+MNC digits, e.g. "26201". Usually only known for the serving cell. */
    val plmn: String? = null,
    val operator: String? = null,
    /** Only LTE cells report it, and usually only the serving one. */
    val bandwidthKhz: Int? = null,
) {
    val key get() = "$rat:$arfcn:$pci"

    val bandLabel get() = rat.bandLabel(band)

    val frequencyName get() = rat.frequencyName(band)
}

// Samsung's RIL reports n14 for n28 cells.
private val NR_RIL_MISLABELS = mapOf(14 to 28)

object Cells {
    // -200 dBm is below anything a modem reports, so cells without a reading come last.
    private val displayOrder =
        compareByDescending<Cell> { it.registered }
            .thenByDescending { it.rat.ordinal }
            .thenByDescending { it.rsrp ?: -200 }

    // Some radio HALs report a wrong band (e.g. n1 for an n78 ARFCN), so the ARFCN table wins on disagreement.
    fun lteBand(
        reported: IntArray,
        earfcn: Int,
    ): Int? = Bands.lteBandOf(earfcn) ?: reported.firstOrNull()

    fun nrBand(
        reported: IntArray,
        arfcn: Int,
    ): Int? {
        val candidates = Bands.nrBandsOf(arfcn)
        val corrected = reported.map { band -> NR_RIL_MISLABELS[band]?.takeIf { it in candidates } ?: band }
        return corrected.firstOrNull { it in candidates } ?: candidates.firstOrNull() ?: corrected.firstOrNull()
    }

    /**
     * Joins both lists in display order. A cell that appears twice (same RAT, channel and PCI) becomes one entry:
     * the values of its first appearance are kept, so [primary] wins, and later ones only fill in what is missing.
     */
    fun merge(
        primary: List<Cell>,
        secondary: List<Cell>,
    ): List<Cell> {
        val byKey = LinkedHashMap<String, Cell>()
        for (cell in primary + secondary) {
            val earlier = byKey[cell.key]
            byKey[cell.key] = earlier?.copy(
                registered = earlier.registered || cell.registered,
                rsrp = earlier.rsrp ?: cell.rsrp,
                note = earlier.note.ifEmpty { cell.note },
                band = earlier.band ?: cell.band,
                plmn = earlier.plmn ?: cell.plmn,
                operator = earlier.operator ?: cell.operator,
                bandwidthKhz = earlier.bandwidthKhz ?: cell.bandwidthKhz,
            ) ?: cell
        }
        return byKey.values.sortedWith(displayOrder)
    }
}
