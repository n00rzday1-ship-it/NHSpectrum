package com.noorzzz.nhspectrum.data.models

/** Input age and display lifetime are separate. Never advance a measurement's timestamp. */
internal object LiveWindow {
    const val WIFI = 12_000L
    const val BLE = 6_000L
    const val CELL = 20_000L
    const val BLE_DISPLAY = 12_000L
    fun period(economy: Boolean) = if (economy) 60 else 30
    fun wifiDisplay(economy: Boolean) = period(economy) * 1000L + 6000
    fun cellDisplay(economy: Boolean) = if (economy) 65_000L else CELL

    fun wifiBatch(rows: List<WifiSignal>, now: Long): List<WifiSignal> = rows
        .filter { MeasurementTime.recent(it.lastSeen, now, WIFI) }
        .groupBy { it.bssid.lowercase() }.values.map { group -> group.maxBy { it.lastSeen } }
        .sortedByDescending { it.rssi }

    // A successful empty sweep is meaningful. A failed or entirely cached notification is not.
    fun replaceWifi(updated: Boolean, emptySweep: Boolean, accepted: Int) =
        updated && (emptySweep || accepted > 0)

    fun fresh(data: ScanSnapshot, now: Long) = filtered(data,now,WIFI,BLE,CELL,0L)
    fun display(data: ScanSnapshot, now: Long, economy: Boolean, since: Long = 0L) =
        filtered(data, now, wifiDisplay(economy), BLE_DISPLAY, cellDisplay(economy), since)

    private fun filtered(data: ScanSnapshot, now: Long, wifi: Long, ble: Long, cell: Long, since: Long) = ScanSnapshot(
        data.wifi.filter { it.lastSeen >= since && MeasurementTime.recent(it.lastSeen, now, wifi) },
        data.ble.filter { it.lastSeen >= since && MeasurementTime.recent(it.lastSeen, now, ble) },
        data.cell.filter { it.lastSeen >= since && MeasurementTime.recent(it.lastSeen, now, cell) },
        data.drones.filter { it.lastSeen >= since && MeasurementTime.recent(it.lastSeen, now, ble) }
    )
}
