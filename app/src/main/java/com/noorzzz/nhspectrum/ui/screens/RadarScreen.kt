package com.noorzzz.nhspectrum.ui.screens

import android.hardware.*
import android.view.Surface as DisplayRotation
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextOverflow
import com.noorzzz.nhspectrum.R
import com.noorzzz.nhspectrum.data.models.*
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import kotlinx.coroutines.delay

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

internal enum class RadioIcon { WIFI, BLE, CELL, DRONE, HEART, FITNESS, THERMOMETER, HID, AUDIO, WEATHER, CYCLING, BEACON,
    TV, HEADSET, WEARABLE, VEHICLE, MESH, SPEAKER, PRINTER, PHONE, CAMERA, COMPUTER
}

// A display hint from the advertised name. Never use this for identity or counts.
private val separators = Regex("[^a-z0-9]+")
internal fun iconHint(name: String, fallback: RadioIcon): RadioIcon {
    val words = name.lowercase().split(separators)
    return when {
        words.any { it in listOf("tv", "smarttv", "television", "chromecast") } -> RadioIcon.TV
        words.any { it in listOf("headset","headphones","earbuds","earphones","airpods","buds") } -> RadioIcon.HEADSET
        words.any { it in listOf("watch","smartwatch","wearable","fitbit","wristband") } -> RadioIcon.WEARABLE
        words.any { it in listOf("car","carplay","vehicle","carkit","automotive") } -> RadioIcon.VEHICLE
        "mesh" in words -> RadioIcon.MESH
        "speaker" in words || "soundbar" in words -> RadioIcon.SPEAKER
        "printer" in words -> RadioIcon.PRINTER
        "phone" in words || "iphone" in words || "smartphone" in words -> RadioIcon.PHONE
        "camera" in words || "webcam" in words -> RadioIcon.CAMERA
        "desktop" in words || "laptop" in words || "macbook" in words -> RadioIcon.COMPUTER
        else -> fallback
    }
}

internal fun RadioIcon.hintLabel(): String = when (this) {
    RadioIcon.TV -> "TV"
    RadioIcon.HID -> "Keyboard / input"
    RadioIcon.WIFI, RadioIcon.BLE -> "Unknown"
    else -> name.lowercase().replaceFirstChar { it.uppercase() }
}

internal fun bleIcon(services: List<String>): RadioIcon {
    fun has(id: String) = services.any { it.equals("0000$id-0000-1000-8000-00805f9b34fb", true) }
    return when {
        has("1827") || has("1828") -> RadioIcon.MESH
        has("180d") -> RadioIcon.HEART
        has("1816") || has("1818") -> RadioIcon.CYCLING
        has("1826") || has("1814") -> RadioIcon.FITNESS
        has("1809") -> RadioIcon.THERMOMETER
        has("1812") -> RadioIcon.HID
        has("184e") || has("1850") -> RadioIcon.AUDIO
        has("181a") -> RadioIcon.WEATHER
        has("feaa") -> RadioIcon.BEACON
        else -> RadioIcon.BLE
    }
}

