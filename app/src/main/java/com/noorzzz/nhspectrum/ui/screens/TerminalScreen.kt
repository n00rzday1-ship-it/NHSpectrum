package com.noorzzz.nhspectrum.ui.screens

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
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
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
    val openFlasher = webFlasherAction()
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
        if (cmd.isEmpty()) return
        when (cmd.lowercase()) {
            "/firmware" -> openFlasher()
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
                ready -> "HUNTWARE ready"
                connected -> "USB open"
                waiting -> "Waiting for permission"
                else -> inventory.entries.singleOrNull { it.driver != null }?.let { "${it.driver} · chip unconfirmed" } ?: inventory.status
            }, color = if (ready) SuccessColor else TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                if (connected || waiting) viewModel.disconnectEsp32() else viewModel.connectEsp32()
            }) { Text(if (connected) "Disconnect" else if (waiting) "Cancel" else "Connect") }
            WebFlasherButton()
        }
        if (connected) {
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
                AssistChip({ send(command) }, { Text(command, style = mono, color = green) })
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
            }.padding(vertical = 14.dp), singleLine = true,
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
            TextButton(onClick = { send() }, enabled = input.text.isNotBlank()) { Text("Send", style = mono) }
        }
    }
}
