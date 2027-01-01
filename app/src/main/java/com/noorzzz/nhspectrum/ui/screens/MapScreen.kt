package com.noorzzz.nhspectrum.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.ui.res.stringResource
import com.noorzzz.nhspectrum.R
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import android.view.HapticFeedbackConstants
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import com.noorzzz.nhspectrum.data.wardrive.WardriveFix
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import com.noorzzz.nhspectrum.data.models.Waypoint
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll

private const val MAP_TAG = "NHSpectrum.Map"

@SuppressLint("MissingPermission")
@Composable
fun MapScreen(viewModel: ScannerViewModel, visible: Boolean, startScan: () -> Unit) {
    val context = LocalContext.current
    val wardrive by viewModel.wardriveState.collectAsState()
    val storageError by viewModel.storageError.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    var permissionRefresh by remember { mutableIntStateOf(0) }
    val requestGps = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionRefresh++
    }
    val scope = rememberCoroutineScope()

    var mapView by remember { mutableStateOf<MapView?>(null) }
    var routeLine by remember { mutableStateOf<Polyline?>(null) }
    var lastRenderedRouteTimestamp by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var userMarker by remember { mutableStateOf<Marker?>(null) }
    val observationMarkers = remember { mutableMapOf<Long, Marker>() }
    val destination by viewModel.destination.collectAsState()
    val guidance by viewModel.guidance.collectAsState()
    val running by viewModel.running.collectAsState()
    var speed by remember { mutableStateOf<String?>(null) }
    var renderedCount by remember { mutableIntStateOf(0) }

    var hasFix by remember { mutableStateOf(false) }
    var accuracy by remember { mutableFloatStateOf(0f) }
    var fixAgeSeconds by remember { mutableIntStateOf(0) }
    var elapsedRecordingSeconds by remember { mutableLongStateOf(0L) }
    var lastFixElapsedNanos by remember { mutableLongStateOf(0L) }
    var lastFixTimestampMillis by remember { mutableLongStateOf(0L) }
    var latitude by remember { mutableDoubleStateOf(0.0) }
    var longitude by remember { mutableDoubleStateOf(0.0) }
    var cameraCentered by remember { mutableStateOf(false) }
    var followLocation by remember { mutableStateOf(true) }
    var gpsStatus by remember { mutableStateOf("WAITING FOR GPS") }

    fun export(uri: android.net.Uri?, geo: Boolean) {
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = if (geo) viewModel.exportWardriveGeoJson() else viewModel.exportWardriveJson()
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                            ?: error("Unable to open export destination")
                    }.isSuccess
                }
                Toast.makeText(context, if (ok) "Session exported" else "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/geo+json")) { export(it, true) }
    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")) { export(it, false) }

    val locationManager = remember {
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    // Append only new vertices. Rebuild after a reset, a gap, or at a chunk
    // boundary to bound drawing cost without losing the full export history.
    fun syncRouteOverlay(map: MapView, fixes: List<WardriveFix>) {
        val line = routeLine ?: return
        val last = fixes.lastOrNull()?.timestamp ?: Long.MIN_VALUE
        if (last == lastRenderedRouteTimestamp && renderedCount > 0) return
        if (renderedCount in 1..4999 && fixes.getOrNull(fixes.lastIndex - 1)?.timestamp == lastRenderedRouteTimestamp) {
            val fix = fixes.last()
            line.addPoint(GeoPoint(fix.latitude, fix.longitude))
            renderedCount++
        } else {
            val tail = fixes.takeLast(if (renderedCount >= 5000) 4500 else 5000)
            line.setPoints(tail.map { GeoPoint(it.latitude, it.longitude) })
            renderedCount = tail.size
        }
        lastRenderedRouteTimestamp = last
        map.postInvalidateOnAnimation()
    }

    val locationListener = remember {
        object : LocationListener {
            override fun onLocationChanged(fix: Location) {
                if (!fix.hasAccuracy() || !fix.accuracy.isFinite() || fix.accuracy <= 0f ||
                    !fix.latitude.isFinite() || !fix.longitude.isFinite() ||
                    fix.latitude !in -90.0..90.0 || fix.longitude !in -180.0..180.0
                ) return
                val ageNanos = SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos
                if (ageNanos !in 0L..9_999_999_999L || fix.elapsedRealtimeNanos <= lastFixElapsedNanos) return

                latitude = fix.latitude
                longitude = fix.longitude
                accuracy = fix.accuracy
                lastFixElapsedNanos = fix.elapsedRealtimeNanos
                lastFixTimestampMillis = fix.time
                fixAgeSeconds = 0
                hasFix = true
                val speedMps = if (fix.hasSpeed() && fix.speed.isFinite()) fix.speed else null
                val speedAccuracyMps = if (android.os.Build.VERSION.SDK_INT >= 26 &&
                    fix.hasSpeedAccuracy() && fix.speedAccuracyMetersPerSecond.isFinite()
                ) fix.speedAccuracyMetersPerSecond else null
                speed = speedMps?.takeIf { it >= 0 && speedAccuracyMps != null && speedAccuracyMps in 0f..1.5f }
                    ?.let { "%.1f km/h".format(it * 3.6) }
                // One GPS stream drives both the live marker and the wardriving recorder.
                // This avoids duplicate provider subscriptions and timestamp drift.
                viewModel.updateWardriveLocation(
                    fix.latitude, fix.longitude, fix.accuracy, fix.time, speedMps, speedAccuracyMps
                )
                gpsStatus = when {
                    accuracy > 100f -> "GPS VERY WEAK · ±${accuracy.toInt()} m"
                    accuracy > 50f -> "GPS WEAK · ±${accuracy.toInt()} m"
                    accuracy > 25f -> "GPS MODERATE · ±${accuracy.toInt()} m"
                    else -> "GPS FIX · ±${accuracy.toInt()} m"
                }
            }

            override fun onProviderDisabled(provider: String) {
                if (provider == LocationManager.GPS_PROVIDER) { hasFix = false; gpsStatus = "GPS disabled" }
            }

            override fun onProviderEnabled(provider: String) {
                if (provider == LocationManager.GPS_PROVIDER) gpsStatus = "WAITING FOR FRESH GPS FIX"
            }
        }
    }

    // For wardriving, use fresh satellite GPS measurements rather than a cached
    // fused/network location which can remain nearly stationary during movement.
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    DisposableEffect(context, locationManager, locationListener, permissionRefresh, fine) {
        var registered = false
        try {
            if (fine && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, context.mainLooper
                )
                registered = true
                gpsStatus = "WAITING FOR FRESH GPS FIX"
                val last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (last != null) locationListener.onLocationChanged(last)
            } else if (fine) {
                gpsStatus = "GPS DISABLED · ENABLE DEVICE LOCATION"
            } else {
                gpsStatus = "PRECISE LOCATION PERMISSION REQUIRED"
            }
        } catch (error: Exception) {
            gpsStatus = "GPS UNAVAILABLE · ${error.javaClass.simpleName}"
            Log.e(MAP_TAG, "GPS provider subscription failed", error)
        }
        onDispose {
            if (registered) runCatching { locationManager.removeUpdates(locationListener) }
            viewModel.updateGuide(null, 0f)
        }
    }

    LaunchedEffect(destination, hasFix, latitude, longitude, accuracy) {
        viewModel.updateGuide(if (hasFix && destination != null) Waypoint(latitude,longitude) else null, accuracy)
    }

    LaunchedEffect(hasFix, lastFixElapsedNanos) {
        if (hasFix && lastFixElapsedNanos > 0L) {
            while (isActive) {
                val age = (SystemClock.elapsedRealtimeNanos() - lastFixElapsedNanos).coerceAtLeast(0L)
                fixAgeSeconds = (age / 1_000_000_000L).toInt()
                if (fixAgeSeconds >= 10) {
                    hasFix = false
                    gpsStatus = "GPS STALE · NO FRESH FIX"
                    break
                }
                delay(1000L)
            }
        }
    }

    LaunchedEffect(
        wardrive.isRecording,
        wardrive.fixes.firstOrNull()?.timestamp,
        wardrive.fixes.lastOrNull()?.timestamp
    ) {
        val firstFixAt = wardrive.fixes.firstOrNull()?.timestamp
        val lastFixAt = wardrive.fixes.lastOrNull()?.timestamp
        if (firstFixAt == null || lastFixAt == null) {
            elapsedRecordingSeconds = 0L
        } else if (wardrive.isRecording) {
            while (isActive) {
                elapsedRecordingSeconds =
                    (System.currentTimeMillis() - firstFixAt).coerceAtLeast(0L) / 1000L
                delay(1000L)
            }
        } else {
            // Keep the completed session duration visible after Stop; only Clear resets it.
            elapsedRecordingSeconds = (lastFixAt - firstFixAt).coerceAtLeast(0L) / 1000L
        }
    }

    // Capture the exact instance that keyed this effect. AndroidView may set
    // mapView between composition and effect startup. A previous effect must
    // never pause a newly attached map or clear its route and camera handles.
    val attachedMap = mapView
    DisposableEffect(attachedMap) {
        runCatching { attachedMap?.onResume() }
            .onFailure { Log.e(MAP_TAG, "MapView resume failed", it) }
        onDispose { runCatching { attachedMap?.onPause() } }
    }

    // The dashed guide is a straight line to a manually chosen pin. Never send
    // the coordinates to a routing service. Remove it when GPS becomes stale.
    val guideLine = remember(mapView) { Polyline().apply {
        outlinePaint.color = AndroidColor.parseColor("#FFE12242")
        outlinePaint.strokeWidth = 4f * context.resources.displayMetrics.density
        outlinePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(26f, 14f), 0f)
        outlinePaint.isAntiAlias = true
    } }
    DisposableEffect(attachedMap, destination) {
        val map = attachedMap
        val pin = destination?.let { target -> map?.let {
            Marker(it).apply {
                position = GeoPoint(target.latitude, target.longitude)
                title = "Destination · direct guide"
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    val px = (18 * context.resources.displayMetrics.density).toInt()
                    setSize(px,px)
                    setColor(AndroidColor.parseColor("#FFE12242"))
                    setStroke(3, AndroidColor.WHITE)
                }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
        } }
        if (map != null && pin != null) {
            map.overlays.add(guideLine)
            map.overlays.add(pin)
            map.postInvalidateOnAnimation()
        }
        onDispose {
            if (map != null && pin != null) {
                map.overlays.remove(guideLine)
                map.overlays.remove(pin)
                map.postInvalidateOnAnimation()
            }
        }
    }
    LaunchedEffect(mapView, destination, latitude, longitude, hasFix, accuracy, visible) {
        val target = destination
        guideLine.setPoints(if (visible && target != null && hasFix && accuracy <= 25f)
            listOf(GeoPoint(latitude, longitude), GeoPoint(target.latitude,target.longitude)) else emptyList())
        if (visible) mapView?.postInvalidateOnAnimation()
    }

    LaunchedEffect(mapView, hasFix, latitude, longitude, accuracy, visible) {
        if (!visible) return@LaunchedEffect
        val map = mapView ?: return@LaunchedEffect
        if (hasFix) {
            val point = GeoPoint(latitude, longitude)
            val marker = userMarker ?: Marker(map).apply {
                val density = context.resources.displayMetrics.density
                icon = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setSize((20*density).toInt(), (20*density).toInt())
                    setColor(AndroidColor.rgb(12, 114, 245))
                    setStroke((3*density).toInt(), AndroidColor.WHITE)
                }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                title = "NHSpectrum · Live GPS location"
            }.also {
                map.overlays.add(it)
                userMarker = it
            }
            marker.position = point
            marker.snippet = "Live GPS · accuracy ±${accuracy.toInt()} m"
            if (!cameraCentered && followLocation) {
                map.controller.setZoom(17.0)
                map.controller.setCenter(point)
                cameraCentered = true
            } else if (followLocation && visible) {
                // Do not restart an animation on every one-second GPS update.
                // setCenter keeps the camera locked to the accepted live fix.
                map.controller.setCenter(point)
            }
        } else {
            userMarker?.let { map.overlays.remove(it) }
            userMarker = null
        }
        map.invalidate()
    }

    LaunchedEffect(mapView, wardrive.fixes, visible) {
        if (!visible) return@LaunchedEffect
        val map = mapView ?: return@LaunchedEffect
        syncRouteOverlay(map, wardrive.fixes)
    }

    LaunchedEffect(mapView, wardrive.fixes, visible) {
        val map = mapView ?: return@LaunchedEffect
        if (!visible) return@LaunchedEffect
        val window = wardrive.fixes.takeLast(80)
        val retained = window.mapTo(mutableSetOf()) { it.timestamp }
        (observationMarkers.keys - retained).forEach { stamp ->
            observationMarkers.remove(stamp)?.let { map.overlays.remove(it) }
        }
        window.forEach { fix ->
            if (fix.timestamp in observationMarkers) return@forEach
            val counts = fix.counts ?: return@forEach
            val marker = Marker(map).apply {
                position = GeoPoint(fix.latitude, fix.longitude)
                title = "Receiver sample · GPS ±${fix.accuracyMeters.toInt()} m"
                snippet = "Wi-Fi ${counts.wifi} · BLE ${counts.ble} · cell ${counts.cell} (within 5 s)"
                val radius = (5 + kotlin.math.sqrt((counts.wifi + counts.ble + counts.cell).toDouble()).toInt()).coerceIn(5,15)
                val pixels = (radius * 2 * context.resources.displayMetrics.density).toInt()
                icon = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setSize(pixels, pixels)
                    setColor(AndroidColor.argb(160, 30, 193, 220))
                    setStroke(2, AndroidColor.WHITE)
                }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
            observationMarkers[fix.timestamp] = marker
            map.overlays.add(marker)
        }
        map.invalidate()
    }

    // Keep the native MapView at its real measured size for its entire lifetime.
    // INVISIBLE prevents drawing/touch interception on other tabs without collapsing it.
    Box(Modifier.fillMaxSize().background(Color(0xFF061014))) {
        AndroidView<View>(
            modifier = Modifier.fillMaxSize().testTag("survey-map"),
            factory = { ctx ->
                try {
                    val configuration = Configuration.getInstance()
                    configuration.load(ctx, androidx.preference.PreferenceManager.getDefaultSharedPreferences(ctx))
                    configuration.userAgentValue = "NHSpectrum/${com.noorzzz.nhspectrum.BuildConfig.VERSION_NAME} (${ctx.packageName})"
                    val root = java.io.File(ctx.filesDir, "NHSpectrum/osmdroid")
                    configuration.osmdroidBasePath = root
                    configuration.osmdroidTileCache = java.io.File(root, "tiles").apply { mkdirs() }

                    val map = DestinationMap(ctx, pauseFollow = { followLocation = false },
                        place = { point ->
                            followLocation = false
                            viewModel.pin(point)
                        }).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        tileProvider.setUseDataConnection(visible)
                        visibility = if (visible) View.VISIBLE else View.INVISIBLE
                        setMultiTouchControls(true)
                        setMinZoomLevel(3.0)
                        setMaxZoomLevel(20.0)
                        setBackgroundColor(AndroidColor.rgb(232, 235, 232))
                        // Start at a neutral India overview. Never label an old saved
                        // wardriving fix or the hard-coded fallback as the live location.
                        controller.setZoom(5.0)
                        controller.setCenter(GeoPoint(20.5937, 78.9629))
                        cameraCentered = false
                        followLocation = true
                        userMarker = null

                        val line = Polyline().apply {
                            outlinePaint.color = AndroidColor.parseColor("#FFFF3158")
                            outlinePaint.strokeWidth = 9f
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                            outlinePaint.isAntiAlias = true
                        }
                        overlays.add(line)
                        routeLine = line

                    }
                    mapView = map
                    map
                } catch (error: Exception) {
                    Log.e(MAP_TAG, "MapView initialization failed", error)
                    FrameLayout(ctx).apply {
                        setBackgroundColor(AndroidColor.rgb(6, 16, 20))
                        addView(TextView(ctx).apply {
                            text = "MAP INITIALIZATION FAILED\n${error.javaClass.simpleName}: ${error.message ?: "No details"}"
                            setTextColor(AndroidColor.WHITE)
                            textSize = 14f
                            setPadding(24, 24, 24, 24)
                        })
                    }
                }
            },
            update = { view ->
                val map = view as? MapView
                if (map != null) {
                    map.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                    map.tileProvider.setUseDataConnection(visible)
                }
            }
        )
        if (visible) {
            Column(Modifier.align(Alignment.TopStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MapHud(gpsStatus, hasFix && accuracy <= 25f)
                destination?.let { pin ->
                    MapHud("Pin  %.5f, %.5f".format(pin.latitude,pin.longitude), true)
                }
                if (hasFix) {
                    MapHud("%.5f, %.5f · %ds".format(latitude, longitude, fixAgeSeconds))
                    MapHud("${speed ?: "Speed —"} · ${if (followLocation) "Following" else "Follow paused"}")
                    if (running) ReceiverIcons(viewModel)
                }
                else if (gpsStatus.contains("PERMISSION")) {
                    Button(onClick = { requestGps.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION)) }) { Text("Allow location") }
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                FloatingActionButton(
                    modifier = Modifier.align(Alignment.End).padding(end = 14.dp, bottom = 12.dp),
                    containerColor = Panel,
                    contentColor = if (hasFix && followLocation) Accent else TextPrimary,
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        followLocation = true
                        when {
                            !fine -> requestGps.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION))
                            !runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                                runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                                    .onFailure { Toast.makeText(context, gpsStatus, Toast.LENGTH_SHORT).show() }
                            !hasFix || SystemClock.elapsedRealtimeNanos() - lastFixElapsedNanos !in 0L..9_999_999_999L -> {
                                cameraCentered = false
                                permissionRefresh++
                                Toast.makeText(context, "Waiting for a fresh GPS fix", Toast.LENGTH_SHORT).show()
                            }
                            else -> {
                                mapView?.controller?.setZoom(17.0)
                                mapView?.controller?.animateTo(GeoPoint(latitude, longitude))
                            }
                        }
                    }
                ) { Icon(Icons.Outlined.MyLocation, stringResource(R.string.current_location)) }
                Column(Modifier.fillMaxWidth().background(
                    Panel.copy(alpha = .97f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                ).heightIn(max = 245.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${"%.2f".format(wardrive.distanceMeters / 1000.0)} km   ·   ${wardrive.fixes.size} fixes   ·   ${formatElapsed(elapsedRecordingSeconds)}",
                        color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (storageError) Text("Unable to save route. Export before leaving.", color = WarningColor)
                    if (wardrive.hasLegacyData) Text("Legacy identifiers remain in local storage until cleared. Export includes only route data.", color = WarningColor, fontSize = 12.sp)
                    Text(if (destination == null) "Hold map to pin a destination · © OpenStreetMap contributors"
                        else "Destination pinned · ${guidance?.let { "%.0f m".format(it.distance) } ?: "waiting for GPS"} · © OpenStreetMap contributors",
                        fontSize = 11.sp, lineHeight = 15.sp, color = TextDim)
                    MapSignalTotals(viewModel)
                    val sample = wardrive.fixes.lastOrNull()?.counts
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (!running) "Survey paused · GPS only" else if (!wardrive.isRecording) "Log total · cells incl. neighbors" else if (sample == null) "Waiting for a fresh route sample"
                            else "Last fix · Wi-Fi ${sample.wifi} · BLE ${sample.ble} · Cell ${sample.cell} · ID ${sample.remoteIdHints ?: "—"}",
                            fontSize = 12.sp, color = TextDim, modifier = Modifier.weight(1f))
                        ScanLogButton(viewModel)
                        ScanButton(viewModel, startScan)
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { jsonLauncher.launch("NHSpectrum-survey.json") },
                            enabled = wardrive.fixes.isNotEmpty() && !wardrive.isRecording) { Text("JSON") }
                        TextButton(onClick = { exportLauncher.launch("NHSpectrum-route.geojson") },
                            enabled = wardrive.fixes.isNotEmpty() && !wardrive.isRecording) { Text("GeoJSON") }
                        TextButton(
                            enabled = destination != null || attachedMap != null,
                            onClick = {
                                if (destination != null) viewModel.pin(null)
                                else attachedMap?.let { map ->
                                    val point = map.projection.fromPixels(map.width / 2, map.height / 2)
                                    followLocation = false
                                    viewModel.pin(Waypoint(point.latitude, point.longitude))
                                }
                            }
                        ) { Text(if (destination != null) "Unpin" else "Pin center") }
                        TextButton(onClick = { confirmClear = true },
                            enabled = !wardrive.isRecording && (wardrive.fixes.isNotEmpty() || wardrive.hasLegacyData)) { Text("Clear route") }
                    }
                    val saved = wardrive.fixes.isNotEmpty() || wardrive.hasLegacyData
                    Button(onClick = {
                        if (wardrive.isRecording) viewModel.stopWardriving()
                        else if (!viewModel.startWardriving(latitude, longitude, accuracy, lastFixTimestampMillis))
                            Toast.makeText(context, "Wait for a fresh GPS fix", Toast.LENGTH_SHORT).show()
                    }, enabled = wardrive.isRecording || (!saved && hasFix && accuracy <= 25f),
                        modifier = Modifier.fillMaxWidth()) {
                        Text(when {
                            wardrive.isRecording -> "Stop recording"
                            saved -> "Clear saved route to record again"
                            else -> "Start wardriving"
                        })
                    }
                }
            }
            if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
                title = { Text("Delete saved session?") },
                text = { Text("The local route and its saved observations will be removed. Existing exports will stay on disk.") },
                confirmButton = { TextButton(onClick = { viewModel.clearWardriveSession(); confirmClear = false }) { Text("Delete") } },
                dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } })
        }
    }
}

