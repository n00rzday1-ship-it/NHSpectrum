package com.noorzzz.nhspectrum.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noorzzz.nhspectrum.BuildConfig
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel

@Composable
fun OpsScreen(viewModel: ScannerViewModel, openGuide: () -> Unit, openConsole: () -> Unit) {
    val context = LocalContext.current
    val inventory by viewModel.usbInventory.collectAsStateWithLifecycle()
    val connected by viewModel.espConnected.collectAsStateWithLifecycle()
    val waiting by viewModel.espConnecting.collectAsStateWithLifecycle()
    val busy by viewModel.firmwareBusy.collectAsStateWithLifecycle()
    val hint by viewModel.linkHint.collectAsStateWithLifecycle()
    val board by viewModel.rom.collectAsStateWithLifecycle()
    val profile by viewModel.espProfile.collectAsStateWithLifecycle()
    var diagnostics by remember { mutableStateOf(emptyList<String>()) }
    fun refresh() {
        viewModel.refreshUsb()
        fun grant(p: String) = if (context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED)
            "granted" else "missing"
        fun feature(f: String) = if (context.packageManager.hasSystemFeature(f)) "reported" else "unavailable"
        val gps = runCatching { context.getSystemService(LocationManager::class.java)
            ?.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrNull()
        diagnostics = buildList {
            add("Wi-Fi hardware · ${feature(PackageManager.FEATURE_WIFI)}")
            add("BLE hardware · ${feature(PackageManager.FEATURE_BLUETOOTH_LE)}")
            add("GPS provider · ${when (gps) { true -> "enabled"; false -> "off"; null -> "unavailable" }}")
            add("Precise location · ${grant(Manifest.permission.ACCESS_FINE_LOCATION)}")
            add("Phone state · ${grant(Manifest.permission.READ_PHONE_STATE)}")
            if (Build.VERSION.SDK_INT >= 31) {
                add("Bluetooth scan · ${grant(Manifest.permission.BLUETOOTH_SCAN)}")
                add("Bluetooth connect · ${grant(Manifest.permission.BLUETOOTH_CONNECT)}")
            }
        }
    }
    LifecycleResumeEffect(Unit) { refresh(); onPauseOrDispose {} }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FieldPanel("USB host") {
            Text(inventory.status, color = TextDim)
            inventory.entries.forEach { item ->
                HorizontalDivider(color = Border)
                Text(item.name, color = TextPrimary)
                Text("${item.ids}   ·   ${item.driver ?: "No supported serial driver"}", color = TextDim, fontSize = 13.sp)
                if (item.driver != null) {
                    Text(if (item.granted) "USB permission granted" else "Permission required", color = TextDim)
                    OutlinedButton(onClick = { viewModel.connectEsp32(item.id) },
                        enabled = !connected && !waiting && !busy) { Text("Connect serial device") }
                }
            }
            Text("A USB ID alone cannot confirm a chipset or Android driver. External Wi-Fi and SDR data are unsupported.", fontSize = 13.sp, color = TextDim)
            TextButton(onClick = { refresh() }) { Text("Refresh diagnostics") }
        }
        FieldPanel("Companion") {
            Text(when {
                busy -> "Firmware operation in progress"
                profile != null -> "HUNTWARE ready · protocol v1"
                board != null -> "Download mode · open Console to finish or close"
                connected -> hint
                waiting -> "Waiting for USB permission"
                else -> "Disconnected"
            }, color = if (profile != null) SuccessColor else TextDim)
            profile?.let {
                Text("${it.chip}  ·  ${it.firmware}", color = TextPrimary)
                Text("Reported flash · ${it.capacity?.let { n -> "$n bytes" } ?: "unavailable"}", color = TextDim)
                if (!it.allowsWroomUpdate) Text("Android updates unavailable for this profile", color = WarningColor)
            }
            if (connected && profile == null && board == null && !busy) {
                OutlinedButton(onClick = viewModel::retryHandshake) { Text("Retry handshake") }
            }
            Button(onClick = openConsole) { Text("Console and firmware") }
            TextButton(onClick = openGuide) { Text("Field guide") }
            if (connected || waiting) OutlinedButton(onClick = viewModel::disconnectEsp32, enabled = !busy) {
                Text(if (waiting) "Cancel connection" else "Disconnect")
            }
        }
        WaterfallPanel(viewModel)
        FieldPanel("${Build.MANUFACTURER} ${Build.MODEL}") {
            Text("Android ${Build.VERSION.RELEASE}  /  NHSpectrum ${BuildConfig.VERSION_NAME}", color = Accent)
            diagnostics.forEach { Text(it, fontSize = 14.sp, color = TextDim) }
        }
    }
}
