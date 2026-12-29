package dev.ririxi.bunnylock.data

import android.annotation.SuppressLint
import android.content.Context
import android.telephony.CellIdentityGsm
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import dev.ririxi.bunnylock.core.Bands
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val FRESH_SCAN_WAIT = 4.seconds

private fun Int.availableOrNull(): Int? = takeIf { it != CellInfo.UNAVAILABLE }

class AndroidCells(
    private val context: Context,
) : CellSource {
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    override suspend fun latest(
        subId: Int,
        wait: Duration,
    ): CellReading {
        val telephony = telephonyFor(subId) ?: return CellReading()
        // The refresh callback isn't guaranteed to arrive, so the wait is capped and an earlier list is used instead.
        val cellInfo = freshCellInfo(telephony, subId, wait) ?: lastCellInfo[subId] ?: cachedCellInfo(telephony)
        return readingOf(cellInfo, telephony)
    }

    override suspend fun fresh(subId: Int): CellReading? {
        val telephony = telephonyFor(subId) ?: return null
        return freshCellInfo(telephony, subId, FRESH_SCAN_WAIT)?.let { readingOf(it, telephony) }
    }

    private fun readingOf(
        cellInfo: List<CellInfo>,
        telephony: TelephonyManager,
    ) = CellReading(cellInfo.mapNotNull(::toCell), signals(telephony))

    private fun signals(telephony: TelephonyManager): List<Signal> {
        val strength = runCatching { telephony.signalStrength }.getOrNull() ?: return emptyList()
        return strength.cellSignalStrengths.mapNotNull { signal ->
            when (signal) {
                is CellSignalStrengthLte ->
                    Signal(Rat.LTE, signal.rsrp.availableOrNull(), signal.rsrq.availableOrNull(), signal.rssnr.availableOrNull())

                is CellSignalStrengthNr ->
                    Signal(Rat.NR, signal.ssRsrp.availableOrNull(), signal.ssRsrq.availableOrNull(), signal.ssSinr.availableOrNull())

                else -> null
            }
        }
    }

    private fun telephonyFor(subId: Int): TelephonyManager? {
        val defaultTelephony = context.getSystemService(TelephonyManager::class.java) ?: return null
        return if (subId >= 0) defaultTelephony.createForSubscriptionId(subId) else defaultTelephony
    }

    private val lastCellInfo = ConcurrentHashMap<Int, List<CellInfo>>()

    private suspend fun freshCellInfo(
        telephony: TelephonyManager,
        subId: Int,
        wait: Duration,
    ): List<CellInfo>? = withTimeoutOrNull(wait) { requestCellInfo(telephony) }?.also { lastCellInfo[subId] = it }

    @SuppressLint("MissingPermission")
    private suspend fun requestCellInfo(telephony: TelephonyManager): List<CellInfo>? =
        suspendCancellableCoroutine { cont ->
            try {
                telephony.requestCellInfoUpdate(
                    callbackExecutor,
                    object : TelephonyManager.CellInfoCallback() {
                        override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                            if (cont.isActive) cont.resume(cellInfo)
                        }

                        override fun onError(
                            errorCode: Int,
                            detail: Throwable?,
                        ) {
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            } catch (_: SecurityException) {
                if (cont.isActive) cont.resume(emptyList())
            }
        }

    /** Android's cached list mixes the cells of every SIM, so it's only used when one modem is active. */
    @SuppressLint("MissingPermission")
    private fun cachedCellInfo(telephony: TelephonyManager): List<CellInfo> {
        if (telephony.activeModemCount > 1) return emptyList()
        return runCatching { telephony.allCellInfo }.getOrNull() ?: emptyList()
    }

    private fun plmnOf(
        mcc: String?,
        mnc: String?,
    ) = if (mcc.isNullOrEmpty() || mnc.isNullOrEmpty()) null else mcc + mnc

    private fun toCell(info: CellInfo): Cell? {
        val cell = baseCell(info) ?: return null
        val identity = info.cellIdentity
        val plmn =
            when (identity) {
                is CellIdentityLte -> plmnOf(identity.mccString, identity.mncString)
                is CellIdentityNr -> plmnOf(identity.mccString, identity.mncString)
                is CellIdentityWcdma -> plmnOf(identity.mccString, identity.mncString)
                is CellIdentityGsm -> plmnOf(identity.mccString, identity.mncString)
                else -> null
            }
        return cell.copy(plmn = plmn, operator = identity.operatorAlphaLong?.toString()?.takeIf { it.isNotBlank() })
    }

    private fun baseCell(info: CellInfo): Cell? =
        when (info) {
            is CellInfoLte -> lteCell(info)
            is CellInfoNr -> nrCell(info)
            is CellInfoWcdma -> wcdmaCell(info)
            is CellInfoGsm -> gsmCell(info)
            else -> null
        }

    private fun lteCell(info: CellInfoLte): Cell? {
        val identity = info.cellIdentity
        val earfcn = identity.earfcn
        if (earfcn == CellInfo.UNAVAILABLE || identity.pci == CellInfo.UNAVAILABLE) return null
        return Cell(
            Rat.LTE,
            earfcn.toLong(),
            identity.pci,
            Cells.lteBand(identity.bands, earfcn),
            registered = info.isRegistered,
            rsrp = info.cellSignalStrength.rsrp.availableOrNull(),
            source = "android",
            bandwidthKhz = identity.bandwidth.availableOrNull(),
        )
    }

    private fun nrCell(info: CellInfoNr): Cell? {
        val identity = info.cellIdentity as CellIdentityNr
        val signal = info.cellSignalStrength as CellSignalStrengthNr
        val nrarfcn = identity.nrarfcn
        if (nrarfcn == CellInfo.UNAVAILABLE || identity.pci == CellInfo.UNAVAILABLE) return null
        return Cell(
            Rat.NR,
            nrarfcn.toLong(),
            identity.pci,
            Cells.nrBand(identity.bands, nrarfcn),
            registered = info.isRegistered,
            rsrp = signal.ssRsrp.availableOrNull(),
            source = "android",
        )
    }

    private fun wcdmaCell(info: CellInfoWcdma): Cell? {
        val identity = info.cellIdentity
        if (identity.uarfcn == CellInfo.UNAVAILABLE) return null
        return Cell(
            Rat.WCDMA,
            identity.uarfcn.toLong(),
            pci = identity.psc.availableOrNull() ?: -1,
            band = Bands.wcdmaBandsAt(identity.uarfcn).firstOrNull(),
            registered = info.isRegistered,
            rsrp = info.cellSignalStrength.dbm.availableOrNull(),
            source = "android",
        )
    }

    private fun gsmCell(info: CellInfoGsm): Cell? {
        val identity = info.cellIdentity
        if (identity.arfcn == CellInfo.UNAVAILABLE) return null
        return Cell(
            Rat.GSM,
            identity.arfcn.toLong(),
            pci = identity.bsic.availableOrNull() ?: -1,
            band = Bands.gsmBandsAt(identity.arfcn).singleOrNull(),
            registered = info.isRegistered,
            rsrp = info.cellSignalStrength.dbm.availableOrNull(),
            source = "android",
        )
    }
}
