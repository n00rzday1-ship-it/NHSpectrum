package com.noorzzz.nhspectrum

import androidx.compose.foundation.layout.Column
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
        ui.onNodeWithText("No frames in this window").assertExists()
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
