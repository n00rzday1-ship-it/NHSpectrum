package com.noorzzz.nhspectrum.ui.screens

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    val busy by vm.firmwareBusy.collectAsStateWithLifecycle()
    val phase by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val health = profile?.firmware?.startsWith("huntware-wroom32-health-") == true
    val available = ready && profile != null && !health && !busy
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
    FieldPanel("Deauth waterfall") {
        val data = frame
        val state = data?.monitoring
        Text(when {
            busy -> "Unavailable during firmware updates"
            health -> "Diagnostics firmware · radio disabled"
            !available -> "Connect a supported HUNTWARE passive companion"
            state == null -> "Waiting for fresh ESP32 status"
            state -> "Listening · CH ${data?.channel}  /  2.4 GHz"
            else -> "Monitor stopped · last channel ${data?.channel}"
        }, color = if (state == true) SuccessColor else TextDim, fontSize = 13.sp)
        if (available && data != null) {
            WaterfallChart(data)
            Text("Device queue drops · ${data.dropped ?: "—"} since boot", fontSize = 12.sp,
                color = if ((data.dropped ?: 0L) > 0) WarningColor else TextDim)
        }
        Text("Received Wi-Fi management frames by channel. Blank areas have no reported events. A disconnect alone cannot establish an attack.",
            fontSize = 12.sp, lineHeight = 17.sp, color = TextDim)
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
}

private val Deauth = Color(0xFFFF536D)
private val Disassoc = Color(0xFFFFBA54)
private val ChartInk = Color(0xFF050B11)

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
    Text("CHANNEL   /   1 s per row   /   60 s history", fontSize = 11.sp, color = TextDim)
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
        val label = minOf(10.dp.toPx(), dx*.69f)
        paint.textSize = label
        for (i in 1..EventWaterfall.CHANNELS) {
            val x = left + (i-1)*dx
            val active = data.monitoring == true && data.channel == i
            if (active) drawRect(Accent.copy(alpha = .12f), Offset(x,top),Size(dx,size.height-top))
            drawLine(Border.copy(alpha = .65f),Offset(x,top),Offset(x,size.height))
            paint.color = (if (active) Accent else TextDim).toArgb()
            drawContext.canvas.nativeCanvas.drawText(i.toString(), x+dx/2,top*.68f,paint)
        }
        paint.color = TextDim.toArgb()
        drawContext.canvas.nativeCanvas.drawText("dBm", (limit+size.width)/2,top*.68f,paint)
        for (i in 0..5) {
            val y = top + dy*10*i
            drawLine(Border,Offset(left,y),Offset(limit,y))
            drawContext.canvas.nativeCanvas.drawText(if (i == 0) "now" else "${10*i}s",left*.5f,y+label,paint)
        }
        fun strength(count: Int) = (.38f + .19f*ln(count.toFloat())).coerceAtMost(1f)
        for (bin in data.bins) {
            val y = top + (data.second-bin.second)*dy
            val x = left + (bin.channel-1)*dx
            val split = bin.deauth > 0 && bin.disassoc > 0
            val width = if (split) dx/2 else dx
            if (bin.deauth > 0) drawRect(Deauth.copy(alpha = strength(bin.deauth)),Offset(x,y),Size(width,dy))
            if (bin.disassoc > 0) drawRect(Disassoc.copy(alpha = strength(bin.disassoc)),Offset(x+dx-width,y),Size(width,dy))
            val peak = ((bin.peakDbm+110)/80f).coerceIn(.03f,1f)
            drawLine(WifiColor,Offset(limit,y+dy/2),Offset(limit+peak*(size.width-limit),y+dy/2),dy*.8f)
        }
    }
    val chosen = data.bins.find { it.second == selected?.first && it.channel == selected?.second }
        ?: data.bins.maxByOrNull { it.second }
    if (chosen != null) {
        Text("${data.second - chosen.second}s ago · CH ${chosen.channel} · ${chosen.peakDbm} dBm · ${chosen.deauth} deauth / ${chosen.disassoc} disassoc",
            color = TextPrimary, fontSize = 12.sp)
    } else Text("No frames in this window", color = TextDim, fontSize = 12.sp)
    Text("Tap a mark to inspect it. Brighter = more frames. Blue = peak signal per bin. USB arrival time, no SDR samples.",
        color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
}