@Composable
internal fun RadioGlyph(kind: RadioIcon, color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    if (kind == RadioIcon.DRONE) {
        Canvas(modifier) {
            val u = size.minDimension / 24
            drawLine(color, Offset(5*u,5*u),Offset(19*u,19*u),2*u)
            drawLine(color, Offset(5*u,19*u),Offset(19*u,5*u),2*u)
            drawCircle(color,3*u)
            for (x in listOf(5,19)) for (y in listOf(5,19)) {
                drawCircle(color,3.7f*u, Offset(x*u,y*u), style = Stroke(1.8f*u))
            }
        }
        return
    }
    val glyph = when (kind) {
        RadioIcon.WIFI -> Icons.Outlined.Wifi
        RadioIcon.CELL -> Icons.Outlined.SignalCellularAlt
        RadioIcon.HEART -> Icons.Outlined.MonitorHeart
        RadioIcon.FITNESS -> Icons.Outlined.FitnessCenter
        RadioIcon.THERMOMETER -> Icons.Outlined.Thermostat
        RadioIcon.HID -> Icons.Outlined.Keyboard
        RadioIcon.AUDIO -> Icons.Outlined.Headphones
        RadioIcon.WEATHER -> Icons.Outlined.Cloud
        RadioIcon.CYCLING -> Icons.AutoMirrored.Outlined.DirectionsBike
        RadioIcon.BEACON -> Icons.Outlined.Sensors
        RadioIcon.TV -> Icons.Outlined.Tv
        RadioIcon.HEADSET -> Icons.Outlined.Headset
        RadioIcon.WEARABLE -> Icons.Outlined.Watch
        RadioIcon.VEHICLE -> Icons.Outlined.DirectionsCar
        RadioIcon.MESH -> Icons.Outlined.Hub
        RadioIcon.SPEAKER -> Icons.Outlined.Speaker
        RadioIcon.PRINTER -> Icons.Outlined.Print
        RadioIcon.PHONE -> Icons.Outlined.Smartphone
        RadioIcon.CAMERA -> Icons.Outlined.CameraAlt
        RadioIcon.COMPUTER -> Icons.Outlined.Laptop
        else -> Icons.Outlined.Bluetooth
    }
    Icon(glyph, null, modifier, tint = color)
}

private data class Reading(val group: Int, val key: String, val name: String, val detail: String,
    val icon: RadioIcon, val dbm: Int?, val seen: Long) {
    val metric get() = dbm?.let { "$it dBm" } ?: "No dBm"
}
private val colors = listOf(WifiColor, BleColor, CellColor, DroneColor)
private val labels = listOf("WI-FI","BLE","CELL","DRONE")

private fun ScanSnapshot.readings() = buildList {
    wifi.forEach { add(Reading(0, "w"+it.id, it.ssid.ifBlank { "Hidden network" },
        "${it.band} · CH ${it.channel.takeIf { n -> n > 0 } ?: "—"} · ${it.security}", iconHint(it.ssid, RadioIcon.WIFI), it.rssi, it.lastSeen)) }
    ble.sortedByDescending { it.paired }.forEach { add(Reading(1, "b"+it.id, it.name.ifBlank { "Bluetooth LE" },
        "${if (it.paired) "Paired · " else ""}${it.serviceUuids.size} advertised services", iconHint(it.name, bleIcon(it.serviceUuids)), it.rssi, it.lastSeen)) }
    cell.servingLinks().forEach { add(Reading(2, "c"+it.id, it.heading,
        "${it.role} · ${it.metric}", RadioIcon.CELL, it.powerDbm, it.lastSeen)) }
    drones.forEach { add(Reading(3, "d"+it.id, it.model, "Remote ID hint · unverified BLE subset",
        RadioIcon.DRONE, it.rssi, it.lastSeen)) }
}

