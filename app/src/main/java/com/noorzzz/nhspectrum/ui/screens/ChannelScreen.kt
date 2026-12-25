package com.noorzzz.nhspectrum.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noorzzz.nhspectrum.data.models.*
import android.net.wifi.WifiManager
import android.os.Build
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.noorzzz.nhspectrum.R
import kotlin.math.abs
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.*

@Composable
fun ChannelScreen(vm: ScannerViewModel) {
    val frames by vm.history.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val wifiStatus by vm.wifiStatus.collectAsStateWithLifecycle()
    val config by vm.settings.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    val context = LocalContext.current
    val supported = remember(context) {
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        runCatching {
            listOf(if (Build.VERSION.SDK_INT >= 31) wifi?.is24GHzBandSupported else null,
                wifi?.is5GHzBandSupported, if (Build.VERSION.SDK_INT >= 30) wifi?.is6GHzBandSupported else null)
        }.getOrElse { listOf(null, null, null) }
    }
    val bands = SpectrumBand.values()
    val counts = bands.map { band -> snapshot.wifi.count { it.frequency in band.frequencies } }
    val band = if (selected >= 0) selected else counts.indices.maxBy { counts[it] }
    val active = bands[band]
    val range = active.frequencies
    val color = listOf(WifiColor, BleColor, CellColor)[band]
    val peaks = remember(snapshot.wifi, band) { spectrumPeaks(snapshot.wifi, active) }
    var chosen by rememberSaveable(band) { mutableIntStateOf(0) }
    val highlighted = peaks.filter { it.primary == chosen }.maxByOrNull { it.dbm } ?: peaks.maxByOrNull { it.dbm }
    val scope = rememberCoroutineScope()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = requireNotNull(context.contentResolver.openOutputStream(uri))
                    stream.bufferedWriter().use { it.write(ChannelHistory.csv(frames)) }
                }.isSuccess
            }
            Toast.makeText(context, if (saved) "Channel report saved" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Choices(bands.mapIndexed { i, b -> "${b.title}  ·  ${counts[i]}" }, band) { selected = it }
        FieldPanel(stringResource(R.string.wifi_spectrum)) {
            Text(if (config.wifi) wifiStatus else "Wi-Fi source off in Settings", color = TextDim, fontSize = 12.sp)
            if (peaks.isEmpty()) {
                Text(if (supported[band] == false) "Phone reports no ${active.title} support"
                    else "No recent ${active.title} readings", color = WarningColor)
            } else {
                SpectrumGraph(peaks, active, color, highlighted?.primary, false) { chosen = it }
                highlighted?.let { peak ->
                    val group = peaks.filter { it.primary == peak.primary }
                    Text("CH ${RadioMetadata.channelFromFrequency(peak.primary)}  ·  ${peak.primary} MHz  ·  ${peak.dbm} dBm",
                        color = color)
                    Text("${group.sumOf { it.count }} readings  ·  ${widthLabel(group)}", color = TextPrimary, fontSize = 13.sp)
                }
                val last = snapshot.wifi.filter { it.frequency in range }.maxOfOrNull { it.lastSeen }
                if (last != null) Text("Last reading · " + DateFormat.getTimeInstance().format(Date(last)),
                    color = TextDim, fontSize = 12.sp)
            }
            Text("Tap a channel. Dots show peak RSSI at each primary frequency. Curves outline the reported widths. Android scans do not measure continuous RF power.",
                color = TextDim, fontSize = 12.sp)
        }
        FieldPanel("Channel history") {
            Text("Newest batch first · up to 24 batches · brighter marks mean stronger RSSI. Rows show updates at irregular intervals.",
                color = TextDim, fontSize = 13.sp)
            if (frames.any { frame -> frame.peaksDbm.keys.any { it in range } }) {
                Canvas(Modifier.fillMaxWidth().height((frames.size * 8).dp)) {
                    val height = size.height / frames.size
                    frames.asReversed().forEachIndexed { i, frame ->
                        val y = height * (i + .5f)
                        drawLine(Border.copy(alpha = .5f), Offset(0f,y), Offset(size.width,y), height*.78f)
                        frame.peaksDbm.forEach { (mhz, dbm) ->
                            if (mhz in range) {
                                val x = size.width * (mhz-range.first) / (range.last-range.first)
                                drawLine(color.copy(alpha = 1f + dbm/200f), Offset(x,y-height*.35f),
                                    Offset(x,y+height*.35f), 3.dp.toPx(), StrokeCap.Butt)
                            }
                        }
                    }
                }
                FrequencyAxis(range)
            } else Text("No history for this band", color = TextDim)
            OutlinedButton(onClick = { export.launch("NHSpectrum-channels.csv") }, enabled = frames.isNotEmpty()) {
                Text("Export all bands · CSV")
            }
        }
        if (peaks.isNotEmpty()) FieldPanel("Channels in view") {
            peaks.groupBy { it.primary }.forEach { (mhz, group) ->
                TextButton(onClick = { chosen = mhz }, modifier = Modifier.fillMaxWidth()) {
                    val tint = if (highlighted?.primary == mhz) color else TextPrimary
                    Column(Modifier.weight(1f)) {
                        Text("CH ${RadioMetadata.channelFromFrequency(mhz)}  ·  $mhz MHz", color = tint)
                        Text("${group.sumOf { it.count }} readings · ${widthLabel(group)}", color = TextDim, fontSize = 11.sp)
                    }
                    Text("${group.maxOf { it.dbm }} dBm", color = tint)
                }
            }
        }
    }
}

