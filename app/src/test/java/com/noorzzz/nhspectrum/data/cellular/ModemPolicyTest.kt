package com.noorzzz.nhspectrum.data.cellular

import org.junit.Assert.*
import org.junit.Test

class ModemPolicyTest {
    private val now = 200_000L
    private fun cell(slot: Int?, plmn: String, id: Long, serving: Boolean = true,
                     signal: Boolean = false, stamp: Long = now) =
        ModemPolicy.reading("LTE","",plmn,slot,serving,-78,"RSRP",stamp,now,id,
            area=Int.MAX_VALUE,sector=101,channel=1430,signalOnly=signal)!!

    @Test fun avoidsCountingTheSameCachedServingCellTwice() {
        val rows = listOf(cell(null,"40401",45),cell(1,"40401",45),cell(2,"40402",45),
            cell(1,"40401",-1,signal=true))
        val output = ModemPolicy.merge(rows,now)
        assertEquals(2,output.size)
        assertEquals(setOf(1,2),output.map { it.slot }.toSet())
        assertTrue(output.none { it.signalOnly })
    }

    @Test fun partialNeighborNeedsSomeIdentityButDoesNotRequireASim() {
        val neighbor = cell(null,"40403",Long.MAX_VALUE,false)
        assertEquals("Neighbor",neighbor.role)
        assertNull(neighbor.slot)
        assertEquals(-1L,neighbor.cid)
        assertEquals(-1,neighbor.tac)
        assertNull(ModemPolicy.reading("GSM","","",null,false,-90,"RSSI",now,now))
        assertNull(ModemPolicy.reading("LTE","","",null,false,Int.MAX_VALUE,"RSRP",now,now,cid=56))
    }

    @Test fun barsDoNotInventARegisteredCell() {
        val bars = cell(2,"40402",-1,signal=true)
        assertFalse(bars.registered)
        assertEquals("Signal only",bars.role)
        assertEquals(2,ModemPolicy.merge(listOf(cell(1,"40401",1),bars),now).size)
        assertEquals(0,ModemPolicy.merge(listOf(bars),now+120_001).size)
    }

    @Test fun acceptsLegacyRadioAndRejectsStaleOrFutureMeasurements() {
        for (radio in listOf("GSM","WCDMA","TD-SCDMA","LTE","NR 5G")) {
            fun sample(time: Long) = ModemPolicy.reading(radio,"carrier","40499",1,true,-98,
                "dBm",time,now,cid=55)
            assertEquals(radio,sample(now)?.type)
            assertNull(sample(now-120_001))
            assertNull(sample(now+1))
        }
    }
}
