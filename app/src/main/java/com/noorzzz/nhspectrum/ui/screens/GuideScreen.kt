package com.noorzzz.nhspectrum.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.noorzzz.nhspectrum.app.LocalGuide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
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
    var input by remember { mutableStateOf("") }
    val messages = remember { mutableStateListOf<Pair<String,String>>() }
    val scroll = rememberLazyListState()
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf(LocalGuide.present(context)) }
    var useAi by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }
    var manage by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                LocalGuide.install(context, uri)
                installed = true
                useAi = false
                info = "Model saved. Open AI model → Use for this session, then ask a question."
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { info = "Import failed. Check format, size and available storage." }
            finally { busy = false }
        }
    }
    fun ask(raw: String) {
        if (busy) return
        val question = raw.trim()
        if (question.isEmpty()) return
        val q = question.lowercase()
        val reply = when {
            "waterfall" in q || "deauth" in q -> "Red marks count deauth frames received in the last minute. Orange marks show disassociations. A frame alone cannot confirm an attack."
            "usb" in q || "esp" in q || "firmware" in q ->
                if (ready) "HUNTWARE is connected. No reinstall is required for this link. Firmware opens the desktop web flasher."
                else "No firmware handshake. Check OTG support, a data cable and power. Open Hardware to review driver and permission status."
            "gps" in q || "map" in q -> "Long-press the map to pin a destination. The dashed line points directly to it. Allow scan access to include aggregate readings. Recording requires precise location and a fresh fix within ±25 m. Offline coverage depends on cached tiles."
            "radar" in q || "distance" in q -> "Stronger signals appear near the center. The red arrow points to your chosen map pin. Strength alone cannot measure distance or direction."
            "channel" in q || "spectrum" in q -> "Wi-Fi spectrum shows channel widths and peak RSSI. Rows correspond to scan updates. Missing bins have no sample."
            "security" in q -> "Scan → Security groups advertised capabilities. Confirm your own router settings in its administration interface."
            listOf("scan","status","wi-fi","wifi","ble","cell","bluetooth").any { it in q } ->
                "Phone scans are ${if (running) "enabled" else "paused"}.\nWi-Fi · ${if (settings.wifi) wifi else "Off"}\nBLE · ${if (settings.bluetooth) ble else "Off"}\nCell · ${if (settings.cellular) cell else "Off"}"
            else -> "I can explain scan status, GPS, USB, radar, channels and security. Choose a topic below."
        }
        if (messages.size == 20) messages.removeAt(0)
        messages.add(question to reply)
        input = ""
        if (useAi && installed) scope.launch {
            busy = true
            try {
                val explanation = LocalGuide.explain(context, question, reply)
                messages[messages.lastIndex] = question to "$reply\n\nOn-device AI · verify before use\n$explanation"
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: LinkageError) { info = "AI runtime unavailable on this device. Showing local guide." }
            catch (_: Exception) { info = "Model unavailable or incompatible. Showing local guide." }
            finally { busy = false }
        }
    }
    LaunchedEffect(messages.lastOrNull()) { if (messages.isNotEmpty()) scroll.scrollToItem(messages.lastIndex) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(when {
                busy -> "Working on device…"
                useAi -> "Guide + on-device AI"
                else -> "Offline guide · built-in answers"
            }, color = TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { manage = true }, enabled = !busy) { Text("AI model") }
        }
        if (info.isNotEmpty()) Text(info, color = TextDim, fontSize = 12.sp)
        if (manage) AlertDialog(onDismissRequest = { manage = false }, title = { Text("On-device AI") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Try a topic below for an instant offline answer.")
                Text("For extra explanations, choose a trusted .litertlm text model up to 3 GiB. Smaller models use less memory.")
                Text("After import, open AI model again, enable Use for this session and tap Done. Try “What does the waterfall show?”")
                Text("The model uses your question and the guide answer on this phone. No cloud service.")
                if (installed) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("Use for this session", Modifier.weight(1f))
                        Switch(checked = useAi, onCheckedChange = { useAi = it; info = "" })
                    }
                    TextButton(onClick = {
                        manage = false
                        scope.launch {
                            busy = true
                            try {
                                if (LocalGuide.remove(context)) {
                                    installed = false
                                    useAi = false
                                    info = "Model removed"
                                } else info = "Could not remove model"
                            } finally { busy = false }
                        }
                    }) { Text("Delete local model") }
                }
            } },
            confirmButton = { TextButton(onClick = {
                manage = false
                picker.launch(arrayOf("*/*"))
            }) { Text("Choose model") } },
            dismissButton = { TextButton(onClick = { manage = false }) { Text("Done") } })

        LazyColumn(Modifier.weight(1f), state = scroll, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(messages.size) { index ->
                val (question, answer) = messages[index]
                FieldPanel(question) { Text(answer, color = TextDim) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Scan status","GPS","USB","Waterfall","Radar","Spectrum","Security").forEach {
                AssistChip(onClick = { ask(it) }, label = { Text(it) })
            }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it.take(180) }, singleLine = true, modifier = Modifier.weight(1f),
                placeholder = { Text("Ask about a reading") })
            TextButton(onClick = { ask(input) }, enabled = input.isNotBlank() && !busy) { Text("Ask") }
        }
    }
}
