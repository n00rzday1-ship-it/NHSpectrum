package com.noorzzz.nhspectrum.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.noorzzz.nhspectrum.hardware.EventWaterfall
import com.noorzzz.nhspectrum.hardware.EventWindow
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ln

@Composable
internal fun WaterfallPanel(vm: ScannerViewModel) {
    val profile by vm.espProfile.collectAsStateWithLifecycle()
    val ready by vm.espReady.collectAsStateWithLifecycle()
    val phase by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val health = profile?.firmware?.startsWith("huntware-wroom32-health-") == true
    val available = ready && profile != null && !health
    var frame by remember(profile) { mutableStateOf<EventWindow?>(null) }
    LaunchedEffect(available, phase, profile) {
        if (!available || phase != Lifecycle.State.RESUMED) {
            frame = null
            return@LaunchedEffect
        }
        while (true) {
            frame = vm.managementWindow()
            delay(500L)
        }
    }
    val radio = combinedActivity(vm)
    FieldPanel("Deauth waterfall") {
        val data = frame
        val state = data?.monitoring
        Text(when {
            health -> "Diagnostics firmware · radio disabled"
            !available -> "Connect HUNTWARE to view events."
            state == null -> "Waiting for fresh ESP32 status"
            state && radio.phase?.startsWith("BLE") == true -> "BLE window · Wi-Fi paused"
            state -> "Listening · CH ${data?.channel}  /  2.4 GHz"
            else -> "Monitor stopped"
        }, color = if (state == true) SuccessColor else TextDim, fontSize = 13.sp)
        if (available && data != null) {
            WaterfallChart(data)
            data.dropped?.takeIf { it > 0 }?.let {
                Text("$it events dropped since restart", fontSize = 12.sp, color = WarningColor)
            }
        }
        OutlinedButton(enabled = available, onClick = {
            vm.sendCommand(when (state) { null -> "status"; true -> "scan stop"; false -> "scan start" })
        }, modifier = Modifier.fillMaxWidth()) {
            Text(when (state) {
                true -> "Stop passive monitor"
                false -> "Start passive monitor"
                null -> "Read monitor status"
            })
        }
    }
    FieldPanel("Wi-Fi & BLE activity") {
        if (available && profile?.firmware != "huntware-wroom32-1.1.0") {
            Text("Install HUNTWARE 1.1.0 for combined activity.", color = TextDim, fontSize = 12.sp)
        }
        ActivityChart(radio)
    }
}

private val Deauth = Color(0xFFFF4558)
private val Disassoc = Color(0xFFFFB345)
private val ChartInk = Color(0xFF040D1E)
private val Trace = Color(0xFF51E0FF)
private val Grid = Color(0xFF183756)

// Separate signal strength (top) from received frame counts (waterfall).
// Missing channels stay empty. Each peak covers just one measured channel.
@Composable
private fun ChannelPeaks(data: EventWindow) {
    val label = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    } }
    Canvas(Modifier.fillMaxWidth().height(76.dp).background(ChartInk)
        .semantics { contentDescription = "Peak signal by channel in the last minute" }) {
        val left = 34.dp.toPx()
        val limit = size.width - 32.dp.toPx()
        val dx = (limit - left) / EventWaterfall.CHANNELS
        val margin = 9.dp.toPx()
        val bottom = size.height - margin
        if (dx <= 0) return@Canvas
        label.textSize = 9.dp.toPx()
        label.color = Color(0xFF8BB8D4).toArgb()
        for (i in 0..2) {
            val y = margin + i * (bottom - margin) / 2
            drawLine(Grid, Offset(left,y), Offset(limit,y))
            drawContext.canvas.nativeCanvas.drawText((-20-i*45).toString(),left/2,y+label.textSize/3,label)
        }
        drawContext.canvas.nativeCanvas.drawText("dBm",(limit+size.width)/2,margin+label.textSize/3,label)
        for (channel in 1..EventWaterfall.CHANNELS) {
            val x = left + (channel-1)*dx
            drawLine(Grid.copy(alpha=.55f),Offset(x,margin),Offset(x,bottom))
            val dbm = data.channelPeaks[channel] ?: continue
            val y = bottom - ((dbm+110)/90f).coerceIn(.04f,1f)*(bottom-margin)
            val crest = Path().apply {
                moveTo(x,bottom)
                cubicTo(x+dx*.2f,bottom, x+dx*.23f,y, x+dx*.5f,y)
                cubicTo(x+dx*.77f,y, x+dx*.8f,bottom, x+dx,bottom)
            }
            drawPath(crest, Brush.verticalGradient(listOf(Trace.copy(alpha=.65f),Trace.copy(alpha=.04f)), y, bottom))
            drawPath(crest, Trace, style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx()))
            drawCircle(Color.White, 1.8.dp.toPx(), Offset(x+dx*.5f,y))
        }
    }
}

