package com.noorzzz.nhspectrum.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.style.TextOverflow
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel

@Composable
fun TerminalScreen(viewModel: ScannerViewModel) {
    val lines by viewModel.terminalLines.collectAsState()
    val espConnected by viewModel.espConnected.collectAsState()
    val espConnecting by viewModel.espConnecting.collectAsState()
    val espReady by viewModel.espReady.collectAsState()
    val espFlashSizeBytes by viewModel.espFlashSizeBytes.collectAsState()
    val flashBusy by viewModel.firmwareBusy.collectAsState()
    val flashProgress by viewModel.firmwareProgress.collectAsState()
    val flashStage by viewModel.firmwareStage.collectAsState()
    var showFirmwareManager by remember { mutableStateOf(false) }
    var selectedPackage by remember { mutableStateOf<Uri?>(null) }
    var manualFlashSizeMb by remember { mutableIntStateOf(2) }
    var flashSizeMenuExpanded by remember { mutableStateOf(false) }
    val packagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) selectedPackage = uri }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current

    fun submit() {
        if (input.isNotBlank()) {
            viewModel.sendCommand(input)
            input = ""
            keyboard?.hide()
        }
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier.fillMaxWidth().background(Panel2).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("// HUNTWARE · ESP32 TELEMETRY", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        espReady -> "HUNTWARE LINK READY · PROTOCOL VERIFIED"
                        espConnected -> "ESP32 BOOTING · WAITING FOR FIRMWARE HELLO"
                        espConnecting -> "WAITING FOR USB PERMISSION"
                        else -> "DISCONNECTED · CONNECT ESP32"
                    },
                    color = if (espReady) SuccessColor else TextMuted, fontSize = 9.sp
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("FIRMWARE", color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(Panel, RoundedCornerShape(6.dp))
                        .border(1.dp, Accent, RoundedCornerShape(6.dp))
                        .clickable { showFirmwareManager = true }.padding(horizontal = 10.dp, vertical = 6.dp))
                Text(
                    when { espConnected -> "DISCONNECT"; espConnecting -> "WAITING…"; else -> "CONNECT" },
                    color = if (espConnected) ThreatColor else Accent,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.background(Panel, RoundedCornerShape(6.dp))
                        .border(1.dp, if (espConnected) ThreatColor else Accent, RoundedCornerShape(6.dp))
                        .clickable(enabled = !espConnecting) {
                            if (espConnected) viewModel.disconnectEsp32() else viewModel.connectEsp32()
                        }.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
        if (espConnected && !espReady) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF241C08)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ESP32 BOOTING", color = Color(0xFFFFC857), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text("Waiting for HUNTWARE hello_ack · keep USB connected", color = Color(0xFFE8D8AE), fontSize = 9.sp)
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().background(Color(0xFF050807)).padding(12.dp)
        ) {
            items(lines) { line ->
                when {
                    line.startsWith("SECTION|") -> Text(line.substringAfter("SECTION|"), color = Accent,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 5.dp))
                    line.startsWith("CMD|") -> {
                        val parts = line.split("|", limit = 3)
                        if (parts.size == 3) Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                            Text(parts[1], color = Color(0xFF75DDBF), fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace, modifier = Modifier.width(145.dp))
                            Text(parts[2], color = Color(0xFFA3E4D7), fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        }
                    }
                    else -> Text(line, color = when {
                        line.startsWith(">") -> Accent
                        line.contains("ERROR", true) || line.contains("FATAL", true) -> ThreatColor
                        line.contains("PASS", true) || line.contains("READY", true) || line.contains("OBSERVED", true) -> SuccessColor
                        else -> Color(0xFFA3E4D7)
                    }, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Panel2).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                enabled = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(Accent),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrect = false),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth()) {
                        if (input.isEmpty()) Text("Type /help · status · scan start · devices", color = TextMuted, fontSize = 11.sp)
                        inner()
                    }
                },
                modifier = Modifier.weight(1f).background(Panel, RoundedCornerShape(8.dp))
                    .border(1.dp, Accent.copy(alpha = .55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "SEND", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(Accent, RoundedCornerShape(8.dp))
                    .clickable(enabled = input.isNotBlank()) { submit() }
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            )

    if (showFirmwareManager) {
        AlertDialog(
            onDismissRequest = { if (!flashBusy) showFirmwareManager = false },
            title = { Text("ESP32 FIRMWARE MANAGER", color = Accent, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Target: ESP32-WROOM-32 · CH340 · flash: " +
                            (espFlashSizeBytes?.let { "${it / (1024 * 1024)} MB · device reported" }
                                ?: "$manualFlashSizeMb MB · manual selection"),
                        color = TextPrimary, fontSize = 12.sp
                    )
                    if (espFlashSizeBytes == null) {
                        Box {
                            OutlinedButton(onClick = { flashSizeMenuExpanded = true }, enabled = !flashBusy) {
                                Text("FLASH SIZE · $manualFlashSizeMb MB")
                            }
                            DropdownMenu(
                                expanded = flashSizeMenuExpanded,
                                onDismissRequest = { flashSizeMenuExpanded = false }
                            ) {
                                listOf(2, 4, 8, 16).forEach { sizeMb ->
                                    DropdownMenuItem(
                                        text = { Text("$sizeMb MB") },
                                        onClick = {
                                            manualFlashSizeMb = sizeMb
                                            flashSizeMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        Text(
                            "Older firmware does not report flash capacity. The previous boot log showed 2 MB; verify the module label or boot log before proceeding.",
                            color = ThreatColor, fontSize = 10.sp
                        )
                    } else {
                        Text("Flash capacity was reported by the connected ESP32 firmware.", color = TextMuted, fontSize = 10.sp)
                    }
                    Text(
                        "Standard flashing erases only sectors occupied by the selected images. Full-chip erase is disabled to protect existing data.",
                        color = TextMuted, fontSize = 10.sp
                    )
                    Text("Select the HUNTWARE firmware ZIP downloaded from NHSpectrum GitHub Actions.", color = TextMuted, fontSize = 11.sp)
                    OutlinedButton(
                        onClick = { packagePicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                        enabled = !flashBusy, modifier = Modifier.fillMaxWidth()
                    ) { Text(if (selectedPackage == null) "SELECT FIRMWARE PACKAGE (.ZIP)" else "PACKAGE SELECTED · CHANGE") }
                    Text(selectedPackage?.lastPathSegment?.substringAfterLast('/') ?: "No package selected",
                        color = if (selectedPackage != null) SuccessColor else TextMuted, fontSize = 10.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (flashBusy) {
                        LinearProgressIndicator(progress = { flashProgress / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("$flashProgress% · $flashStage", color = Accent, fontSize = 10.sp)
                    } else Text(flashStage, color = TextMuted, fontSize = 10.sp)
                    Text("Keep USB connected during flashing. If automatic bootloader reset fails, hold BOOT and tap EN when prompted.",
                        color = TextMuted, fontSize = 10.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedPackage?.let {
                            val capacity = espFlashSizeBytes ?: (manualFlashSizeMb * 1024 * 1024)
                            viewModel.flashEsp32Package(it, capacity)
                        }
                    },
                    enabled = selectedPackage != null && espConnected && !flashBusy
                ) { Text("FLASH FIRMWARE") }
            },
            dismissButton = {
                TextButton(onClick = { showFirmwareManager = false }, enabled = !flashBusy) { Text("CLOSE") }
            },
            containerColor = Panel2
        )
    }
        }
    }
}
