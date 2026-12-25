package com.noorzzz.nhspectrum.data.models

import org.junit.Assert.*
import org.junit.Test

class DisplayTest {
    private fun wifi(primary: Int, width: Int?, center: Int?, strength: Int = -60) =
        WifiSignal("sample", "", "", strength, primary, 0, "", "", channelWidthMhz = width, centerMhz = center)

    @Test fun neverInventWideChannelCenters() {
        assertEquals(listOf(SpectrumSegment(2412,20)), spectrumSegments(wifi(2412,20,null)))
        assertEquals(listOf(SpectrumSegment(5210,80)), spectrumSegments(wifi(5180,80,5210)))
        assertTrue(spectrumSegments(wifi(5180,80,null)).isEmpty())
        assertTrue(spectrumSegments(wifi(5180,80,5180)).isEmpty())
        assertTrue(spectrumSegments(wifi(5180,80,5500)).isEmpty())
        assertTrue(spectrumSegments(wifi(5180,null,5210)).isEmpty())
    }

    @Test fun splitChannelsStaySeparate() {
        val split = wifi(5180,80,5210).copy(secondCenterMhz = 5530)
        val peaks = spectrumPeaks(listOf(split), SpectrumBand.HIGH)
        assertEquals(listOf(SpectrumSegment(5210,80),SpectrumSegment(5530,80)), peaks.single().segments)
        val range = spectrumRange(peaks, SpectrumBand.HIGH)
        assertTrue(5170 in range && 5570 in range)
    }

    @Test fun groupsFrequenciesBySpanAndFiltersInvalidReadings() {
        val signals = listOf(wifi(5955,320,6105),wifi(5955,320,6105,-40),
            wifi(5955,20,null),wifi(2412,20,null),wifi(5962,20,null),wifi(5955,20,null,127))
        val peaks = spectrumPeaks(signals, SpectrumBand.SIX)
        assertEquals(2, peaks.size)
        val wide = peaks.single { it.count == 2 }
        assertEquals(-40, wide.dbm)
        assertEquals(320, wide.segments.single().width)
        val chart = spectrumRange(peaks, SpectrumBand.SIX)
        assertTrue(5945 in chart && 6265 in chart && 2412 !in chart)
        assertTrue(spectrumPeaks(signals, SpectrumBand.HIGH).isEmpty())
    }

    @Test fun soundRequiresFreshBondedAccessoryAndFollowsStrength() {
        val own = BleSignal("test", "", "", -70, lastSeen = 4000L, paired = true)
        assertTrue(pairedCueInterval(own, 4050)!! > pairedCueInterval(own.copy(rssi = -50), 4050)!!)
        assertNull(pairedCueInterval(own.copy(paired = false), 4050))
        assertNull(pairedCueInterval(own.copy(rssi = 127), 4050))
        assertNull(pairedCueInterval(own, 7001))
        assertNull(pairedCueInterval(own, 3999))
        assertNull(pairedCueInterval(null, 4050))
    }

    @Test fun frameCategoriesRejectMalformedAndUnsupportedData() {
        val single = ByteArray(27).apply { this[0] = 13; this[2] = 0x02 }
        assertEquals("Basic ID", RemoteFrame.category(single))
        assertNull(RemoteFrame.category(single.copyOf(26)))
        assertNull(RemoteFrame.category(single.copyOf(28)))
        assertNull(RemoteFrame.category(single.clone().apply { this[0] = 1 }))
        assertNull(RemoteFrame.category(single.clone().apply { this[2] = 0x72 }))
        val pack = ByteArray(55).apply { this[0] = 13; this[2] = 0xf2.toByte(); this[3] = 25; this[4] = 2 }
        assertEquals("Message pack · 2", RemoteFrame.category(pack))
        assertNull(RemoteFrame.category(pack.copyOf(54)))
        assertNull(RemoteFrame.category(pack.clone().apply { this[3] = 24 }))
        assertNull(RemoteFrame.category(null))
    }
}
