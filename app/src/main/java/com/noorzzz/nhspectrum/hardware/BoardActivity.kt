package com.noorzzz.nhspectrum.hardware

import com.noorzzz.nhspectrum.data.models.ActivitySample
import com.noorzzz.nhspectrum.data.models.RadioHealth
import org.json.JSONObject

/** Bounded aggregate history. USB arrival and phone samples share elapsedRealtime. */
internal class BoardActivity {
    private val rows = ArrayDeque<ActivitySample>()
    private var seq = -1L
    private var uptime = -1L
    private var status = -1L
    private var channel = 0
    private var phase = ""
    private var ble = false

    @Synchronized fun clearHistory() = rows.clear()
    @Synchronized fun reset() {
        rows.clear()
        seq = -1L
        uptime = -1L
        status = -1L
        channel = 0
        phase = ""
        ble = false
    }

    private fun integer(value: Any?): Long? = when (value) {
        is Int -> value.toLong()
        is Long -> value
        else -> null
    }

    @Synchronized fun accept(now: Long, msg: JSONObject) {
        if (now < 0 || integer(msg.opt("v")) != 1L || msg.has("simulated")) return
        val type = msg.optString("type")
        if (type !in setOf("status","hello_ack","radio_window")) return
        val id = integer(msg.opt("seq"))?.takeIf { it in 0..0xffffffffL } ?: return
        val up = integer(msg.opt("uptime_ms"))?.takeIf { it in 0..0xffffffffL } ?: return
        if (type != "radio_window" && uptime > up && uptime-up < 0x80000000L) reset()
        if (seq >= 0 && ((id-seq) and 0xffffffffL) !in 1..0x7fffffffL) return
        if (uptime >= 0 && ((up-uptime) and 0xffffffffL) > 0x7fffffffL) return
        when (type) {
            "status" -> {
                val ch = integer(msg.opt("wifi_channel"))?.takeIf { it in 1..13 }?.toInt() ?: return
                val next = msg.optString("phase")
                val active = msg.optString("wifi_scan_state") == "MONITOR"
                if (msg.optString("wifi_scan_state") !in setOf("STOPPED","MONITOR")) return
                if (next !in setOf("STOPPED","WIFI","BLE") || active != (next != "STOPPED")) return
                if (next=="BLE" && msg.opt("ble_ready") != true) return
                if (!active || ch != channel || now-status !in 0..12000) rows.clear()
                phase = next
                ble = msg.opt("ble_ready") == true
                channel = ch
                status = now
            }
            "radio_window" -> {
                if (status < 0 || now-status !in 0..12000) return
                val wifi = when (msg.optString("source")) {
                    "wifi" -> if (phase=="WIFI") true else return
                    "ble" -> if (phase=="BLE" && ble) false else return
                    else -> return
                }
                val ch = if (wifi) channel else 0
                if (integer(msg.opt("channel")) != ch.toLong()) return
                val count = integer(msg.opt("count"))?.takeIf { it in 1..256 }?.toInt() ?: return
                val peak = integer(msg.opt("peak"))?.takeIf { it in -127..-1 }?.toInt() ?: return
                val flags = integer(msg.opt("flags"))?.takeIf { it in 0..5 }?.toInt() ?: return
                val mixed = flags and 4 != 0
                if (flags==3 || mixed && (!wifi || count<2) || (flags and 1 != 0 && count<12)) return
                val bins = msg.optJSONArray("levels")?.takeIf { it.length()==20 } ?: return
                val levels = List(20) {
                    integer(bins.opt(it))?.takeIf { n -> n in 0..256 }?.toInt() ?: return
                }
                if (levels.sum()!=count || levels.indexOfLast { it>0 } != ((peak+120)/5).coerceIn(0,19)) return
                val label = if (wifi) "Wi-Fi" else "BLE"
                val warning = when {
                    flags and 1 != 0 -> "$label · possible spam burst"
                    flags and 2 != 0 -> "$label · possible interference"
                    else -> null
                }
                if (rows.size>=48) rows.removeFirst()
                rows.addLast(ActivitySample(now/1000,wifi,count,peak,warning,levels,true,mixed,ch))
            }
        }
        seq=id
        uptime=up
    }

    @Synchronized fun snapshot(now: Long): RadioHealth {
        val second = now/1000
        if (status<0 || now-status !in 0..12000 || phase=="STOPPED") return RadioHealth(second)
        while (rows.isNotEmpty() && second-rows.first().second !in 0..119) rows.removeFirst()
        val label = when {
            phase=="BLE" -> "BLE · Wi-Fi paused"
            ble -> "Wi-Fi · CH $channel"
            else -> "Wi-Fi · CH $channel · BLE unavailable"
        }
        return RadioHealth(second,rows.toList(),label)
    }
}
