package com.noorzzz.nhspectrum.data.models

/** One observation window. No addresses or advertised strings leave the reducer. */
internal data class ActivitySample(
    val second: Long, val wifi: Boolean, val count: Int, val peak: Int,
    val warning: String? = null, val levels: List<Int> = emptyList(),
    val board: Boolean = false, val mixed: Boolean = false, val channel: Int = 0
)

internal data class RadioHealth(
    val second: Long = 0, val samples: List<ActivitySample> = emptyList(), val phase: String? = null
) {
    // Coalesce matching *patterns*, never counts or inferred device identities.
    fun warnings(): List<String> {
        val recent = samples.filter { second - it.second in 0..11 }
        val lines = mutableListOf<String>()
        fun append(group: List<ActivitySample>, text: String) {
            if (group.isEmpty()) return
            val source = when {
                group.all { it.board } -> "ESP32"
                group.none { it.board } -> "Phone"
                else -> "Phone + ESP32"
            }
            lines.add("$source · $text")
        }
        append(recent.filter { it.wifi && it.mixed }, "Possible evil twin · same Wi-Fi name, open and protected")
        for (wifi in listOf(true,false)) {
            val rows = recent.filter { it.wifi == wifi && it.warning != null }
            for (loss in listOf(false,true)) {
                val group = rows.filter { it.warning!!.contains("interference") == loss }
                val last = group.lastOrNull() ?: continue
                val radio = if (wifi) "Wi-Fi" else "BLE"
                val text = when {
                    loss -> "$radio · possible interference or jamming · two drops"
                    group.any { it.board } && group.any { !it.board } -> "$radio · possible spam burst"
                    else -> last.warning!!
                }
                append(group,text)
            }
        }
        return lines
    }

    fun combined(board: RadioHealth) = RadioHealth(board.second,
        (samples + board.samples).filter { board.second - it.second in 0..119 }.sortedBy { it.second },
        board.phase)
}

/** Compare completed Wi-Fi batches and non-overlapping, eight-second LE windows.
 * Silence, permission changes and cached Android callbacks are never evidence.
 * The thresholds describe patterns in received advertisements, not intent.
 */
internal class ActivityMonitor {
    private val samples = mutableListOf<ActivitySample>()
    private var bleStart = 0L
    private var lastTick = 0L
    private val ble = LinkedHashMap<String, Pair<String,Int>>()
    private val wifiTrend = Trend()
    private val bleTrend = Trend()

    private class Trend {
        private val baseline = mutableListOf<Pair<Int,Int>>()
        private var last = 0L
        private var weak = false
        fun clear() { baseline.clear(); weak = false; last = 0L }
        fun drop(second: Long, count: Int, peak: Int, wifi: Boolean): Boolean {
            if (second - last !in 1..(if (wifi) 75L else 12L)) clear()
            last = second
            val lower = baseline.size >= 3 && baseline.all {
                it.first >= 5 && count * 3 <= it.first && peak <= it.second - 15
            }
            val warn = weak && lower
            weak = lower
            if (!lower) {
                baseline.add(count to peak)
                if (baseline.size > 3) baseline.removeAt(0)
            } else if (warn) clear()
            return warn
        }
    }

    fun resetWifi() {
        wifiTrend.clear()
        samples.removeAll { it.wifi }
    }
    fun resetBle() {
        ble.clear()
        bleStart = 0
        bleTrend.clear()
        samples.removeAll { !it.wifi }
    }
    fun clear() {
        resetWifi()
        resetBle()
        lastTick = 0
    }
    fun wifi(now: Long, rows: List<WifiSignal>) {
        val fresh = rows.filter { valid(it.bssid) && it.rssi in -127..-1 }.distinctBy { it.bssid.lowercase() }
        val mixed = fresh.filter { it.ssid.isNotBlank() && it.ssid.lowercase() !in hidden }
            .groupBy { it.ssid }.values.any { group ->
                group.any { it.security == "OPEN" } && group.any {
                    it.security.contains("WPA",ignoreCase=true) || it.security == "WEP"
                }
            }
        if (fresh.isNotEmpty()) record(now, true, fresh.map { it.ssid to it.rssi },mixed)
        else wifiTrend.clear()
    }
    fun advertisement(time: Long, row: BleSignal) {
        if (row.paired || !valid(row.address) || row.rssi !in -127..-1) return
        if (bleStart == 0L) bleStart = time
        if (time < bleStart || time - bleStart > 11000L) return
        val key = row.address.lowercase()
        if (ble.size >= 512 && key !in ble) return
        val old = ble[key]
        ble[key] = row.name.ifBlank { old?.first.orEmpty() } to maxOf(row.rssi,old?.second ?: -128)
    }
    private fun valid(id: String) = id.isNotBlank() && id.lowercase() !in masked

    fun tick(now: Long): RadioHealth {
        if (lastTick != 0L && now - lastTick !in 0L..4500L) clear()
        lastTick = now
        if (bleStart != 0L && now - bleStart >= 8000L) {
            if (ble.isNotEmpty() && now - bleStart <= 11000L) record(now, false, ble.values.toList())
            else bleTrend.clear()
            ble.clear()
            bleStart = now
        }
        val second = now / 1000
        samples.removeAll { second - it.second !in 0..119 }
        return RadioHealth(second, samples.toList())
    }

    private fun record(now: Long, wifi: Boolean, rows: List<Pair<String,Int>>, mixed: Boolean = false) {
        val second = now / 1000
        val label = if (wifi) "Wi-Fi" else "BLE"
        val trend = if (wifi) wifiTrend else bleTrend
        val peak = rows.maxOf { it.second }
        val names = rows.filter { it.first.isNotBlank() && it.first.lowercase() !in hidden && it.second >= -65 }
        val repeat = names.groupingBy { it.first.trim().lowercase() }.eachCount().values.maxOrNull() ?: 0
        val cluster = names.filter { it.second >= -55 && it.second >= peak - 10 }
        val distinct = cluster.map { it.first }.distinct().size
        val pattern = when {
            repeat >= 12 -> "Name flood · $repeat IDs share one name"
            distinct >= 15 -> "Possible spam · $distinct strong names"
            rows.count { it.second >= -50 && it.second >= peak - 8 } >= 32 ->
                "Unusual burst · many strong signals"
            else -> null
        }
        if (pattern != null || mixed) trend.clear()
        val warning = when {
            pattern != null -> "$label · $pattern"
            !mixed && trend.drop(second, rows.size, peak, wifi) -> "$label · sharp drop twice · possible interference"
            else -> null
        }
        samples.removeAll { it.wifi == wifi && it.second == second }
        val levels = IntArray(20)
        rows.forEach { levels[((it.second + 120) / 5).coerceIn(0,19)]++ }
        samples.add(ActivitySample(second, wifi, rows.size, peak, warning, levels.toList(), mixed=mixed))
    }

    private companion object {
        val hidden = setOf("<hidden>","<unknown ssid>","<unknown>")
        val masked = setOf("02:00:00:00:00:00","00:00:00:00:00:00","ff:ff:ff:ff:ff:ff","not exposed by android")
    }
}