/** Logged totals stay independent of the live plot, its filter and pagination. */
@Composable
internal fun RadarCounters(
    logged: List<SeenCount>, live: IntArray, filter: Int, onFilter: (Int) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minCard = maxOf(70, logged.maxOf { it.toString().length } * 9)
        val columns = if (maxWidth.value >= minCard * 4 * LocalDensity.current.fontScale) 4 else 2
        val gap = 6.dp
        val cardWidth = (maxWidth - gap * (columns - 1)) / columns
        val available = (cardWidth.value - 6f) / LocalDensity.current.fontScale
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (start in labels.indices step columns) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (i in start until start + columns) {
                        val name = labels[i]
                        val color = colors[i]
                        val total = logged[i].toString()
                        val now = "Now ${live[i]}"
                        Surface(
                            onClick = { onFilter(if (filter == i) -1 else i) },
                            modifier = Modifier.weight(1f).semantics { selected = filter == i },
                            shape = MaterialTheme.shapes.medium,
                            color = if (filter == i) color.copy(alpha = .18f) else Panel
                        ) {
                            Column(Modifier.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioGlyph(RadioIcon.values()[i], color, Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(name, fontSize = 10.sp, lineHeight = 15.sp, color = TextDim, letterSpacing = .4.sp)
                                }
                                Text(total, modifier = Modifier.semantics { contentDescription = "$total logged" },
                                    color = color, fontSize = minOf(21f, available / (.66f * total.length)).sp,
                                    fontWeight = FontWeight.Bold, lineHeight = 26.sp, letterSpacing = 0.sp)
                                Text(now, color = TextPrimary, lineHeight = 17.sp, letterSpacing = 0.sp,
                                    fontSize = minOf(12f, available / (.63f * now.length)).sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RadarScreen(vm: ScannerViewModel, start: () -> Unit, enableCell: () -> Unit, spectrum: () -> Unit) {
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val logged by vm.logged.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val config by vm.settings.collectAsStateWithLifecycle()
    val wifi by vm.wifiStatus.collectAsStateWithLifecycle()
    val ble by vm.bleStatus.collectAsStateWithLifecycle()
    val cell by vm.cellStatus.collectAsStateWithLifecycle()
    val goal by vm.destination.collectAsStateWithLifecycle()
    val guide by vm.guidance.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableIntStateOf(-1) }
    var picked by remember { mutableStateOf<String?>(null) }
    var locating by remember { mutableStateOf<String?>(null) }
    var showDetails by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    val all = remember(snapshot) {
        // Give each active radio a place on the first page even during an LE surge.
        val groups = snapshot.readings().groupBy { it.group }.values.toList()
        buildList<Reading> {
            for (i in 0 until (groups.maxOfOrNull { it.size } ?: 0)) {
                groups.forEach { group -> group.getOrNull(i)?.let { add(it) } }
            }
        }
    }
    val live = remember(all, running) {
        IntArray(labels.size).also { counts ->
            if (running) all.forEach { counts[it.group]++ }
        }
    }
    val filtered = remember(all,filter) { all.filter { filter == -1 || it.group == filter } }
    val heading = if (goal != null) trueHeading(vm) else null
    val direction = guide?.let { g -> heading?.takeIf { g.distance > g.uncertainty }?.let { relativeBearing(g.bearing,it) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val plotSize = minOf(maxWidth - 24.dp, maxOf(maxHeight - 180.dp, 252.dp), 510.dp)
        val layout = remember(filtered, plotSize) {
            arrangeRings(filtered.map { strengthRadius(it.dbm, it.group == 2) }, plotSize.value / 2 - 21f)
        }
        val pages = layout.size
        val current = page.coerceAtMost(pages - 1)
        val slots = layout[current]
        val shown = slots.map { filtered[it.index] }
        val selected = filtered.find { it.key == picked }
        LaunchedEffect(selected?.key) {
            if (selected == null) {
                picked = null
                showDetails = false
                locating = null
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            RadarCounters(logged,live,filter) {
                filter = it
                picked = null
                page = 0
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ReadingAge(running, snapshot.wifi.maxOfOrNull { it.lastSeen }, config.wifi, Modifier.weight(1f))
                ScanButton(vm, start)
            }
            RadarWarnings(vm)
            if (filter == 2) {
                CellSummary(snapshot.cell, config.cellular, running, cell, enableCell)
            }
            RadarPlot(plotSize, shown, slots, running && android.animation.ValueAnimator.areAnimatorsEnabled(), picked, direction) {
                picked = if (picked == it) null else it
            }
            if (goal != null) {
                val g = guide
                Text(when {
                    g == null -> "Destination pinned · waiting for GPS ±25 m or better"
                    g.distance <= g.uncertainty -> "Within GPS accuracy of destination"
                    direction == null -> "Pin · %.0f m · %.0f° true · compass unavailable".format(g.distance,g.bearing)
                    else -> "Red arrow · map pin · %.0f m · ±%.0f m".format(g.distance,g.uncertainty)
                }, color = ThreatColor, fontSize = 12.sp)
            }
            if (selected != null) {
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) {
                    while (true) { now = System.currentTimeMillis(); delay(1000L) }
                }
                Surface(onClick = { showDetails = true }, color = Panel, shape = MaterialTheme.shapes.medium) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioGlyph(selected.icon, colors[selected.group])
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(selected.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = TextPrimary)
                            if (selected.group < 2) {
                                val hint = selected.icon.hintLabel()
                                val source = if (selected.group == 0) "Wi-Fi" else "BLE"
                                Text(if (hint == "Unknown") source else "$source · $hint hint",
                                    color = colors[selected.group], fontSize = 11.sp)
                            }
                            Text(selected.detail, color = TextDim, fontSize = 12.sp)
                            Text("View details  ›", color = Accent, fontSize = 12.sp)
                        }
                        Column {
                            Text(selected.metric, color = colors[selected.group])
                            Text("${(now-selected.seen).coerceAtLeast(0)/1000}s ago", color = TextDim, fontSize = 12.sp)
                        }
                    }
                }
                if (showDetails) RadioDetails(snapshot, selected.key, config.pairedAudio, { vm.configure(config.copy(pairedAudio = it)) }) { showDetails = false }
                Button(onClick = { locating = selected.key }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.VolumeUp,null,Modifier.size(19.dp))
                    Text("Signal beep",modifier = Modifier.padding(start = 8.dp))
                }
                if (locating == selected.key) {
                    SignalPanel(snapshot,selected.key,config.pairedAudio,
                        { vm.configure(config.copy(pairedAudio = it)) }) { locating = null }
                }
            }
            if (pages > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = current > 0, onClick = { page = current - 1; picked = null }) { Text("Previous") }
                Text("${current+1} / $pages · ${filtered.size} readings", color = TextDim, fontSize = 12.sp)
                TextButton(enabled = current+1 < pages, onClick = { page = current + 1; picked = null }) { Text("Next") }
            }
            if (running && filtered.isEmpty()) Text("Waiting for fresh readings", color = Accent, fontSize = 13.sp)
            Text("Max age · Wi-Fi ${LiveWindow.wifiDisplay(config.economy)/1000}s · BLE / RID 12s · Cell ${LiveWindow.cellDisplay(config.economy)/1000}s",
                color = TextDim, fontSize = 11.sp)
            Text("Stronger signals sit nearer the center. Angles only separate icons.",
                fontSize = 12.sp, lineHeight = 16.sp, color = TextDim, modifier = Modifier.padding(vertical = 8.dp))
            if (config.wifi) {
                val band = remember(snapshot.wifi) {
                    SpectrumBand.values().maxBy { b -> snapshot.wifi.count { it.frequency in b.frequencies } }
                }
                val peaks = remember(snapshot.wifi) { spectrumPeaks(snapshot.wifi, band) }
                Surface(onClick = spectrum, shape = MaterialTheme.shapes.large, color = Panel,
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.wifi_spectrum), color = WifiColor, fontWeight = FontWeight.Bold)
                            Text(if (peaks.isEmpty()) "›" else "${band.title}   ›", color = TextDim)
                        }
                        if (peaks.isNotEmpty()) SpectrumGraph(peaks, band, WifiColor, null, true)
                        Text(if (peaks.isEmpty()) wifi else "${peaks.sumOf { it.count }} ${if (peaks.sumOf { it.count } == 1) "reading" else "readings"} · peak ${peaks.maxOf { it.dbm }} dBm",
                            color = TextDim, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            FieldPanel(stringResource(R.string.scan_sources)) {
                listOf(if (config.wifi) wifi else "Off", if (config.bluetooth) ble else "Off",
                    if (config.cellular) cell else "Off", if (config.bluetooth) "Remote ID hints · included in BLE" else "Requires Bluetooth").forEachIndexed { i, status ->
                    Text("${labels[i]}  ·  $status", color = colors[i], fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun RadarPlot(diameter: androidx.compose.ui.unit.Dp, shown: List<Reading>, slots: List<RingSlot>, sweeping: Boolean,
    selected: String?, direction: Double?, pick: (String) -> Unit) {
    val sweep = if (sweeping) rememberInfiniteTransition(label = "Sweep").animateFloat(
        0f, 360f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "Angle") else null
    val radius = diameter / 2 - 21.dp
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = radius.toPx()
            val bounds = Offset(center.x - r, center.y - r)
            val area = Size(2*r, 2*r)
            drawCircle(Brush.radialGradient(listOf(Accent.copy(alpha = .08f), Panel.copy(alpha = .3f)), radius = r), r)
            for (i in 1..4) drawCircle(Accent.copy(alpha = if (i == 4) .46f else .16f), i*r/4, style = Stroke(1.dp.toPx()))
            drawLine(Border,Offset(center.x-r,center.y), Offset(center.x+r, center.y))
            drawLine(Border,Offset(center.x,center.y-r), Offset(center.x,center.y+r))
            sweep?.let { angle ->
                rotate(angle.value) {
                    drawArc(Brush.sweepGradient(0f to Color.Transparent,.86f to Color.Transparent,
                        1f to Accent.copy(alpha = .24f)), -50f, 50f, true, bounds, area)
                    drawLine(Accent.copy(alpha = .8f), center, Offset(center.x+r, center.y), 1.dp.toPx())
                }
            }
            drawCircle(Accent.copy(alpha = .17f), 9.dp.toPx())
            drawCircle(Accent, 3.dp.toPx())
        }
        shown.forEachIndexed { i, item ->
            val color = colors[item.group]
            val pos = slots[i]
            Box(Modifier.absoluteOffset(pos.x.dp, pos.y.dp).size(38.dp)
                .semantics { contentDescription = "${labels[item.group]}, ${item.name}, ${item.metric}" }
                .clickable { pick(item.key) }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(27.dp).background(if (selected == item.key) color else Panel2, CircleShape),
                    contentAlignment = Alignment.Center) {
                    RadioGlyph(item.icon, if (selected == item.key) Bg else color, Modifier.size(18.dp))
                }
            }
        }
        if (direction != null) Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = direction.toFloat() },
            contentAlignment = Alignment.TopCenter) {
            Icon(Icons.Outlined.Navigation, "Map destination", Modifier.size(20.dp), tint = ThreatColor)
        }
    }
}

@Composable
private fun trueHeading(vm: ScannerViewModel): Double? {
    val context = LocalContext.current
    val view = LocalView.current
    val point by vm.receiver.collectAsStateWithLifecycle()
    val declination = remember(point) { point?.let {
        GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
    } }
    var magnetic by remember { mutableStateOf<Double?>(null) }
    DisposableEffect(context, view) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val raw = FloatArray(9)
        val matrix = FloatArray(9)
        val angles = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                if (accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) magnetic = null
            }
            override fun onSensorChanged(event: SensorEvent) {
                if (event.accuracy < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM ||
                    (event.values.size >= 5 && event.values[4] > .52f)) { magnetic = null; return }
                SensorManager.getRotationMatrixFromVector(raw, event.values)
                val axes = when (view.display?.rotation) {
                    DisplayRotation.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    DisplayRotation.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    DisplayRotation.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(raw,axes.first,axes.second,matrix)
                SensorManager.getOrientation(matrix,angles)
                magnetic = Math.toDegrees(angles[0].toDouble()).takeIf { it.isFinite() && kotlin.math.abs(angles[1]) < 1.3f }
            }
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager?.unregisterListener(listener) }
    }
    return if (declination != null) magnetic?.plus(declination.toDouble()) else null
}

