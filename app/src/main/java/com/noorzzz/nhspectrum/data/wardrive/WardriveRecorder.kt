package com.noorzzz.nhspectrum.data.wardrive

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

data class WardriveFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestamp: Long,
    val speedMetersPerSecond: Float? = null,
    val speedAccuracyMetersPerSecond: Float? = null,
    val counts: RadioCounts? = null
)

data class RadioCounts(val wifi: Int, val ble: Int, val cell: Int)

data class WardriveSessionState(
    val isRecording: Boolean = false,
    val fixes: List<WardriveFix> = emptyList(),
    val distanceMeters: Double = 0.0,
    val hasLegacyData: Boolean = false
)

internal object WardriveRouteFilter {
    private const val MIN_STEP_METERS = 3.5
    private const val ACCURACY_FACTOR = 0.9
    private const val MIN_TRUSTED_SPEED_MPS = 0.35f
    private const val MAX_TRUSTED_SPEED_ACCURACY = 1.5f
    private const val SPEED_ASSISTED_MIN_STEP_METERS = 2.0
    private const val SPEED_ASSISTED_ACCURACY_FACTOR = 0.6

    fun accepts(
        distanceMeters: Double,
        previousAccuracyMeters: Float,
        currentAccuracyMeters: Float,
        speedMetersPerSecond: Float?,
        speedAccuracyMetersPerSecond: Float?
    ): Boolean {
        if (!distanceMeters.isFinite() || distanceMeters < 0.0 ||
            !previousAccuracyMeters.isFinite() || previousAccuracyMeters <= 0f ||
            !currentAccuracyMeters.isFinite() || currentAccuracyMeters <= 0f
        ) return false
        val combinedAccuracy = maxOf(previousAccuracyMeters, currentAccuracyMeters).toDouble()
        val movementThreshold = maxOf(MIN_STEP_METERS, combinedAccuracy * ACCURACY_FACTOR)
        val speedIsTrustworthy = speedMetersPerSecond != null &&
            speedMetersPerSecond.isFinite() && speedMetersPerSecond >= MIN_TRUSTED_SPEED_MPS &&
            speedAccuracyMetersPerSecond != null &&
            speedAccuracyMetersPerSecond.isFinite() &&
            speedAccuracyMetersPerSecond in 0f..MAX_TRUSTED_SPEED_ACCURACY
        val speedAssistedThreshold = maxOf(
            SPEED_ASSISTED_MIN_STEP_METERS,
            combinedAccuracy * SPEED_ASSISTED_ACCURACY_FACTOR
        )
        return distanceMeters >= movementThreshold ||
            (speedIsTrustworthy && distanceMeters >= speedAssistedThreshold)
    }
}

