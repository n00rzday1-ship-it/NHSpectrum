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