@Composable
internal fun WaterfallChart(data: EventWindow) {
    var selected by remember { mutableStateOf<Pair<Long,Int>?>(null) }
    val current by rememberUpdatedState(data)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(Triple("Deauth",data.deauth.toString(),Deauth),
            Triple("Disassoc",data.disassoc.toString(),Disassoc),
            Triple("Peak dBm",data.peak?.toString() ?: "—",WifiColor)).forEach { (name,value,color) ->
            Column {
                Text(name, color = color, fontSize = 12.sp)
                Text(value, color = TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 21.sp,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
    val recent = data.deauthByAge.take(3).sum()
    val hot = recent > 0
    Row(Modifier.fillMaxWidth().background(if (hot) Color(0xFF541123) else ChartInk, MaterialTheme.shapes.small)
        .padding(horizontal = 10.dp, vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(if (hot) "$recent deauth · 3 s" else "Last 60 s", fontSize = 12.sp,
            color = if (hot) Color.White else TextDim, fontWeight = FontWeight.SemiBold)
        Text("Peak ${data.peakRate}/s", fontSize = 12.sp, color = if (data.deauth > 0) Deauth else TextDim)
    }
    var byChannel by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!byChannel, { byChannel = false }, { Text("Burst view") })
        FilterChip(byChannel, { byChannel = true }, { Text("Channels") })
    }
    if (!byChannel) {
        BurstChart(data)
        return
    }
    Text("Channel peaks  ·  1 s per row  ·  newest first", fontSize = 11.sp, color = TextDim)
    Column {
        ChannelPeaks(data)
        val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            textAlign = Paint.Align.CENTER
        } }
        Canvas(Modifier.fillMaxWidth().height(246.dp).background(ChartInk)
            .semantics { contentDescription = "Last minute, ${data.deauth} deauth and ${data.disassoc} disassociation frames" }
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    val top = 24.dp.toPx()
                    val left = 34.dp.toPx()
                    val dx = (size.width - left - 32.dp.toPx()) / EventWaterfall.CHANNELS
                    val dy = (size.height - top) / EventWaterfall.SECONDS
                    val bin = current.bins.minByOrNull {
                        val x = (p.x-left)/dx - it.channel + .5f
                        val y = (p.y-top)/dy - (current.second - it.second).toFloat() - .5f
                        x*x + y*y*.12f
                    }
                    selected = bin?.takeIf {
                        abs(left + (it.channel-.5f)*dx - p.x) < maxOf(dx,14.dp.toPx()) &&
                            abs(top + (current.second-it.second+.5f)*dy - p.y) <= 14.dp.toPx()
                    }?.let { it.second to it.channel }
                }
            }) {
            val left = 34.dp.toPx()
            val top = 24.dp.toPx()
            val limit = size.width - 32.dp.toPx()
            val dx = (limit-left) / EventWaterfall.CHANNELS
            val dy = (size.height-top) / EventWaterfall.SECONDS
            if (dx <= 0) return@Canvas
            val label = minOf(10.dp.toPx(), dx*.69f)
            drawRect(Brush.verticalGradient(listOf(Color(0xFF092952),Color(0xFF04132B))),
                Offset(left,top),Size(limit-left,size.height-top))
            paint.textSize = label
            for (i in 1..EventWaterfall.CHANNELS) {
                val x = left + (i-1)*dx
                val active = data.monitoring == true && data.channel == i
                if (active) drawRect(Trace.copy(alpha = .12f), Offset(x,top),Size(dx,size.height-top))
                drawLine(Grid.copy(alpha = .65f),Offset(x,top),Offset(x,size.height))
                paint.color = (if (active) Accent else TextDim).toArgb()
                drawContext.canvas.nativeCanvas.drawText(i.toString(), x+dx/2,top*.68f,paint)
            }
            paint.color = TextDim.toArgb()
            drawContext.canvas.nativeCanvas.drawText("D/s", (limit+size.width)/2,top*.68f,paint)
            for (i in 0..5) {
                val y = top + dy*10*i
                drawLine(Grid,Offset(left,y),Offset(limit,y))
                drawContext.canvas.nativeCanvas.drawText(if (i == 0) "now" else "${10*i}s",left*.5f,y+label,paint)
            }
            for ((age, count) in data.deauthByAge.withIndex()) {
                if (count == 0) continue
                val y = top+age*dy
                val rate = count.toFloat()/data.peakRate
                drawRect(Deauth.copy(alpha = .07f + .15f*rate), Offset(left,y),Size(limit-left,dy))
                drawRect(Deauth,Offset(limit+2.dp.toPx(),y),Size((size.width-limit-4.dp.toPx())*rate.coerceAtLeast(.08f),dy))
            }
            fun heat(x: Float, y: Float, w: Float, count: Int, red: Boolean) {
                val amount = (ln(1f+count)/ln(33f)).coerceAtMost(1f)
                val edge = if (red) Color(0xFF8B0926) else Color(0xFF008ABE)
                val mid = if (red) Color(0xFFFF172D) else Disassoc
                val core = if (red) Color(0xFFFFD2A1) else Color(0xFFFFF5AE)
                val band = Brush.horizontalGradient(listOf(edge,mid,lerp(mid,core,amount),mid,edge),x,x+w)
                drawRect(band,Offset(x,y),Size(w,dy), alpha = .73f+.27f*amount)
            }
            for (bin in data.bins) {
                val y = top + (data.second-bin.second)*dy
                val x = left + (bin.channel-1)*dx
                val split = bin.deauth > 0 && bin.disassoc > 0
                val width = if (split) dx/2 else dx
                if (bin.deauth > 0) heat(x,y,width,bin.deauth,true)
                if (bin.disassoc > 0) heat(x+dx-width,y,width,bin.disassoc,false)
                if (bin.second == selected?.first && bin.channel == selected?.second) {
                    drawRect(Color.White,Offset(x,y),Size(dx,dy),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                }
            }
        }
    }
    val chosen = data.bins.find { it.second == selected?.first && it.channel == selected?.second }
        ?: data.bins.maxByOrNull { it.second }
    if (chosen != null) {
        Text("${data.second - chosen.second}s ago · CH ${chosen.channel} · ${chosen.peakDbm} dBm · ${chosen.deauth} deauth / ${chosen.disassoc} disassoc",
            color = TextPrimary, fontSize = 12.sp)
    } else Text(if (data.monitoring == false) "Start to see events." else "No events in the last minute.",
        color = TextDim, fontSize = 12.sp)
    Text("Red · deauth    Amber · disassoc    D/s · deauth per second", color = TextDim, fontSize = 11.sp)
}