@Composable
private fun FrequencyAxis(range: IntRange) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(range.first,(range.first+range.last)/2,range.last).forEach {
            Text("$it MHz", fontSize = 11.sp, color = TextDim)
        }
    }
}

private fun widthLabel(group: List<SpectrumPeak>) = group.map {
    it.segments.joinToString(" + ") { span -> span.width.toString() }.let { width ->
        if (width.isEmpty()) "width unknown" else "$width MHz"
    }
}.distinct().joinToString(" / ")

@Composable
internal fun SpectrumGraph(peaks: List<SpectrumPeak>, band: SpectrumBand, color: Color, chosen: Int?,
    compact: Boolean, onFrequency: ((Int) -> Unit)? = null) {
    val range = remember(peaks, band) { spectrumRange(peaks, band) }
    val span = range.last - range.first
    val graphHeight = if (compact) 76.dp else 178.dp
    val axis = remember(peaks) {
        val top = maxOf(-20, peaks.maxOf { it.dbm })
        val bottom = minOf(-100, peaks.minOf { it.dbm })
        listOf(top, (top+bottom)/2, bottom)
    }
    val touch = if (onFrequency == null) Modifier else Modifier.pointerInput(peaks, range) {
        detectTapGestures { offset ->
            val mhz = range.first + span * offset.x / size.width
            peaks.minByOrNull { abs(it.primary - mhz) }?.let { onFrequency(it.primary) }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.height(graphHeight).padding(end = 7.dp), verticalArrangement = Arrangement.SpaceBetween) {
            axis.forEach { Text(it.toString(), color = TextDim, fontSize = 10.sp, lineHeight = 12.sp) }
        }
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(graphHeight).then(touch).semantics {
                contentDescription = "${band.title}, ${peaks.sumOf { it.count }} readings, ${axis.first()} to ${axis.last()} dBm"
            }) {
                val w = size.width
                val h = size.height
                fun x(freq: Int) = w * (freq-range.first) / span
                fun y(dbm: Int) = 4.dp.toPx() + (h - 8.dp.toPx()) * (axis.first()-dbm) / (axis.first()-axis.last())
                for (i in 0..6) drawLine(Border.copy(alpha = .65f), Offset(w*i/6f,0f), Offset(w*i/6f,h))
                axis.forEach { drawLine(Border, Offset(0f, y(it)), Offset(w, y(it))) }
                clipRect {
                    for (peak in peaks) {
                        val active = chosen == peak.primary
                        val tint = if (active) Accent else color
                        val top = y(peak.dbm)
                        for (part in peak.segments) {
                            val left = x(part.low)
                            val right = x(part.high)
                            val slope = (right-left)*.28f
                            val path = Path().apply {
                                moveTo(left,h)
                                cubicTo(left+slope*.45f,h,left+slope*.4f,top,left+slope,top)
                                lineTo(right-slope,top)
                                cubicTo(right-slope*.4f,top,right-slope*.45f,h,right,h)
                            }
                            drawPath(path, tint.copy(alpha = if (active) 1f else .7f), style = Stroke(1.4.dp.toPx()))
                            path.close()
                            drawPath(path, Brush.verticalGradient(listOf(tint.copy(alpha = if (active) .35f else .15f),
                                Color.Transparent), startY = top, endY = h))
                        }
                        val point = Offset(x(peak.primary),top)
                        drawLine(tint.copy(alpha = .6f), point, Offset(point.x,h), if (active) 2.dp.toPx() else 1.dp.toPx())
                        drawCircle(if (active) TextPrimary else tint, if (active) 4.dp.toPx() else 2.6.dp.toPx(), point)
                    }
                }
            }
            FrequencyAxis(range)
        }
    }
}
