package com.noorzzz.nhspectrum.data.repo

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothDevice
import android.os.ParcelUuid
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult as BleScanResult
import android.bluetooth.le.ScanSettings
import android.content.pm.PackageManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellInfo
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.TelephonyManager
import android.util.Log
import android.os.SystemClock
import java.util.concurrent.TimeUnit
import com.noorzzz.nhspectrum.data.cellular.CellCandidate
import com.noorzzz.nhspectrum.data.cellular.CellIdentityValidator
import androidx.core.content.ContextCompat
import com.noorzzz.nhspectrum.data.wifi.WifiBandClassifier
import com.noorzzz.nhspectrum.data.models.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

class ScannerRepository(private val context: Context) {

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val _wifiStatus = MutableStateFlow("Paused")
    val wifiStatus = _wifiStatus.asStateFlow()
    private val _cellStatus = MutableStateFlow("Paused")
    val cellStatus = _cellStatus.asStateFlow()
    private val _history = MutableStateFlow<List<ChannelFrame>>(emptyList())
    val history = _history.asStateFlow()
    private var cellGeneration = 0L
    private var lastWifiUs = 0L
    private var bluetoothPower: Boolean? = null
    private var legacyOnly = false
    private var activeBle: ScanCallback? = null
    @Volatile private var bleScanning = false
    private val _bleStatus = MutableStateFlow("BLE scanner not started")
    val bleStatus: StateFlow<String> = _bleStatus.asStateFlow()

    private val _snapshot = MutableStateFlow(ScanSnapshot())
    val snapshot: StateFlow<ScanSnapshot> = _snapshot.asStateFlow()

    private val wifiCache = ConcurrentHashMap<String, WifiSignal>()
    private val bleCache = ConcurrentHashMap<String, BleSignal>()
    private val ridUuid = ParcelUuid.fromString("0000fffa-0000-1000-8000-00805f9b34fb")

    // ---------- BLE passive discovery ----------
    @SuppressLint("MissingPermission")
    fun checkBluetoothPower() {
        val on = runCatching { bluetoothManager?.adapter?.isEnabled }.getOrNull() ?: return
        if (on == bluetoothPower) return
        bluetoothPower = on
        if (on) startBleScan() else {
            stopBleScan()
            bleCache.clear()
            _snapshot.value = _snapshot.value.copy(ble = emptyList(), drones = emptyList())
            _bleStatus.value = "Bluetooth is off"
        }
    }

