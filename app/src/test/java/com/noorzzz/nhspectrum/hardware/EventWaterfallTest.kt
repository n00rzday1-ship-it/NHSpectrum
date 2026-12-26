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
}
