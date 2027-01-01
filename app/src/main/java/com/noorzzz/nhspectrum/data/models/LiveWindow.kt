package com.noorzzz.nhspectrum.data.models

/** Phone observation age limits. The session counters live outside this window. */
internal object LiveWindow {
    const val WIFI = 12_000L
    const val BLE = 6_000L
    const val CELL = 20_000L

    fun wifiBatch(rows: List<WifiSignal>, now: Long): List<WifiSignal> = rows
        .filter { MeasurementTime.recent(it.lastSeen, now, WIFI) }
        .groupBy { it.bssid.lowercase() }.values.map { group -> group.maxBy { it.lastSeen } }
        .sortedByDescending { it.rssi }

    fun fresh(data: ScanSnapshot, now: Long) = ScanSnapshot(
        data.wifi.filter { MeasurementTime.recent(it.lastSeen, now, WIFI) },
        data.ble.filter { MeasurementTime.recent(it.lastSeen, now, BLE) },
        data.cell.filter { MeasurementTime.recent(it.lastSeen, now, CELL) },
        data.drones.filter { MeasurementTime.recent(it.lastSeen, now, BLE) }
    )
}