    @SuppressLint("MissingPermission")
    fun startBleScan() {
        if (bleScanning) return
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            _bleStatus.value = "BLE is not supported by this device"
            return
        }
        val scanGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
        if (!scanGranted) { _bleStatus.value = "Bluetooth scan permission required"; return }
        val adapter = bluetoothManager?.adapter
        if (adapter == null) { _bleStatus.value = "Bluetooth adapter unavailable"; return }
        val enabled = try { adapter.isEnabled } catch (_: SecurityException) { null }
        bluetoothPower = enabled
        if (enabled == false) { _bleStatus.value = "Turn Bluetooth on to scan nearby BLE advertisements"; return }
        val scanner = try { adapter.bluetoothLeScanner } catch (_: SecurityException) { null }
        if (scanner == null) { _bleStatus.value = "BLE scanner unavailable"; return }
        try {
            val extended = !legacyOnly && runCatching { adapter.isLeExtendedAdvertisingSupported }.getOrDefault(false)
            val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .setLegacy(!extended).setReportDelay(0L).build()
            val callback = newBleCallback(extended)
            activeBle = callback
            bleScanning = true
            try {
                scanner.startScan(null, settings, callback)
            } catch (error: Exception) {
                activeBle = null
                bleScanning = false
                if (extended && error !is SecurityException) {
                    legacyOnly = true
                    startBleScan()
                    return
                }
                throw error
            }
            _bleStatus.value = "Scanning for nearby BLE advertisements"
        } catch (e: SecurityException) {
            _bleStatus.value = "Bluetooth permission denied by Android"
            Log.e("NHSpectrum", "BLE permission rejected", e)
        } catch (e: Exception) {
            _bleStatus.value = "BLE scan could not start: " + (e.message ?: "unknown error")
            Log.e("NHSpectrum", "BLE scan could not start", e)
        }
    }

    @SuppressLint("MissingPermission")
    fun stopBleScan() {
        if (!bleScanning) return
        val active = activeBle
        activeBle = null
        try { if (active != null) bluetoothManager?.adapter?.bluetoothLeScanner?.stopScan(active) } catch (_: Exception) {}
        bleScanning = false
        _bleStatus.value = "BLE scan paused"
    }

    @SuppressLint("MissingPermission")
    private fun newBleCallback(extended: Boolean): ScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: BleScanResult) {
            try {
                if (activeBle !== this || !bleScanning || RadioMetadata.validSignalDbm(result.rssi) == null) return
                val now = MeasurementTime.epoch(result.timestampNanos / 1_000_000L,
                    SystemClock.elapsedRealtime(), System.currentTimeMillis(), 120_000) ?: return
                val record = result.scanRecord
                val exposedAddress = try { result.device.address } catch (_: SecurityException) { null }
                val address = exposedAddress ?: "BLE-ANON-${System.identityHashCode(result.device).toString(16)}"
                val displayAddress = exposedAddress ?: "Not exposed by Android"
                val companies = record?.manufacturerSpecificData
                val ids = if (companies == null) emptyList() else List(companies.size()) { companies.keyAt(it) }
                val services = (record?.serviceUuids.orEmpty() + record?.serviceData?.keys.orEmpty())
                    .map { it.uuid.toString() }.distinct()
                val previous = bleCache[address]
                if (previous != null && previous.lastSeen > now) return
                val paired = runCatching { result.device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                val label = record?.deviceName.orEmpty().ifBlank {
                    if (paired) runCatching { result.device.name }.getOrNull().orEmpty() else ""
                }
                bleCache[address] = BleSignal(
                    id = address, name = label, address = displayAddress, rssi = result.rssi,
                    txPower = record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE }, lastSeen = now,
                    companyIds = ids, serviceUuids = services, paired = paired, extended = !result.isLegacy,
                    connectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.isConnectable else null
                )

                // OpenDroneID BLE advertisements: service UUID 0xFFFA, app code 0x0D.
                RemoteFrame.category(record?.getServiceData(ridUuid))?.let { category ->
                    val droneId = "BLE-RID:" + address
                    val drone = DroneSignal(droneId, "Remote ID · $category", result.rssi, now)
                    _snapshot.value = _snapshot.value.copy(
                        drones = (_snapshot.value.drones.filterNot { it.id == droneId } + drone).takeLast(128)
                    )
                }
                if (bleCache.size > 512) bleCache.minByOrNull { it.value.lastSeen }?.let { bleCache.remove(it.key) }

            } catch (e: SecurityException) {
                _bleStatus.value = "BLE data access blocked · grant Nearby devices permission"
                Log.w("NHSpectrum", "Could not read BLE scan result", e)
            } catch (e: Exception) {
                Log.e("NHSpectrum", "Could not parse BLE scan result", e)
            }
        }

        override fun onBatchScanResults(results: MutableList<BleScanResult>) { results.forEach { onScanResult(0, it) } }
        override fun onScanFailed(errorCode: Int) {
            if (activeBle !== this) return
            activeBle = null
            bleScanning = false
            if (extended && errorCode == ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED) {
                legacyOnly = true
                startBleScan()
                return
            }
            _bleStatus.value = when (errorCode) {
                ScanCallback.SCAN_FAILED_ALREADY_STARTED -> "BLE scan already active"
                ScanCallback.SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "BLE scanner registration failed"
                ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED -> "BLE scanning is unsupported"
                ScanCallback.SCAN_FAILED_INTERNAL_ERROR -> "Android BLE scanner internal error"
                ScanCallback.SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES -> "BLE scanner out of hardware resources"
                else -> "BLE scan failed · error " + errorCode
            }
            Log.e("NHSpectrum", _bleStatus.value)
        }
    }
    // ---------- WiFi ----------
    @SuppressLint("MissingPermission")
    fun startWifiScan() {
        val fineLocationGranted = context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fineLocationGranted) {
            _wifiStatus.value = "Precise location permission required"
            return
        }
        try {
            _wifiStatus.value = when {
                wifiManager == null -> "Wi-Fi service unavailable"
                !wifiReceiverRegistered -> "Result receiver unavailable"
                !wifiManager.isWifiEnabled -> "Wi-Fi disabled"
                context.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == false ->
                    "Turn on phone location for Wi-Fi scans"
                wifiManager.startScan() -> "Requested · awaiting Android results"
                else -> "Throttled or rejected · showing recent results only"
            }
        } catch (_: SecurityException) {
            _wifiStatus.value = "Android denied Wi-Fi access"
        } catch (_: Exception) {
            _wifiStatus.value = "Wi-Fi request failed"
        }
    }

    @SuppressLint("MissingPermission")
    private val wifiReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (!wifiReceiverRegistered || intent?.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
            if (intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)) readWifiScanResults()
            else _wifiStatus.value = "No update · cached broadcast ignored"
        }
    }

    @SuppressLint("MissingPermission")
    private fun readWifiScanResults() {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Log.w("NHSpectrum", "Wi-Fi scan results withheld: precise location permission is not granted")
            return
        }
        try {
            processWifiResults(wifiManager?.scanResults.orEmpty())
        } catch (e: SecurityException) {
            _wifiStatus.value = "Android denied Wi-Fi results"
        } catch (_: Exception) {
            _wifiStatus.value = "Wi-Fi results unavailable"
        }
    }

    private var wifiReceiverRegistered = false

    fun registerWifiReceiver() {
        if (wifiReceiverRegistered) return
        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        try {
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(wifiReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else @Suppress("DEPRECATION") context.registerReceiver(wifiReceiver, filter)
            wifiReceiverRegistered = true
        } catch (e: Exception) {
            Log.e("NHSpectrum", "Wi-Fi receiver registration failed", e)
        }
    }

    fun unregisterWifiReceiver() {
        if (!wifiReceiverRegistered) return
        try { context.unregisterReceiver(wifiReceiver) } catch (_: Exception) {}
        finally { wifiReceiverRegistered = false }
    }

    private fun processWifiResults(results: List<ScanResult>) {
        try {
            val now = System.currentTimeMillis()
            val elapsed = SystemClock.elapsedRealtime()
            val batch = mutableListOf<WifiSignal>()
            results.forEach { r ->
                val bssid = r.BSSID ?: return@forEach
                if (r.timestamp <= lastWifiUs || RadioMetadata.validSignalDbm(r.level) == null) return@forEach
                val measured = MeasurementTime.epoch(r.timestamp / 1000L, elapsed, now, 120_000L) ?: return@forEach
                val info = WifiBandClassifier.classify(r.frequency)
                val security = r.capabilities.orEmpty()
                val signal = WifiSignal(
                    id = bssid,
                    ssid = (if (Build.VERSION.SDK_INT >= 33) r.wifiSsid?.toString()?.removeSurrounding("\"") else r.SSID)?.ifBlank { "<hidden>" } ?: "<hidden>",
                    bssid = bssid,
                    rssi = r.level,
                    frequency = r.frequency,
                    channel = info.channel ?: 0,
                    band = info.band.label,
                    security = RadioMetadata.securityFromCapabilities(security),
                    ciphers = RadioMetadata.ciphers(security),
                    lastSeen = measured,
                    centerMhz = r.centerFreq0.takeIf { it > 0 },
                    secondCenterMhz = r.centerFreq1.takeIf { r.channelWidth == ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ && it > 0 },
                    standard = if (Build.VERSION.SDK_INT >= 30) when (r.wifiStandard) {
                        ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
                        ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 · 802.11n"
                        ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 · 802.11ac"
                        ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 · 802.11ax"
                        ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 · 802.11be"
                        else -> null
                    } else null,
                    channelWidthMhz = when (r.channelWidth) {
                        ScanResult.CHANNEL_WIDTH_20MHZ -> 20
                        ScanResult.CHANNEL_WIDTH_40MHZ -> 40
                        ScanResult.CHANNEL_WIDTH_80MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 80
                        ScanResult.CHANNEL_WIDTH_160MHZ -> 160
                        ScanResult.CHANNEL_WIDTH_320MHZ -> 320
                        else -> null
                    }
                )
                if (measured >= (wifiCache[bssid]?.lastSeen ?: 0L)) wifiCache[bssid] = signal
                batch += signal
            }
            val latest = results.maxOfOrNull { if (it.timestamp / 1000L <= elapsed) it.timestamp else 0L } ?: 0L
            lastWifiUs = maxOf(lastWifiUs, latest)
            _history.value = ChannelHistory.append(_history.value, batch)
            _wifiStatus.value = if (batch.isEmpty()) "No new valid readings" else "${batch.size} new readings"
            expire()
        } catch (e: Exception) {
            _wifiStatus.value = "Wi-Fi results unavailable"
            Log.w("NHSpectrum", "Could not read results", e)
        }
    }

    // ---------- Cellular (read-only serving/neighbor cell observations) ----------
    @SuppressLint("MissingPermission")
    fun scanCell() {
        val request = ++cellGeneration
        val locationGranted = context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val phoneStateGranted = context.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (!locationGranted || !phoneStateGranted) {
            _cellStatus.value = "Precise location and phone permission required"
            return
        }
        val feature = if (Build.VERSION.SDK_INT >= 33) PackageManager.FEATURE_TELEPHONY_RADIO_ACCESS
            else PackageManager.FEATURE_TELEPHONY
        if (telephonyManager == null || !context.packageManager.hasSystemFeature(feature)) {
            _cellStatus.value = "Modem service unavailable"
            Log.i("NHSpectrum", "Cell scan unavailable: this device does not expose telephony radio access")
            _snapshot.value = _snapshot.value.copy(cell = emptyList())
            return
        }

        try {
            _cellStatus.value = "Waiting for modem"
            telephonyManager.requestCellInfoUpdate(context.mainExecutor, object : TelephonyManager.CellInfoCallback() {
                override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                    if (request != cellGeneration) return
                    val now = System.currentTimeMillis()
                    val nowElapsedNanos = SystemClock.elapsedRealtimeNanos()
                    val list = cellInfo.orEmpty().mapNotNull { info ->
                        @Suppress("DEPRECATION")
                        val timestampNanos = if (Build.VERSION.SDK_INT >= 30) TimeUnit.MILLISECONDS.toNanos(info.timestampMillis)
                            else info.timeStamp
                        val measured = MeasurementTime.epoch(timestampNanos / 1_000_000L,
                            nowElapsedNanos / 1_000_000L, now, 120_000L) ?: return@mapNotNull null
                        when (info) {
                            is CellInfoLte -> {
                                val identity = info.cellIdentity
                                val strength = info.cellSignalStrength
                                val candidate = CellCandidate(
                                    technology = "LTE",
                                    cellId = identity.ci.toLong(),
                                    tac = identity.tac,
                                    pci = identity.pci,
                                    signalDbm = strength.rsrp.takeIf { it != Int.MAX_VALUE },
                                    registered = info.isRegistered,
                                    timestampNanos = timestampNanos
                                )
                                if (!CellIdentityValidator.validate(candidate, nowElapsedNanos).accepted) return@mapNotNull null
                                val operator = identity.operatorAlphaShort?.toString().orEmpty()
                                    .ifBlank { identity.operatorAlphaLong?.toString().orEmpty() }
                                val bands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    runCatching { identity.bands.filter { it > 0 }.joinToString(",") { "B$it" } }.getOrDefault("")
                                } else ""
                                CellSignal(
                                    id = "LTE:${identity.ci}", type = "LTE", operator = operator,
                                    cid = identity.ci.toLong(), tac = identity.tac, pci = identity.pci,
                                    rsrp = strength.rsrp, rsrq = strength.rsrq.takeIf { it != Int.MAX_VALUE } ?: Int.MIN_VALUE,
                                    band = bands, lastSeen = measured,
                                    channelNumber = identity.earfcn.takeIf { it >= 0 } ?: Int.MIN_VALUE,
                                    registered = info.isRegistered
                                )
                            }
                            is CellInfoNr -> {
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@mapNotNull null
                                val identity = info.cellIdentity
                                val strength = info.cellSignalStrength
                                val nci = readNumericProperty(identity, "getNci", -1L)
                                val tac = readNumericProperty(identity, "getTac", -1L).toInt()
                                val pci = readNumericProperty(identity, "getPci", -1L).toInt()
                                val rsrp = readNumericProperty(strength, "getSsRsrp", Int.MAX_VALUE.toLong()).toInt()
                                val candidate = CellCandidate(
                                    technology = "NR", cellId = nci, tac = tac, pci = pci,
                                    signalDbm = rsrp.takeIf { it != Int.MAX_VALUE },
                                    registered = info.isRegistered, timestampNanos = timestampNanos
                                )
                                if (!CellIdentityValidator.validate(candidate, nowElapsedNanos).accepted) return@mapNotNull null
                                val operator = identity.operatorAlphaShort?.toString().orEmpty()
                                    .ifBlank { identity.operatorAlphaLong?.toString().orEmpty() }
                                val bands = readIntArrayProperty(identity, "getBands").filter { it > 0 }.joinToString(",") { "n$it" }
                                CellSignal(
                                    id = "NR:$nci", type = "NR 5G", operator = operator,
                                    cid = nci, tac = tac, pci = pci, rsrp = rsrp,
                                    rsrq = readNumericProperty(strength, "getSsRsrq", Int.MAX_VALUE.toLong()).toInt()
                                        .takeIf { it != Int.MAX_VALUE } ?: Int.MIN_VALUE,
                                    band = bands, lastSeen = measured,
                                    channelNumber = readNumericProperty(identity, "getNrarfcn", Int.MIN_VALUE.toLong()).toInt(),
                                    registered = info.isRegistered
                                )
                            }
                            else -> null
                        }
                    }.distinctBy { it.id }
                    _cellStatus.value = "Last update · ${list.size} valid cells"
                    _snapshot.value = _snapshot.value.copy(cell = list)
                    Log.d("NHSpectrum", "Fresh modem cell update: accepted ${list.size} validated LTE/NR observations")
                }

                override fun onError(errorCode: Int, detail: Throwable?) {
                    if (request != cellGeneration) return
                    _cellStatus.value = "Modem error $errorCode"
                    Log.w("NHSpectrum", "CellInfo update failed: error=$errorCode", detail)
                }
            })
        } catch (e: SecurityException) {
            _cellStatus.value = "Permission denied"
            Log.w("NHSpectrum", "Android denied access to cellular information", e)
        } catch (e: UnsupportedOperationException) {
            _cellStatus.value = "Modem updates unsupported"
            Log.i("NHSpectrum", "CellInfo update is unsupported on this device", e)
        } catch (e: Exception) {
            _cellStatus.value = "Cell update failed"
            Log.e("NHSpectrum", "Cell scan failed", e)
        }
    }

    // ---------- helpers ----------
    /** Publish at a bounded rate, including periods with no new callbacks. */
    fun expire() {
        val now = System.currentTimeMillis()
        wifiCache.entries.removeIf { !MeasurementTime.recent(it.value.lastSeen, now) }
        bleCache.entries.removeIf { !MeasurementTime.recent(it.value.lastSeen, now) }
        if (bleScanning) _bleStatus.value =
            if (context.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == false)
                "Enable phone location for BLE results"
            else "Listening · ${bleCache.size} recent BLE readings"
        _snapshot.value = _snapshot.value.copy(
            wifi = wifiCache.values.sortedByDescending { it.rssi },
            ble = bleCache.values.sortedByDescending { it.rssi },
            cell = _snapshot.value.cell.filter { MeasurementTime.recent(it.lastSeen, now) },
            drones = _snapshot.value.drones.filter { MeasurementTime.recent(it.lastSeen, now) }
        )
    }

    // Reflection keeps this optional NR metadata compatible across vendor/API SDK stubs.
    private fun readNumericProperty(target: Any, getter: String, fallback: Long): Long {
        return try {
            (target.javaClass.getMethod(getter).invoke(target) as? Number)?.toLong() ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun readIntArrayProperty(target: Any, getter: String): IntArray {
        return try {
            target.javaClass.getMethod(getter).invoke(target) as? IntArray ?: intArrayOf()
        } catch (_: Exception) {
            intArrayOf()
        }
    }

    fun pause() {
        cellGeneration++
        unregisterWifiReceiver()
        stopBleScan()
        bluetoothPower = null
        _wifiStatus.value = "Paused"
        _cellStatus.value = "Paused"
        _bleStatus.value = "Paused"
        wifiCache.clear()
        bleCache.clear()
        _snapshot.value = ScanSnapshot()
    }

    fun clearHistory() { _history.value = emptyList() }
}
