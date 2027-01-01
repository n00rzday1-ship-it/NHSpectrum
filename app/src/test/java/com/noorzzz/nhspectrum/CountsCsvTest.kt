package com.noorzzz.nhspectrum

import com.noorzzz.nhspectrum.data.models.*
import org.junit.Assert.*
import org.junit.Test

class CountsCsvTest {
    @Test fun onlyCountsLeaveTheAppAndRefreshDoesNotDoubleCount() {
        val totals = SessionTotals(1)
        totals.record(Source.WIFI,"private-A")
        totals.record(Source.WIFI,"private-a")
        totals.record(Source.BLE,"ble-anon-hidden")
        val scan = ScanSnapshot(wifi = listOf(WifiSignal("private","=sensitive","private-A",-60,2412,1,"","","",0L)))
        val csv = countsCsv(scan,totals.counts.value,totals.counts.value)
        assertEquals("category,live,seen_this_session,session_capped,logged_since_clear,logged_capped\r\nwifi,1,1,false,1,false\r\nble,0,0,false,0,false\r\n" +
            "cell_including_neighbors,0,0,false,0,false\r\nremote_id_hints_in_ble,0,0,false,0,false\r\n",csv)
        totals.record(Source.WIFI,"private-B")
        assertTrue(countsCsv(ScanSnapshot(),totals.counts.value,totals.counts.value).contains("wifi,0,1,true"))
        totals.reset()
        assertTrue(totals.counts.value.all { it == SeenCount() })
    }
}
