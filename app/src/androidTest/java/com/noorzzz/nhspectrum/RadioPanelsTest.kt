package com.noorzzz.nhspectrum

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import com.noorzzz.nhspectrum.ui.screens.FieldPanel
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.noorzzz.nhspectrum.data.cellular.ModemPolicy
import com.noorzzz.nhspectrum.data.models.BleSignal
import com.noorzzz.nhspectrum.data.models.ScanSnapshot
import com.noorzzz.nhspectrum.data.models.WifiSignal
import com.noorzzz.nhspectrum.ui.screens.RadioDetails
import com.noorzzz.nhspectrum.ui.screens.RadarCounters
import com.noorzzz.nhspectrum.data.models.SeenCount
import com.noorzzz.nhspectrum.hardware.EventWaterfall
import com.noorzzz.nhspectrum.ui.screens.AccessoryLocator
import com.noorzzz.nhspectrum.ui.screens.CellSummary
import com.noorzzz.nhspectrum.ui.screens.WaterfallChart
import com.noorzzz.nhspectrum.ui.theme.NHSpectrumTheme
import org.junit.Rule
import org.junit.Test

/** Local fixtures only. Nothing is transmitted or injected into the actual scan repository. */
class RadioPanelsTest {
    @get:Rule val ui = createComposeRule()

