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
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.noorzzz.nhspectrum.data.models.RadioHealth
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import kotlinx.coroutines.delay

@Composable
internal fun combinedActivity(vm: ScannerViewModel): RadioHealth {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var state by remember(vm) { mutableStateOf(RadioHealth()) }
    LaunchedEffect(vm,lifecycle) {
        if (lifecycle != Lifecycle.State.RESUMED) {
            state = RadioHealth()
            return@LaunchedEffect
        }
        while (true) {
            state = vm.radioHealth()
            delay(500L)
        }
    }
    return state
}

@Composable
internal fun RadarWarnings(vm: ScannerViewModel) {
    val radio = combinedActivity(vm)
    val ready by vm.espReady.collectAsStateWithLifecycle()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var burst by remember(ready,lifecycle) { mutableIntStateOf(0) }
    LaunchedEffect(ready,lifecycle) {
        while (ready && lifecycle == Lifecycle.State.RESUMED) {
            val frame = vm.managementWindow()
            burst = if (frame.monitoring == true) frame.deauthByAge.take(3).sum() else 0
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
            Text("This pattern alone cannot confirm an attack. Check your network before connecting.",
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
    val paired = data.phase != null || data.samples.any { it.board }
    val lanes = if (paired) 4 else 2
    val columns = lanes*20
    val window = data.second / 4
    val chosen = selected?.takeIf { window - it in 0L..29L }
    Text("2 min · newest at top · tap to inspect", fontSize = 12.sp, color = TextDim)
    data.phase?.let { Text("ESP32 listening · $it", fontSize = 12.sp, color = SuccessColor) }
    Row(Modifier.fillMaxWidth()) {
        listOf(true,false).forEach { wifi ->
            Text(if (wifi) "Wi-Fi" else "BLE", modifier = Modifier.weight(1f),
                color = if (wifi) WifiColor else BleColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
    val recent = List(lanes) { i ->
        val board = paired && i%2==1
        data.samples.filter { it.wifi==(i<lanes/2) && it.board==board }
            .maxByOrNull { it.second }
    }
    Row(Modifier.fillMaxWidth()) {
        repeat(lanes) { i ->
            val board = paired && i%2==1
            val last = recent[i]
            Column(Modifier.weight(1f)) {
                Text(if (board) "ESP32" else "Phone",fontSize=11.sp,color=TextPrimary)
                Text(last?.let { "${it.count} · ${data.second-it.second}s" } ?: "—",
                    fontSize=11.sp,color=TextDim)
            }
        }
    }
    // Trace only the latest histogram in each lane. Age above the trace and
    // empty rows below separate a quiet interval from continuous reception.
    Canvas(Modifier.fillMaxWidth().height(42.dp).background(Color(0xFF040D1E))
        .semantics { contentDescription = "Latest ID counts by signal strength" }) {
        val dx = size.width / columns
        val bottom = size.height - 1.dp.toPx()
        val chartHeight = bottom-3.dp.toPx()
        for (i in 1 until 4) {
            val y=size.height*i/4
            drawLine(Color(0xFF16304A),Offset(0f,y),Offset(size.width,y))
        }
        recent.forEachIndexed { lane, sample ->
            val x = lane*20*dx
            if (lane!=0) drawLine(TextDim,Offset(x,0f),Offset(x,size.height))
            if (sample == null || sample.levels.size!=20) return@forEachIndexed
            val color = if (sample.wifi) WifiColor else BleColor
            val path = Path().apply {
                moveTo(x,bottom)
                sample.levels.forEachIndexed { i, n ->
                    val level = (32-Integer.numberOfLeadingZeros(n)).coerceAtMost(8)
                    lineTo(x+(i+.5f)*dx,bottom-chartHeight*level/8)
                }
                lineTo(x+20*dx,bottom)
            }
            drawPath(path,Brush.verticalGradient(listOf(color.copy(alpha=.45f),color.copy(alpha=.05f))))
            drawPath(path,color,style=Stroke(1.3.dp.toPx()))
        }
    }
    val cells = IntArray(30*columns)
    val marks = BooleanArray(30*lanes)
    // A cell is the maximum completed window count for one receiver, never
    // the sum across receivers. Red marks are independent of heat intensity.
    data.samples.forEach { sample ->
        val row = (window-sample.second/4).toInt()
        if (row in 0..29) {
            val lane = (if (sample.wifi) 0 else lanes/2) + if (sample.board) 1 else 0
            sample.levels.forEachIndexed { bin, count ->
                val i = row*columns + lane*20 + bin
                cells[i] = maxOf(cells[i],count)
            }
            if (sample.warning != null || sample.mixed) marks[row*lanes+lane] = true
        }
    }
    Canvas(Modifier.fillMaxWidth().height(204.dp).background(intensity.first())
        .semantics { contentDescription = "Advertisement counts by received strength and time" }
        .pointerInput(Unit) {
            detectTapGestures { pos ->
                val bin = latest.second / 4 - (30 * pos.y / size.height).toInt().coerceIn(0,29)
                selected = if (selected == bin) null else bin
            }
        }) {
        val dx = size.width / columns
        val dy = size.height / 30
        for (i in 0 until 30 step 5) drawLine(Color(0xFF17416C),Offset(0f,i*dy),Offset(size.width,i*dy))
        for (i in 0..columns step 5) drawLine(Color(0xFF113257),Offset(i*dx,0f),Offset(i*dx,size.height))
        cells.forEachIndexed { i,count ->
            if (count > 0) {
                val x=(i%columns)*dx
                val y=(i/columns)*dy
                val level=(32-Integer.numberOfLeadingZeros(count)).coerceAtMost(8)
                val fill=Brush.horizontalGradient(listOf(intensity[level-1],intensity[level],intensity[level-1]),x,x+dx)
                drawRect(fill,Offset(x,y),Size(dx+.35f,dy+.1f))
                drawRect(intensity[level],Offset(x+dx*.25f,y),Size(dx*.5f,dy))
            }
        }
        for (i in 1 until lanes) {
            val x=i*20*dx
            drawLine(if (i==lanes/2) TextPrimary else TextDim,Offset(x,0f),Offset(x,size.height),1.dp.toPx())
        }
        marks.forEachIndexed { i, marked ->
            if (marked) {
                val x=(i%lanes)*20*dx
                val y=(i/lanes)*dy
                drawRect(Color(0xFFFF3758),Offset(x,y),Size(4.dp.toPx(),dy))
                drawLine(Color(0xFFFF3758),Offset(x,y),Offset(x+20*dx,y),1.dp.toPx())
            }
        }
        chosen?.let {
            val y = (window-it)*dy
            drawRect(Color.White,Offset(0f,y),Size(size.width,dy),style=Stroke(1.dp.toPx()))
        }
    }
    Row(Modifier.fillMaxWidth()) {
        repeat(lanes) {
            Text("−120 → −20", Modifier.weight(1f), color = TextDim, fontSize = 10.sp)
        }
    }
    Spacer(Modifier.fillMaxWidth().height(5.dp).background(Brush.horizontalGradient(intensity.drop(1))))
    Text("Latest count above · 1 to 128+ IDs per 5 dB band · gaps are empty", fontSize = 11.sp, color = TextDim)
    Text("Red edge · warning in this 4 s row",fontSize = 11.sp,color = Color(0xFFFF8096))
    val detail = data.samples.filter { if (chosen != null) it.second/4 == chosen else it.warning != null || it.mixed }
    if (chosen != null && detail.isEmpty()) Text("No samples in this row.", color = TextDim)
    detail.takeLast(if (chosen!=null) 8 else 3).asReversed().forEach {
        val label = if (it.wifi) "Wi-Fi" else "BLE"
        val source = if (it.board) "ESP32" else "Phone"
        val note = if (it.mixed) " · possible evil twin" else ""
        val ch = if (it.channel>0) " · CH ${it.channel}" else ""
        Text("${data.second-it.second}s ago · $source · ${it.warning ?: label}$ch$note · ${it.count} IDs · peak ${it.peak} dBm",
            fontSize = 12.sp, color = if (it.warning != null || it.mixed) ThreatColor else TextPrimary)
    }
    Text("Signal strength in dBm, grouped by receiver. Phone BLE uses 8 s windows. ESP32 alternates 6 s of Wi-Fi and 3 s of BLE when available. Crowds, movement and guest networks can trigger warnings. Jamming cannot be confirmed from these readings.",
        color = TextDim, fontSize = 12.sp, lineHeight = 17.sp)
}
