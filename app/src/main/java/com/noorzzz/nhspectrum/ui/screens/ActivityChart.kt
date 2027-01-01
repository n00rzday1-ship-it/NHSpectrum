package com.noorzzz.nhspectrum.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noorzzz.nhspectrum.data.models.RadioHealth
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import kotlinx.coroutines.delay

@Composable
internal fun RadarWarnings(vm: ScannerViewModel) {
    val radio by vm.radioHealth.collectAsStateWithLifecycle()
    val ready by vm.espReady.collectAsStateWithLifecycle()
    var burst by remember(ready) { mutableIntStateOf(0) }
    LaunchedEffect(ready) {
        while (ready) {
            burst = vm.managementWindow().deauthByAge.take(3).sum()
            delay(750L)
        }
    }
    val alerts = radio.warnings() + if (burst >= 5) listOf("Deauth burst · $burst frames in 3 s") else emptyList()
    if (alerts.isNotEmpty()) WarningStrip(alerts)
}

@Composable
private fun WarningStrip(lines: List<String>) {
    Surface(Modifier.fillMaxWidth(), color = Color(0xFF380F1E), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            lines.forEach {
                Text(it, color = Color(0xFFFF6A84), fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Text("Check your equipment. This pattern alone cannot confirm an attack.",
                color = Color(0xFFFFCFD7), fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

private val intensity = listOf(0xFF06172D,0xFF124DAD,0xFF078BEB,0xFF00D9E8,0xFF66EFA1,
    0xFFFFE652,0xFFFF912F,0xFFFF492E,0xFFE80032).map { Color(it) }

@Composable
internal fun ActivityChart(data: RadioHealth) {
    val latest by rememberUpdatedState(data)
    var selected by remember { mutableStateOf<Long?>(null) }
    val alerts = data.warnings()
    if (alerts.isNotEmpty()) WarningStrip(alerts)
    Text("Last 2 min · newest at top · tap a row", fontSize = 12.sp, color = TextDim)
    Row(Modifier.fillMaxWidth()) {
        listOf(true,false).forEach { wifi ->
            val sample = data.samples.lastOrNull { it.wifi == wifi }
            val age = sample?.let { " · ${it.count} · ${data.second-it.second}s ago" }.orEmpty()
            Text((if (wifi) "Wi-Fi" else "BLE") + age, modifier = Modifier.weight(1f),
                color = if (wifi) WifiColor else BleColor, fontSize = 12.sp)
        }
    }
    val window = data.second / 4
    val chosen = selected?.takeIf { window - it in 0L..29L }
    Canvas(Modifier.fillMaxWidth().height(188.dp).background(intensity.first())
        .semantics { contentDescription = "Advertisement counts by received strength and time" }
        .pointerInput(Unit) {
            detectTapGestures { pos ->
                val bin = latest.second / 4 - (30 * pos.y / size.height).toInt().coerceIn(0,29)
                selected = if (selected == bin) null else bin
            }
        }) {
        val dx = size.width / 40
        val dy = size.height / 30
        for (i in 0 until 30 step 5) drawLine(Color(0xFF143958),Offset(0f,i*dy),Offset(size.width,i*dy))
        for (i in 0..40 step 5) drawLine(Color(0xFF143958),Offset(i*dx,0f),Offset(i*dx,size.height))
        // A bin shows the largest observed per-window count at each level. Never
        // interpolate across missing samples or invent continuous frequency data.
        val peak = IntArray(30*40)
        data.samples.forEach { sample ->
            val row = (window-sample.second/4).toInt()
            if (row in 0..29) {
                val start = if (sample.wifi) 0 else 20
                sample.levels.forEachIndexed { bin, count ->
                    val i = row*40 + start + bin
                    peak[i] = maxOf(peak[i],count)
                }
                if (sample.warning != null) drawRect(ThreatColor,Offset(start*dx,row*dy),Size(2.dp.toPx(),dy))
            }
        }
        peak.forEachIndexed { i,count ->
            if (count > 0) drawRect(intensity[(32-Integer.numberOfLeadingZeros(count)).coerceAtMost(8)],
                Offset((i%40)*dx,(i/40)*dy),Size(dx+.4f,dy+.2f))
        }
        drawLine(TextDim,Offset(size.width/2,0f),Offset(size.width/2,size.height))
        chosen?.let {
            val y = (window-it)*dy
            drawRect(Color.White,Offset(0f,y),Size(size.width,dy),style=androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(2) {
            Text("≤−115    −70    ≥−25 dBm", color = TextDim, fontSize = 10.sp)
        }
    }
    Row(Modifier.fillMaxWidth().height(5.dp)) {
        intensity.drop(1).forEach { Spacer(Modifier.weight(1f).fillMaxHeight().background(it)) }
    }
    Text("1 to 128+ IDs per 5 dB band · dark means no sample", fontSize = 11.sp, color = TextDim)
    val detail = data.samples.filter { if (chosen != null) it.second/4 == chosen else it.warning != null }
    if (chosen != null && detail.isEmpty()) Text("No samples in this row.", color = TextDim)
    detail.takeLast(3).asReversed().forEach {
        val label = if (it.wifi) "Wi-Fi" else "BLE"
        Text("${data.second-it.second}s ago · ${it.warning ?: label} · ${it.count} IDs · peak ${it.peak} dBm",
            fontSize = 12.sp, color = if (it.warning != null) ThreatColor else TextPrimary)
    }
    Text("Wi-Fi uses completed scans. BLE groups unpaired advertisements over 8 s. Crowds, movement and obstruction can resemble spam or interference. A phone scan cannot confirm jamming.",
        color = TextDim, fontSize = 12.sp, lineHeight = 17.sp)
}