    @Test fun radarCardsKeepTotalsWhileFilteringAndLosingLiveReadings() {
        val totals = listOf(SeenCount(70), SeenCount(294), SeenCount(7), SeenCount(0))
        var live by mutableStateOf(intArrayOf(2,289,2,0))
        var filter by mutableIntStateOf(-1)
        ui.setContent {
            NHSpectrumTheme {
                Column(Modifier.testTag("radar-counters").background(com.noorzzz.nhspectrum.ui.theme.Bg).padding(12.dp)) {
                    RadarCounters(totals,live,filter) { filter=it }
                }
            }
        }
        fun card(title: String, total: String, now: Int) =
            ui.onNode(hasText(title) and hasText(total) and hasText("Now $now") and hasClickAction())
        card("WI-FI","70",2).assertIsDisplayed()
        card("BLE","294",289).assertIsDisplayed()
        card("CELL","7",2).assertIsDisplayed()
        card("DRONE","0",0).assertIsDisplayed()
        ui.onAllNodesWithText("Seen", substring=true, useUnmergedTree=true).assertCountEquals(0)
        val bitmap = ui.onNodeWithTag("radar-counters").captureToImage().asAndroidBitmap()
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.openFileOutput("radar-partial.png",android.content.Context.MODE_PRIVATE).use {
            org.junit.Assert.assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it))
        }
        ctx.getFileStreamPath("radar-partial.png").renameTo(ctx.getFileStreamPath("radar-check.png"))
        card("BLE","294",289).performClick()
        card("BLE","294",289).assertIsSelected()
        card("WI-FI","70",2).assertIsDisplayed()
        ui.runOnIdle { live = IntArray(4) }
        card("BLE","294",0).assertIsSelected().performClick()
        card("BLE","294",0).assertIsNotSelected()
        card("WI-FI","70",0).assertIsDisplayed()
        card("CELL","7",0).assertIsDisplayed()
    }

    @Test fun phoneActivityShowsWarningsWithoutUsbAndAllowsInspectingGaps() {
        val monitor = com.noorzzz.nhspectrum.data.models.ActivityMonitor()
        monitor.wifi(60_000L, List(17) {
            WifiSignal("w$it","Test $it","test$it",-44,2412,1,"2.4","WPA2")
        })
        val state = monitor.tick(60_000L)
        ui.setContent {
            NHSpectrumTheme { Column { com.noorzzz.nhspectrum.ui.screens.ActivityChart(state) } }
        }
        ui.onNodeWithText("This pattern alone",substring=true).assertIsDisplayed()
        val chart = ui.onNodeWithContentDescription("Advertisement counts by received strength and time")
        chart.performTouchInput { click(center) }
        ui.onNodeWithText("No samples in this row.").assertExists()
        chart.performTouchInput { click(Offset(width/4f,2f)) }
        ui.onNodeWithText("peak -44 dBm",substring=true).assertExists()
    }

    @Test fun boardWindowsRequireLiveMatchingStatusAndConsistentHistogram() {
        val bridge=com.noorzzz.nhspectrum.hardware.BoardActivity()
        fun status(id:Int,phase:String) = org.json.JSONObject().put("v",1).put("type","status")
            .put("seq",id).put("uptime_ms",id*1000).put("phase",phase).put("ble_ready",true)
            .put("wifi_scan_state",if (phase=="STOPPED") "STOPPED" else "MONITOR").put("wifi_channel",6)
        fun window(id:Int) = org.json.JSONObject().put("v",1).put("type","radio_window")
            .put("seq",id).put("uptime_ms",id*1000).put("source","wifi").put("channel",6)
            .put("count",14).put("peak",-44).put("flags",5)
            .put("levels",org.json.JSONArray(List(20) { if (it==15) 14 else 0 }))
        fun size(n:Int) = org.junit.Assert.assertEquals(n,bridge.snapshot(60_000).samples.size)
        bridge.accept(60_000,window(2))
        size(0)
        bridge.accept(60_000,status(1,"WIFI"))
        for (bad in listOf(window(2).put("channel",2),window(2).put("simulated",true),
            window(2).put("peak",-85),window(2).put("count",12),window(2).put("count",14.1),
            window(2).put("flags",9),window(2).put("levels",org.json.JSONArray()))) bridge.accept(60_000,bad)
        size(0)
        repeat(2) { bridge.accept(60_000,window(2)) }
        size(1)
        bridge.accept(60_000,status(3,"BLE"))
        val ble=window(4).put("source","ble").put("channel",0)
        bridge.accept(60_000,ble)
        size(1)
        bridge.accept(60_000,ble.put("flags",2))
        size(2)
        org.junit.Assert.assertTrue(bridge.snapshot(72_001).samples.isEmpty())
        bridge.accept(60_000,status(5,"STOPPED"))
        size(0)
        bridge.accept(60_000,status(6,"WIFI"))
        bridge.accept(60_000,window(7))
        size(1)
        bridge.accept(60_000,status(1,"WIFI"))
        size(0)
        bridge.accept(60_000,window(2))
        bridge.clearHistory()
        bridge.accept(60_000,window(2))
        size(0)
    }

    @Test fun combinedActivityRendersSeparateReceiverLanesAndOneWarning() {
        val rows = mutableListOf<com.noorzzz.nhspectrum.data.models.ActivitySample>()
        for (i in 0..29) for (lane in 0..3) {
            if ((i%3==1 && lane==2) || (i%2==0 && lane==3)) continue
            val center = 8+lane+((i/4+lane)%3)
            val height = if (lane==1 && i%7==0) 6 else 3+(i*7+lane)%3
            val bins = List(20) { n ->
                val d=kotlin.math.abs(n-center)
                if (d>height) 0 else 1 shl (height-d)
            }
            rows.add(com.noorzzz.nhspectrum.data.models.ActivitySample(
                120L-i*4, lane<2, bins.sum(), -120+(center+height)*5, levels=bins,
                board=lane%2==1, mixed=i==0 && lane<2))
        }
        val state=com.noorzzz.nhspectrum.data.models.RadioHealth(120,rows,"Wi-Fi · CH 6")
        ui.setContent {
            NHSpectrumTheme {
                Column(Modifier.testTag("combined-check").background(com.noorzzz.nhspectrum.ui.theme.Bg).padding(12.dp)) {
                    FieldPanel("Wi-Fi & BLE · Test data") {
                        com.noorzzz.nhspectrum.ui.screens.ActivityChart(state)
                    }
                }
            }
        }
        ui.onNodeWithText("Phone + ESP32 · Possible evil twin",substring=true).assertIsDisplayed()
        ui.onAllNodesWithText("ESP32").assertCountEquals(2)
        ui.onNodeWithContentDescription("Latest ID counts by signal strength").assertIsDisplayed()
        ui.onNodeWithText("190 · 0s").assertExists()
        val bitmap=ui.onNodeWithTag("combined-check").captureToImage().asAndroidBitmap()
        val ctx=androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.openFileOutput("activity-partial.png",android.content.Context.MODE_PRIVATE).use {
            org.junit.Assert.assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it))
        }
        ctx.getFileStreamPath("activity-partial.png").renameTo(ctx.getFileStreamPath("activity-check.png"))
    }

    @Test fun simFreeNeighborIsVisibleWithoutPhonePermission() {
        val reading = ModemPolicy.reading("GSM","","",null,false,-85,"RSSI",1000,1000,cid=7)!!
        ui.setContent {
            NHSpectrumTheme {
                CellSummary(listOf(reading),true,true,"All radios · no visible SIM") { }
            }
        }
        ui.onNodeWithText("All radios · no visible SIM").assertIsDisplayed()
        ui.onNodeWithText("1 neighbor",substring=true).assertIsDisplayed()
        ui.onNodeWithText("Allow SIM labels").assertHasClickAction()
    }

    @Test fun waterfallCanInspectAnOlderEventAndClearExpiredMarks() {
        val graph = EventWaterfall()
        graph.status(60_000,"MONITOR",6,0)
        graph.event(30_000,1,"DISASSOC",6,-75)
        graph.event(60_000,2,"DEAUTH",6,-54)
        var frame by mutableStateOf(graph.snapshot(60_000))
        ui.setContent { NHSpectrumTheme { Column { WaterfallChart(frame) } } }
        ui.onNodeWithText("Channels").performClick()
        val plot = ui.onNodeWithContentDescription("Last minute, 1 deauth and 1 disassociation frames")
        plot.assertIsDisplayed()
        ui.onNodeWithText("CH 6 · -54 dBm",substring=true).assertExists()
        plot.performTouchInput {
            val x = 34.dp.toPx() + (width - 66.dp.toPx()) * 5.5f / 14f
            val y = 24.dp.toPx() + (height - 24.dp.toPx()) * 30.5f / 60f
            click(Offset(x,y))
        }
        ui.onNodeWithText("CH 6 · -75 dBm",substring=true).assertExists()
        ui.runOnIdle { frame = graph.snapshot(121_000) }
        ui.onNodeWithText("No events in the last minute.").assertExists()
    }

    @Test fun redBurstUsesReceivedFramesAndPeakPerSecond() {
        val graph = EventWaterfall()
        repeat(45) { graph.event(60_000, it.toLong(), "DEAUTH", 6, -52) }
        graph.event(59_000, 45L, "DEAUTH", 1, -40)
        ui.setContent { NHSpectrumTheme { Column { WaterfallChart(graph.snapshot(60_000)) } } }
        ui.onNodeWithText("46 deauth · 3 s").assertExists()
        ui.onNodeWithText("Peak 45/s").assertExists()
    }

    @Test fun waterfallScreenshotShowsChannelColorAndActivity() {
        // Deterministic rendering fixture only. No device or actual scan data.
        val graph = EventWaterfall()
        graph.status(60_000L, "MONITOR", 6, 0)
        var sequence = 1L
        for (second in 1L..60L) {
            if (second in 9L..17L || second in 28L..33L || second in 53L..60L) {
                repeat(1 + (second*7 % 29).toInt()) {
                    graph.event(second*1000L, sequence++, "DEAUTH", 6, -52)
                }
            }
            if (second%5L == 0L) graph.event(second*1000L, sequence++, "DISASSOC", 6, -55)
            if (second in 39L..46L) graph.event(second*1000L, sequence++, "DISASSOC", 11, -68)
            if (second in 3L..6L) graph.event(second*1000L, sequence++, "DEAUTH", 1, -72)
        }
        val frame = graph.snapshot(60_000)
        ui.setContent {
            NHSpectrumTheme {
                Column(Modifier.testTag("event-check").background(com.noorzzz.nhspectrum.ui.theme.Bg).padding(12.dp)) {
                    FieldPanel("Deauth waterfall · Test data") { WaterfallChart(frame) }
                }
            }
        }
        val bitmap = ui.onNodeWithTag("event-check").captureToImage().asAndroidBitmap()
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        context.openFileOutput("waterfall-partial.png", android.content.Context.MODE_PRIVATE).use {
            org.junit.Assert.assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it))
        }
        context.getFileStreamPath("waterfall-partial.png").renameTo(context.getFileStreamPath("waterfall-check.png"))
    }

    @Test fun firmwareOpensTheProjectSiteWithoutUsb() {
        val opened = mutableListOf<String>()
        val handler = object : androidx.compose.ui.platform.UriHandler {
            override fun openUri(uri: String) { opened.add(uri) }
        }
        ui.setContent {
            CompositionLocalProvider(androidx.compose.ui.platform.LocalUriHandler provides handler) {
                com.noorzzz.nhspectrum.ui.screens.WebFlasherButton()
            }
        }
        ui.onNodeWithText("Firmware").performClick()
        ui.runOnIdle { org.junit.Assert.assertEquals(listOf("https://n00rzday1-ship-it.github.io/NHSpectrum/"), opened) }
    }

    @Test fun explicitHintsAndUnknownNamesKeepTheirSource() {
        val wifi = com.noorzzz.nhspectrum.ui.screens.RadioIcon.WIFI
        val ble = com.noorzzz.nhspectrum.ui.screens.RadioIcon.BLE
        for ((name,expected) in listOf("Office-TV" to "TV","Mesh 2" to "MESH","Car Kit" to "VEHICLE",
            "My Watch" to "WEARABLE","BT Headset" to "HEADSET","Printer" to "PRINTER")) {
            for (fallback in listOf(wifi, ble)) {
                org.junit.Assert.assertEquals(expected, com.noorzzz.nhspectrum.ui.screens.iconHint(name,fallback).name)
            }
        }
        org.junit.Assert.assertEquals(wifi, com.noorzzz.nhspectrum.ui.screens.iconHint("Carpet",wifi))
        org.junit.Assert.assertEquals(ble, com.noorzzz.nhspectrum.ui.screens.iconHint("",ble))
    }

    @Test fun mutedLocatorHasVisibleSignalAndCloses() {
        ui.setContent {
            var open by remember { mutableStateOf(true) }
            val sample = remember { BleSignal("personal","My watch","",-68,paired=true) }
            NHSpectrumTheme {
                if (open) AccessoryLocator(sample,false,{}, { open = false })
            }
        }
        ui.onNodeWithText("My watch").assertIsDisplayed()
        ui.onNodeWithText("-68 dBm").assertExists()
        ui.onNodeWithText("Stop locating").performClick()
        ui.onNodeWithText("My watch").assertDoesNotExist()
    }

    @Test fun wifiDetailsExposeBeepAndPauseOnExpiredSamples() {
        val ap = WifiSignal("test","Home","aa:bb:cc:dd:ee:01",-68,5180,36,"5 GHz","WPA2",lastSeen=1)
        ui.setContent {
            NHSpectrumTheme { RadioDetails(ScanSnapshot(wifi=listOf(ap)),"wtest",true,{}) {} }
        }
        ui.onNodeWithText("Signal beep").performClick()
        ui.onNodeWithText("Sound paused.",substring=true).assertExists()
        ui.onNodeWithText("Test beep").performScrollTo().assertHasClickAction()
        ui.onNodeWithText("Stop listening").performClick()
        ui.onNodeWithText("Signal beep").assertExists()
    }

    @Test fun unpairedBleCellAndRemoteIdHaveTheSameSoundControl() {
        val now = System.currentTimeMillis()
        val cell = ModemPolicy.reading("LTE","Example","40499",1,true,-91,"RSRP",now,now,cid=7)!!
        val snapshot = ScanSnapshot(
            ble=listOf(BleSignal("one","BLE test","",-65,lastSeen=now)),
            cell=listOf(cell),
            drones=listOf(com.noorzzz.nhspectrum.data.models.DroneSignal("rid","Remote ID",-58,now)))
        var key by mutableStateOf("bone")
        ui.setContent { NHSpectrumTheme { RadioDetails(snapshot,key,false,{}) {} } }
        for (entry in listOf("bone","c"+cell.id,"drid")) {
            ui.runOnIdle { key = entry }
            ui.onNodeWithText("Signal beep").performClick()
            ui.onNodeWithText("Signal beeps").assertExists()
            ui.onNodeWithText("Stop listening").performClick()
        }
    }
}
