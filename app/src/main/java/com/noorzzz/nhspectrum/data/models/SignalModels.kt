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
    val ciphers: String = "Not reported",
    val lastSeen: Long = System.currentTimeMillis(),
    val channelWidthMhz: Int? = null,
    val centerMhz: Int? = null,
    val secondCenterMhz: Int? = null,
    val standard: String? = null
)

data class BleSignal(
    val id: String,
    val name: String,
    val address: String,
    val rssi: Int,
    val txPower: Int? = null,
    val lastSeen: Long = System.currentTimeMillis(),
    val companyIds: List<Int> = emptyList(),
    val serviceUuids: List<String> = emptyList(),
    val connectable: Boolean? = null,
    val paired: Boolean = false,
    val extended: Boolean = false
)

data class CellSignal(
    val id: String,
    val type: String,
    val operator: String,
    val cid: Long,
    val tac: Int,
    val pci: Int,
    val powerDbm: Int,
    val rsrq: Int,
    val band: String = "",
    val lastSeen: Long = System.currentTimeMillis(),
    val channelNumber: Int = Int.MIN_VALUE,
    val registered: Boolean = false,
    val metric: String = "RSRP",
    val plmn: String = "",
    val slot: Int? = null,
    val signalOnly: Boolean = false
) {
    val role get() = when {
        signalOnly -> "Signal only"
        registered -> "Serving"
        else -> "Neighbor"
    }
    val heading get() = listOfNotNull(slot?.let { "SIM $it" }, operator.ifBlank { plmn }.ifBlank { null }, type)
        .joinToString(" · ")
}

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

/** The Cell view keeps every observation. Only current serving links belong on Radar. */
internal fun List<CellSignal>.servingLinks() = filter { it.registered && !it.signalOnly }
