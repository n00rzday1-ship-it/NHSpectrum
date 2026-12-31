package com.noorzzz.nhspectrum.viewmodel

import android.Manifest
import com.noorzzz.nhspectrum.data.models.*
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.ContextCompat
import com.noorzzz.nhspectrum.data.models.MeasurementTime
import com.noorzzz.nhspectrum.data.wardrive.RadioCounts
import com.noorzzz.nhspectrum.app.FieldSettings
import com.noorzzz.nhspectrum.data.repo.ScannerRepository
import com.noorzzz.nhspectrum.hardware.Esp32Bridge
import com.noorzzz.nhspectrum.data.wardrive.WardriveRecorder
import com.noorzzz.nhspectrum.data.wardrive.WardriveSessionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile
import com.noorzzz.nhspectrum.hardware.Esp32Image
import com.noorzzz.nhspectrum.hardware.FirmwareLayout
import java.io.DataInputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

data class EspObservedDevice(
    val id: String,
    val ssid: String,
    val bssid: String,
    val rssiDbm: Int,
    val channel: Int,
    val lastSeenUptimeMs: Long
)

class ScannerViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = ScannerRepository(application)
    private val esp32 = Esp32Bridge(application)
    private val wardrive = WardriveRecorder(application)
    val wardriveState: StateFlow<WardriveSessionState> = wardrive.state
    val bleStatus: StateFlow<String> = repo.bleStatus

    val snapshot = repo.snapshot
    internal val seen = repo.seen
    val wifiStatus = repo.wifiStatus
    val cellStatus = repo.cellStatus
    val history = repo.history
    private val _destination = MutableStateFlow<Waypoint?>(null)
    val destination = _destination.asStateFlow()
    private val _guidance = MutableStateFlow<Guidance?>(null)
    private val _receiver = MutableStateFlow<Waypoint?>(null)
    val receiver = _receiver.asStateFlow()
    val guidance = _guidance.asStateFlow()
    fun pin(point: Waypoint?) {
        _guidance.value = null
        _destination.value = point
    }
    fun updateGuide(point: Waypoint?, accuracy: Float) {
        _receiver.value = point
        val goal = destination.value
        _guidance.value = if (point != null && goal != null && accuracy in 0.01f..25f)
            guide(point, goal, accuracy) else null
    }
    val storageError = wardrive.storageError
    private val _running = MutableStateFlow(false)
    val running = _running.asStateFlow()
    private val _settings = MutableStateFlow(FieldSettings.load(application))
    val settings = _settings.asStateFlow()

    fun configure(next: FieldSettings) {
        val old = _settings.value
        if (old.wifi != next.wifi || old.bluetooth != next.bluetooth ||
            old.cellular != next.cellular || old.economy != next.economy || !next.autoScan) suspendScan()
        _settings.value = next
        next.save(getApplication())
    }

    fun clearReadings() {
        stopScanning()
        repo.clearHistory()
        _terminalLines.value = listOf("Local history cleared")
        _espDevices.value = emptyList()
        _selectedEspDevice.value = null
    }

    val usbInventory = esp32.inventory
    val espProfile = esp32.profile
    val linkHint = esp32.linkHint
    fun retryHandshake() = esp32.retryHandshake()
    val espConnected = esp32.isConnected
    val linkId get() = esp32.linkId
    internal fun managementWindow() = esp32.events()
    fun refreshUsb() = esp32.refreshInventory()
    val espConnecting: StateFlow<Boolean> = esp32.isConnecting
    val espReady: StateFlow<Boolean> = esp32.isReady
    val espFlashSizeBytes: StateFlow<Int?> = esp32.flashSizeBytes

    private val _espDevices = MutableStateFlow<List<EspObservedDevice>>(emptyList())
    val espDevices: StateFlow<List<EspObservedDevice>> = _espDevices.asStateFlow()
    private val _selectedEspDevice = MutableStateFlow<EspObservedDevice?>(null)
    val selectedEspDevice: StateFlow<EspObservedDevice?> = _selectedEspDevice.asStateFlow()

    private val _terminalLines = MutableStateFlow(listOf(
        "HUNTWARE   /   NHSpectrum V.${com.noorzzz.nhspectrum.BuildConfig.VERSION_NAME}",
        "Local diagnostics  ·  USB serial 115200 8N1",
        "Type /help for commands. Use ↑ and ↓ for history."
    ))
    val terminalLines: StateFlow<List<String>> = _terminalLines.asStateFlow()
    private var scanJob: Job? = null
    private var cellJob: Job? = null
    private val _firmwareBusy = MutableStateFlow(false)
    val firmwareBusy: StateFlow<Boolean> = _firmwareBusy.asStateFlow()
    private val _firmwareProgress = MutableStateFlow(0)
    val firmwareProgress: StateFlow<Int> = _firmwareProgress.asStateFlow()
    private val _firmwareStage = MutableStateFlow("No firmware package selected")
    val firmwareStage: StateFlow<String> = _firmwareStage.asStateFlow()

    init {
        viewModelScope.launch {
            esp32.isConnected.collect { connected ->
                if (!connected) {
                    _espDevices.value = emptyList()
                    _selectedEspDevice.value = null
                }
            }
        }
        viewModelScope.launch {
            esp32.incoming.collect { line -> handleEspLine(line) }
        }
        viewModelScope.launch {
            esp32.isReady.collect { ready ->
                if (ready) {
                    addTerminalLine(" ")
                    addTerminalLine("H U N T W A R E  //  LINK ESTABLISHED")
                    espProfile.value?.let {
                        addTerminalLine("HUNTWARE ready · ${it.firmware} · ${it.chip} · protocol v1")
                    }
                    addTerminalLine("[SELF-CHECK] Requesting firmware diagnostics…")
                    esp32.send("self_test")
                    esp32.send("status")
                }
            }
        }
    }

    fun refreshCells() {
        if (!_running.value || !_settings.value.cellular || cellJob?.isActive == true) return
        cellJob = viewModelScope.launch { repo.scanCell() }
    }

    fun resumeScanning() {
        if (!_settings.value.autoScan) configure(_settings.value.copy(autoScan = true))
        if (running.value) {
            if (_settings.value.bluetooth) repo.startBleScan()
            cellJob?.cancel()
            refreshCells()
        } else startScanning()
    }

    fun startScanning() {
        val config = _settings.value
        if (_running.value || !config.autoScan || !(config.wifi || config.bluetooth || config.cellular)) return
        val app = getApplication<Application>()
        fun granted(permission: String) = ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED
        val nearby = android.os.Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_SCAN)
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            !(config.wifi || (config.bluetooth && nearby) || config.cellular)) return
        _running.value = true
        if (config.wifi) repo.registerWifiReceiver()
        scanJob = viewModelScope.launch {
            val period = if (config.economy) 60 else 30
            while (isActive) {
                if (config.wifi) repo.startWifiScan()
                if (config.bluetooth) repo.startBleScan()
                if (config.cellular) refreshCells()
                repeat(period) { tick ->
                    delay(1000)
                    if (config.bluetooth && tick % 2 == 1) repo.checkBluetoothPower()
                    if (config.cellular && !config.economy && tick == 14) refreshCells()
                    repo.expire()
                }
            }
        }
    }

    fun stopScanning() {
        configure(_settings.value.copy(autoScan = false))
    }

    private fun suspendScan() {
        cellJob?.cancel()
        cellJob = null
        scanJob?.cancel()
        scanJob = null
        _running.value = false
        repo.pause()
    }

    fun background() {
        suspendScan()
        wardrive.stop()
    }

    private fun countsAt(timestamp: Long): RadioCounts? {
        if (!running.value) return null
        val data = snapshot.value
        fun close(time: Long) = time > 0 && kotlin.math.abs(time - timestamp) <= 5_000L
        val wifi = data.wifi.filter { close(it.lastSeen) }
        val ble = data.ble.filter { close(it.lastSeen) }
        val cell = data.cell.filter { !it.signalOnly && close(it.lastSeen) }
        if (wifi.isEmpty() && ble.isEmpty() && cell.isEmpty()) return null
        return RadioCounts(wifi.size, ble.size, cell.size, data.drones.count { close(it.lastSeen) },
            wifi.maxOfOrNull { it.rssi }, ble.maxOfOrNull { it.rssi },
            cell.map { it.powerDbm }.filter { it in -160..-1 }.maxOrNull())
    }

    fun startWardriving(latitude: Double, longitude: Double, accuracyMeters: Float, timestamp: Long): Boolean {
        val app = getApplication<Application>()
        val fineGranted = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted || latitude !in -90.0..90.0 || longitude !in -180.0..180.0 ||
            !accuracyMeters.isFinite() || accuracyMeters <= 0f || accuracyMeters > 25f || !MeasurementTime.recent(timestamp, System.currentTimeMillis(), 10_000)
        ) return false
        if (wardrive.state.value.isRecording) return true
        wardrive.start()
        wardrive.updateFix(latitude, longitude, accuracyMeters, timestamp, counts = countsAt(timestamp))
        return true
    }

    fun stopWardriving() = wardrive.stop()
    fun clearWardriveSession(): Boolean = wardrive.clearSession()

    fun updateWardriveLocation(
        latitude: Double, longitude: Double, accuracyMeters: Float, timestamp: Long,
        speedMetersPerSecond: Float? = null, speedAccuracyMetersPerSecond: Float? = null
    ) {
        if (wardrive.state.value.isRecording && MeasurementTime.recent(timestamp, System.currentTimeMillis(), 10_000))
            wardrive.updateFix(latitude, longitude, accuracyMeters, timestamp, speedMetersPerSecond,
                speedAccuracyMetersPerSecond, countsAt(timestamp))
    }

    fun exportWardriveJson() = wardrive.exportJson()
    fun exportWardriveGeoJson(): String = wardrive.exportGeoJson()

    fun connectEsp32(deviceId: Int? = null) {
        if (_firmwareBusy.value) return
        if (esp32.isConnected.value || esp32.isConnecting.value) return
        _firmwareStage.value = ""
        _firmwareProgress.value = 0
        addTerminalLine("> USB device connection requested")
        esp32.connect(deviceId)
    }

    fun disconnectEsp32() {
        if (_firmwareBusy.value) return
        esp32.disconnect()
        addTerminalLine("> ESP32 USB link closed")
    }

    internal val rom = esp32.rom

    fun exitBoardSetup() {
        val report = rom.value ?: return
        if (_firmwareBusy.value) return
        viewModelScope.launch {
            _firmwareBusy.value = true
            try {
                esp32.cancelSetup(report.link)
                _firmwareStage.value = "Setup closed. No sectors changed."
            } catch (e: Exception) {
                _firmwareStage.value = "Setup closed. Press EN once to restart the board."
            } finally {
                addTerminalLine(_firmwareStage.value)
                _firmwareBusy.value = false
            }
        }
    }

    fun detectBoard(manual: Boolean) {
        if (_firmwareBusy.value) return
        viewModelScope.launch {
            _firmwareBusy.value = true
            _firmwareProgress.value = 0
            _firmwareStage.value = "Reading ESP32 ROM and flash ID…"
            try {
                val report = esp32.detectBoard(manual)
                _firmwareStage.value = "Classic ESP32 · ${report.mib} MiB verified. No flash sectors changed."
            } catch (e: Exception) {
                _firmwareStage.value = "Detection failed · ${e.message ?: "Check USB power"}"
            } finally {
                addTerminalLine(_firmwareStage.value)
                _firmwareBusy.value = false
            }
        }
    }

    fun hasBundle(mib: Int) = runCatching {
        getApplication<Application>().assets.list("").orEmpty().contains("huntware-$mib.zip")
    }.getOrDefault(false)

    fun flashEsp32Package(uri: Uri?, confirmedLink: Long) {
        val report = rom.value ?: return
        val selectedFlashSizeBytes = report.capacity
        if (report.link != confirmedLink || confirmedLink != esp32.linkId) return
        if (_firmwareBusy.value) return
        if (!esp32.isConnected.value) {
            addTerminalLine("FLASH ERROR · Connect the ESP32 USB device first.")
            return
        }
        viewModelScope.launch {
            _firmwareBusy.value = true
            _firmwareProgress.value = 0
            _firmwareStage.value = "Reading firmware package"
            addTerminalLine("> FIRMWARE FLASH REQUESTED")
            try {
                val images = withContext(Dispatchers.IO) {
                    val found = mutableMapOf<String, ByteArray>()
                    val resolver = getApplication<Application>().contentResolver
                    val archiveFile = File.createTempFile("huntware-firmware-", ".zip", getApplication<Application>().cacheDir)
                    try {
                        val source = if (uri == null)
                            getApplication<Application>().assets.open("huntware-${report.mib}.zip")
                        else resolver.openInputStream(uri)
                        source?.use { input ->
                            FileOutputStream(archiveFile).use { output ->
                                val buffer = ByteArray(16 * 1024)
                                var total = 0L
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    total += count
                                    if (total > 24L * 1024 * 1024) {
                                        throw IllegalArgumentException("Firmware archive exceeds 24 MB safety limit")
                                    }
                                    output.write(buffer, 0, count)
                                }
                            }
                        } ?: throw IllegalArgumentException("Android could not open the selected ZIP file")

                        // ZipFile reads the central directory. This is more reliable for SAF
                        // document-provider downloads than streaming entries from ZipInputStream.
                        ZipFile(archiveFile).use { zip ->
                            require(zip.size() <= 32) { "Too many archive entries" }
                            val entries = zip.entries()
                            while (entries.hasMoreElements()) {
                                val entry = entries.nextElement()
                                if (entry.isDirectory) continue
                                val name = entry.name.substringAfterLast('/').lowercase()
                                if (name !in setOf("bootloader.bin", "partitions.bin", "firmware.bin")) continue
                                if (entry.size <= 0L || entry.size > 4L * 1024 * 1024) {
                                    throw IllegalArgumentException("Invalid size for $name: ${entry.size} bytes")
                                }
                                if (found.containsKey(name)) {
                                    throw IllegalArgumentException("Duplicate firmware entry: $name")
                                }
                                zip.getInputStream(entry).use { stream ->
                                    val bytes = ByteArray(entry.size.toInt())
                                    DataInputStream(stream).readFully(bytes)
                                    if (stream.read() != -1 || java.util.zip.CRC32().apply { update(bytes) }.value != entry.crc) {
                                        throw IllegalArgumentException("Incomplete ZIP entry $name: expected ${entry.size}, read ${bytes.size}")
                                    }
                                    found[name] = bytes
                                }
                            }
                        }
                    } finally {
                        archiveFile.delete()
                    }
                    val required = listOf("bootloader.bin", "partitions.bin", "firmware.bin")
                    val missing = required.filterNot { found.containsKey(it) }
                    if (missing.isNotEmpty()) {
                        throw IllegalArgumentException(
                            "Firmware ZIP is missing: ${missing.joinToString()}. Select the original HUNTWARE-ESP32-WROOM32 ZIP artifact, not an extracted folder or APK."
                        )
                    }
                    FirmwareLayout.validate(found.getValue("bootloader.bin"), found.getValue("partitions.bin"),
                        found.getValue("firmware.bin"), selectedFlashSizeBytes)
                    listOf(
                        Esp32Image("bootloader.bin", 0x1000, found.getValue("bootloader.bin")),
                        Esp32Image("partitions.bin", 0x8000, found.getValue("partitions.bin")),
                        Esp32Image("firmware.bin", 0x10000, found.getValue("firmware.bin"))
                    )
                }
                check(esp32.rom.value == report && esp32.linkId == confirmedLink) { "USB link changed" }
                _firmwareStage.value =
                    "Preparing ROM flash · ${selectedFlashSizeBytes / (1024 * 1024)} MB capacity"
                esp32.flashFirmware(images, confirmedLink, selectedFlashSizeBytes) { stage, progress ->
                    _firmwareStage.value = stage
                    _firmwareProgress.value = progress.coerceIn(0, 100)
                }
                _firmwareStage.value = "All three checksums passed. Waiting for HUNTWARE to start."
                addTerminalLine("[FLASH] Firmware written · MD5 verification passed")
                addTerminalLine("[FLASH] ESP32 reboot requested · waiting for HUNTWARE handshake")
            } catch (e: Exception) {
                val message = e.message ?: "unknown flash error"
                val stage = _firmwareStage.value
                _firmwareStage.value = "Failed during $stage · $message"
                addTerminalLine("FLASH ERROR · $stage · $message")
            } finally {
                _firmwareBusy.value = false
            }
        }
    }

    /** Local help/device commands never require a connected board. */
    private fun describeUsb() {
        refreshUsb()
        val inventory = usbInventory.value
        addTerminalLine(inventory.status)
        inventory.entries.forEach {
            addTerminalLine("${it.name} · ${it.ids} · ${it.driver ?: "No serial driver"} · ${if (it.granted) "granted" else "permission required"}")
        }
        espProfile.value?.let { addTerminalLine("Protocol v1 · ${it.chip} · ${it.firmware} · ${it.capacity ?: "unknown"} bytes") }
            ?: addTerminalLine("Chip unconfirmed. Connect with BOOT released and try hello.")
    }

    fun showHistory(commands: List<String>) {
        addTerminalLine("PROMPT|history")
        if (commands.isEmpty()) addTerminalLine("No commands in this session.")
        commands.takeLast(32).forEachIndexed { index, command -> addTerminalLine("  ${index + 1}  $command") }
    }

    fun sendCommand(raw: String) {
        if (_firmwareBusy.value) return
        val command = raw.filterNot { it.isISOControl() }.trim().take(180)
        if (command.isBlank()) return
        val normalized = command.lowercase()
        addTerminalLine("PROMPT|$command")

        when {
            normalized in setOf("/help", "help", "?") -> printHelp()
            normalized == "whoami" -> addTerminalLine("operator · NHSpectrum app session")
            normalized in setOf("uname", "uname -a") -> addTerminalLine(
                "Android ${android.os.Build.VERSION.RELEASE} · API ${android.os.Build.VERSION.SDK_INT} · ${android.os.Build.MODEL} · NHSpectrum V.${com.noorzzz.nhspectrum.BuildConfig.VERSION_NAME}")
            normalized == "date" -> addTerminalLine(java.text.DateFormat.getDateTimeInstance().format(java.util.Date()))
            normalized == "uptime" -> {
                val seconds = android.os.SystemClock.elapsedRealtime() / 1000L
                addTerminalLine("Phone up ${seconds / 3600}h ${seconds / 60 % 60}m ${seconds % 60}s")
            }
            normalized in setOf("/detect", "lsusb") -> describeUsb()
            normalized == "/connect" -> { refreshUsb(); connectEsp32() }
            normalized == "hello" && espConnected.value && !espReady.value -> retryHandshake()
            normalized == "/disconnect" -> disconnectEsp32()
            normalized == "/wifi" -> {
                addTerminalLine("Wi-Fi · ${if (settings.value.wifi) wifiStatus.value else "Off"}")
                val data = snapshot.value.wifi
                val legacy = data.count { it.security == "OPEN" || it.security.contains("WEP") || it.ciphers.contains("TKIP") }
                addTerminalLine("Local review · $legacy open or legacy advertisements out of ${data.size}. Verify your router configuration.")
            }
            normalized == "/ble" -> {
                val data = snapshot.value.ble
                addTerminalLine("BLE · ${if (settings.value.bluetooth) bleStatus.value else "Off"}")
                addTerminalLine("${data.size} recent · ${data.count { it.connectable == true }} connectable · ${data.count { it.serviceUuids.isNotEmpty() }} advertise services. No pairing performed.")
            }
            normalized == "/alerts" -> {
                if (espProfile.value?.firmware?.startsWith("huntware-wroom32-health-") == true)
                    addTerminalLine("This diagnostics build has no radio monitor.")
                else if (!espReady.value) addTerminalLine("Connect a compatible passive companion for live deauth and disassociation counters.")
                else sendFirmwareCommand("status")
            }
            normalized == "clear" -> _terminalLines.value = listOf("HUNTWARE // console cleared", "Type /help for commands.")
            normalized in setOf("devices", "device list") -> printDevices()
            normalized.startsWith("select ") -> selectDevice(command.substringAfter(' ').trim())
            normalized.startsWith("inspect ") -> inspectDevice(command.substringAfter(' ').trim())
            normalized == "about" -> {
                addTerminalLine("NHSpectrum · HUNTWARE companion · protocol v1")
                addTerminalLine("ESP32-WROOM-32 / ESP32-S3 profiles · capability-reported by firmware")
                addTerminalLine("USB serial · CH340 / CP210x / FTDI · 115200 8-N-1")
            }
            else -> sendFirmwareCommand(normalized)
        }
    }

    private fun sendFirmwareCommand(command: String) {
        if (!esp32.isConnected.value) {
            addTerminalLine("ERROR: no USB serial port. Connect the ESP32 first.")
            return
        }
        if (!esp32.isReady.value && command != "hello") {
            addTerminalLine("No HUNTWARE identity yet. Release BOOT, tap EN once and retry the handshake.")
            return
        }
        val firmwareCommand = when (command) {
            "status" -> "status"
            "self-test", "selftest", "test" -> "self_test"
            "hello" -> "hello"
            "scan start", "monitor start", "scanap", "scan_start_passive" -> "scan_start_passive"
            "scan stop", "monitor stop", "stopscan", "scanstop", "scan_stop" -> "scan_stop"
            "lab tests", "lab run tests" -> "lab_run_tests"
            "lab simulate deauth" -> "lab_simulate_deauth"
            "lab simulate evil-twin" -> "lab_simulate_evil_twin"
            "lab simulate ble-flood" -> "lab_simulate_ble_flood"
            else -> null
        }
        if (firmwareCommand == null) {
            addTerminalLine("ERROR: unknown command. Type /help.")
            return
        }
        if (esp32.profile.value?.firmware?.startsWith("huntware-wroom32-health-") == true &&
            firmwareCommand !in setOf("hello", "self_test", "status")) {
            addTerminalLine("Diagnostics firmware · only hello, status and self-test are supported.")
            return
        }
        if (!esp32.send(firmwareCommand)) addTerminalLine("ERROR: USB write failed.")
        else if (firmwareCommand in setOf("scan_start_passive","scan_stop")) esp32.send("status")
    }

    private fun printHelp() {
        listOf("SECTION|NHSpectrum · USB and diagnostics",
            "CMD|whoami · uname -a · date · uptime|App session and phone information",
            "CMD|history · clear|Session commands and console reset",
            "CMD|/detect · lsusb|Refresh USB drivers, permissions and reported chip",
            "CMD|/connect · /disconnect|Request a serial link or close it",
            "CMD|/firmware|Review a trusted WROOM ZIP before sector erase and install",
            "CMD|/wifi · /ble|Review phone radio health and current readings",
            "CMD|/alerts|Read passive deauth and disassociation totals on supported firmware"
        ).forEach(::addTerminalLine)
        if (esp32.profile.value?.firmware?.startsWith("huntware-wroom32-health-") == true) {
            addTerminalLine("Diagnostics firmware · radio off")
            addTerminalLine("Commands · hello, status, self-test, about, clear")
            return
        }
        listOf(
            "SECTION|HUNTWARE // COMMAND REFERENCE",
            "SECTION|LOCAL COMMANDS · work without ESP32",
            "CMD|/help|Show this command list",
            "CMD|clear|Clear terminal output",
            "CMD|devices|List ESP32-observed access points",
            "CMD|select <number>|Select an observed device",
            "CMD|inspect <number>|Show selected device details",
            "CMD|about|Show bridge and firmware profile",
            "SECTION|FIRMWARE COMMANDS · requires LINK READY",
            "CMD|status|Read firmware and monitor status",
            "CMD|self-test|Run firmware-side health checks",
            "CMD|scan start|Listen for Wi-Fi management events including deauthentication",
            "CMD|scan stop / stopscan / scanstop|Stop passive observation",
            "CMD|hello|Repeat protocol handshake",
            "CMD|lab tests|Run synthetic detector-path tests",
            "CMD|lab simulate deauth|Simulate deauth alert · no RF transmission",
            "CMD|lab simulate evil-twin|Simulate SSID/security mismatch",
            "CMD|lab simulate ble-flood|Simulate BLE rate alert",
            "SECTION|SAFETY",
            "CMD|Passive only|No attack transmission · lab events are synthetic"
        ).forEach(::addTerminalLine)
    }

    private fun printDevices() {
        val devices = _espDevices.value
        if (devices.isEmpty()) {
            addTerminalLine("No ESP32 AP observations yet. Run 'scan start' and wait for nearby beacons.")
            return
        }
        addTerminalLine("ESP32 OBSERVED ACCESS POINTS · ${devices.size}")
        devices.forEachIndexed { index, device ->
            addTerminalLine("[${index + 1}] ${device.ssid.ifBlank { "<hidden>" }} · ${device.bssid} · ${device.rssiDbm} dBm · CH ${device.channel}")
        }
    }

    private fun selectDevice(token: String) {
        val devices = _espDevices.value
        val selected = token.toIntOrNull()?.let { devices.getOrNull(it - 1) }
            ?: devices.firstOrNull { it.bssid.equals(token, true) || it.id.equals(token, true) }
        if (selected == null) {
            _selectedEspDevice.value = null
            addTerminalLine("No matching observed device. Use 'devices' to list valid indexes/BSSIDs.")
            return
        }
        _selectedEspDevice.value = selected
        addTerminalLine("SELECTED [${devices.indexOf(selected) + 1}] ${selected.ssid.ifBlank { "<hidden>" }} · ${selected.bssid}")
    }

    private fun inspectDevice(token: String) {
        if (token.isNotBlank()) selectDevice(token)
        val device = _selectedEspDevice.value
        if (device == null) {
            addTerminalLine("No device selected. Use 'select <number>' first.")
            return
        }
        addTerminalLine("DEVICE DETAIL · ${device.ssid.ifBlank { "<hidden>" }}")
        addTerminalLine("BSSID: ${device.bssid} · RSSI: ${device.rssiDbm} dBm · CHANNEL: ${device.channel}")
        addTerminalLine("Last firmware uptime: ${device.lastSeenUptimeMs} ms")
        addTerminalLine("Observation only · signal strength is not a calibrated distance estimate.")
    }

    private fun handleEspLine(line: String) {
        if (!line.startsWith("{")) {
            addTerminalLine(line)
            return
        }
        val json = runCatching { JSONObject(line) }.getOrNull() ?: run {
            addTerminalLine("Malformed firmware frame ignored")
            return
        }
        when (json.optString("type")) {
            "hello_ack" -> {
                addTerminalLine("Firmware: ${json.optString("firmware", "unknown")} · ${json.optString("chip", "ESP32")}")
                val caps = json.optJSONArray("capabilities")
                if (caps != null) addTerminalLine("Capabilities: " + (0 until caps.length()).joinToString(", ") { caps.optString(it) })
            }
            "self_test" -> {
                val passed = json.optBoolean("ok")
                addTerminalLine("[SELF-CHECK] " + if (passed) "PASS" else "CHECK REQUIRED")
                addTerminalLine("Radio: ${json.optString("wifi", "unknown")} · queue: ${json.optString("queue", "unknown")} · heap: ${json.optString("free_heap_bytes", "—")} bytes")
            }
            "status" -> if (esp32.profile.value?.firmware?.startsWith("huntware-wroom32-health-") == true) {
                addTerminalLine("HEALTH · radios off · heap ${json.optString("free_heap_bytes","—")} bytes · uptime ${json.optString("uptime_ms","—")} ms")
            } else addTerminalLine(
                "STATUS · monitor ${json.optString("wifi_scan_state")} · CH ${json.optString("wifi_channel", "—")} · AP events ${json.optString("aps_seen", "—")} · deauth observed ${json.optString("deauth_events", "—")} · disassoc observed ${json.optString("disassoc_events", "—")} · dropped ${json.optString("dropped_events", "—")}"
            )
            "wifi_ap_observation" -> {
                if (!json.has("rssi_dbm") || !json.has("channel") || json.optString("bssid").isBlank() ||
                    json.optInt("rssi_dbm", 127) !in -160..0 || json.optInt("channel") !in 1..14) return
                val device = EspObservedDevice(
                    id = json.optString("bssid"),
                    ssid = json.optString("ssid"),
                    bssid = json.optString("bssid"),
                    rssiDbm = json.optInt("rssi_dbm"),
                    channel = json.optInt("channel"),
                    lastSeenUptimeMs = json.optLong("uptime_ms")
                )
                _espDevices.update { old ->
                    (listOf(device) + old.filterNot { it.bssid.equals(device.bssid, true) }).take(64)
                }
                addTerminalLine("AP OBSERVED · ${device.ssid.ifBlank { "<hidden>" }} · ${device.bssid} · ${device.rssiDbm} dBm · CH ${device.channel}")
            }
            "wifi_management_event" -> addTerminalLine(
                "802.11 ${json.optString("subtype")} OBSERVED · TX ${json.optString("transmitter")} · BSSID ${json.optString("bssid")} · reason ${json.optString("reason_code", "—")} · ${json.optString("rssi_dbm", "—")} dBm"
            )
            "lab_simulation" -> addTerminalLine("[SIMULATED LAB EVENT] ${json.optString("test")} · ${json.optString("detail")}")
            "lab_test_summary" -> addTerminalLine("[LAB TESTS] ${json.optInt("tests")} synthetic detector-path checks emitted · ${if (json.optBoolean("ok")) "PASS" else "FAILED"}")
            "help" -> addTerminalLine("Firmware command list received · use /help for NHSpectrum command reference")
            "ack" -> addTerminalLine("OK · ${json.optString("command")} · ${if (json.optBoolean("ok")) "accepted" else "failed"}")
            "error" -> addTerminalLine("FIRMWARE ERROR · ${json.optString("error")}")
            "fatal" -> addTerminalLine("FIRMWARE FATAL · ${json.optString("error")}")
            else -> addTerminalLine("FIRMWARE · ${line.take(240)}")
        }
    }

    private fun addTerminalLine(line: String) {
        _terminalLines.update { (it + line).takeLast(240) }
    }

    override fun onCleared() {
        background()
        wardrive.close()
        esp32.release()
        super.onCleared()
    }
}
