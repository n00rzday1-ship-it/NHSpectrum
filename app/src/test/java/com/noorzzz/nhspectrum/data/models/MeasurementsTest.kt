package com.noorzzz.nhspectrum.data.models

import org.junit.Assert.*
import org.junit.Test

class MeasurementsTest {
    private fun wifi(time: Long, power: Int, mhz: Int = 2412) =
        WifiSignal("private", "test-network", "test-address", power, mhz, 1, "", "", lastSeen = time)

    @Test fun respectsDeviceClockAndRejectsMissingOldOrFutureSamples() {
        assertEquals(990L, MeasurementTime.epoch(90, 100, 1000, 10))
        for (stamp in listOf(0L, -1L, 89L, 101L, Long.MAX_VALUE))
            assertNull(MeasurementTime.epoch(stamp, 100, 1000, 10))
        assertFalse(MeasurementTime.recent(101, 100))
        assertFalse(MeasurementTime.recent(0, 100))
    }

    @Test fun keepsPeakPerFrequencyAndRejectsReplay() {
        val readings = listOf(wifi(1,-80), wifi(2,-57), wifi(2,-75,5180), wifi(2,127), wifi(2,-12,2413))
        val data = ChannelHistory.append(emptyList(), readings)
        assertEquals(mapOf(2412 to -57, 5180 to -75), data.single().peaksDbm)
        assertSame(data, ChannelHistory.append(data, readings))
        val next = ChannelHistory.append(data, readings + wifi(3,-77))
        assertEquals(mapOf(2412 to -77), next.last().peaksDbm)
        assertEquals("batch_latest_epoch_ms,primary_frequency_mhz,peak_rssi_dbm\n2,2412,-57\n2,5180,-75\n3,2412,-77\n",
            ChannelHistory.csv(next))
    }

    @Test fun historyIsBounded() {
        var frames = emptyList<ChannelFrame>()
        repeat(100) { frames = ChannelHistory.append(frames, listOf(wifi(it + 1L, -55))) }
        assertEquals(24, frames.size)
        assertEquals(77L, frames.first().timeMs)
    }

    @Test fun noRoundedChannelsOrUnknownOpenNetworks() {
        for (f in listOf(2413, 5000, 5181, 5956, 60000)) assertEquals(0, RadioMetadata.channelFromFrequency(f))
        assertEquals("Unknown", RadioMetadata.securityFromCapabilities(""))
        assertEquals("Unknown", RadioMetadata.securityFromCapabilities("[OTHER][ESS]"))
        assertEquals("WPA3-Enterprise", RadioMetadata.securityFromCapabilities("[WPA3-EAP-CCMP]"))
        assertEquals("WPA2-PSK", RadioMetadata.securityFromCapabilities("[RSN-PSK-CCMP]"))
        assertEquals("WAPI", RadioMetadata.securityFromCapabilities("[WAPI-PSK-SMS4]"))
        assertEquals("CCMP · TKIP", RadioMetadata.ciphers("[WPA2-PSK-CCMP+TKIP]"))
    }
}
