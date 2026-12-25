package com.noorzzz.nhspectrum.ui.screens

import android.net.Uri
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel

@Composable
fun TerminalScreen(viewModel: ScannerViewModel) {
    val inventory by viewModel.usbInventory.collectAsStateWithLifecycle()
    val waiting by viewModel.espConnecting.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshUsb() }
    val lines by viewModel.terminalLines.collectAsStateWithLifecycle()
    val connected by viewModel.espConnected.collectAsStateWithLifecycle()
    val ready by viewModel.espReady.collectAsStateWithLifecycle()
    val profile by viewModel.espProfile.collectAsStateWithLifecycle()
    val busy by viewModel.firmwareBusy.collectAsStateWithLifecycle()
    val progress by viewModel.firmwareProgress.collectAsStateWithLifecycle()
    val stage by viewModel.firmwareStage.collectAsStateWithLifecycle()
    var showManager by remember { mutableStateOf(false) }
    var selected by remember(profile, connected) { mutableStateOf<Uri?>(null) }
    var selectedLink by remember { mutableLongStateOf(-1L) }
    var confirming by remember(profile, connected) { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (viewModel.linkId == selectedLink) selected = uri
    }
    var input by remember { mutableStateOf("") }
    val scroll = rememberLazyListState()
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(lines, follow) { if (follow && lines.isNotEmpty()) scroll.scrollToItem(lines.lastIndex) }

    fun send() {
        val cmd = input.trim()
        if (cmd.isEmpty() || busy) return
        if (cmd.equals("/firmware", true)) showManager = true else viewModel.sendCommand(cmd)
        input = ""
        follow = true
    }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp)) {
        Text("HUNTWARE  /  ESP TELEMETRY", color = Accent, fontFamily = FontFamily.Monospace,
            fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(when {
                busy -> "Installing · $progress%"
                ready -> profile?.chip ?: "Protocol v1"
                connected -> "Awaiting firmware"
                waiting -> "Waiting for permission"
                else -> inventory.entries.singleOrNull { it.driver != null }?.let { "${it.driver} · chip unconfirmed" } ?: inventory.status
            }, color = if (ready) SuccessColor else TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(enabled = !busy, onClick = {
                if (connected || waiting) viewModel.disconnectEsp32() else viewModel.connectEsp32()
            }) { Text(if (connected) "Disconnect" else if (waiting) "Cancel" else "Connect") }
            TextButton(onClick = { showManager = true }) { Text("Firmware") }
        }
        LazyColumn(state = scroll, modifier = Modifier.weight(1f).fillMaxWidth()
            .background(androidx.compose.ui.graphics.Color(0xFF040A09), MaterialTheme.shapes.medium).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(lines) { line ->
                val message = line.removePrefix("CMD|").removePrefix("SECTION|").replace("|", "  ·  ")
                Text(message, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp,
                    color = when {
                        line.startsWith(">") || line.startsWith("SECTION|") -> Accent
                        line.contains("error",true) || line.contains("failed",true) -> ThreatColor
                        line.contains("SIMULATED") -> WarningColor
                        else -> androidx.compose.ui.graphics.Color(0xFFB0DACB)
                    })
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(follow, { follow = !follow }, { Text("Follow") })
            listOf("/help", "/detect", "/wifi", "/ble", "/alerts", "status", "self-test", "clear").forEach { command ->
                AssistChip({ follow = true; viewModel.sendCommand(command) }, { Text(command) }, enabled = !busy)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
            OutlinedTextField(input, { input = it.take(180) }, Modifier.weight(1f), enabled = !busy,
                placeholder = { Text("Type /help") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }))
            TextButton(onClick = ::send,
                enabled = input.isNotBlank() && !busy) { Text("Send") }
        }
    }

    if (showManager) {
        val allowed = selected != null && profile?.allowsWroomUpdate == true && ready &&
            connected && selectedLink == viewModel.linkId && !busy
        AlertDialog(onDismissRequest = { if (!busy) { showManager = false; confirming = false } },
            title = { Text(if (confirming) "Overwrite firmware?" else "Firmware manager") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(profile?.let { "${it.chip} · ${it.firmware}" } ?: "No supported profile reported")
                    Text(profile?.capacity?.let { "Reported capacity · $it bytes" } ?: "Capacity unavailable")
                    if (busy) {
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("$progress% · $stage", color = Accent)
                    } else {
                        Text(stage, fontSize = 13.sp, color = TextDim)
                        if (profile?.allowsWroomUpdate != true) {
                            Text("Updates require a recognized WROOM-32 companion reporting 2 or 4 MiB. Manual capacity guesses are disabled.", color = WarningColor)
                        } else {
                            Text("Use a trusted build for this exact board. The app checks layout and written bytes. It cannot authenticate the publisher or back up the board.", fontSize = 14.sp)
                            if (!confirming) OutlinedButton(onClick = {
                                selectedLink = viewModel.linkId
                                selected = null
                                picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                            }) { Text("Choose firmware ZIP") }
                            selected?.let { Text(it.lastPathSegment?.substringAfterLast('/') ?: "Selected package", color = Accent) }
                            if (confirming) Text("This will erase and rewrite bootloader, partition table and application sectors. Existing data can become inaccessible. Keep power and USB connected. Continue only with a recovery plan.", color = WarningColor)
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = allowed, onClick = {
                    if (!confirming) confirming = true
                    else {
                        confirming = false
                        selected?.let { viewModel.flashEsp32Package(it, selectedLink) }
                        selected = null
                    }
                }) { Text(if (confirming) "Erase sectors and install" else "Review update") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = {
                if (confirming) confirming = false else showManager = false
            }) { Text(if (confirming) "Cancel" else "Close") } })
    }
}
