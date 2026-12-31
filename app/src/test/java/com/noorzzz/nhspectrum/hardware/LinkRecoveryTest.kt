package com.noorzzz.nhspectrum.hardware

import com.noorzzz.nhspectrum.data.models.*
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class LinkRecoveryTest {
    @Test fun boundedRetriesRecoverDelayedBoardAndStopOnIdentity() {
        val w = HelloWindow()
        w.restart(100)
        assertTrue(w.poll(100))
        assertFalse(w.poll(130))
        assertTrue(w.poll(750))
        w.finish("ready")
        assertFalse(w.poll(8500))
        w.restart(9000)
        assertEquals(5, (9000L..19000L step 100).count { w.poll(it) })
        assertFalse(w.onStatus(20000))
        assertTrue(w.onStatus(31000))
        assertFalse(w.onStatus(31001))
    }

    @Test fun ch340IdleTimeoutIsNotADisconnect() {
        var time = 0L
        assertEquals(0, readCh340(300, { true }, { time }, { fail() }) { time += 299; -1 })
        var tries = 0
        assertEquals(64, readCh340(300, { true }, { time }, {}) { if (++tries < 3) -1 else 64 })
        assertEquals(3, tries)
    }

    @Test fun ch340DetachAndRepeatFailureStopReads() {
        assertThrows(IOException::class.java) {
            readCh340(300, { false }, { 0L }, { fail() }) { -1 }
        }
        var reads = 0
        assertThrows(IOException::class.java) {
            readCh340(300, { true }, { 0L }, {}) { reads++; -1 }
        }
        assertEquals(3, reads)
    }

    @Test fun distinctSessionTotalsSurviveEmptyBatchesAndDoNotCountAnonymousSamples() {
        val totals = SessionTotals()
        val serving = CellSignal("a","LTE","",12,1,1,-89,-9,registered = true)
        repeat(2) {
            totals.record(Source.WIFI, "Ab")
            totals.record(Source.WIFI, "ab")
            totals.record(Source.BLE, null)
            totals.record(Source.BLE, "02:00:00:00:00:00")
            totals.record(Source.BLE, "BLE-ANON-987")
            totals.record(Source.BLE, "one")
            totals.record(Source.REMOTE_ID, "one")
            totals.cells(listOf(serving, serving.copy(id="b",cid=13,registered=false),
                serving.copy(id="c",signalOnly=true),serving.copy(id="d",cid=-1)))
            totals.cells(emptyList())
        }
        assertEquals(listOf(1,1,2,1), totals.counts.value.map { it.count })
        totals.reset()
        assertTrue(totals.counts.value.all { it.count == 0 })
    }

    @Test fun saturationIsExplicitAndDuplicatesDoNotTripIt() {
        val totals = SessionTotals(1)
        repeat(3) { totals.record(Source.BLE,"one") }
        assertEquals("1",totals.counts.value[1].toString())
        totals.record(Source.BLE,"two")
        assertEquals("1+",totals.counts.value[1].toString())
    }
}