private fun formatElapsed(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

@Composable
private fun MapHud(text: String, highlight: Boolean = false) {
    Text(
        text, color = if (highlight) Accent else TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.background(Panel.copy(alpha = 0.96f), RoundedCornerShape(7.dp))
            .border(1.dp, if (highlight) Accent else Border, RoundedCornerShape(7.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp)
    )
}

// Observe the raw contact before osmdroid dispatches it to markers or paths.
// A held pixel uses the map projection at touch-down even if GPS updates arrive.
private class DestinationMap(
    context: Context,
    val pauseFollow: () -> Unit,
    val place: (Waypoint) -> Unit
) : MapView(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val holdMs = ViewConfiguration.getLongPressTimeout().toLong()
    private var startX = 0f
    private var startY = 0f
    private var pending: Waypoint? = null
    private var dragging = false
    private var single = false
    private val commit = Runnable {
        val point = pending ?: return@Runnable
        pending = null
        if (isShown && isAttachedToWindow) {
            place(point)
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    private fun cancelHold() {
        removeCallbacks(commit)
        pending = null
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelHold()
                single = true
                dragging = false
                startX = event.x
                startY = event.y
                val point = projection.fromPixels(startX.toInt(), startY.toInt())
                if (point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0) {
                    pending = Waypoint(point.latitude,point.longitude)
                    postDelayed(commit,holdMs)
                }
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                val dx = event.x - startX
                val dy = event.y - startY
                if (single && !dragging && dx*dx + dy*dy > slop*slop) {
                    dragging = true
                    cancelHold()
                    pauseFollow()
                }
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    if (single && event.eventTime - event.downTime >= holdMs) commit.run()
                    cancelHold()
                }
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                single = false
                cancelHold()
            }
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        cancelHold()
        super.onDetachedFromWindow()
    }
}


/** Keep scan recomposition out of the osmdroid AndroidView and route overlays. */
@Composable
private fun MapSignalTotals(vm: ScannerViewModel) {
    val live by vm.snapshot.collectAsState()
    val seen by vm.seen.collectAsState()
    val logged by vm.logged.collectAsState()
    val counts = listOf(live.wifi.size, live.ble.size, live.cell.count { !it.signalOnly }, live.drones.size)
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        val names = listOf("Wi-Fi", "BLE", "Cell", "RID hints")
        val colors = listOf(WifiColor, BleColor, CellColor, DroneColor)
        names.forEachIndexed { index, name ->
            Column(Modifier.weight(1f)) {
                Text("$name ${logged[index]}", color = colors[index], fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
                Text("Now ${counts[index]} · Seen ${seen[index]}", color = TextDim, fontSize = 10.sp, lineHeight = 14.sp)
            }
        }
    }
}