// A mirrored activity meter, not a frequency axis. A row is drawn only for
// received events. Width follows log count, while the top trace is linear.
@Composable
private fun BurstChart(data: EventWindow) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = android.graphics.Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    } }
    val scale = maxOf(1, data.peakRate, data.disassocByAge.maxOrNull() ?: 0)
    var selected by remember { mutableStateOf<Long?>(null) }
    val current by rememberUpdatedState(data)
    Canvas(Modifier.fillMaxWidth().height(322.dp).background(ChartInk)
        .semantics { contentDescription = "Packet rate waterfall, ${data.deauth} deauth and ${data.disassoc} disassociation frames" }
        .pointerInput(Unit) {
            detectTapGestures { pos ->
                val top = 93.dp.toPx()
                val age = ((pos.y-top) * EventWaterfall.SECONDS / (size.height-top)).toInt()
                selected = if (pos.y >= top && age in 0 until EventWaterfall.SECONDS) current.second-age else null
            }
        }) {
        val d = 1.dp.toPx()
        val x0 = 31*d
        val x1 = size.width - 31*d
        val middle = size.width / 2
        val top = 93*d
        val base = 69*d
        val width = x1-x0
        if (width <= 0f) return@Canvas
        val row = (size.height-top)/EventWaterfall.SECONDS
        paint.textSize = 9.5f*d
        paint.color = Color(0xFFA6C6E4).toArgb()
        fun label(value: String,x: Float,y: Float) = drawContext.canvas.nativeCanvas.drawText(value,x,y,paint)
        for (i in 0..6) {
            val x = x0+i*width/6f
            drawLine(Grid, Offset(x,10*d),Offset(x,base))
            if (i%2 == 0) label(if (i==6) "now" else "${60-i*10}s",x,base+13*d)
        }
        for (i in 0..3) {
            val y = 10*d + i*(base-10*d)/3
            drawLine(Grid,Offset(x0,y),Offset(x1,y))
        }
        label(scale.toString(), x0/2,14*d)
        label("0", x0/2,base)
        label("pkt/s", x1+15*d,14*d)
        fun trace(series: IntArray, color: Color) {
            if (series.none { it > 0 }) return
            val line = Path()
            for (a in series.indices.reversed()) {
                val x = x1-a*width/series.lastIndex
                val y = base-series[a]*(base-10*d)/scale
                if (a == series.lastIndex) line.moveTo(x,y) else line.lineTo(x,y)
            }
            drawPath(line,color,style=androidx.compose.ui.graphics.drawscope.Stroke(1.25f*d))
            line.lineTo(x1,base)
            line.lineTo(x0,base)
            line.close()
            drawPath(line, Brush.verticalGradient(listOf(color.copy(alpha=.48f),color.copy(alpha=.03f)),0f,base))
        }
        trace(data.disassocByAge,Disassoc)
        trace(data.deauthByAge,Trace)
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF031C55),Color(0xFF044994),Color(0xFF031C55)),x0,x1),
            Offset(x0,top),Size(width,size.height-top))
        for (i in 0..8) {
            val x = x0+width*i/8
            drawLine(Color.White.copy(alpha=if(i==4) .28f else .08f), Offset(x,top),Offset(x,size.height))
        }
        for (i in 0..5) {
            val y = top+row*10*i
            label(if(i==0) "now" else "${10*i}s",x0/2,y+9*d)
            drawLine(Color.White.copy(alpha=.12f),Offset(x0,y),Offset(x1,y))
        }
        fun mark(count: Int, y: Float, h: Float, isDeauth: Boolean) {
            if (count == 0) return
            val level = (ln(1f + count) / ln(1f + maxOf(scale, 16))).coerceIn(0f,1f)
            val half = width*(.036f + .45f*level)
            val color = if (isDeauth) Color(0xFFFF1305) else Color(0xFFFFAB15)
            val edge = Color(0xFF00CFFF)
            val warm = if (isDeauth) Color(0xFFFFA800) else Color(0xFFFFEC77)
            val center = if (isDeauth) lerp(Color(0xFFFF4732),Color(0xFFA60016),level) else color
            val band = Brush.horizontalGradient(
                0f to edge.copy(alpha=.25f), .09f to edge, .19f to Color(0xFF86FFBE),
                .28f to Color(0xFFFFEF47), .33f to warm, .40f to color, .50f to center,
                .60f to color, .67f to warm, .72f to Color(0xFFFFEF47), .81f to Color(0xFF86FFBE),
                .91f to edge, 1f to edge.copy(alpha=.25f), startX=middle-half,endX=middle+half)
            drawRect(band,Offset(middle-half,y),Size(half*2,h))
        }
        for (age in data.deauthByAge.indices) {
            val a = data.deauthByAge[age]
            val b = data.disassocByAge[age]
            val y = top + age*row
            val h = if (a > 0 && b > 0) row*.62f else row
            mark(a,y,h,true)
            mark(b,if(a>0) y+h else y,if(a>0) row-h else row,false)
            if (data.second-age == selected) {
                drawRect(Color.White,Offset(x0,y),Size(width,row),
                    style=androidx.compose.ui.graphics.drawscope.Stroke(d))
            }
            if (a+b > 0) {
                val tint = if (a>0) Deauth else Disassoc
                drawRect(tint,Offset(x1+3*d,y),Size((24*d*maxOf(a,b)/scale).coerceAtLeast(2*d),row*.92f))
            }
        }
    }
    val age = selected?.let { (data.second-it).toInt() }?.takeIf { it in data.deauthByAge.indices }
    val latest = data.bins.maxByOrNull { it.second }
    Text(when {
        age != null -> "${age}s ago  ·  ${data.deauthByAge[age]} deauth  /  ${data.disassocByAge[age]} disassoc"
        latest != null -> "CH ${latest.channel}  ·  ${latest.peakDbm} dBm  ·  ${data.second-latest.second}s ago"
        data.monitoring == false -> "Start to see events."
        else -> "No events in the last minute."
    }, color = TextPrimary, fontSize = 12.sp)
    Text("Red deauth  ·  Amber disassoc  ·  Wider = more packets/s",color=TextDim,fontSize=11.sp)
}