class WardriveRecorder(context: Context, storeName: String = "nhspectrum_wardrive") {
    private val prefs = context.applicationContext.getSharedPreferences(storeName, Context.MODE_PRIVATE)
    private val lock = Any()
    private val _state = MutableStateFlow(load())
    val state: StateFlow<WardriveSessionState> = _state.asStateFlow()
    // Single ordered writer. Intermediate states can be skipped, never a newer clear/stop.
    private val writes = Channel<WardriveSessionState>(Channel.CONFLATED)
    private val _storageError = MutableStateFlow(false)
    val storageError = _storageError.asStateFlow()
    init {
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            for (item in writes) {
                _storageError.value = !runCatching { persist(item) }.getOrDefault(false)
            }
        }
    }

    fun close() { writes.close() }

    fun start() = synchronized(lock) {
        publish(WardriveSessionState(isRecording = true))
    }

    fun stop() = synchronized(lock) {
        if (_state.value.isRecording) publish(_state.value.copy(isRecording = false))
    }

    fun clearSession(): Boolean = synchronized(lock) {
        if (_state.value.isRecording) return@synchronized false
        publish(WardriveSessionState())
        true
    }

    fun updateFix(
        latitude: Double,
        longitude: Double,
        accuracy: Float,
        timestamp: Long = System.currentTimeMillis(),
        speedMetersPerSecond: Float? = null,
        speedAccuracyMetersPerSecond: Float? = null,
        counts: RadioCounts? = null
    ) = synchronized(lock) {
        if (!latitude.isFinite() || !longitude.isFinite() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return
        if (timestamp <= 0L) return
        if (!accuracy.isFinite() || accuracy <= 0f || accuracy > MAX_ROUTE_ACCURACY_METERS) return
        val speed = speedMetersPerSecond?.takeIf { it.isFinite() && it >= 0f }
        val speedAccuracy = speedAccuracyMetersPerSecond?.takeIf { it.isFinite() && it >= 0f }
        val fix = WardriveFix(latitude, longitude, accuracy, timestamp, speed, speedAccuracy, counts)
        if (!_state.value.isRecording) return

        val previous = _state.value.fixes.lastOrNull()
        if (previous == null) {
            publish(_state.value.copy(fixes = listOf(fix)))
            return
        }

        val elapsedMs = timestamp - previous.timestamp
        if (elapsedMs <= 0L) return
        val rawDistance = haversineMeters(previous.latitude, previous.longitude, latitude, longitude)
        val elapsedSeconds = elapsedMs / 1000.0
        // Reject physically implausible jumps while allowing normal road travel.
        val allowedJump = MAX_ROUTE_SPEED_MPS * elapsedSeconds +
            previous.accuracyMeters.toDouble() + accuracy.toDouble()
        if (rawDistance > allowedJump) return

        // Reject stationary GPS wander, but accept corroborated slow-walking steps.
        val movedEnough = WardriveRouteFilter.accepts(
            rawDistance, previous.accuracyMeters, accuracy, speed, speedAccuracy
        )
        if (movedEnough) {
            publish(_state.value.copy(
                fixes = (_state.value.fixes + fix).takeLast(MAX_FIXES),
                distanceMeters = _state.value.distanceMeters + rawDistance
            ))
        }
    }

    fun exportGeoJson(): String {
        val current = _state.value
        val features = JSONArray()
        if (current.fixes.isNotEmpty()) {
            val coords = JSONArray()
            for (fix in current.fixes) {
                val point = JSONArray().put(fix.longitude).put(fix.latitude)
                coords.put(point)
                val counts = fix.counts
                if (counts != null || current.fixes.size == 1) {
                    val props = JSONObject().put("kind", "receiver").put("accuracy_m", fix.accuracyMeters)
                        .put("timestamp_ms", fix.timestamp)
                    counts?.let { props.put("wifi_count", it.wifi).put("ble_count", it.ble).put("cell_count", it.cell) }
                    features.put(JSONObject().put("type", "Feature").put("properties", props)
                        .put("geometry", JSONObject().put("type", "Point").put("coordinates", point)))
                }
            }
            if (current.fixes.size >= 2) {
                features.put(JSONObject().put("type", "Feature")
                    .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
                    .put("properties", JSONObject().put("kind", "route").put("distance_m", current.distanceMeters)))
            }
        }
        return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
    }

    private fun publish(value: WardriveSessionState) {
        _state.value = value
        writes.trySend(value)
    }

    private fun persist(value: WardriveSessionState): Boolean {
        if (value.fixes.isEmpty()) return prefs.edit().remove(KEY_SESSION).commit()
        val fixes = JSONArray()
        for (fix in value.fixes) {
            val row = JSONObject().put("lat", fix.latitude).put("lon", fix.longitude)
                .put("accuracy", fix.accuracyMeters).put("time", fix.timestamp)
            fix.counts?.let { row.put("wifi", it.wifi).put("ble", it.ble).put("cell", it.cell) }
            fixes.put(row)
        }
        val root = JSONObject().put("distance_m", value.distanceMeters).put("fixes", fixes)
        return prefs.edit().putString(KEY_SESSION, root.toString()).commit()
    }

    private fun load(): WardriveSessionState {
        return try {
            val root = JSONObject(prefs.getString(KEY_SESSION, null) ?: return WardriveSessionState())
            val fixesJson = root.optJSONArray("fixes") ?: JSONArray()
            val observationsJson = root.optJSONArray("observations") ?: JSONArray()
            // Discard corrupt or out-of-range persisted coordinates before they reach MapView.
            val fixes = (0 until fixesJson.length()).mapNotNull { i ->
                val x = fixesJson.optJSONObject(i) ?: return@mapNotNull null
                val lat = x.optDouble("lat", Double.NaN)
                val lon = x.optDouble("lon", Double.NaN)
                val accuracy = x.optDouble("accuracy", Double.NaN).toFloat()
                if (!lat.isFinite() || !lon.isFinite() ||
                    lat !in -90.0..90.0 || lon !in -180.0..180.0 ||
                    !accuracy.isFinite() || accuracy <= 0f
                ) return@mapNotNull null
                WardriveFix(
                    lat, lon, accuracy, x.optLong("time"),
                    x.optDouble("speed_mps", Double.NaN).toFloat().takeIf { it.isFinite() && it >= 0f },
                    x.optDouble("speed_accuracy_mps", Double.NaN).toFloat().takeIf { it.isFinite() && it >= 0f },
                    if (x.has("wifi") && x.has("ble") && x.has("cell"))
                        RadioCounts(x.getInt("wifi"), x.getInt("ble"), x.getInt("cell")) else null
                )
            }.takeLast(MAX_FIXES)
            val distance = root.optDouble("distance_m", 0.0).takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            WardriveSessionState(false, fixes, distance, observationsJson.length() > 0)
        } catch (_: Exception) { WardriveSessionState() }
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earth = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2.0) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2.0)
        return earth * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }

    companion object {
        private const val KEY_SESSION = "last_session_geojson_v1"
        private const val MAX_FIXES = 20000
        private const val MAX_ROUTE_ACCURACY_METERS = 25f
        private const val MAX_ROUTE_SPEED_MPS = 55.0
    }
}
