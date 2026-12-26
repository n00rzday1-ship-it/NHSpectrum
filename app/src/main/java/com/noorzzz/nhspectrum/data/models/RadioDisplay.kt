package com.noorzzz.nhspectrum.data.models

/** Only a frame category. Never unpack ID, pilot or aircraft data. */
object RemoteFrame {
    private val categories = listOf("Basic ID", "Location", "Authentication", "Self ID", "System", "Operator ID")
    fun category(data: ByteArray?): String? {
        if (data == null || data.size < 27 || data[0].toInt() != 0x0D) return null
        val type = (data[2].toInt() and 0xf0) ushr 4
        if (type != 15) return if (data.size == 27) categories.getOrNull(type) else null
        val count = data[4].toInt() and 255
        if (data[3].toInt() != 25 || count !in 1..9 || data.size != 5 + count * 25) return null
        return "Message pack · $count"
    }
}

/** A cue for a bonded personal accessory, never a distance in metres. */
fun pairedCueInterval(sample: BleSignal?, nowMs: Long): Long? {
    if (sample?.paired != true || !MeasurementTime.recent(sample.lastSeen, nowMs, 3_000) ||
        sample.rssi !in -127..-1) return null
    return 270L + (-sample.rssi - 40).coerceIn(0, 55) * 26L
}

/** Local display history only while the owner has opened the paired accessory dialog. */
internal data class AccessoryMeter(val id: String, val time: Long, val levels: List<Int>) {
    val power get() = levels.last()
    val change get() = power - levels.first()

    companion object {
        fun update(previous: AccessoryMeter?, sample: BleSignal, now: Long): AccessoryMeter? {
            if (pairedCueInterval(sample, now) == null) return null
            val last = previous?.takeIf { it.id == sample.id && MeasurementTime.recent(it.time,now,3000) }
            if (last != null && last.time >= sample.lastSeen) return last
            val value = if (last == null) sample.rssi else
                kotlin.math.round(.55 * last.power + .45 * sample.rssi).toInt()
            return AccessoryMeter(sample.id, sample.lastSeen, (last?.levels.orEmpty() + value).takeLast(20))
        }
    }
}
