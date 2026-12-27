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

    @Test fun onlyAssociatedWifiGetsLiveCues() {
        val ap = "aa:bb:cc:dd:ee:01"
        assertEquals(-54,connectedPower(ap,ap.uppercase(),-54))
        assertNull(connectedPower(ap,"aa:bb:cc:dd:ee:02",-46))
        assertNull(connectedPower(ap,null,-48))
        assertNull(connectedPower(ap,ap,-127))
        assertNull(connectedPower("02:00:00:00:00:00","02:00:00:00:00:00",-55))
        assertTrue(signalPeriod(-49) < signalPeriod(-78))
    }

    @Test fun signalSoundCoversAllTypesAndExpiresEvenIfTheRowIsCached() {
        val data = ScanSnapshot(
            wifi=listOf(WifiSignal("1","Home","",-58,2412,1,"2.4","",lastSeen=1000)),
            ble=listOf(owner.copy(paired=false,lastSeen=1000)),
            cell=listOf(CellSignal("1","LTE","",1,2,3,-96,-11,lastSeen=1000)),
            drones=listOf(DroneSignal("1","Hint",-61,1000)))
        for (key in listOf("w1","bmine","c1","d1")) {
            val level = data.levelFor(key)!!
            assertTrue(level.fresh(1100))
            assertFalse(level.fresh(999))
            assertFalse(level.fresh(1001 + level.lifetime))
        }
        assertNull(data.levelFor("bother"))
        assertTrue(signalPeriod(-88,true) < signalPeriod(-113,true))
    }
}
