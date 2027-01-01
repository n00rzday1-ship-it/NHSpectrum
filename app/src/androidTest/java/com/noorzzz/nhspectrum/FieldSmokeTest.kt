package com.noorzzz.nhspectrum

import android.content.Context
import com.noorzzz.nhspectrum.hardware.SerialLines
import com.noorzzz.nhspectrum.hardware.companionIdentity
import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.noorzzz.nhspectrum.data.wardrive.RadioCounts
import com.noorzzz.nhspectrum.data.wardrive.WardriveRecorder
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Runs on a clean, English, permission-free emulator. Never requires a live transmitter. */
class FieldSmokeTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun overview() {
        ui.waitUntil(timeoutMillis = 15000) {
            ui.onAllNodesWithText("Allow access").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Allow access").assertIsDisplayed()
        ui.onNodeWithText("RADAR PAUSED").assertExists()
        ui.onAllNodesWithText("Seen", substring = true, useUnmergedTree = true).assertCountEquals(0)
        ui.onAllNodesWithText("Now 0", useUnmergedTree = true).assertCountEquals(4)
        ui.onNodeWithText("Scan log").assertDoesNotExist()
        ui.onNodeWithText("LIVE OBSERVATIONS").assertDoesNotExist()
        ui.onAllNodesWithText("0", useUnmergedTree = true).assertCountEquals(4)
    }

    private fun tab(title: String) {
        ui.onNode(hasText(title) and hasClickAction()).performScrollTo().performClick()
        ui.waitForIdle()
    }

    @Test fun webFirmwareAndNewHeartbeatsRecognizeOnlyACompleteIdentity() {
        val old = """{"v":1,"type":"hello_ack","seq":1,"uptime_ms":250,"firmware":"huntware-wroom32-1.0.0","flash_size_bytes":4194304,"chip":"ESP32-WROOM-32","usb_bridge":"CH340-or-compatible-UART","capabilities":["self_test"]}"""
        val newer = old.replace("hello_ack","status").replace("1.0.0","1.0.1")
        for (frame in listOf(old, newer)) {
            val lines = SerialLines()
            val results = mutableListOf<String>()
            ("ets Jul 29\r\n" + frame + "\r\n").toByteArray().forEach { b ->
                lines.accept(byteArrayOf(b), { fail() }) { if (it.startsWith("{")) results.add(it) }
            }
            val profile = JSONObject(results.single()).companionIdentity()
            assertEquals(4194304, profile?.capacity)
            assertTrue(profile?.allowsWroomUpdate == true)
            assertNull(JSONObject(frame).put("v", 2).companionIdentity())
            assertNull(JSONObject(frame).put("type","self_test").companionIdentity())
            assertNull(JSONObject(frame).put("chip","other").companionIdentity())
        }
        assertNull(JSONObject("""{"type":"status","v":1,"uptime_ms":5000}""").companionIdentity())
    }