/** Icons belong to one projected phone fix. They do not supply transmitter positions. */
@Composable
internal fun ReceiverIcons(vm: ScannerViewModel, fixTime: Long) {
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val config by vm.settings.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<String?>(null) }
    val bonded = snapshot.ble.filter { it.paired && kotlin.math.abs(fixTime-it.lastSeen) <= 5000 }
    val accessory = bonded.firstOrNull { it.id == selected }
    if (accessory != null) {
        AccessoryLocator(accessory, config.pairedAudio,
            { vm.configure(config.copy(pairedAudio = !config.pairedAudio)) }) { selected = null }
    }
    LaunchedEffect(accessory?.id) { if (accessory == null) selected = null }
    val groups = remember(snapshot,fixTime) {
        snapshot.readings().filter { kotlin.math.abs(fixTime-it.seen) <= 5000 }.groupBy { it.group }
    }
    if (groups.isEmpty()) return
    // A compact callout with leaders to one GPS fix. Slot offsets are screen
    // units only, never coordinates, directions or RSSI-based distance guesses.
    Box(Modifier.size(220.dp,106.dp), contentAlignment = Alignment.Center) {
        groups.toSortedMap().entries.forEachIndexed { index, (source,rows) ->
            key(source) {
                val slot = index - (groups.size-1)/2f
                val x = slot * 54f
                val y = if (groups.size > 2 && kotlin.math.abs(slot) >= 1f) 12f else -28f
                val tint = colors[source]
                Canvas(Modifier.fillMaxSize()) {
                    drawLine(Color(0xFF082125), Offset(center.x, size.height-24.dp.toPx()),
                        Offset(center.x+x.dp.toPx(),center.y+y.dp.toPx()), 2.dp.toPx())
                }
                var open by remember { mutableStateOf(false) }
                Box(Modifier.absoluteOffset(x.dp,y.dp)) {
                    Surface(onClick = { open = true }, shape = CircleShape, color = Panel,
                        modifier = Modifier.size(48.dp).semantics { contentDescription = "${labels[source]} at phone · ${rows.size}" }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            RadioGlyph(RadioIcon.values()[source], tint, Modifier.size(17.dp))
                            Text(rows.size.toString(), color = tint, fontSize = 11.sp, lineHeight = 13.sp,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        Column(Modifier.padding(horizontal = 14.dp,vertical = 6.dp)) {
                            Text("${labels[source]} · ${rows.size} at your phone", color = tint)
                            Text("Within 5 s of GPS · direction unknown", fontSize = 12.sp)
                            rows.mapNotNull { it.dbm }.maxOrNull()?.let { Text("Peak $it dBm", fontSize = 12.sp) }
                            if (source < 2) rows.groupingBy { it.icon }.eachCount().forEach { (kind,n) ->
                                Text("${kind.hintLabel()} · $n", fontSize = 12.sp, color = TextDim)
                            }
                        }
                        if (source == 1) bonded.forEach { device ->
                            DropdownMenuItem(text = { Text("My accessory · " + device.name.ifBlank { "Paired BLE" }) },
                                onClick = { open = false; selected = device.id })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingAge(active: Boolean, last: Long?, wifi: Boolean, modifier: Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active, last) {
        while (active && last != null) { now = System.currentTimeMillis(); delay(1000) }
    }
    val seconds = last?.let { (now-it).coerceAtLeast(0) / 1000 }
    Text(when {
        !active -> "RADAR PAUSED"
        !wifi -> "Wi-Fi off"
        seconds == null -> "Waiting for Wi-Fi"
        else -> "Wi-Fi · ${seconds}s ago"
    }, color = if (seconds != null && seconds > 12) WarningColor else Accent,
        modifier = modifier, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}
