package com.noorzzz.nhspectrum.data.models

import org.junit.Assert.*
import org.junit.Test

class AccessoryMeterTest {
    private val owner = BleSignal("mine","test","",-80,lastSeen=5000,paired=true)
    @Test fun smoothingDoesNotTurnReplayedSignalsIntoMoreSamples() {
        val first = AccessoryMeter.update(null,owner,5001)!!
        assertSame(first,AccessoryMeter.update(first,owner,5002))
        val closer = owner.copy(rssi=-40,lastSeen=6000)
        val next = AccessoryMeter.update(first,closer,6050)!!
        assertTrue(next.change > 0)
        assertTrue(next.power in -79..-41)
        assertTrue(pairedCueInterval(closer.copy(rssi=next.power),6050)!! < pairedCueInterval(owner,5001)!!)
        assertNull(AccessoryMeter.update(next,closer,9001))
        assertNull(AccessoryMeter.update(next,closer.copy(paired=false),6010))
    }

    @Test fun boundedHistoryResetsForAnotherAccessory() {
        var history: AccessoryMeter? = null
        repeat(80) { i ->
            val t = 5000L+i*200
            history = AccessoryMeter.update(history,owner.copy(lastSeen=t),t)
        }
        assertEquals(20,history!!.levels.size)
        val other = owner.copy(id="other",lastSeen=21000)
        assertEquals(1,AccessoryMeter.update(history,other,21000)!!.levels.size)
    }
}
