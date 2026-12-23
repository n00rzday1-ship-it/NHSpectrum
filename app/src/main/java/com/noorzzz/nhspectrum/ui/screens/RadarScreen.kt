package com.noorzzz.nhspectrum.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun FieldPanel(title: String, body: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = Panel, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 16.sp)
            body()
        }
    }
}

@Composable
internal fun Choices(options: List<String>, selected: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, label ->
            FilterChip(selected == index, { onChange(index) }, { Text(label) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent.copy(alpha = .18f),
                    selectedLabelColor = Accent, labelColor = TextDim))
        }
    }
}

private data class Reading(val dbm: Int, val time: Long)
private data class Group(val name: String, val color: Color, val data: List<Reading>, val status: String)

@Composable
fun RadarScreen(viewModel: ScannerViewModel) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val running by viewModel.running.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val wifi by viewModel.wifiStatus.collectAsStateWithLifecycle()
    val cell by viewModel.cellStatus.collectAsStateWithLifecycle()
    val ble by viewModel.bleStatus.collectAsStateWithLifecycle()
    val ready by viewModel.espReady.collectAsStateWithLifecycle()
    val connected by viewModel.espConnected.collectAsStateWithLifecycle()
    val groups = remember(snapshot, wifi, ble, cell, settings) {
        listOf(
            Group("Wi-Fi", WifiColor, snapshot.wifi.map { Reading(it.rssi,it.lastSeen) }, if (settings.wifi) wifi else "Off"),
            Group("BLE", BleColor, snapshot.ble.map { Reading(it.rssi,it.lastSeen) }, if (settings.bluetooth) ble else "Off"),
            Group("Cell", CellColor, snapshot.cell.map { Reading(it.rsrp,it.lastSeen) }, if (settings.cellular) cell else "Off"),
            Group("Remote ID", DroneColor, snapshot.drones.map { Reading(it.rssi,it.lastSeen) }, "Subset of BLE · frame hints only")
        )
    }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running, settings.quietDisplay) {
        while (running) {
            now = System.currentTimeMillis()
            delay(if (settings.quietDisplay) 5_000L else 1_000L)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!running) {
            Text("Scanning is paused. Start a foreground scan only where authorized. Select sources in More → Settings.",
                color = TextDim, fontSize = 14.sp)
        }
        FieldPanel("Signal strength by age") {
            Choices(listOf("All") + groups.map { it.name }, filter) { filter = it }
            val visible = groups.filterIndexed { i, _ -> filter == 0 || filter == i+1 }
            val empty = visible.all { it.data.isEmpty() }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(236.dp).semantics {
                    contentDescription = "Strength by age. Counts and strongest values below."
                }) {
                    val r = size.minDimension * .46f
                    for (i in 1..4) drawCircle(Border, r*i/4, style = Stroke(1.dp.toPx()))
                    for (i in 0..11) {
                        val a = i * Math.PI / 6
                        val tick = Offset(cos(a).toFloat(), sin(a).toFloat())
                        drawLine(if (i == 9) Accent else TextMuted, center + tick * r, center + tick * (r+5.dp.toPx()), 1.dp.toPx())
                    }
                    groups.forEachIndexed { i, group ->
                        if (filter != 0 && filter != i+1) return@forEachIndexed
                        group.data.forEach { reading ->
                            val age = now - reading.time
                            if (age !in 0L..120_000L) return@forEach
                            val angle = Math.PI * (age / 60_000.0 - .5)
                            val radius = r * ((-reading.dbm) / 160f).coerceIn(0f, 1f)
                            val p = center + Offset(cos(angle).toFloat(),sin(angle).toFloat()) * radius
                            val d = 4.dp.toPx()
                            when (i) {
                                0 -> drawCircle(group.color, d, p)
                                1 -> drawRect(group.color, p - Offset(d,d), Size(d*2,d*2))
                                2 -> drawCircle(group.color, d*1.4f, p, style = Stroke(2.dp.toPx()))
                                else -> {
                                    drawLine(group.color,p-Offset(d,0f),p+Offset(d,0f),2.dp.toPx())
                                    drawLine(group.color,p-Offset(0f,d),p+Offset(0f,d),2.dp.toPx())
                                }
                            }
                        }
                    }
                }
                if (empty) Text(if (running) "Waiting for readings" else "Paused", color = TextDim)
            }
            Text("Top = now · clockwise = 120 seconds. Rings mark −40, −80, −120 and −160 dBm. Stronger readings sit closer to the centre.",
                fontSize = 12.sp, lineHeight = 18.sp, color = TextDim)
            Text("No bearing or distance measured", fontSize = 12.sp, color = Accent)
        }
        FieldPanel("Android sources") {
            groups.forEachIndexed { i, group ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${listOf("●","■","○","+")[i]}  ${group.name}  ·  ${group.data.size}",
                            color = group.color, fontWeight = FontWeight.Medium)
                        Text(group.status, color = TextDim, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    group.data.maxOfOrNull { it.dbm }?.let {
                        Text("$it dBm", color = TextPrimary, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
            Text("Strongest recent reading per source · cell uses RSRP, others use RSSI",
                fontSize = 12.sp, color = TextDim)
        }
        FieldPanel("USB companion") {
            Text(when { ready -> "Protocol v1 reported"; connected -> "Serial open · awaiting identification"
                else -> "No active link" }, color = if (ready) SuccessColor else TextDim)
        }
    }
}
