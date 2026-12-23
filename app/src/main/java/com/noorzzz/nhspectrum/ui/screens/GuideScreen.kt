package com.noorzzz.nhspectrum.ui.screens

import androidx.compose.foundation.horizontalScroll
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
    fun ask(raw: String) {
        val question = raw.trim()
        if (question.isEmpty()) return
        val q = question.lowercase()
        val reply = when {
            "usb" in q || "esp" in q || "firmware" in q ->
                if (ready) "The connected firmware reports protocol v1. Read the chip profile and flash capacity in Hardware before considering updates."
                else "No firmware handshake. Check OTG support, a data cable and power. Open Hardware to review driver and permission status."
            "gps" in q || "map" in q -> "Map follows the phone. Recording requires precise location and a fresh fix within ±25 m. Offline mode can only show cached tiles."
            "radar" in q || "distance" in q -> "Each revolution represents two minutes of age. The centre is 0 dBm. Strength alone cannot measure distance or direction."
            "channel" in q || "spectrum" in q -> "Channels shows peak Wi-Fi RSSI at each reported primary frequency. Rows correspond to scan updates. Missing bins have no sample."
            "security" in q -> "Scan → Security groups advertised capabilities. Confirm your own router settings in its administration interface."
            listOf("scan","status","wi-fi","wifi","ble","cell","bluetooth").any { it in q } ->
                "Phone scans are ${if (running) "enabled" else "paused"}.\nWi-Fi · ${if (settings.wifi) wifi else "Off"}\nBLE · ${if (settings.bluetooth) ble else "Off"}\nCell · ${if (settings.cellular) cell else "Off"}"
            else -> "I can explain scan status, GPS, USB, radar, channels and security. Choose a topic below."
        }
        if (messages.size == 20) messages.removeAt(0)
        messages.add(question to reply)
        input = ""
    }
    LaunchedEffect(messages.lastOrNull()) { if (messages.isNotEmpty()) scroll.scrollToItem(messages.lastIndex) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Offline guide · local rules and current status · no cloud AI", color = TextDim, fontSize = 13.sp)
        LazyColumn(Modifier.weight(1f), state = scroll, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(messages.size) { index ->
                val (question, answer) = messages[index]
                FieldPanel(question) { Text(answer, color = TextDim) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Scan status","GPS","USB","Radar","Channels","Security").forEach {
                AssistChip(onClick = { ask(it) }, label = { Text(it) })
            }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it.take(180) }, singleLine = true, modifier = Modifier.weight(1f),
                placeholder = { Text("Ask about a reading") })
            TextButton(onClick = { ask(input) }, enabled = input.isNotBlank()) { Text("Ask") }
        }
    }
}
