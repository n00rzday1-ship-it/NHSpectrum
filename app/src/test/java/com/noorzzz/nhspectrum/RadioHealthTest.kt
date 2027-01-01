package com.noorzzz.nhspectrum

import com.noorzzz.nhspectrum.app.GuideAnswers
import com.noorzzz.nhspectrum.data.models.*
import org.junit.Assert.*
import org.junit.Test

class RadioHealthTest {
    private val time = 100_000L
    private fun wifi(index: Int, name: String = "sample$index", power: Int = -45) =
        WifiSignal("w$index",name,"private$index",power,2412,1,"2.4 GHz","WPA2",lastSeen=time)
    private fun ble(index: Int) = BleSignal("b$index","label$index","hidden$index",-44,lastSeen=time)

    @Test fun displayBridgesRequestsButNeverRefreshesMeasurementTime() {
        val sample = ScanSnapshot(listOf(wifi(1)), listOf(ble(1)))
        assertEquals(sample,LiveWindow.display(sample,time+10_000,false))
        assertEquals(time,LiveWindow.display(sample,time+31_000,false).wifi.single().lastSeen)
        assertTrue(LiveWindow.display(sample,time+12_001,false).ble.isEmpty())
        assertTrue(LiveWindow.display(sample,time+36_001,false).wifi.isEmpty())
        assertEquals(1,LiveWindow.display(sample,time+61_000,true).wifi.size)
        assertEquals(ScanSnapshot(),LiveWindow.display(sample,time+66_001,true))
        assertEquals(ScanSnapshot(),LiveWindow.display(sample,time+1000,false,time+1))
        assertTrue(LiveWindow.wifiBatch(sample.wifi,time+31_000).isEmpty())
    }
    @Test fun failedAndCachedSweepsCannotEvictAnActiveBatch() {
        assertFalse(LiveWindow.replaceWifi(false,true,0))
        assertFalse(LiveWindow.replaceWifi(true,false,0))
        assertTrue(LiveWindow.replaceWifi(true,true,0))
        assertTrue(LiveWindow.replaceWifi(true,false,1))
    }
    @Test fun alertOnManyUniqueNamesAndRepeatedNameButNotRepeatedAddress() {
        val monitor = ActivityMonitor()
        monitor.wifi(time,List(42) { wifi(1) })
        assertTrue(monitor.tick(time).warnings().isEmpty())
        monitor.wifi(time+1000,List(15) { wifi(it) })
        assertTrue(monitor.tick(time+1000).warnings().single().contains("spam"))
        monitor.wifi(time+2000,List(15) { wifi(it,"test") })
        val data = monitor.tick(time+2000)
        assertTrue(data.warnings().single().contains("Name flood"))
        assertEquals(15,data.samples.last().levels.sum())
        assertFalse(data.toString().contains("private"))
        for (i in 3..14) monitor.tick(time+i*1000)
        assertTrue(monitor.tick(time+14000).warnings().isEmpty())
        monitor.clear()
        assertTrue(monitor.tick(time+15000).samples.isEmpty())
    }
    @Test fun advertisementWindowsIgnoreBondedMaskedAndDuplicateReports() {
        val monitor = ActivityMonitor()
        repeat(40) {
            monitor.advertisement(time,ble(2))
            monitor.advertisement(time,ble(it).copy(paired=true))
            monitor.advertisement(time,ble(it).copy(address="Not exposed by Android"))
        }
        for (i in 0..7) assertTrue(monitor.tick(time+i*1000).samples.isEmpty())
        assertEquals(1,monitor.tick(time+8000).samples.single().count)
        repeat(40) { monitor.advertisement(time+9000,ble(it)) }
        for (i in 9..15) monitor.tick(time+i*1000)
        val result = monitor.tick(time+16000)
        assertTrue(result.warnings().single().contains("BLE"))
        assertEquals(40,result.samples.last().count)
        monitor.resetBle()
        assertTrue(monitor.tick(time+17000).samples.isEmpty())
    }
    @Test fun lossNeedsRepeatedMeasuredDropsAfterBaselineAndCannotBeProvenBySilence() {
        val m = ActivityMonitor()
        for (i in 0..4) {
            val stamp = time+i*30000L
            m.wifi(stamp,if (i<3) List(9) { wifi(it) } else listOf(wifi(1,power=-82)))
            val view = m.tick(stamp)
            assertEquals(i==4,view.warnings().isNotEmpty())
            for (s in 1..29) m.tick(stamp+s*1000)
        }
        assertTrue(m.tick(time+200_000).warnings().isEmpty())
    }
    @Test fun possibleTwinNeedsOneRealNameTwoDifferentIdsAndOpenAndProtected() {
        val m = ActivityMonitor()
        val open = wifi(1,"Test").copy(security="OPEN")
        val secured = wifi(2,"Test")
        for (other in listOf(secured.copy(bssid=open.bssid), secured.copy(ssid="test"),
            secured.copy(security="Unknown"), secured.copy(security="OPEN"))) {
            m.wifi(time,listOf(open,other))
            assertTrue(m.tick(time).warnings().isEmpty())
        }
        m.wifi(time,listOf(open.copy(ssid="<hidden>"),secured.copy(ssid="<hidden>")))
        assertTrue(m.tick(time).warnings().isEmpty())
        m.wifi(time,listOf(open,secured))
        val phone=m.tick(time)
        assertTrue(phone.warnings().single().contains("Possible evil twin"))
        assertFalse(phone.toString().contains("Test"))
        val esp=RadioHealth(103,listOf(phone.samples.single().copy(second=103L,board=true)))
        val both=phone.combined(esp)
        assertTrue(both.warnings().single().startsWith("Phone + ESP32"))
        assertEquals(listOf(2,2),both.samples.map { it.count })
        assertTrue(both.copy(second=115).warnings().isEmpty())
        assertTrue(phone.combined(RadioHealth(220)).samples.isEmpty())
    }

