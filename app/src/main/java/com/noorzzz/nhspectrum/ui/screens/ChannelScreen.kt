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
import com.noorzzz.nhspectrum.data.models.ChannelHistory
import com.noorzzz.nhspectrum.data.models.ChannelFrame
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.*

@Composable
fun ChannelScreen(vm: ScannerViewModel) {
    val frames by vm.history.collectAsStateWithLifecycle()
    var band by rememberSaveable { mutableIntStateOf(0) }
    val range = listOf(2400..2500, 5000..5900, 5925..7125)[band]
    val color = listOf(WifiColor, BleColor, CellColor)[band]
    val context = LocalContext.current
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
    val latest = frames.lastOrNull()
    val peaks = latest?.peaksDbm.orEmpty().filterKeys { it in range }.toSortedMap()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Choices(listOf("2.4 GHz","5 GHz","6 GHz"), band) { band = it }
        FieldPanel("Wi-Fi · latest batch") {
            Text(latest?.let { "Last sample · " + DateFormat.getTimeInstance().format(Date(it.timeMs)) }
                ?: "Waiting for a new Wi-Fi batch", color = TextDim, fontSize = 13.sp)
            Text("One peak RSSI per reported primary frequency. Gaps have no samples. Raw spectrum, noise floor and interference are unavailable.",
                color = TextDim, fontSize = 13.sp)
            if (peaks.isEmpty()) Text("No readings for this band in the latest batch.", color = WarningColor)
            else {
                Text("0 dBm", color = TextDim, fontSize = 11.sp)
                Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                    for (i in 0..4) {
                        val y = size.height*i/4
                        drawLine(Border, Offset(0f,y), Offset(size.width,y))
                    }
                    peaks.forEach { (mhz, dbm) ->
                        val x = size.width * (mhz-range.first) / (range.last-range.first)
                        val y = size.height * -dbm / 160f
                        drawLine(color.copy(alpha = .6f), Offset(x,size.height), Offset(x,y), 2.dp.toPx())
                        drawCircle(color, 3.dp.toPx(), Offset(x,y))
                    }
                }
                Text("−160 dBm", color = TextDim, fontSize = 11.sp)
                FrequencyAxis(range)
                val peak = peaks.maxBy { it.value }
                Text("Peak  ${peak.key} MHz  /  ${peak.value} dBm", color = color)
            }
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
        if (peaks.isNotEmpty()) FieldPanel("Latest readings") {
            peaks.forEach { (mhz, dbm) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("$mhz MHz", color = TextDim)
                    Text("$dbm dBm", color = color)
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
