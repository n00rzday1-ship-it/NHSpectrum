package com.noorzzz.nhspectrum

import com.noorzzz.nhspectrum.app.GuideAnswers
import com.noorzzz.nhspectrum.app.GuideFile
import com.noorzzz.nhspectrum.app.GuideProblem
import com.noorzzz.nhspectrum.data.models.*
import com.noorzzz.nhspectrum.hardware.EventWaterfall
import org.junit.Assert.*
import org.junit.Test

class LiveGuideTest {
    private val now = 200000L
    private fun ap(id: String, age: Long) = WifiSignal(id,"test",id,-61,2412,1,"2.4","",lastSeen=now-age)
    @Test fun batchDropsStaleFutureAndDuplicateRows() {
        val fresh = ap("a",100)
        assertEquals(listOf(fresh),LiveWindow.wifiBatch(listOf(ap("A",200),fresh,ap("b",12001),ap("c",-1)),now))
        assertEquals(emptyList<WifiSignal>(),LiveWindow.wifiBatch(emptyList(),now))
    }
    @Test fun disappearingAccessPointOnlyRemainsInCounts() {
        val session = SessionTotals()
        fun publish(vararg rows: WifiSignal): List<WifiSignal> {
            val batch = LiveWindow.wifiBatch(rows.toList(),now)
            batch.forEach { session.record(Source.WIFI,it.id) }
            return batch
        }
        publish(ap("a",12000),ap("b",2000))
        val current = publish(ap("b",500))
        assertEquals(listOf("b"),current.map { it.id })
        assertTrue(LiveWindow.fresh(ScanSnapshot(wifi=current),now+12000).wifi.isEmpty())
        assertEquals(2,session.counts.value[0].count)
    }
    @Test fun sourcesExpireSeparatelyWithoutAnotherScan() {
        val sample = ScanSnapshot(listOf(ap("a",0)),listOf(BleSignal("b","b","",-84,lastSeen=now)),
            listOf(CellSignal("c","LTE","",2,0,0,-90,0,lastSeen=now,registered=true)),
            listOf(DroneSignal("d","test",-70,now)))
        assertEquals(sample,LiveWindow.fresh(sample,now+6000))
        val first = LiveWindow.fresh(sample,now+6001)
        assertTrue(first.ble.isEmpty() && first.drones.isEmpty())
        assertEquals(1,first.wifi.size)
        assertEquals(1,LiveWindow.fresh(sample,now+20000).cell.size)
        assertEquals(ScanSnapshot(),LiveWindow.fresh(sample,now+20001))
    }
    @Test fun modelErrorsAreRejectedBeforeRuntime() {
        for (body in listOf("Access to model is restricted", "<html>", "version https://git-lfs", "LITERTLM")) {
            assertThrows(GuideProblem::class.java) { GuideFile.checkHeader(body.toByteArray(),100) }
        }
        GuideFile.checkHeader("LITERTLM".toByteArray(),2_000_000)
    }
    @Test fun builtInQuestionsAndWordBoundaries() {
        fun reply(q:String) = GuideAnswers.builtIn(q,"status",false)
        assertTrue(reply("what is ai")!!.contains("artificial intelligence"))
        assertTrue(reply("what is apk")!!.contains("Android Package"))
        assertTrue(reply("What is BLE?")!!.contains("Low Energy"))
        assertTrue(reply("എന്താണ് AI?")!!.contains("നിർമിത ബുദ്ധി"))
        assertTrue(reply("APK എന്താണ്?")!!.contains("Android"))
        assertTrue(reply("Does AI scan automatically?")!!.contains("separately"))
        assertNull(reply("What is a table?"))
        assertEquals("status",reply("Wi-Fi status"))
        assertTrue(reply("RSSI?")!!.contains("dBm"))
    }
    @Test fun helloDoesNotClearButBoardRestartResetsWindow() {
        val graph = EventWaterfall()
        graph.heartbeat(3000)
        graph.event(1000,23,"DEAUTH",6,-63)
        graph.heartbeat(5000)
        graph.event(1999,24,"DISASSOC",6,-73)
        assertEquals(1,graph.snapshot(2000).disassocByAge[1])
        assertEquals(1,graph.snapshot(2000).deauthByAge[1])
        graph.heartbeat(500)
        graph.event(3000,2,"DEAUTH",6,-48)
        val current = graph.snapshot(3000)
        assertEquals(1,current.deauth)
        assertEquals(0,current.disassoc)
        assertEquals(-48,current.peak)
    }
}
