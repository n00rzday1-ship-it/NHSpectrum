package com.noorzzz.nhspectrum.hardware

import org.junit.Assert.*
import org.junit.Test

class EventWaterfallTest {
    @Test fun distinguishesTimeChannelAndFrameType() {
        val graph = EventWaterfall()
        graph.status(1000,"MONITOR",6,3)
        graph.event(1050,1,"DEAUTH",6,-70)
        graph.event(1100,2,"DEAUTH",6,-55)
        graph.event(1910,3,"DISASSOC",6,-60)
        graph.event(1990,4,"DEAUTH",1,-72)
        graph.event(2000,5,"DISASSOC",6,-71)
        val frame = graph.snapshot(2500)
        assertEquals(3,frame.deauth)
        assertEquals(2,frame.disassoc)
        assertEquals(-55,frame.peak)
        assertEquals(3,frame.bins.size)
        assertTrue(frame.bins.contains(EventBin(1,6,2,1,-55)))
        assertEquals(3L,frame.dropped)
        assertEquals(true,frame.monitoring)
    }

    @Test fun rejectsInvalidDuplicateOutOfOrderAndSimulatedFrames() {
        val graph = EventWaterfall()
        graph.event(100,23,"DEAUTH",0,-70)
        graph.event(100,24,"DEAUTH",15,-70)
        graph.event(100,25,"DEAUTH",1,127)
        graph.event(100,26,"LAB_SIMULATION",1,-60)
        graph.event(100,27,"DISASSOC",1,-63)
        graph.event(100,27,"DISASSOC",1,-63)
        graph.event(100,26,"DEAUTH",1,-63)
        assertEquals(listOf(EventBin(0,1,0,1,-63)), graph.snapshot(101).bins)
    }

    @Test fun noCumulativeCounterInflationAndNoStaleState() {
        val graph = EventWaterfall()
        repeat(10) { graph.status(0,"MONITOR",1,32) }
        assertTrue(graph.snapshot(1).bins.isEmpty())
        graph.event(9,0xffffffffL,"DEAUTH",1,-65)
        graph.event(10,0,"DEAUTH",1,-62)
        assertEquals(2,graph.snapshot(59_000).deauth)
        assertNull(graph.snapshot(12_001).monitoring)
        assertTrue(graph.snapshot(60_000).bins.isEmpty())
        graph.event(60_001,1,"DISASSOC",1,-90)
        assertEquals(1,graph.snapshot(60_002).disassoc)
        graph.reset()
        assertTrue(graph.snapshot(60_003).bins.isEmpty())
        assertNull(graph.snapshot(60_003).channel)
    }

    @Test fun clearKeepsLinkStateAndRateUsesTheBusiestSecondAcrossChannels() {
        val log = EventWaterfall()
        log.status(1000L,"MONITOR",1,2L)
        log.event(1000L,1L,"DEAUTH",1,-60)
        log.event(1100L,2L,"DEAUTH",2,-70)
        log.event(1200L,3L,"DISASSOC",2,-40)
        log.event(2300L,4L,"DEAUTH",1,-80)
        val window = log.snapshot(2500L)
        org.junit.Assert.assertEquals(2,window.peakRate)
        org.junit.Assert.assertEquals(mapOf(1 to -60, 2 to -40),window.channelPeaks)
        log.clearEvents()
        log.event(2500L,4L,"DEAUTH",1,-80)
        org.junit.Assert.assertEquals(0,log.snapshot(2700L).deauth)
        org.junit.Assert.assertEquals(true,log.snapshot(2700L).monitoring)
    }
}
