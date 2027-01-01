package com.noorzzz.nhspectrum.hardware

/** A frame count, never an RF power sample. The clock is Android USB arrival time. */
internal data class EventBin(
    val second: Long,
    val channel: Int,
    val deauth: Int,
    val disassoc: Int,
    val peakDbm: Int
)

internal data class EventWindow(
    val second: Long,
    val bins: List<EventBin>,
    val monitoring: Boolean?,
    val channel: Int?,
    val dropped: Long?
) {
    val deauth = bins.sumOf { it.deauth }
    val disassoc = bins.sumOf { it.disassoc }
    val peak = bins.maxOfOrNull { it.peakDbm }
    val deauthByAge = IntArray(EventWaterfall.SECONDS).also { counts ->
        bins.forEach { bin ->
            val age = (second - bin.second).toInt()
            if (age in counts.indices) counts[age] += bin.deauth
        }
    }
    val disassocByAge = IntArray(EventWaterfall.SECONDS).also { counts ->
        bins.forEach { bin ->
            val age = (second - bin.second).toInt()
            if (age in counts.indices) counts[age] += bin.disassoc
        }
    }
    val peakRate = deauthByAge.maxOrNull() ?: 0
    val channelPeaks = bins.groupBy { it.channel }.mapValues { (_, v) -> v.maxOf { it.peakDbm } }
}

/** Populated before terminal rendering, so console backpressure cannot distort the graph. */
internal class EventWaterfall {
    companion object { const val SECONDS = 60; const val CHANNELS = 14 }
    private val ring = arrayOfNulls<EventBin>(SECONDS * CHANNELS)
    private var lastSequence = -1L
    private var lastUptime = -1L
    private var lastStatus = -1L
    private var monitoring: Boolean? = null
    private var channel: Int? = null
    private var dropped: Long? = null

    // Keep the source's sequence watermark and link state when only history is cleared.
    @Synchronized fun clearEvents() { ring.fill(null) }

    @Synchronized fun reset() {
        ring.fill(null)
        lastSequence = -1L
        lastUptime = -1L
        lastStatus = -1L
        monitoring = null
        channel = null
        dropped = null
    }

    // Only ordered identity/status messages carry the current boot clock.
    // Radio events may have sat in the board queue and can have earlier times.
    @Synchronized fun heartbeat(uptime: Long) {
        if (uptime !in 0L..0xffffffffL) return
        if (lastUptime >= 0 && uptime < lastUptime && lastUptime - uptime < 0x80000000L) reset()
        lastUptime = uptime
    }

    // For v1 boards status supplies state only. Never mix cumulative counters
    // with individual frames or treat a lab simulation as an observation.
    @Synchronized fun status(now: Long, state: String, ch: Int, lost: Long) {
        if (now < 0 || ch !in 1..CHANNELS || state !in setOf("MONITOR","STOPPED")) return
        lastStatus = now
        monitoring = state == "MONITOR"
        channel = ch
        dropped = lost.takeIf { it in 0L..0xffffffffL }
    }

    @Synchronized fun event(now: Long, seq: Long, subtype: String, ch: Int, dbm: Int) {
        if (now < 0 || seq !in 0L..0xffffffffL || ch !in 1..CHANNELS || dbm !in -127..-1) return
        val deauth = if (subtype == "DEAUTH") 1 else if (subtype == "DISASSOC") 0 else return
        val difference = (seq - lastSequence) and 0xffffffffL
        if (lastSequence >= 0 && (difference == 0L || difference > 0x7fffffffL)) return
        lastSequence = seq
        val second = now / 1000L
        val i = ((second % SECONDS)*CHANNELS).toInt() + ch - 1
        val old = ring[i]?.takeIf { it.second == second }
        ring[i] = EventBin(second, ch, (old?.deauth ?: 0) + deauth, (old?.disassoc ?: 0) + 1 - deauth,
            maxOf(old?.peakDbm ?: -128, dbm))
    }

    @Synchronized fun snapshot(now: Long): EventWindow {
        val second = now / 1000L
        val recent = lastStatus >= 0 && now - lastStatus in 0..12_000L
        return EventWindow(second, ring.filterNotNull().filter { second - it.second in 0L until SECONDS.toLong() },
            monitoring.takeIf { recent }, channel.takeIf { recent }, dropped.takeIf { recent })
    }
}