    @Test fun launcherUsesTheAdaptiveEmblem() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(R.mipmap.ic_launcher, context.applicationInfo.icon)
        val icon = context.getDrawable(context.applicationInfo.icon)
        assertTrue(icon is android.graphics.drawable.AdaptiveIconDrawable)
        val foreground = (icon as android.graphics.drawable.AdaptiveIconDrawable).foreground
        foreground.setBounds(0, 0, 1080, 1080)
        // The circle and all four ticks must fit the 66 dp safe area of a 108 dp layer.
        val bounds = (foreground as android.graphics.drawable.InsetDrawable).drawable!!.bounds
        assertEquals(540, bounds.centerX())
        assertEquals(540, bounds.centerY())
        assertTrue(bounds.width() in 700..720 && bounds.width() == bounds.height())
    }

    @Test fun coldLaunchNavigationAndRecreation() {
        overview()
        tab("SCAN")
        ui.onNodeWithText("Wi-Fi spectrum").performScrollTo().performClick()
        ui.onNodeWithText("Channel history").assertExists()
        ui.onNodeWithText("Export all bands · CSV").assertIsNotEnabled()
        tab("HARDWARE")
        ui.onNodeWithText("USB host").assertExists()
        ui.onNodeWithText("Open web flasher").performScrollTo().assertHasClickAction()
        ui.onNodeWithText("Copy link").assertHasClickAction()
        ui.onNodeWithText("Open console").performScrollTo().performClick()
        ui.onNodeWithText("Firmware").assertHasClickAction()
        ui.onNodeWithText("Detect ESP32").assertDoesNotExist()
        ui.onNodeWithTag("terminal-input").performTextInput("whoami")
        ui.onNodeWithText("Send").performClick()
        ui.onNodeWithText("operator · NHSpectrum app session").assertExists()
        ui.onNodeWithText("↑").performClick()
        ui.onNodeWithTag("terminal-input").assertTextContains("whoami")
        ui.onNodeWithText("/help").performClick()
        ui.onNodeWithText("Follow").assertExists()
        tab("SATELLITES")
        ui.onNodeWithText("LIVE GNSS SKY VIEW").assertExists()
        tab("HARDWARE")
        ui.onNodeWithText("Field guide").performScrollTo().performClick()
        ui.onNodeWithText("AI model").performClick()
        ui.onNodeWithText(".litertlm", substring = true).assertExists()
        ui.onNodeWithText("Done").performClick()
        ui.onNodeWithText("Scan status").performClick()
        ui.onNodeWithText("Phone scans are paused", substring = true).assertExists()
        tab("RADAR")
        ui.activityRule.scenario.recreate()
        overview()
    }

    @Test fun savedCountsSurviveRestartWithoutSavingIdentifiers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("counts_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val log = com.noorzzz.nhspectrum.data.repo.CountLog(prefs)
        val source = com.noorzzz.nhspectrum.data.models.SessionTotals()
        source.record(com.noorzzz.nhspectrum.data.models.Source.WIFI, "redacted-id")
        log.update(source.counts.value)
        log.update(source.counts.value)
        assertEquals(1, log.counts.value.first().count)
        assertTrue(prefs.all.values.all { it is Int || it is Boolean })
        val reopened = com.noorzzz.nhspectrum.data.repo.CountLog(prefs)
        assertEquals(1, reopened.counts.value.first().count)
        reopened.update(source.counts.value)
        assertEquals(2, reopened.counts.value.first().count)
        reopened.clear()
        assertTrue(prefs.all.isEmpty())
        assertTrue(reopened.counts.value.all { it.count == 0 })
    }

    @Test fun scanLogCanCancelClearAndReopenOnTheMap() {
        overview()
        tab("SETTINGS")
        ui.onNodeWithText("Scan log").performScrollTo().performClick()
        ui.onNodeWithText("Export counts CSV").assertHasClickAction()
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.onNodeWithText("Export counts CSV").assertHasClickAction()
        ui.onNodeWithText("Clear scan log").performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Clear scan log").performClick()
        ui.onNodeWithText("Pause and clear").performClick()
        tab("RADAR")
        overview()
        tab("MAP")
        ui.onNodeWithText("Scan log").performScrollTo().performClick()
        ui.onNodeWithText("Export counts CSV").assertExists()
        ui.onNodeWithText("Done").performClick()
        tab("SETTINGS")
        ui.onNodeWithText("Scan while the app is open").performScrollTo().assertIsOff().performClick()
    }

    @Test fun radarSpectrumAndBluetoothDiagnostics() {
        overview()
        ui.onNodeWithText("Start scan").assertDoesNotExist()
        ui.onNodeWithText("Wi-Fi spectrum").performScrollTo().performClick()
        ui.onNodeWithText("Channel history").assertExists()
        ui.onNodeWithText("Bluetooth").performScrollTo().performClick()
        ui.onNodeWithText("Paired on this phone").assertExists()
        ui.onNodeWithText("Find accessories").assertHasClickAction()
        ui.onNodeWithText("Remote ID").performScrollTo().performClick()
        ui.onNodeWithText("Remote ID · BLE").assertExists()
        ui.onNodeWithText("No compatible Remote ID frames received").assertExists()
        tab("SETTINGS")
        ui.onNodeWithText("Launch animation").performScrollTo().assertIsOn()
        val beeps = ui.onNodeWithText("Signal beeps for all radio types")
        beeps.performScrollTo().assertIsOn().performClick().assertIsOff()
        ui.onNodeWithText("Test beep").assertDoesNotExist()
        ui.activityRule.scenario.recreate()
        beeps.performScrollTo().assertIsOff().performClick().assertIsOn()
        ui.onNodeWithText("Test beep").assertExists()
        ui.onNodeWithText("Scan while the app is open").performScrollTo().performClick().assertIsOff()
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("Scan while the app is open").performScrollTo().assertIsOff().performClick().assertIsOn()
    }

    @Test fun cellControlsAndWaterfallWithoutHardware() {
        overview()
        ui.onNodeWithText("CELL").performClick()
        ui.onNodeWithText("Cellular reception").assertExists()
        ui.onNodeWithText("Allow cellular access").assertHasClickAction()
        tab("SCAN")
        ui.onNodeWithText("Cell").performScrollTo().performClick()
        ui.onNodeWithText("No recent cell readings").assertExists()
        tab("HARDWARE")
        ui.onNodeWithText("Deauth waterfall").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Read monitor status").assertIsNotEnabled()
        ui.onNodeWithText("Wi-Fi & BLE activity").performScrollTo().assertIsDisplayed()
        tab("SETTINGS")
        ui.onNodeWithText("Cellular · phone permission").performScrollTo().assertIsOn().performClick()
        tab("RADAR")
        ui.onNodeWithText("CELL").performClick()
        ui.onNodeWithText("Enable cellular").assertExists()
        tab("SETTINGS")
        ui.onNodeWithText("Cellular · phone permission").performScrollTo().assertIsOff().performClick()
    }

    @Test fun fontChoiceAndCredits() {
        overview()
        tab("SETTINGS")
        ui.onNodeWithText("Use cached map tiles only").assertDoesNotExist()
        ui.onNodeWithText("Hack Mono").performScrollTo().assertIsDisplayed().performClick()
        ui.onNodeWithText("Hack Mono").assertIsSelected()
        ui.onNodeWithText("NHSpectrum V.${BuildConfig.VERSION_NAME}").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Created by Noorzzz").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("System").performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
    }

    @Test fun mapPinSurvivesPauseAndNoLocationDoesNotRecord() {
        overview()
        tab("MAP")
        ui.onNodeWithText("Allow location").assertExists()
        ui.onNodeWithContentDescription("Current location").assertIsDisplayed().assertHasClickAction()
        ui.onNodeWithText("Start wardriving").assertIsNotEnabled()
        ui.onNodeWithText("JSON").assertIsNotEnabled()
        ui.onNodeWithText("GeoJSON").assertIsNotEnabled()
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.onNodeWithText("Recenter").assertDoesNotExist()
        ui.onNodeWithText("REQUESTING TILES", substring = true).assertDoesNotExist()
        ui.onNodeWithText("Pin center").assertIsEnabled()
        ui.onNodeWithTag("survey-map").performTouchInput {
            longClick(androidx.compose.ui.geometry.Offset(width*.48f,height*.36f), durationMillis = 950L)
        }
        ui.waitUntil(5000) { ui.onAllNodesWithText("Unpin").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Unpin").performScrollTo().performClick()
        ui.onNodeWithText("Pin center").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Destination pinned", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Destination pinned", substring = true).assertExists()
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.onNodeWithText("Unpin").assertExists()
        tab("RADAR")
    }

    @Test fun routeExportHasValidGeometryAndNoDeviceIdentifiers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val recorder = WardriveRecorder(context, "test_receiver_route")
        try {
            recorder.start()
            recorder.updateFix(1.0, 2.0, 4f, 1000L, counts = RadioCounts(3, 1, 0, 1, -50, -76))
            assertFalse(recorder.clearSession())
            val point = JSONObject(recorder.exportGeoJson()).getJSONArray("features")
            assertEquals(1, point.length())
            assertEquals("Point", point.getJSONObject(0).getJSONObject("geometry").getString("type"))
            recorder.updateFix(1.0001, 2.0, 4f, 3000L)
            recorder.updateFix(1.0002, 2.0, 40f, 5000L)
            recorder.stop()
            val survey = JSONObject(recorder.exportJson())
            assertEquals("nhspectrum.receiver.v2", survey.getString("schema"))
            val fixes = survey.getJSONArray("fixes")
            assertEquals(2, fixes.length())
            assertEquals(3, fixes.getJSONObject(0).getJSONObject("signals").getInt("wifi"))
            val signals = fixes.getJSONObject(0).getJSONObject("signals")
            assertEquals(-50, signals.getInt("wifi_peak_dbm"))
            assertEquals(1, signals.getInt("remote_id_hints_in_ble"))
            assertFalse(signals.has("cell_peak_dbm"))
            assertTrue(fixes.getJSONObject(1).isNull("signals"))
            assertFalse(survey.toString().contains("bssid"))
            val features = JSONObject(recorder.exportGeoJson()).getJSONArray("features")
            assertEquals(2, features.length())
            val props = features.getJSONObject(0).getJSONObject("properties")
            assertEquals(setOf("kind","accuracy_m","timestamp_ms","wifi_count","ble_count","cell_count"), props.keys().asSequence().toSet())
            assertEquals("LineString", features.getJSONObject(1).getJSONObject("geometry").getString("type"))
            assertTrue(recorder.clearSession())
            assertEquals(0, JSONObject(recorder.exportGeoJson()).getJSONArray("features").length())
        } finally { recorder.close() }
    }

    @Test fun guideSurvivesTabChangeAndRecreation() {
        overview()
        tab("HARDWARE")
        ui.onNodeWithText("Field guide").performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).performTextInput("what is apk")
        ui.onNodeWithText("Ask").performClick()
        ui.onNodeWithText("APK stands for",substring=true).assertExists()
        tab("SCAN")
        tab("HARDWARE")
        ui.onNodeWithText("Field guide").performScrollTo().performClick()
        ui.onNodeWithText("APK stands for",substring=true).assertExists()
        ui.activityRule.scenario.recreate()
        ui.waitUntil(15000L) { ui.onAllNodesWithText("APK stands for",substring=true).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Clear").performClick()
        ui.onNodeWithText("APK stands for",substring=true).assertDoesNotExist()
    }

    @Test fun slowWalkingRetainsStartAndIgnoresStationaryJitter() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val route = WardriveRecorder(context,"test_walk")
        try {
            route.start()
            for (i in 0..20) route.updateFix(0.0,i*0.00001,3f,1000L+i*1000L,1.1f,.3f)
            route.updateFix(0.0,0.000201,3f,22000L,0f,.3f)
            route.updateFix(0.0,0.5,3f,23000L,0f,.3f)
            route.stop()
            val data = route.state.value
            assertEquals(0.0,data.fixes.first().longitude,0.0)
            assertEquals(.0002,data.fixes.last().longitude,.000001)
            assertTrue(data.distanceMeters in 21.0..23.0)
            assertTrue(route.clearSession())
        } finally { route.close() }
    }

    @Suppress("DEPRECATION")
    @Test fun gpsRouteDrawsAfterSwitchingTabs() {
        if (androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("routeFixture") != "true") {
            overview()
            tab("MAP")
            ui.onNodeWithContentDescription("Phone GPS fix").assertDoesNotExist()
            ui.onNodeWithText("Start wardriving").assertIsNotEnabled()
            return
        }
        // Separate, disposable Android 15 AVD run. Never run against phone GPS.
        check(android.os.Build.MODEL.contains("sdk",ignoreCase=true) || android.os.Build.FINGERPRINT.contains("emulator") || android.os.Build.FINGERPRINT.contains("sdk"))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(android.location.LocationManager::class.java)!!
        val gps = android.location.LocationManager.GPS_PROVIDER
        manager.addTestProvider(gps,false,true,false,false,true,true,true,
            android.location.Criteria.POWER_LOW,android.location.Criteria.ACCURACY_FINE)
        try {
            manager.setTestProviderEnabled(gps,true)
            fun sample(lon: Double) {
                manager.setTestProviderLocation(gps,android.location.Location(gps).apply {
                    latitude = 0.0
                    longitude = lon
                    accuracy = 3f
                    elapsedRealtimeNanos = android.os.SystemClock.elapsedRealtimeNanos()
                    time = System.currentTimeMillis()
                })
            }
            ui.waitUntil(15000L) { ui.onAllNodesWithText("MAP").fetchSemanticsNodes().isNotEmpty() }
            tab("MAP")
            ui.onNodeWithText("Start wardriving").assertIsDisplayed()
            sample(0.0)
            ui.waitUntil(8000L) { ui.onAllNodesWithContentDescription("Phone GPS fix").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Start wardriving").performClick()
            ui.onNodeWithText("Start saved",substring=true).assertExists()
            Thread.sleep(1250)
            sample(.00025)
            ui.waitUntil(6000L) { ui.onAllNodesWithText("2 fixes",substring=true).fetchSemanticsNodes().isNotEmpty() }
            tab("SCAN")
            Thread.sleep(1250)
            sample(.00050)
            ui.waitUntil(6000L) { ui.onAllNodesWithText("3 fixes",substring=true).fetchSemanticsNodes().isNotEmpty() }
            tab("MAP")
            ui.onNodeWithContentDescription("Phone GPS fix").assertIsDisplayed()
            ui.onNodeWithText("3 fixes",substring=true).assertExists()
            Thread.sleep(650)
            val stop = ui.onNodeWithText("Stop recording").assertIsDisplayed()
            val tabBar = ui.onNode(hasText("MAP") and hasClickAction()).fetchSemanticsNode().boundsInRoot
            assertTrue("Stop overlaps navigation", stop.fetchSemanticsNode().boundsInRoot.bottom < tabBar.top)
            val image = ui.onRoot().captureToImage().asAndroidBitmap()
            val pixels = IntArray(image.width*image.height)
            image.getPixels(pixels,0,image.width,0,0,image.width,image.height)
            fun count(rgb: Int) = pixels.count { (it and 0xffffff) == rgb }
            assertTrue("Green hand pin missing", count(0x40DB61) > 100)
            assertTrue("Red route missing", count(0xE60C2D) > 250)
            context.openFileOutput("gps-check.png", Context.MODE_PRIVATE).use {
                image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
            stop.performClick()
        } finally { manager.removeTestProvider(gps) }
    }
}
