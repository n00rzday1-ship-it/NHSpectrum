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

// Angles are display slots only. Keep each measured radius intact and start a
// new page if no free angular slot can accommodate the next icon at that radius.
data class RingSlot(val index: Int, val x: Float, val y: Float)

private val directions = List(64) { i ->
    val a = Math.PI * 2 * Integer.reverse(i).ushr(26) / 64 - Math.PI / 2
    cos(a).toFloat() to sin(a).toFloat()
}

fun arrangeRings(strengths: List<Float>, radius: Float): List<List<RingSlot>> {
    val pages = mutableListOf<List<RingSlot>>()
    var page = mutableListOf<RingSlot>()
    for ((index, fraction) in strengths.withIndex()) {
        val d = radius * fraction
        val slot = if (page.size == 16) null else directions.firstOrNull { (x,y) ->
            page.none {
                val dx = it.x - d*x
                val dy = it.y - d*y
                dx*dx + dy*dy < 40f * 40f
            }
        }
        if (slot == null) {
            pages.add(page)
            page = mutableListOf()
        }
        val (x,y) = slot ?: directions.first()
        page.add(RingSlot(index, d*x, d*y))
    }
    pages.add(page)
    return pages
}