    @Test fun concurrentPatternsStaySeparateAndRepeatedSourcesDoNotInflateCounts() {
        val phone=ActivitySample(40,false,18,-35,"BLE · Possible spam")
        val esp=phone.copy(board=true,second=43,count=25)
        val wifi=esp.copy(wifi=true,mixed=true,warning="Wi-Fi · Possible spam")
        val health=RadioHealth(45,listOf(phone,esp,wifi))
        assertEquals(3,health.warnings().size)
        assertTrue(health.warnings().any { it.contains("Phone + ESP32 · BLE") })
        assertTrue(health.warnings().none { it.contains("43 IDs") })
        assertEquals(3,health.copy(second=52).warnings().size)
        assertTrue(health.copy(second=52).warnings().none { it.contains("Phone") })
    }

    @Test fun logLabelsStayLocalAndSummaryUsesFixedVocabulary() {
        val sample = ScanSnapshot(listOf(wifi(1,"=untrusted"),wifi(2).copy(security="=untrusted")),
            listOf(ble(1)),drones=listOf(DroneSignal("rid-private","sensitive",-42,time)))
        val labels = LogLabels()
        val view = sample.logLines(0,labels)
        assertEquals(view,sample.logLines(0,labels))
        assertEquals(2,view.map { it.label }.distinct().size)
        assertFalse(view.toString().contains("private"))
        val csv = sample.summaryCsv()
        assertTrue(csv.contains("wifi,wpa2,1,-45"))
        assertTrue(csv.contains("rid,hints_in_ble,1,-42"))
        for (word in listOf("untrusted","hidden","private","sensitive",view.first().label)) assertFalse(csv.contains(word))
    }
    @Test fun guideAnswersRealQuestionsWithoutSendingStatus() {
        fun answer(text:String) = GuideAnswers.builtIn(text,"PRIVATE SCAN SUMMARY",false)!!
        assertTrue(answer("what is blutooth and who created this?").contains("Haartsen"))
        assertTrue(answer("what is blutooth").contains("short-range"))
        assertTrue(answer("full form wifi").contains("no official full form"))
        assertTrue(answer("how to stable my wifi signal").contains("router"))
        assertTrue(answer("How do I secure my Wi-Fi?").contains("WPA3"))
        assertTrue(answer("what is phishing?").contains("verification code"))
        assertTrue(answer("എന്താണ് വൈഫൈ?").contains("ബ്രാൻഡ്"))
        assertEquals("PRIVATE SCAN SUMMARY",answer("Scan status"))
        assertTrue(answer(GuideAnswers.contextual("Who created it?","What is blutooth?")).contains("Ericsson"))
        assertNull(GuideAnswers.builtIn("Compare Bluetooth with infrared","status",false))
    }
}
