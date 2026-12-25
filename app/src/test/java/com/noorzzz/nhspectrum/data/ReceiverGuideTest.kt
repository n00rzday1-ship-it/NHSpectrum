package com.noorzzz.nhspectrum.data

import com.noorzzz.nhspectrum.data.models.*
import org.junit.Assert.*
import org.junit.Test

class ReceiverGuideTest {
    @Test fun pinOnRightRotatesToFrontWhenTurningEast() {
        val pin = guide(Waypoint(0.0,0.0), Waypoint(0.0,0.001), 6f)
        assertEquals(111.195, pin.distance, .01)
        assertEquals(90.0, relativeBearing(pin.bearing,0.0), .001)
        assertEquals(0.0, relativeBearing(pin.bearing,90.0), .001)
        assertEquals(270.0, relativeBearing(pin.bearing,180.0), .001)
    }

    @Test fun crossingInternationalDateLineUsesShortPath() {
        val result = guide(Waypoint(0.0,179.999), Waypoint(0.0,-179.999), 5f)
        assertEquals(222.39, result.distance, .05)
        assertEquals(90.0, result.bearing, .001)
        assertEquals(2.0, relativeBearing(1.0,359.0), .001)
    }

    @Test fun coincidentPinHasZeroDistance() {
        val here = Waypoint(9.0,76.0)
        assertEquals(0.0, guide(here,here,4f).distance,.01)
    }

    @Test fun radiusIsBoundedAndUnknownRendersSeparately() {
        assertTrue(strengthRadius(-50,false) < strengthRadius(-92,false))
        assertTrue(strengthRadius(-92,true) < strengthRadius(-92,false))
        assertTrue(strengthRadius(null,true) > strengthRadius(-150,true))
        assertTrue(strengthRadius(-160,true) < 1)
    }

    @Test fun crowdedIconsKeepTheirStrengthAndNeverOverlap() {
        val distances = List(512) { if (it < 80) .22f else .22f + (it%68) / 100f }
        val pages = arrangeRings(distances, 112f)
        assertEquals(distances.indices.toList(), pages.flatten().map { it.index })
        for (page in pages) {
            assertTrue(page.size in 1..16)
            for (p in page) {
                assertEquals(distances[p.index] * 112f, kotlin.math.hypot(p.x, p.y), .001f)
                for (other in page) if (p != other) {
                    assertTrue(kotlin.math.hypot(p.x - other.x, p.y - other.y) >= 39.99f)
                }
            }
        }
        assertTrue(arrangeRings(emptyList(), 112f).single().isEmpty())
    }
}
