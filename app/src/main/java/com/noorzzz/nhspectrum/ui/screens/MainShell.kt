package com.noorzzz.nhspectrum.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.noorzzz.nhspectrum.R
import com.noorzzz.nhspectrum.app.MonitorNotification
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel

@Composable
fun MainShell(vm: ScannerViewModel, usbEvent: Int, consumeUsb: () -> Unit) {
    ScanLogDialog(vm)
    var openSpectrum by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateAsState()
    val active = phase.isAtLeast(Lifecycle.State.STARTED)
    val config by vm.settings.collectAsStateWithLifecycle()

    val running by vm.running.collectAsStateWithLifecycle()
    val monitor = remember(context) { MonitorNotification(context.applicationContext) }
    val notificationRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(running, phase) {
        if (running && phase == Lifecycle.State.RESUMED && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            val prefs = context.getSharedPreferences("nhspectrum_prefs", 0)
            if (!prefs.getBoolean("asked_notifications", false)) {
                prefs.edit().putBoolean("asked_notifications", true).apply()
                notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    LaunchedEffect(running, active, monitor) {
        if (running && active) monitor.display(vm.snapshot) else monitor.clear()
    }
    val session by vm.wardriveState.collectAsStateWithLifecycle()
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) vm.resumeScanning()
    }
    val needs = buildList {
        if (config.wifi || config.cellular || config.bluetooth) {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (config.cellular) add(Manifest.permission.READ_PHONE_STATE)
        if (config.bluetooth && Build.VERSION.SDK_INT >= 31) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }
    val missingGrant = needs.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    fun start() {
        if (missingGrant)
            permissionRequest.launch(needs.toTypedArray())
        else vm.resumeScanning()
    }
    fun enableCell() {
        val access = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE)
        if (!config.cellular) vm.configure(config.copy(cellular = true))
        if (access.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED })
            permissionRequest.launch(access)
        else vm.resumeScanning()
    }
    // Returning to the foreground never opens a permission dialog or restarts a route.
    LaunchedEffect(phase, config) {
        if (phase == Lifecycle.State.RESUMED) vm.startScanning()
    }
    LaunchedEffect(usbEvent) {
        if (usbEvent > 0) { vm.refreshUsb(); page = 5; consumeUsb() }
    }
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { vm.background(); monitor.clear() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    BackHandler(page != 0) { page = if (page == 7) 4 else 0 }
    val destination by vm.destination.collectAsStateWithLifecycle()
    val names = listOf(R.string.nav_radar, R.string.nav_scan, R.string.nav_map, R.string.nav_sats,
        R.string.nav_hardware, R.string.nav_term, R.string.nav_settings)
    val icons = listOf(Icons.Outlined.Radar, Icons.Outlined.Sensors, Icons.Outlined.Map,
        Icons.Outlined.SatelliteAlt, Icons.Outlined.Memory, Icons.Outlined.Terminal, Icons.Outlined.Settings)
    Column(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.weight(1f)) {
            if (active && (page == 2 || session.isRecording || (page == 0 && destination != null))) {
                MapScreen(vm, visible = page == 2, startScan = ::start)
            }
            when (page) {
                0 -> if (active) RadarScreen(vm, ::start, ::enableCell) { openSpectrum = true; page = 1 }
                1 -> Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.scan_sources), color = TextDim, modifier = Modifier.weight(1f))
                        ScanButton(vm, ::start)
                    }
                    if (running && missingGrant) TextButton(onClick = ::start) { Text(stringResource(R.string.allow_scan)) }
                    ScannerScreen(vm, openSpectrum, ::enableCell)
                }
                3 -> if (active) SatsScreen()
                4 -> OpsScreen(vm, openGuide = { page = 7 }, openConsole = { page = 5 })
                5 -> TerminalScreen(vm)
                6 -> SettingsScreen(vm)
                7 -> GuideScreen(vm)
            }
        }
        if (session.isRecording && page != 2) {
            Surface(onClick = { page = 2 }, color = ThreatColor.copy(alpha = .12f), modifier = Modifier.fillMaxWidth()) {
                Text("●  GPS  ·  ${session.fixes.size} fixes  ·  Return to map", color = ThreatColor,
                    fontSize = 12.sp, modifier = Modifier.padding(10.dp))
            }
        }
        HorizontalDivider(color = Border)
        BoxWithConstraints(Modifier.fillMaxWidth().background(Panel)) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val unit = maxOf(maxWidth / 7, 48.dp, 46.dp * density.fontScale)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                icons.forEachIndexed { i, icon ->
                    val selected = page == i || (page == 7 && i == 4)
                    val tint = if (selected) Accent else TextDim
                    val label = stringResource(names[i])
                    Column(Modifier.width(unit).selectable(selected, role = Role.Tab, onClick = { openSpectrum = false; page = i })
                        .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(40.dp, 30.dp).background(
                            if (selected) Accent.copy(alpha = .13f) else Panel, MaterialTheme.shapes.large),
                            contentAlignment = Alignment.Center) {
                            Icon(icon, null, Modifier.size(22.dp), tint = tint)
                        }
                        Text(label, color = tint, fontWeight = FontWeight.SemiBold, fontSize = if (label.length >= 10) 8.sp else 9.sp,
                            letterSpacing = 0.sp, lineHeight = 12.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScanButton(vm: ScannerViewModel, start: () -> Unit) {
    val running by vm.running.collectAsStateWithLifecycle()
    val config by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val granted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (running) OutlinedButton(onClick = vm::stopScanning) { Text(stringResource(R.string.pause_scan)) }
    else Button(onClick = start, enabled = config.wifi || config.bluetooth || config.cellular) {
        Text(stringResource(if (granted && !config.autoScan) R.string.resume_scan else R.string.allow_scan))
    }
}
