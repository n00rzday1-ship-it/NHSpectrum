package com.noorzzz.nhspectrum.ui.screens

import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.border
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.testTag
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
    val hint by viewModel.linkHint.collectAsStateWithLifecycle()
    val profile by viewModel.espProfile.collectAsStateWithLifecycle()
    val busy by viewModel.firmwareBusy.collectAsStateWithLifecycle()
    val progress by viewModel.firmwareProgress.collectAsStateWithLifecycle()
    val stage by viewModel.firmwareStage.collectAsStateWithLifecycle()
    var showManager by remember { mutableStateOf(false) }
    val verified by viewModel.rom.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (viewModel.rom.value != null || viewModel.firmwareBusy.value) showManager = true }
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    var manual by remember(connected) { mutableStateOf(false) }
    var bundled by remember(verified,connected) { mutableStateOf(false) }
    var selected by remember(verified, connected) { mutableStateOf<Uri?>(null) }
    var selectedLink by remember { mutableLongStateOf(-1L) }
    var confirming by remember(verified, connected) { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (viewModel.linkId == selectedLink) selected = uri
    }
    val green = Color(0xFF69ECAA)
    val ice = Color(0xFF75CFFB)
    val console = Color(0xFF040A0A)
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp)
    var input by remember { mutableStateOf(TextFieldValue()) }
    val history = remember { mutableStateListOf<String>() }
    var position by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf("") }
    fun recall(delta: Int) {
        if (position == history.size) draft = input.text
        position = (position + delta).coerceIn(0,history.size)
        val value = history.getOrNull(position) ?: draft
        input = TextFieldValue(value, TextRange(value.length))
    }
    val scroll = rememberLazyListState()
    var follow by remember { mutableStateOf(true) }
    LaunchedEffect(lines, follow) { if (follow && lines.isNotEmpty()) scroll.scrollToItem(lines.lastIndex) }

    fun send(value: String = input.text) {
        val cmd = value.trim()
        if (cmd.isEmpty() || busy) return
        when (cmd.lowercase()) {
            "/firmware" -> showManager = true
            "history" -> viewModel.showHistory(history.toList())
            else -> viewModel.sendCommand(cmd)
        }
        if (cmd.equals("clear", true)) history.clear()
        else if (history.lastOrNull() != cmd) {
            history.add(cmd)
            if (history.size > 32) history.removeAt(0)
        }
        position = history.size
        draft = ""
        input = TextFieldValue()
        follow = true
    }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp)) {
        Text("●  HUNTWARE   /   ttyUSB  ·  115200", color = green, fontFamily = FontFamily.Monospace,
            fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(when {
                busy -> if (progress > 0) "Installing · $progress%" else "Working…"
                ready -> "HUNTWARE ready"
                connected -> if (verified != null) "ROM checked" else "USB open"
                waiting -> "Waiting for permission"
                else -> inventory.entries.singleOrNull { it.driver != null }?.let { "${it.driver} · chip unconfirmed" } ?: inventory.status
            }, color = if (ready) SuccessColor else TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(enabled = !busy, onClick = {
                if (connected || waiting) viewModel.disconnectEsp32() else viewModel.connectEsp32()
            }) { Text(if (connected) "Disconnect" else if (waiting) "Cancel" else "Connect") }
            TextButton(onClick = { showManager = true }) { Text("Firmware") }
        }
        if (connected && !busy && verified == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(profile?.firmware ?: hint, color = if (ready) SuccessColor else TextDim,
                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (!ready) TextButton(onClick = viewModel::retryHandshake) { Text("Retry handshake") }
            }
        }
        HorizontalDivider(color = Border)
        LazyColumn(state = scroll, modifier = Modifier.weight(1f).fillMaxWidth()
            .background(console).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(lines) { line ->
                val message = buildAnnotatedString {
                    when {
                        line.startsWith("PROMPT|") -> {
                            withStyle(SpanStyle(color = green)) { append("operator@huntware") }
                            withStyle(SpanStyle(color = ice)) { append(" ~ $ ") }
                            append(line.substringAfter('|'))
                        }
                        line.startsWith("SECTION|") -> withStyle(SpanStyle(color = ice)) {
                            append("\n[ " + line.substringAfter('|') + " ]")
                        }
                        line.startsWith("CMD|") -> {
                            withStyle(SpanStyle(color = green)) { append(line.substringAfter('|').substringBefore('|')) }
                            append("\n  " + line.substringAfterLast('|'))
                        }
                        else -> append(line)
                    }
                }
                SelectionContainer {
                    Text(message, style = mono, color = when {
                        line.startsWith("PROMPT|") -> TextPrimary
                        line.contains("error",true) || line.contains("failed",true) -> ThreatColor
                        line.contains("SIMULATED") -> WarningColor
                        else -> Color(0xFFB9D3CF)
                    })
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(follow, { follow = !follow }, { Text("Follow", style = mono) })
            listOf("/help", "lsusb", "history", "uname -a", "uptime", "/detect", "/wifi", "/ble", "/alerts", "status", "self-test", "clear").forEach { command ->
                AssistChip({ send(command) }, { Text(command, style = mono, color = green) }, enabled = !busy)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).background(console, MaterialTheme.shapes.medium)
            .border(1.dp, Border, MaterialTheme.shapes.medium).padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("~ $ ", color = green, style = mono)
            BasicTextField(input, { next ->
                if (next.text.length <= 180 && next.text.none { it.isISOControl() }) {
                    input = next
                    position = history.size
                }
            }, modifier = Modifier.weight(1f).testTag("terminal-input").onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) false else when (event.key) {
                    Key.DirectionUp -> { recall(-1); true }
                    Key.DirectionDown -> { recall(1); true }
                    Key.Enter -> { send(); true }
                    else -> false
                }
            }.padding(vertical = 14.dp), enabled = !busy, singleLine = true,
                textStyle = mono.copy(color = TextPrimary), cursorBrush = SolidColor(green),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                decorationBox = { field ->
                    Box {
                        if (input.text.isEmpty()) Text("Type /help", color = TextDim, style = mono)
                        field()
                    }
                })
            TextButton(onClick = { recall(-1) }, enabled = position > 0, modifier = Modifier.width(44.dp),
                contentPadding = PaddingValues(0.dp)) { Text("↑") }
            TextButton(onClick = { recall(1) }, enabled = position < history.size, modifier = Modifier.width(44.dp),
                contentPadding = PaddingValues(0.dp)) { Text("↓") }
            TextButton(onClick = { send() }, enabled = input.text.isNotBlank() && !busy) { Text("Send", style = mono) }
        }
    }

    if (showManager) {
        val board = verified?.takeIf { connected && it.link == viewModel.linkId }
        val allowed = (selected != null || bundled) && board != null &&
            connected && selectedLink == viewModel.linkId && !busy
        fun dismissManager() {
            if (busy) return
            if (confirming) {
                confirming = false
                bundled = false
            } else {
                viewModel.exitBoardSetup()
                showManager = false
                selected = null
            }
        }
        AlertDialog(onDismissRequest = { dismissManager() },
            title = { Text(if (confirming) "Overwrite firmware?" else "Firmware manager") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(when {
                        !connected -> "Connect the board by USB first"
                        board != null -> "Classic ESP32 · ${board.mib} MiB · ROM checked"
                        profile != null -> "Installed · ${profile?.firmware}"
                        else -> hint
                    })
                    if (busy) {
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("$progress% · $stage", color = Accent)
                    } else {
                        if (ready) Text("HUNTWARE is running. No reinstall needed.", color = SuccessColor)
                        if (connected && stage.isNotBlank() && (!ready || stage.startsWith("Failed") || stage.startsWith("Detection failed"))) {
                            Text(stage, fontSize = 13.sp, color = if (stage.contains("fail", true)) WarningColor else TextDim)
                        }
                        if (connected && !ready && board == null) {
                            TextButton(onClick = viewModel::retryHandshake) { Text("Retry handshake") }
                        }
                        var update by remember(ready) { mutableStateOf(false) }
                        if (ready && board == null && !update) {
                            if (profile?.allowsWroomUpdate == true) OutlinedButton(onClick = { update = true }) {
                                Text("Update or reinstall…")
                            }
                        } else if (board == null) {
                            Text("Classic ESP32 · 2 or 4 MiB. Detect checks the chip without erasing. Keep USB connected through installation.")
                            if (!connected) Button(onClick = { viewModel.connectEsp32() }, enabled = !waiting) {
                                Text(if (waiting) "Waiting for USB permission" else "Connect USB")
                            }
                            if (connected) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Manual BOOT", modifier = Modifier.weight(1f))
                                    Switch(checked = manual, onCheckedChange = { manual = it })
                                }
                                Text(if (manual) "Hold BOOT, tap EN and release BOOT. Then detect. Leave USB connected. Press EN to exit if you cancel."
                                    else "If automatic reset fails, switch to Manual BOOT.", fontSize = 13.sp)
                            }
                            OutlinedButton(enabled = connected && profile?.chip != "ESP32-S3",
                                onClick = { viewModel.detectBoard(manual) }) { Text("Detect ESP32") }
                            TextButton(onClick = {
                                runCatching { uriHandler.openUri("https://n00rzday1-ship-it.github.io/NHSpectrum/") }
                            }) { Text("Web flasher for desktop") }
                        } else {
                            Text("Download mode held. Leave USB connected and release BOOT. No further button presses needed.", color = Accent)
                            Text("Use a trusted build for this exact board. The app checks layout and written bytes. It cannot authenticate the publisher or back up the board.", fontSize = 14.sp)
                            if (!confirming && remember(board) { viewModel.hasBundle(board.mib) }) {
                                Button(onClick = {
                                    selectedLink = board.link
                                    selected = null
                                    bundled = true
                                    confirming = true
                                }) { Text("Review built-in HUNTWARE") }
                            }
                            if (bundled) Text("Built-in HUNTWARE · ${board.mib} MiB", color = Accent)
                            if (!confirming) OutlinedButton(onClick = {
                                bundled = false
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
                if (!ready && (!connected || selected != null || confirming)) Button(enabled = allowed, onClick = {
                    if (!confirming) confirming = true
                    else {
                        confirming = false
                        viewModel.flashEsp32Package(selected, selectedLink)
                        bundled = false
                        selected = null
                    }
                }) { Text(if (confirming) "Erase sectors and install" else "Review update") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = {
                dismissManager()
            }) { Text(if (confirming) "Cancel" else "Close") } })
    }
}
