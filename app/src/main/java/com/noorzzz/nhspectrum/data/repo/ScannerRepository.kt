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
import android.util.Log
import com.noorzzz.nhspectrum.data.cellular.AndroidModem
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.noorzzz.nhspectrum.data.wifi.WifiBandClassifier
import com.noorzzz.nhspectrum.data.models.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

class ScannerRepository(private val context: Context) {

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val modem = AndroidModem(context)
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

    private val totals = SessionTotals()
    internal val seen = totals.counts
    private val _snapshot = MutableStateFlow(ScanSnapshot())
    val snapshot: StateFlow<ScanSnapshot> = _snapshot.asStateFlow()

    private var openedAt = 0L
    private val monitor = ActivityMonitor()
    private val _health = MutableStateFlow(RadioHealth())
    internal val health = _health.asStateFlow()
    private var economy = false
    private var anchor: Waypoint? = null
    private var since = 0L

    // Use only the GPS stream the user already opened. A single receiver anchor,
    // never per-device positions. Discard old display rows after substantial movement.
    fun receiverMoved(point: Waypoint, accuracy: Float, time: Long) {
        if (accuracy !in 0.01f..25f || time <= since) return
        val from = anchor
        if (from == null) anchor = point
        else if (guide(from,point,accuracy).distance > 80) {
            anchor = point
            since = time
            monitor.clear()
            expire()
        }
    }

    fun begin(lowPower: Boolean) {
        economy = lowPower
        openedAt = SystemClock.elapsedRealtime()
        lastWifiUs = maxOf(lastWifiUs, openedAt * 1000L)
    }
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
            monitor.resetBle()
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
                val measuredAt = result.timestampNanos / 1_000_000L
                if (measuredAt < openedAt) return
                val now = MeasurementTime.epoch(measuredAt,
                    SystemClock.elapsedRealtime(), System.currentTimeMillis(), LiveWindow.BLE) ?: return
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
                    connectable = result.isConnectable
                )

                if (exposedAddress != null) monitor.advertisement(measuredAt, bleCache.getValue(address))
                totals.record(Source.BLE, exposedAddress)
                // OpenDroneID BLE advertisements: service UUID 0xFFFA, app code 0x0D.
                RemoteFrame.category(record?.getServiceData(ridUuid))?.let { category ->
                    totals.record(Source.REMOTE_ID, exposedAddress)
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
            monitor.resetBle()
            bleCache.clear()
            _snapshot.value = _snapshot.value.copy(ble = emptyList(), drones = emptyList())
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
                else -> "Scan delayed by Android"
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
            else {
                _wifiStatus.value = "No update · waiting for a new scan"
                expire()
            }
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
                val measured = MeasurementTime.epoch(r.timestamp / 1000L, elapsed, now, LiveWindow.WIFI) ?: return@forEach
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
                batch += signal
            }
            // Only a successful scan replaces the visible batch. Android can include
            // unchanged results from earlier sweeps, which the watermark excludes.
            val fresh = LiveWindow.wifiBatch(batch, now)
            lastWifiUs = maxOf(lastWifiUs, results.maxOfOrNull {
                if (it.timestamp / 1000L <= elapsed) it.timestamp else 0L
            } ?: 0L)
            if (!LiveWindow.replaceWifi(true, results.isEmpty(), fresh.size)) {
                _wifiStatus.value = "Cached results · waiting for a new scan"
                expire()
                return
            }
            monitor.wifi(elapsed, fresh)
            fresh.forEach { totals.record(Source.WIFI, it.bssid) }
            _snapshot.value = _snapshot.value.copy(wifi = fresh)
            _history.value = ChannelHistory.append(_history.value, fresh)
            _wifiStatus.value = if (fresh.isEmpty()) "Waiting for new Wi-Fi readings" else "${fresh.size} new readings"
            expire()
        } catch (e: Exception) {
            _wifiStatus.value = "Wi-Fi results unavailable"
            Log.w("NHSpectrum", "Could not read results", e)
        }
    }

    // Called from the foreground scan job. A canceled refresh cannot repopulate a paused UI.
    suspend fun scanCell() {
        val request = ++cellGeneration
        try {
            modem.refresh { readings, status ->
                if (request == cellGeneration) {
                    val now = System.currentTimeMillis()
                    val start = now - (SystemClock.elapsedRealtime() - openedAt)
                    val live = readings.filter { it.lastSeen >= maxOf(start,since) && MeasurementTime.recent(it.lastSeen, now, LiveWindow.CELL) }
                    totals.cells(live)
                    _snapshot.value = _snapshot.value.copy(cell = live)
                    _cellStatus.value = status
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            if (request == cellGeneration) {
                _snapshot.value = _snapshot.value.copy(cell = emptyList())
                _cellStatus.value = "Modem unavailable · check location and cellular access"
            }
        }
    }

    // ---------- helpers ----------
    /** Publish at a bounded rate, including periods with no new callbacks. */
    fun expire() {
        val now = System.currentTimeMillis()
        val before = _snapshot.value
        val locationOff = context.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == false
        val wifiOff = wifiReceiverRegistered && runCatching { wifiManager?.isWifiEnabled == false }.getOrDefault(false)
        if (locationOff) { bleCache.clear(); monitor.clear() }
        else if (wifiOff) monitor.resetWifi()
        _health.value = monitor.tick(SystemClock.elapsedRealtime())
        bleCache.entries.removeIf { it.value.lastSeen < since || !MeasurementTime.recent(it.value.lastSeen, now, LiveWindow.BLE_DISPLAY) }
        if (bleScanning) _bleStatus.value =
            if (locationOff) "Enable phone location for BLE results"
            else "Listening · ${bleCache.size} recent BLE readings"
        val live = if (locationOff) ScanSnapshot() else LiveWindow.display(
            before.copy(ble = bleCache.values.sortedByDescending { it.rssi }), now, economy, since)
        _snapshot.value = if (wifiOff) live.copy(wifi = emptyList()) else live
        if (wifiReceiverRegistered) {
            if (wifiOff) _wifiStatus.value = "Wi-Fi disabled"
            else if (locationOff) _wifiStatus.value = "Turn on phone location for Wi-Fi scans"
            else if (before.wifi.isNotEmpty() && live.wifi.isEmpty()) _wifiStatus.value = "Waiting for a fresh Android scan"
        }
    }

    fun pause() {
        cellGeneration++
        unregisterWifiReceiver()
        stopBleScan()
        bluetoothPower = null
        monitor.clear()
        _health.value = RadioHealth()
        since = 0L
        anchor = null
        _wifiStatus.value = "Paused"
        _cellStatus.value = "Paused"
        _bleStatus.value = "Paused"
        bleCache.clear()
        _snapshot.value = ScanSnapshot()
    }

    fun clearHistory() {
        _history.value = emptyList()
        totals.reset()
    }
}
