package com.noorzzz.nhspectrum.data.cellular

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import android.telephony.*
import com.noorzzz.nhspectrum.data.models.CellSignal
import com.noorzzz.nhspectrum.data.models.LiveWindow
import com.noorzzz.nhspectrum.data.models.MeasurementTime
import kotlinx.coroutines.*
import kotlin.coroutines.resume

/** One bounded foreground refresh. Android owns the radio schedule. */
@SuppressLint("MissingPermission")
internal class AndroidModem(private val context: Context) {
    private data class Radio(val manager: TelephonyManager, val slot: Int?, val name: String)
    private data class Reply(val cells: List<CellSignal>, val error: String? = null)
    private val worker = Dispatchers.IO.asExecutor()

    private fun permitted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh(publish: (List<CellSignal>, String) -> Unit) {
        val base = context.getSystemService(TelephonyManager::class.java)
        val pm = context.packageManager
        val hasRadio = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) ||
            (Build.VERSION.SDK_INT >= 33 && pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS))
        if (base == null || !hasRadio) {
            publish(emptyList(), "No cellular modem reported")
            return
        }
        if (!permitted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            publish(emptyList(), "Allow precise location for cell information")
            return
        }
        if (context.getSystemService(LocationManager::class.java)?.isLocationEnabled == false) {
            publish(emptyList(), "Turn on phone location to receive cell information")
            return
        }
        val phone = permitted(Manifest.permission.READ_PHONE_STATE)
        val radios = withContext(Dispatchers.IO) {
            val active = if (!phone) emptyList() else runCatching {
                context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
                    .filter { it.subscriptionId >= 0 }.distinctBy { it.subscriptionId }
                    .mapNotNull { sim ->
                        runCatching {
                            Radio(base.createForSubscriptionId(sim.subscriptionId),
                                sim.simSlotIndex.takeIf { it >= 0 }?.plus(1),
                                sim.carrierName?.toString().orEmpty().take(54))
                        }.getOrNull()
                    }
            }.getOrDefault(emptyList())
            active.ifEmpty { listOf(Radio(base,null,"")) }
        }
        val label = when {
            !phone -> "All radios · SIM labels optional"
            radios.none { it.slot != null } -> "All radios · no visible SIM"
            else -> radios.joinToString("  /  ") { "SIM ${it.slot} ${it.name}".trim() }
        }
        // getAllCellInfo is device-wide, including when no SIM list is available.
        // Do not label cached cells with the default SIM or refresh their timestamps.
        suspend fun deviceCells() = withContext(Dispatchers.IO) {
            runCatching { base.allCellInfo.orEmpty().mapNotNull { convert(it,null) } }.getOrDefault(emptyList())
        }
        val cached = deviceCells() + withContext(Dispatchers.IO) { radios.flatMap { signalReadings(it) } }
        // Keep the last live result during the request. Never briefly restore an older cache.
        val replies = coroutineScope {
            radios.map { radio -> async(Dispatchers.IO) { query(radio) } }.awaitAll()
        }
        val updated = replies.flatMap { it.cells }
        // When there is no usable default subscription, a callback may be empty
        // even if the system list was updated while we were waiting for it.
        val supplemental = if (updated.isEmpty()) deviceCells() else emptyList()
        val results = ModemPolicy.merge(
            if (updated.isNotEmpty()) updated + cached.filter { it.signalOnly }
            else supplemental + cached.filter { it.signalOnly }, System.currentTimeMillis())
        val status = when {
            updated.isNotEmpty() -> "Modem updated"
            results.any { !it.signalOnly } -> "Recent modem cache"
            results.isNotEmpty() -> "Signal available · cell identity unavailable"
            android.provider.Settings.Global.getInt(context.contentResolver,
                android.provider.Settings.Global.AIRPLANE_MODE_ON, 0) == 1 -> "Airplane mode is on"
            radios.none { it.slot != null } -> "No recent reports. Some phones return no cells without an active SIM."
            else -> "No recent cell data"
        }
        val errors = replies.mapNotNull { it.error }.distinct()
        publish(results, (listOf(label, status) + errors).joinToString("  ·  "))
    }

    private suspend fun query(radio: Radio): Reply = withTimeoutOrNull(8_000L) {
        suspendCancellableCoroutine<Reply> { waiter ->
            val completed = java.util.concurrent.atomic.AtomicBoolean()
            fun finish(reply: Reply) {
                if (completed.compareAndSet(false, true) && waiter.isActive) waiter.resume(reply)
            }
            val callback = object : TelephonyManager.CellInfoCallback() {
                override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                    finish(Reply(cellInfo.mapNotNull { convert(it,radio) }))
                }
                override fun onError(errorCode: Int, detail: Throwable?) {
                    finish(Reply(emptyList(),"Modem error $errorCode"))
                }
            }
            try {
                radio.manager.requestCellInfoUpdate(worker,callback)
            } catch (_: SecurityException) {
                finish(Reply(emptyList(),"Android denied cell access"))
            } catch (_: RuntimeException) {
                finish(Reply(emptyList(),"Refresh unavailable"))
            }
        }
    } ?: Reply(emptyList(),"Modem timeout")

    private fun epoch(elapsed: Long) = MeasurementTime.epoch(elapsed, SystemClock.elapsedRealtime(),
        System.currentTimeMillis(), LiveWindow.CELL)

    private fun convert(info: CellInfo, radio: Radio?): CellSignal? = runCatching {
        @Suppress("DEPRECATION")
        val stamp = if (Build.VERSION.SDK_INT >= 30) info.timestampMillis else info.timeStamp / 1_000_000L
        val time = epoch(stamp) ?: return null
        val registered = info.isRegistered
        fun row(identity: CellIdentity, tech: String, code: String?, dbm: Int, metric: String, id: Long,
                area: Int, physical: Int, channel: Int, quality: Int = Int.MIN_VALUE, band: String = ""): CellSignal? {
            val name = identity.operatorAlphaShort?.toString().orEmpty()
                .ifBlank { identity.operatorAlphaLong?.toString().orEmpty() }
                .ifBlank { if (registered) radio?.name.orEmpty() else "" }
            return ModemPolicy.reading(tech,name,code.orEmpty(),radio?.slot,registered,dbm,metric,
                time,System.currentTimeMillis(),id,area,physical,channel,quality,band)
        }
        when (info) {
            is CellInfoLte -> with(info.cellIdentity) {
                val s = info.cellSignalStrength
                val bands = if (Build.VERSION.SDK_INT >= 30) runCatching {
                    this.bands.filter { it > 0 }.joinToString { "B$it" }
                }.getOrDefault("") else ""
                row(this,"LTE",mccString.orEmpty()+mncString.orEmpty(),s.rsrp,"RSRP",ci.toLong(),tac,pci,earfcn,s.rsrq,bands)
            }
            is CellInfoNr -> with(info.cellIdentity as CellIdentityNr) {
                val s = info.cellSignalStrength as CellSignalStrengthNr
                val bands = if (Build.VERSION.SDK_INT >= 30) runCatching {
                    this.bands.filter { it > 0 }.joinToString { "n$it" }
                }.getOrDefault("") else ""
                val ss = s.ssRsrp in -160..-1
                row(this,"NR 5G",mccString.orEmpty()+mncString.orEmpty(),
                    if (ss) s.ssRsrp else s.csiRsrp, if (ss) "SS-RSRP" else "CSI-RSRP",
                    nci,tac,pci,nrarfcn,if (ss) s.ssRsrq else s.csiRsrq,bands)
            }
            is CellInfoCdma -> with(info.cellIdentity) {
                row(this,"CDMA",null,info.cellSignalStrength.dbm,"Power",
                    basestationId.toLong(),systemId,networkId,-1)
            }
            is CellInfoGsm -> with(info.cellIdentity) {
                row(this,"GSM",mccString.orEmpty()+mncString.orEmpty(),info.cellSignalStrength.dbm,"RSSI",
                    cid.toLong(),lac,bsic,arfcn)
            }
            is CellInfoWcdma -> with(info.cellIdentity) {
                row(this,"WCDMA",mccString.orEmpty()+mncString.orEmpty(),info.cellSignalStrength.dbm,"RSCP",
                    cid.toLong(),lac,psc,uarfcn)
            }
            is CellInfoTdscdma -> with(info.cellIdentity) {
                row(this,"TD-SCDMA",mccString.orEmpty()+mncString.orEmpty(),info.cellSignalStrength.dbm,
                    "RSCP",cid.toLong(),lac,cpid,uarfcn)
            }
            else -> null
        }
    }.getOrNull()

    // Android 10 does not expose the age of SignalStrength. Omit that fallback
    // rather than assigning a fresh time to an old reading.
    private fun signalReadings(radio: Radio): List<CellSignal> {
        if (Build.VERSION.SDK_INT < 30 || radio.slot == null) return emptyList()
        return runCatching {
            val snapshot = radio.manager.signalStrength ?: return emptyList()
            val time = epoch(snapshot.timestampMillis) ?: return emptyList()
            val code = radio.manager.networkOperator.orEmpty()
            snapshot.cellSignalStrengths.mapNotNull { power ->
                val (tech, metric) = when (power) {
                    is CellSignalStrengthNr -> "NR 5G" to "SS-RSRP"
                    is CellSignalStrengthLte -> "LTE" to "RSRP"
                    is CellSignalStrengthCdma -> "CDMA" to "Power"
                    is CellSignalStrengthGsm -> "GSM" to "RSSI"
                    is CellSignalStrengthWcdma -> "WCDMA" to "RSCP"
                    is CellSignalStrengthTdscdma -> "TD-SCDMA" to "RSCP"
                    else -> return@mapNotNull null
                }
                ModemPolicy.reading(tech,radio.name,code,radio.slot,false,power.dbm,metric,
                    time,System.currentTimeMillis(),signalOnly = true)
            }
        }.getOrDefault(emptyList())
    }
}
