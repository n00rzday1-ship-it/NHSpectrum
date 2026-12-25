package com.noorzzz.nhspectrum.data.models

import kotlin.math.*

data class Waypoint(val latitude: Double, val longitude: Double)
data class Guidance(val distance: Double, val bearing: Double, val uncertainty: Float)

fun guide(from: Waypoint, to: Waypoint, accuracy: Float): Guidance {
    val a = Math.toRadians(from.latitude)
    val b = Math.toRadians(to.latitude)
    val d = Math.toRadians(to.longitude - from.longitude)
    val x = sin(d) * cos(b)
    val y = cos(a)*sin(b) - sin(a)*cos(b)*cos(d)
    val distance = 6371000.0 * atan2(hypot(x,y), sin(a)*sin(b) + cos(a)*cos(b)*cos(d))
    return Guidance(distance, relativeBearing(Math.toDegrees(atan2(x,y)), 0.0), accuracy)
}

fun relativeBearing(bearing: Double, heading: Double) = ((bearing - heading) % 360 + 360) % 360

// This is a strength scale only. RSSI has no angle component.
fun strengthRadius(dbm: Int?, cellular: Boolean): Float {
    if (dbm == null) return .96f
    val weak = if (cellular) -130 else -100
    return .22f + .67f * (1f - ((dbm - weak) / 70f).coerceIn(0f, 1f))
}
