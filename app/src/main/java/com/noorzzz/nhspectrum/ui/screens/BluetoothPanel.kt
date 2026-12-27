package com.noorzzz.nhspectrum.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.noorzzz.nhspectrum.data.models.*
import com.noorzzz.nhspectrum.ui.theme.*
import kotlinx.coroutines.*

private data class Accessory(val name: String, val mode: String)
private data class BondList(val status: String, val devices: List<Accessory> = emptyList())

@SuppressLint("MissingPermission")
private fun bonded(context: Context): BondList {
    if (Build.VERSION.SDK_INT >= 31 &&
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
        return BondList("Allow Nearby devices to see paired accessories.")
    return runCatching {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return BondList("Bluetooth unavailable")
        if (!adapter.isEnabled) return BondList("Bluetooth is off")
        val devices = adapter.bondedDevices.orEmpty().map {
            val mode = when (it.type) {
                BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic"
                BluetoothDevice.DEVICE_TYPE_LE -> "BLE"
                BluetoothDevice.DEVICE_TYPE_DUAL -> "Classic + BLE"
                else -> "Unknown type"
            }
            Accessory(it.name?.take(80)?.ifBlank { "Unnamed" } ?: "Unnamed", mode)
        }.sortedBy { it.name }
        BondList("${devices.size} paired · pairing does not confirm that a device is nearby.", devices)
    }.getOrElse { BondList("Android could not read paired devices.") }
}

@Composable
internal fun BluetoothPanel(enabled: Boolean) {
    val context = LocalContext.current
    val phase by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var refresh by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf(BondList("Checking Bluetooth…")) }
    LaunchedEffect(phase, refresh, enabled) {
        list = when {
            !enabled -> BondList("Bluetooth source off in Settings.")
            phase != Lifecycle.State.RESUMED -> BondList("Bluetooth paused")
            else -> withContext(Dispatchers.IO) { bonded(context) }
        }
    }
    FieldPanel("Paired on this phone") {
        Text(list.status, color = TextDim, fontSize = 12.sp)
        for (device in list.devices.take(if (expanded) list.devices.size else 3)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadioGlyph(RadioIcon.BLE, BleColor)
                Text(device.name, color = TextPrimary, modifier = Modifier.weight(1f))
                Text(device.mode, color = TextDim, fontSize = 12.sp)
            }
        }
        if (list.devices.size > 3) TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Show fewer" else "Show all")
        }
        Text("Use Android to find and pair Classic accessories. Only BLE advertisements give a live signal here.",
            color = TextDim, fontSize = 12.sp)
        Row {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    .onFailure { Toast.makeText(context, "Open Android Bluetooth settings", Toast.LENGTH_SHORT).show() }
            }) { Text("Find accessories") }
            TextButton(onClick = { refresh++ }, enabled = enabled) { Text("Refresh") }
        }
    }
}

@Composable
private fun SignalCue(id: String, level: Int, seen: Long, limit: Long, cellular: Boolean = false) {
    // A new signal must not restart the cadence. Release audio on deselection or pause.
    val current by rememberUpdatedState(level)
    val measured by rememberUpdatedState(seen)
    val phase by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var message by remember(id) { mutableStateOf("Waiting for a reading") }
    LaunchedEffect(id, phase) {
        if (phase != Lifecycle.State.RESUMED) return@LaunchedEffect
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 65) }.getOrNull()
        if (tone == null) {
            message = "Audio unavailable"
            return@LaunchedEffect
        }
        try {
            while (isActive) {
                if (!MeasurementTime.recent(measured, System.currentTimeMillis(),limit)) {
                    message = "Sound paused · waiting for a new reading"
                    delay(250)
                } else {
                    message = if (tone.startTone(ToneGenerator.TONE_PROP_BEEP, 65))
                        "Stronger signal gives faster beeps" else "Check media volume"
                    delay(signalPeriod(current,cellular))
                }
            }
        } finally {
            tone.release()
        }
    }
    Text(message, color = BleColor, fontSize = 12.sp)
}

