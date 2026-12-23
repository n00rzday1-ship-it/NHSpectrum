package com.noorzzz.nhspectrum.data.models

/** A device clock sample, never a receipt-time substitute for an unknown measurement. */
object MeasurementTime {
    fun epoch(sampleMs: Long, elapsedMs: Long, nowMs: Long, limitMs: Long): Long? {
        if (sampleMs <= 0 || sampleMs > elapsedMs) return null
        val age = elapsedMs - sampleMs
        return if (age > limitMs || age >= nowMs) null else nowMs - age
    }

    fun recent(sampleMs: Long, nowMs: Long, limitMs: Long = 120_000L) =
        sampleMs > 0 && sampleMs <= nowMs && nowMs - sampleMs <= limitMs
}

data class ChannelFrame(val timeMs: Long, val peaksDbm: Map<Int, Int>)

/** Aggregate a single Android batch. No SSIDs, addresses, coordinates, or interpolated bins. */
object ChannelHistory {
    const val LIMIT = 24

    fun append(previous: List<ChannelFrame>, batch: List<WifiSignal>): List<ChannelFrame> {
        val watermark = previous.lastOrNull()?.timeMs ?: 0L
        val fresh = batch.filter {
            it.lastSeen > watermark && RadioMetadata.channelFromFrequency(it.frequency) > 0 &&
                RadioMetadata.validSignalDbm(it.rssi) != null
        }
        if (fresh.isEmpty()) return previous
        val peaks = fresh.groupBy { it.frequency }.mapValues { (_, readings) -> readings.maxOf { it.rssi } }
        return (previous + ChannelFrame(fresh.maxOf { it.lastSeen }, peaks)).takeLast(LIMIT)
    }

    fun csv(frames: List<ChannelFrame>): String = buildString {
        appendLine("batch_latest_epoch_ms,primary_frequency_mhz,peak_rssi_dbm")
        for (frame in frames) for ((mhz, dbm) in frame.peaksDbm.toSortedMap()) {
            appendLine("${frame.timeMs},$mhz,$dbm")
        }
    }
}
