package com.noorzzz.nhspectrum.data.models

import com.noorzzz.nhspectrum.data.wifi.WifiBandClassifier
import kotlin.math.abs

data class SpectrumSegment(val center: Int, val width: Int) {
    val low get() = center - width / 2
    val high get() = center + width / 2
}

// Android supplies the primary frequency separately from wide-channel centers.
// Keep a measured primary dot even if the vendor omitted the center frequency.
fun spectrumSegments(signal: WifiSignal): List<SpectrumSegment> {
    val primary = signal.frequency
    val width = signal.channelWidthMhz ?: return emptyList()
    if (!WifiBandClassifier.supportedChannelWidth(width) || RadioMetadata.channelFromFrequency(primary) == 0)
        return emptyList()
    if (width == 20) return listOf(SpectrumSegment(primary, width))
    val first = signal.centerMhz ?: return emptyList()
    val offset = abs(first.toLong() - primary)
    if (first <= 0 || offset > width / 2 - 10 || offset % 20 != 10L) return emptyList()
    val a = SpectrumSegment(first, width)
    val second = signal.secondCenterMhz ?: return listOf(a)
    if (width != 80 || second !in 5000..7125 || abs(second-first) <= 80 ||
        WifiBandClassifier.classify(first).band != WifiBandClassifier.classify(second).band) return listOf(a)
    return listOf(a, SpectrumSegment(second, 80))
}

data class SpectrumPeak(val primary: Int, val dbm: Int, val count: Int, val segments: List<SpectrumSegment>)

enum class SpectrumBand(val title: String, val frequencies: IntRange) {
    LOW("2.4 GHz", 2400..2500), HIGH("5 GHz", 5000..5900), SIX("6 GHz", 5925..7125)
}

fun spectrumPeaks(readings: List<WifiSignal>, band: SpectrumBand): List<SpectrumPeak> =
    readings.filter { it.frequency in band.frequencies && RadioMetadata.channelFromFrequency(it.frequency) > 0 &&
        RadioMetadata.validSignalDbm(it.rssi) != null }
        .groupBy { it.frequency to spectrumSegments(it) }
        .map { (key, group) -> SpectrumPeak(key.first, group.maxOf { it.rssi }, group.size, key.second) }
        .sortedBy { it.primary }

fun spectrumRange(peaks: List<SpectrumPeak>, band: SpectrumBand): IntRange {
    val bounds = band.frequencies
    if (peaks.isEmpty() || band == SpectrumBand.LOW) return bounds
    val edges = peaks.flatMap { p -> listOf(p.primary) + p.segments.flatMap { listOf(it.low, it.high) } }
    val left = edges.min() - 20
    val right = edges.max() + 20
    val pad = ((180 - (right - left)) / 2).coerceAtLeast(0)
    return maxOf(bounds.first, left-pad)..minOf(bounds.last, right+pad)
}
