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
    return signalPeriod(sample.rssi)
}

internal fun signalPeriod(power: Int, cellular: Boolean = false): Long {
    val dbBelowStrong = if (cellular) -power - 65 else -power - 40
    return 270L + dbBelowStrong.coerceIn(0, 70) * 22L
}

internal data class SignalLevel(val title: String, val source: String, val power: Int,
    val time: Long, val lifetime: Long, val cellular: Boolean = false) {
    fun fresh(now: Long) = power in (if (cellular) -160 else -126)..-1 &&
        MeasurementTime.recent(time, now, lifetime)
}

internal fun ScanSnapshot.levelFor(key: String): SignalLevel? {
    val id = key.drop(1)
    return when (key.firstOrNull()) {
        'w' -> wifi.find { it.id == id }?.let {
            SignalLevel(it.ssid.ifBlank { "Wi-Fi" }, "Wi-Fi scan", it.rssi, it.lastSeen, 35000)
        }
        'b' -> ble.find { it.id == id }?.let {
            SignalLevel(it.name.ifBlank { "Bluetooth LE" }, "BLE advertisement", it.rssi, it.lastSeen, 3000)
        }
        'c' -> cell.find { it.id == id }?.let {
            SignalLevel(it.heading, "${it.role} · ${it.metric}", it.powerDbm, it.lastSeen, 20000, true)
        }
        'd' -> drones.find { it.id == id }?.let {
            SignalLevel(it.model, "Remote ID hint · unverified", it.rssi, it.lastSeen, 3000)
        }
        else -> null
    }
}

internal fun connectedPower(target: String, associated: String?, level: Int): Int? {
    if (level !in -126..-1 || !target.equals(associated, ignoreCase = true)) return null
    if (target == "02:00:00:00:00:00" || target == "00:00:00:00:00:00" ||
        !target.matches(Regex("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}"))) return null
    return level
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
