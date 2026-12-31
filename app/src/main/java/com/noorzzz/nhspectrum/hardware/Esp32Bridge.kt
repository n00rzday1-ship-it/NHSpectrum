package com.noorzzz.nhspectrum.hardware

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import android.content.pm.PackageManager
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

data class UsbEntry(val id: Int, val name: String, val ids: String, val driver: String?, val granted: Boolean)
data class UsbInventory(val status: String, val entries: List<UsbEntry> = emptyList())

/** USB CDC/UART bridge. Physical port-open and firmware handshake are separate states. */
class Esp32Bridge(private val context: Context) {
    private val usbManager = context.getSystemService(UsbManager::class.java)
    private val _inventory = MutableStateFlow(UsbInventory("Checking USB host"))
    val inventory: StateFlow<UsbInventory> = _inventory
    private val _profile = MutableStateFlow<CompanionProfile?>(null)
    val profile: StateFlow<CompanionProfile?> = _profile
    @Volatile private var generation = 0L
    private val management = EventWaterfall()
    internal fun events() = management.snapshot(android.os.SystemClock.elapsedRealtime())
    private val hello = HelloWindow()
    private val _linkHint = MutableStateFlow("")
    val linkHint: StateFlow<String> = _linkHint

    fun retryHandshake() = synchronized(receiveLock) {
        if (!_isConnected.value || !readerActive || flashing || heldLoader != null || _isReady.value) return@synchronized
        receiveLine.reset()
        hello.restart(android.os.SystemClock.elapsedRealtime())
        _linkHint.value = hello.hint
        _incoming.tryEmit("Checking installed firmware · no flash changes")
    }

    private fun tick(session: Long) = synchronized(receiveLock) {
        if (generation != session || !readerActive || flashing || heldLoader != null) return@synchronized
        expireHeartbeat()
        if (!_isReady.value && hello.poll(android.os.SystemClock.elapsedRealtime())) {
            send("hello")
            _linkHint.value = hello.hint
        }
    }

