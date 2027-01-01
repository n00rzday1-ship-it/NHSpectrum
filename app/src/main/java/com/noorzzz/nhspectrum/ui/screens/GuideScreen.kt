package com.noorzzz.nhspectrum.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.noorzzz.nhspectrum.app.LocalGuide
import com.noorzzz.nhspectrum.app.GuideFile
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel

@Composable
fun GuideScreen(vm: ScannerViewModel) {
    val wifi by vm.wifiStatus.collectAsState()
    val ble by vm.bleStatus.collectAsState()
    val cell by vm.cellStatus.collectAsState()
    val ready by vm.espReady.collectAsState()
    val running by vm.running.collectAsState()
    val settings by vm.settings.collectAsState()
    val session = vm.fieldGuide
    val ui by session.ui.collectAsState()
    val messages = ui.messages
    val scroll = rememberLazyListState()
    val context = LocalContext.current.applicationContext
    val browser = LocalUriHandler.current
    val route by vm.wardriveState.collectAsState()
    var manage by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) session.install(uri)
    }
    fun ask(text: String) {
        val scans = "Phone scans are ${if (running) "enabled" else "paused"}.\nWi-Fi · ${if (settings.wifi) wifi else "Off"}\nBLE · ${if (settings.bluetooth) ble else "Off"}\nCell · ${if (settings.cellular) cell else "Off"}"
        session.ask(text, scans, ready)
    }
    LaunchedEffect(messages.lastOrNull()) { if (messages.isNotEmpty()) scroll.scrollToItem(messages.lastIndex) }
    Column(Modifier.fillMaxSize().imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(when {
                ui.busy -> "Working on device…"
                ui.enabled -> "Guide + on-device AI"
                ui.installed -> "Model saved · AI off"
                else -> "Offline guide · built-in answers"
            }, color = TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            if (messages.isNotEmpty()) TextButton(onClick = session::clear, enabled = !ui.busy) { Text("Clear") }
            TextButton(onClick = { manage = true }, enabled = !ui.busy) { Text("AI model") }
        }
        if (ui.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (ui.info.isNotEmpty()) Text(ui.info, color = TextPrimary, fontSize = 12.sp)
        if (manage) AlertDialog(onDismissRequest = { manage = false }, title = { Text("On-device AI") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ui.installed) {
                    Text("Saved on phone · ${LocalGuide.modelMb(context)} MB")
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("Use on-device AI", Modifier.weight(1f))
                        Switch(checked = ui.enabled, onCheckedChange = session::enable)
                    }
                }
                Text("Choose a trusted .litertlm text model up to 3 GiB. A test reply enables it across tabs and restarts.")
                Text("Built-in replies work offline. For other questions the text goes to the model on this phone. No automatic scanning or cloud service.")
                TextButton(enabled = !route.isRecording, onClick = {
                    try { browser.openUri(GuideFile.LINK) }
                    catch (_: RuntimeException) {
                        android.widget.Toast.makeText(context,"Open the model link in the README",android.widget.Toast.LENGTH_LONG).show()
                    }
                }) { Text("Download Qwen3 · 347 MB ↗") }
                if (route.isRecording) Text("Stop recording before opening the browser or file picker.")
                else Text("After downloading, return here and tap Choose model.")
                if (ui.installed) TextButton(onClick = {
                    manage = false
                    session.remove()
                }) { Text("Delete local model") }
            } },
            confirmButton = { TextButton(enabled = !route.isRecording, onClick = {
                manage = false
                picker.launch(arrayOf("*/*"))
            }) { Text("Choose model") } },
            dismissButton = { TextButton(onClick = { manage = false }) { Text("Done") } })
        LazyColumn(Modifier.weight(1f), state = scroll, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (messages.isEmpty()) item {
                FieldPanel(if (ui.enabled) "Ask on this phone" else "Field guide") {
                    Text(if (ui.enabled) "Ask about a reading or try a general question. Check important answers."
                         else "Tap a topic or ask a question. Enable a local model for general questions.", color = TextDim)
                    Text("Try “Who invented Bluetooth?” or “How can I improve my Wi-Fi?”", color = Accent, fontSize = 14.sp)
                }
            }
            items(messages.size) { index ->
                val entry = messages[index]
                FieldPanel(entry.question) {
                    entry.guide?.let {
                        Text("Offline guide", color = Accent, fontSize = 12.sp)
                        Text(it, color = TextPrimary)
                    }
                    entry.ai?.let {
                        Text("On-device AI · verify before use", color = Accent, fontSize = 12.sp)
                        Text(it, color = TextPrimary)
                    }
                    if (entry.guide == null && entry.ai == null) Text(
                        if (ui.busy && index == messages.lastIndex) "Waiting for the model…"
                        else if (ui.enabled) "No generated answer. Check AI model or try a shorter question."
                        else "For this question enable a local model. Tap a topic for built-in help.", color = TextDim)
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Scan status","Wi-Fi stability","Bluetooth","GPS","USB","Waterfall","Radar","Spectrum","Security","Phishing","MFA","RSSI","What is AI?","What is an APK?").forEach {
                AssistChip(enabled = !ui.busy, onClick = { ask(it) }, label = { Text(it) })
            }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(ui.draft, session::draft, singleLine = true, modifier = Modifier.weight(1f),
                placeholder = { Text("Ask a question") })
            TextButton(onClick = { ask(ui.draft) }, enabled = ui.draft.isNotBlank() && !ui.busy) { Text("Ask") }
        }
    }
}
