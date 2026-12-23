package com.noorzzz.nhspectrum.data.models

data class WifiSignal(
    val id: String,
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val frequency: Int,
    val channel: Int,
    val band: String,
    val security: String,
    val vendor: String = "Unknown",
    val ciphers: String = "Not reported",
    val lastSeen: Long = System.currentTimeMillis(),
    val channelWidthMhz: Int? = null
)

data class BleSignal(
    val id: String,
    val name: String,
    val address: String,
    val rssi: Int,
    val txPower: Int? = null,
    val lastSeen: Long = System.currentTimeMillis(),
    val manufacturerData: Map<Int, String> = emptyMap(),
    val serviceUuids: List<String> = emptyList(),
    val connectable: Boolean? = null
)

data class CellSignal(
    val id: String,
    val type: String,          // LTE / NR
    val operator: String,
    val cid: Long,
    val tac: Int,
    val pci: Int,
    val rsrp: Int,
    val rsrq: Int,
    val band: String = "",
    val lastSeen: Long = System.currentTimeMillis(),
    val channelNumber: Int = Int.MIN_VALUE,
    val registered: Boolean = false
)

data class DroneSignal(
    val id: String,
    val model: String,
    val rssi: Int,
    val lastSeen: Long
)

data class ScanSnapshot(
    val wifi: List<WifiSignal> = emptyList(),
    val ble: List<BleSignal> = emptyList(),
    val cell: List<CellSignal> = emptyList(),
    val drones: List<DroneSignal> = emptyList()
)