    private var lastHeartbeatMs = 0L
    fun expireHeartbeat() = synchronized(receiveLock) {
        if (_isReady.value && android.os.SystemClock.elapsedRealtime() - lastHeartbeatMs > 18000L) {
            _isReady.value = false
            _profile.value = null
            _flashSizeBytes.value = null
            management.reset()
            _incoming.tryEmit("Heartbeat expired · checking the firmware again")
            retryHandshake()
        }
    }
    private val _rom = MutableStateFlow<BootReport?>(null)
    internal val rom: StateFlow<BootReport?> = _rom
    val linkId get() = generation
    @Volatile private var pending: UsbDevice? = null
    @Volatile private var flashing = false
    @Volatile private var heldLoader: Esp32RomFlasher? = null
    private val writer = Executors.newSingleThreadExecutor()
    private var eventsRegistered = false
    private val deviceEvents = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == UsbManager.ACTION_USB_DEVICE_DETACHED) {
                val id = getUsbDevice(intent)?.deviceId
                if (id != null && (activeDriver?.device?.deviceId == id || pending?.deviceId == id)) {
                    disconnect()
                    _incoming.tryEmit("USB device removed · link closed")
                }
            }
            refreshInventory()
        }
    }

    fun refreshInventory() {
        val manager = usbManager
        _inventory.value = when {
            manager == null || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST) ->
                UsbInventory("USB host unavailable")
            else -> try {
                val devices = manager.deviceList.values.sortedBy { it.deviceId }.map { d ->
                    val driver = runCatching { UsbSerialProber.getDefaultProber().probeDevice(d) }.getOrNull()
                    UsbEntry(d.deviceId, runCatching { d.productName }.getOrNull()?.take(64) ?: "USB device",
                        "%04X:%04X".format(d.vendorId, d.productId), driver?.javaClass?.simpleName,
                        manager.hasPermission(d))
                }
                UsbInventory(if (devices.isEmpty()) "No device visible · check OTG, power and cable"
                    else "USB host · ${devices.size} attached", devices)
            } catch (_: Exception) { UsbInventory("USB inventory unavailable") }
        }
    }
    @Volatile private var port: UsbSerialPort? = null
    @Volatile private var readerActive = false
    private var usbConnection: UsbDeviceConnection? = null
    private var ioExecutor: ExecutorService? = null
    private var receiverRegistered = false
    @Volatile private var activeDriver: UsbSerialDriver? = null
    private val receiveLine = SerialLines()
    private val receiveLock = Any()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected
    private val _isConnecting = MutableStateFlow(false)
    val isConnecting: StateFlow<Boolean> = _isConnecting
    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady
    private val _flashSizeBytes = MutableStateFlow<Int?>(null)
    val flashSizeBytes: StateFlow<Int?> = _flashSizeBytes
    private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 128)
    val incoming: SharedFlow<String> = _incoming

    private val actionUsbPermission = "com.noorzzz.nhspectrum.USB_PERMISSION"

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != actionUsbPermission) return
            val target = pending ?: return
            val manager = usbManager ?: return
            val device = getUsbDevice(intent)
            if (device != null && device.deviceId != target.deviceId) return
            pending = null
            refreshInventory()
            val driver = runCatching {
                val actual = manager.deviceList[target.deviceName]
                if (actual?.deviceId == target.deviceId && manager.hasPermission(actual) &&
                    intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false))
                    UsbSerialProber.getDefaultProber().probeDevice(actual) else null
            }.getOrNull()
            if (driver == null) {
                _isConnecting.value = false
                _incoming.tryEmit("USB permission denied or device removed")
            } else openPort(driver)
        }
    }

    init {
        try {
            ContextCompat.registerReceiver(context, permissionReceiver, IntentFilter(actionUsbPermission),
                ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
            ContextCompat.registerReceiver(context, deviceEvents, IntentFilter().apply {
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
            eventsRegistered = true
        } catch (e: Exception) {
            Log.e(TAG, "USB receiver registration failed", e)
        }
        refreshInventory()
    }

    fun connect(deviceId: Int? = null) {
        val manager = usbManager ?: return
        if (_isConnected.value || _isConnecting.value || flashing) return
        _isConnecting.value = true
        try {
            val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(manager)
            val driver = drivers.singleOrNull { deviceId == null || it.device.deviceId == deviceId }
            if (driver == null) {
                _isConnecting.value = false
                _incoming.tryEmit("Select one recognized USB serial device in Hardware.")
                return
            }
            if (manager.hasPermission(driver.device)) {
                openPort(driver)
                return
            }
            check(receiverRegistered) { "USB permission receiver unavailable" }
            pending = driver.device
            val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val permission = PendingIntent.getBroadcast(context, driver.device.deviceId,
                Intent(actionUsbPermission).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or flags)
            manager.requestPermission(driver.device, permission)
            _incoming.tryEmit("Waiting for Android USB permission…")
        } catch (e: Exception) {
            pending = null
            _isConnecting.value = false
            _incoming.tryEmit("USB request failed · ${e.javaClass.simpleName}")
        }
    }

    private fun getUsbDevice(intent: Intent): UsbDevice? = try {
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    } catch (_: Exception) { null }

    private fun openPort(driver: UsbSerialDriver) {
        if (_isConnected.value) {
            _isConnecting.value = false
            return
        }
        try {
            val selectedPort = openFreshPort(driver)
            generation++
            synchronized(receiveLock) { receiveLine.reset() }
            port = selectedPort
            activeDriver = driver
            _isConnected.value = true
            _isConnecting.value = false
            _isReady.value = false
            startReader(selectedPort)
            _incoming.tryEmit("USB serial port open · 115200 8-N-1")
            _incoming.tryEmit("Verifying NHSpectrum protocol v1…")
            Log.i(TAG, "USB serial opened for ${driver.device.deviceName}")
        } catch (e: Exception) {
            Log.e(TAG, "USB serial open failed", e)
            _incoming.tryEmit("USB serial open failed: ${e.message ?: "unknown error"}")
            disconnect()
        }
    }

    /** USB callbacks may split UTF-8 and JSON at any byte. Decode only complete lines. */
    private fun consumeBytes(data: ByteArray, session: Long) {
        synchronized(receiveLock) {
            if (generation != session || !readerActive) return
            receiveLine.accept(data, { _incoming.tryEmit("Oversized serial frame discarded") }) { line ->
                if (line.startsWith("{")) {
                    val json = runCatching { org.json.JSONObject(line) }.getOrNull()
                    if (json == null || json.optInt("v", -1) != 1) {
                        _incoming.tryEmit("Malformed or unsupported serial frame ignored")
                        return@accept
                    }
                    val type = json.optString("type")
                    val identifiedStatus = type == "status" && json.has("chip") && json.has("firmware")
                    if (type == "hello_ack" || identifiedStatus) {
                        val reported = json.companionIdentity()
                        if (type == "hello_ack" || _profile.value != reported) management.reset()
                        hello.finish(if (reported == null) "Unsupported firmware profile" else "HUNTWARE ready")
                        _linkHint.value = hello.hint
                        _profile.value = reported
                        _flashSizeBytes.value = reported?.capacity
                        _isReady.value = reported != null
                        if (reported == null) _incoming.tryEmit("Unknown companion firmware · updates blocked")
                    }
                    if (!_isReady.value && type == "status" && !identifiedStatus &&
                        hello.onStatus(android.os.SystemClock.elapsedRealtime())) send("hello")
                    if (_isReady.value && json.optString("type") in setOf("hello_ack", "status")) {
                        lastHeartbeatMs = android.os.SystemClock.elapsedRealtime()
                    }
                    if (_isReady.value) {
                        if (_profile.value?.firmware?.startsWith("huntware-wroom32-health-") == false) {
                            val now = android.os.SystemClock.elapsedRealtime()
                            when (json.optString("type")) {
                                "status" -> management.status(now, json.optString("wifi_scan_state"),
                                    json.optInt("wifi_channel",-1), json.optLong("dropped_events",-1))
                                "wifi_management_event" -> management.event(now, json.optLong("seq",-1),
                                    json.optString("subtype"), json.optInt("channel",-1), json.optInt("rssi_dbm",127))
                            }
                        }
                        _incoming.tryEmit(line)
                    }
                } else if (line.all { it.code in 32..126 }) {
                    if (line.contains("waiting for download", true) || line.contains("DOWNLOAD_BOOT")) {
                        _isReady.value = false
                        _profile.value = null
                        _flashSizeBytes.value = null
                        management.reset()
                        hello.finish("Download mode. Release BOOT and tap EN once to run firmware.")
                        _linkHint.value = hello.hint
                    }
                    _incoming.tryEmit("Serial · " + line.take(240))
                }
            }
        }
    }

    fun send(command: String): Boolean {
        val session = generation
        val output = port ?: return false
        if (!_isConnected.value || flashing || heldLoader != null || command.any { it == '\r' || it == '\n' }) return false
        return runCatching {
            writer.execute {
                if (session == generation && output === port && !flashing && heldLoader == null) {
                    try { output.write((command.trim() + "\n").toByteArray(), 1500) }
                    catch (_: Exception) { _incoming.tryEmit("USB serial write failed") }
                }
            }
            true
        }.getOrDefault(false)
    }

    internal suspend fun detectBoard(manual: Boolean): BootReport {
        val result = romSession(linkId, manual, true) { it.probe() }
        return synchronized(this) {
            check(result.first == generation && _isConnected.value) { "Board disconnected" }
            BootReport(result.first, result.second).also { _rom.value = it }
        }
    }

    internal suspend fun cancelSetup(link: Long) {
        // Leave download mode via the same exclusive handoff used after install.
        romSession(link, false, false) { Unit }
    }

    internal suspend fun flashFirmware(
        images: List<Esp32Image>, expectedLink: Long,
        detectedFlashSizeBytes: Int, onProgress: (String, Int) -> Unit
    ) {
        val report = _rom.value
        check(report != null && report.link == expectedLink && report.capacity == detectedFlashSizeBytes) {
            "Detect this ESP32 again before installing"
        }
        romSession(expectedLink, false, false) { it.flash(report.flashId, images, false, onProgress) }
    }

    private suspend fun <T> romSession(expectedLink: Long, manual: Boolean, inspect: Boolean,
        action: (Esp32RomFlasher) -> T): Pair<Long,T> = withContext(Dispatchers.IO) {
        val driver = activeDriver ?: throw IOException("Connect a serial device first")
        val selectedPort = port ?: throw IOException("USB port unavailable")
        val session = synchronized(this@Esp32Bridge) {
            check(!flashing && _isConnected.value && !_isConnecting.value &&
                generation == expectedLink && selectedPort === port && driver === activeDriver) { "USB link changed" }
            check(_profile.value?.chip != "ESP32-S3") { "ESP32-S3 firmware is not supported" }
            check(inspect == (heldLoader == null)) { "Reopen Firmware and detect the board again" }
            flashing = true
            readerActive = false
            _rom.value = null
            ++generation
        }
        synchronized(receiveLock) {
            _profile.value = null
            _flashSizeBytes.value = null
            _isReady.value = false
            management.reset()
            receiveLine.reset()
        }
        val previousReader = ioExecutor
        ioExecutor = null
        previousReader?.shutdown()
        val loader = heldLoader ?: Esp32RomFlasher(selectedPort, manual, usbConnection) { isAttached(selectedPort) }
        var finished = false
        try {
            writer.submit {}.get(3, java.util.concurrent.TimeUnit.SECONDS)
            check(previousReader?.awaitTermination(2,java.util.concurrent.TimeUnit.SECONDS) != false) {
                "Serial reader still running. Reconnect USB."
            }
            check(session == generation && selectedPort.isOpen) { "Device disconnected" }
            val result = action(loader)
            finished = true
            if (!inspect && session == generation) runCatching { loader.resetBoard() }
                .onFailure { _incoming.tryEmit("Press EN once to restart the board.") }
            session to result
        } finally {
            synchronized(this@Esp32Bridge) {
                val current = _isConnected.value && generation == session
                // Until explicit review or cancel, keep the ROM and its buffered bytes.
                // The telemetry reader and hello must never compete with the downloader.
                heldLoader = if (current && finished && inspect) loader else null
                flashing = false
                if (current && heldLoader == null) {
                    startReader(selectedPort)
                    if (!finished) _incoming.tryEmit("ROM session stopped. Press EN to restart the board.")
                }
            }
        }
    }

    private fun openFreshPort(driver: UsbSerialDriver): UsbSerialPort {
        val connection = usbManager?.openDevice(driver.device)
            ?: throw IOException("Android could not open the USB device")
        val selectedPort = driver.ports.firstOrNull()
            ?: run { connection.close(); throw IOException("USB serial driver exposes no ports") }
        try {
            selectedPort.open(connection)
            selectedPort.setParameters(115200, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            usbConnection = connection
            return selectedPort
        } catch (e: Exception) {
            try { selectedPort.close() } catch (_: Exception) { connection.close() }
            throw e
        }
    }


    private fun isAttached(selected: UsbSerialPort): Boolean {
        if (selected !== port || !selected.isOpen) return false
        val device = selected.driver.device
        return runCatching {
            usbManager?.deviceList?.get(device.deviceName)?.deviceId == device.deviceId
        }.getOrDefault(false)
    }

    private fun startReader(selectedPort: UsbSerialPort) {
        // CH340 (1a86:7523) on some Android OTG host stacks rejects queued UsbRequest
        // re-queues. Use the driver's bounded bulkTransfer path for this low-bandwidth
        // newline-delimited telemetry stream; a timeout with no data returns 0 and is normal.
        val session = generation
        val connection = checkNotNull(usbConnection)
        readerActive = true
        retryHandshake()
        ioExecutor = Executors.newSingleThreadExecutor().also { executor ->
            executor.submit {
                val buffer = ByteArray(READ_BUFFER_BYTES)
                try {
                    while (readerActive && generation == session && selectedPort.isOpen) {
                        tick(session)
                        val count = selectedPort.readWithRecovery(buffer, 300, connection) {
                            readerActive && generation == session && isAttached(selectedPort)
                        }
                        if (count > 0) consumeBytes(buffer.copyOf(count), session)
                    }
                } catch (e: Exception) {
                    if (readerActive && generation == session) {
                        Log.e(TAG, "Queued USB serial reader failed", e)
                        _incoming.tryEmit(
                            "USB transport stopped · ${activeDriver?.device?.vendorId?.toString(16) ?: "?"}:" +
                                "${activeDriver?.device?.productId?.toString(16) ?: "?"} · ${e.message ?: "I/O error"}. " +
                                "Check OTG cable/power and reconnect."
                        )
                        disconnect()
                    }
                }
            }
        }
    }

    @Synchronized
    fun disconnect() {
        generation++
        heldLoader = null
        _rom.value = null
        pending = null
        _profile.value = null
        _isConnecting.value = false
        _isReady.value = false
        _flashSizeBytes.value = null
        readerActive = false
        try { ioExecutor?.shutdownNow() } catch (_: Exception) {}
        try { port?.close() } catch (_: Exception) {}
        try { usbConnection?.close() } catch (_: Exception) {}
        port = null
        usbConnection = null
        activeDriver = null
        ioExecutor = null
        _isConnected.value = false
        synchronized(receiveLock) {
            _linkHint.value = ""
            receiveLine.reset()
            management.reset()
            _isReady.value = false
            _profile.value = null
            _flashSizeBytes.value = null
        }
    }

    fun release() {
        disconnect()
        writer.shutdownNow()
        if (eventsRegistered) runCatching { context.unregisterReceiver(deviceEvents) }
        if (receiverRegistered) {
            try { context.unregisterReceiver(permissionReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
    }

    companion object {
        private const val TAG = "Esp32Bridge"
        private const val READ_BUFFER_BYTES = 4096
    }
}