@Composable
internal fun AccessoryLocator(sample: BleSignal, sound: Boolean, toggleAudio: (Boolean) -> Unit, close: () -> Unit) {
    if (!sample.paired) return
    var meter by remember(sample.id) { mutableStateOf<AccessoryMeter?>(null) }
    LaunchedEffect(sample.id, sample.lastSeen) {
        val now = System.currentTimeMillis()
        meter = AccessoryMeter.update(meter, sample, now)
        if (meter != null) {
            delay((sample.lastSeen + 3001L - now).coerceIn(1L,3001L))
            meter = null
        }
    }
    val reading = meter
    AlertDialog(onDismissRequest = close, containerColor = Panel,
        title = { Column {
            Text("PAIRED ACCESSORY", color = BleColor, fontSize = 11.sp, letterSpacing = 1.sp)
            Text(sample.name.ifBlank { "Bluetooth LE" }, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (reading != null) {
                    val delta = reading.change
                    val trend = when {
                        reading.levels.size < 3 -> "Sampling…"
                        delta >= 3 -> "Stronger  +$delta dB"
                        delta <= -3 -> "Weaker  $delta dB"
                        else -> "Steady"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${reading.power} dBm", color = BleColor, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f))
                        Text(trend, color = TextPrimary, fontSize = 13.sp)
                    }
                    Canvas(Modifier.fillMaxWidth().height(84.dp)) {
                        val dx = size.width / 20
                        repeat(20) { i ->
                            val x = (i+.5f)*dx
                            val base = size.height - dx*.35f
                            drawLine(Border, Offset(x,dx*.35f), Offset(x,base), dx*.65f, StrokeCap.Round)
                            val power = reading.levels.getOrNull(i + reading.levels.size - 20) ?: return@repeat
                            val fraction = ((power + 100) / 65f).coerceIn(.02f,1f)
                            drawLine(if (i == 19) BleColor else Accent.copy(alpha = .35f + .03f*i),
                                Offset(x,base), Offset(x,base-fraction*(base-dx*.35f)),dx*.65f, StrokeCap.Round)
                        }
                    }
                    Text("Smoothed strength · last ${reading.levels.size} readings", color = TextDim, fontSize = 12.sp)
                    if (sound) SignalCue(sample.id,reading.power,reading.time,3000)
                } else {
                    Text("Waiting for a fresh BLE signal. Sound is paused.", color = WarningColor)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Signal beeps", color = TextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = sound, onCheckedChange = toggleAudio)
                }
                Text("Move slowly. Walls and the way you hold the phone can change signal strength. Distance and direction are unavailable.",
                    color = TextDim, fontSize = 13.sp)
            }
        }, confirmButton = { TextButton(onClick = close) { Text("Stop locating") } })
}

@Composable
internal fun TestBeep() {
    var playing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(playing) {
        if (playing) {
            val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC,65) }.getOrNull()
            try {
                if (tone?.startTone(ToneGenerator.TONE_PROP_BEEP,100) != true)
                    Toast.makeText(context, "Audio unavailable", Toast.LENGTH_SHORT).show()
                delay(250)
            } finally {
                tone?.release()
                playing = false
            }
        }
    }
    TextButton(enabled = !playing, onClick = { playing = true }) { Text("Test beep") }
}

@Composable
@Suppress("DEPRECATION")
internal fun SignalPanel(snapshot: ScanSnapshot, key: String, sound: Boolean,
    toggleAudio: (Boolean) -> Unit, close: () -> Unit) {
    val selected = snapshot.levelFor(key)
    if (selected == null) {
        LaunchedEffect(key) { close() }
        return
    }
    val paired = snapshot.ble.find { it.paired && key == "b" + it.id }
    if (paired != null) {
        AccessoryLocator(paired, sound, toggleAudio, close)
        return
    }
    val context = LocalContext.current
    val phase by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val target = snapshot.wifi.find { key == "w" + it.id }?.bssid
    var link by remember(key) { mutableStateOf<SignalLevel?>(null) }
    var now by remember(key) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(key,target,phase) {
        link = null
        if (phase != Lifecycle.State.RESUMED) return@LaunchedEffect
        val wifi = if (target != null) context.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java) else null
        while (isActive) {
            val power = if (target == null) null else withContext(Dispatchers.IO) {
                runCatching {
                    val info = wifi?.connectionInfo
                    if (info != null && info.networkId >= 0 &&
                        info.supplicantState == android.net.wifi.SupplicantState.COMPLETED)
                        connectedPower(target,info.bssid,info.rssi) else null
                }.getOrNull()
            }
            now = System.currentTimeMillis()
            link = power?.let { selected.copy(source="Connected Wi-Fi",power=it,time=now,lifetime=1800) }
            delay(800)
        }
    }
    val value = link ?: selected
    val age = (now - value.time).coerceAtLeast(0)
    val fresh = value.fresh(maxOf(now,System.currentTimeMillis()))
    val color = when (key.first()) {
        'c' -> CellColor
        'b' -> BleColor
        'd' -> DroneColor
        else -> WifiColor
    }
    AlertDialog(onDismissRequest = close, containerColor = Panel,
        title = { Text(value.title, color = color, maxLines = 2) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${value.source} · ${age/1000}s ago", color = TextDim)
                if (fresh) {
                    Text("${value.power} dBm", color = TextPrimary, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    val floor = if (value.cellular) -135 else -110
                    LinearProgressIndicator(progress = { ((value.power-floor)/70f).coerceIn(0f,1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp), color = color)
                    if (sound) SignalCue(key,value.power,value.time,value.lifetime,value.cellular)
                } else {
                    Text("Sound paused. Waiting for a new reading.", color = WarningColor)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Signal beeps",color = TextPrimary,modifier = Modifier.weight(1f))
                    Switch(checked = sound,onCheckedChange = toggleAudio)
                }
                if (sound) TestBeep()
                Text("Use media volume. Beeps follow the latest signal measurement. Android may delay updates. Distance and direction are unavailable.",
                    color = TextDim,fontSize = 13.sp)
            }
        }, confirmButton = { TextButton(onClick = close) { Text("Stop listening") } })
}
