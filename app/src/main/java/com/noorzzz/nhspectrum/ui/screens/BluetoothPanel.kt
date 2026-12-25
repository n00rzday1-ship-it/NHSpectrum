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
internal fun AccessoryCue(sample: BleSignal) {
    // A new signal must not restart the cadence. Release audio on deselection or pause.
    val current by rememberUpdatedState(sample)
    val phase by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var message by remember(sample.id) { mutableStateOf("Waiting for a fresh advertisement") }
    LaunchedEffect(sample.id, phase) {
        if (phase != Lifecycle.State.RESUMED) return@LaunchedEffect
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 28) }.getOrNull()
        if (tone == null) {
            message = "Audio unavailable"
            return@LaunchedEffect
        }
        try {
            while (isActive) {
                val interval = pairedCueInterval(current, System.currentTimeMillis())
                if (interval == null) {
                    message = "Sound paused · waiting for a fresh BLE reading"
                    delay(250)
                } else {
                    message = if (tone.startTone(ToneGenerator.TONE_PROP_BEEP, 65))
                        "Paired · stronger signal gives faster beeps" else "Check media volume"
                    delay(interval)
                }
            }
        } finally {
            tone.release()
        }
    }
    Text(message, color = BleColor, fontSize = 12.sp)
}
