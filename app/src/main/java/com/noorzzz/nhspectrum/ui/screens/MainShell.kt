package com.noorzzz.nhspectrum.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel

@Composable
fun MainShell(vm: ScannerViewModel, usbEvent: Int, consumeUsb: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase by lifecycle.currentStateAsState()
    val active = phase.isAtLeast(Lifecycle.State.STARTED)
    val config by vm.settings.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val session by vm.wardriveState.collectAsStateWithLifecycle()
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) vm.startScanning()
    }
    fun start() {
        val needs = buildList {
            if (config.wifi || config.cellular || (config.bluetooth && Build.VERSION.SDK_INT < 31)) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (config.cellular) add(Manifest.permission.READ_PHONE_STATE)
            if (config.bluetooth && Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        if (needs.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED })
            permissionRequest.launch(needs.toTypedArray())
        else vm.startScanning()
    }
    LaunchedEffect(usbEvent) {
        if (usbEvent > 0) { page = 3; consumeUsb() }
    }
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) vm.background()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    BackHandler(page != 0) { page = if (page > 4) 4 else 0 }
    val names = listOf("Overview", stringResource(R.string.nav_scan), stringResource(R.string.nav_map),
        "Hardware", "More", "Console", stringResource(R.string.nav_sats), stringResource(R.string.nav_settings), "Field guide")
    val icons = listOf(Icons.Outlined.Radar, Icons.Outlined.BarChart, Icons.Outlined.Map,
        Icons.Outlined.Usb, Icons.Outlined.MoreHoriz)
    Column(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NH  /  SPECTRUM", color = Accent, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                Text(names[page], fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
            }
            if (session.isRecording && page != 2) TextButton(onClick = { page = 2 }) { Text("● GPS", color = WarningColor) }
            if (running) OutlinedButton(onClick = vm::stopScanning) { Text("Pause") }
            else Button(onClick = { start() }, enabled = config.wifi || config.bluetooth || config.cellular) {
                Text("Start scan")
            }
        }
        Box(Modifier.weight(1f)) {
            if (active && (page == 2 || session.isRecording)) MapScreen(vm, page == 2)
            when (page) {
                0 -> RadarScreen(vm)
                1 -> ScannerScreen(vm)
                3 -> OpsScreen(vm) { page = 5 }
                4 -> Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("USB messages and firmware", "Satellite sky view", "Preferences and data",
                        "Offline questions and answers").forEachIndexed { i, detail ->
                        Surface(onClick = { page = 5+i }, shape = MaterialTheme.shapes.large, color = Panel,
                            modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp)) {
                                Text(names[i+5], fontWeight = FontWeight.SemiBold, color = Accent)
                                Text(detail, color = TextDim, fontSize = 13.sp)
                            }
                        }
                    }
                }
                5 -> TerminalScreen(vm)
                6 -> if (active) SatsScreen(vm)
                7 -> SettingsScreen(vm)
                8 -> GuideScreen(vm)
            }
        }
        NavigationBar(containerColor = Panel, windowInsets = WindowInsets(0,0,0,0)) {
            icons.forEachIndexed { i, icon ->
                NavigationBarItem(selected = page.coerceAtMost(4) == i, onClick = { page = i },
                    icon = { Icon(icon, contentDescription = names[i]) },
                    label = { Text(names[i], maxLines = 1, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(indicatorColor = Accent.copy(alpha = .16f),
                        selectedIconColor = Accent, selectedTextColor = Accent,
                        unselectedIconColor = TextDim, unselectedTextColor = TextDim))
            }
        }
    }
}
