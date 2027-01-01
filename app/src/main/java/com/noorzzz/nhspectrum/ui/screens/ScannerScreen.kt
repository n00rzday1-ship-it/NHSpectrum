package com.noorzzz.nhspectrum.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import com.noorzzz.nhspectrum.R
import com.noorzzz.nhspectrum.data.ble.ManufacturerIdRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.noorzzz.nhspectrum.data.models.*
import com.noorzzz.nhspectrum.ui.theme.*
import com.noorzzz.nhspectrum.viewmodel.ScannerViewModel

private data class Detail(val title: String, val category: String, val fields: List<Pair<String, String>>)

@Composable
fun ScannerScreen(viewModel: ScannerViewModel, openSpectrum: Boolean, enableCell: () -> Unit) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val bleStatus by viewModel.bleStatus.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(if (openSpectrum) 4 else 0) }
    val running by viewModel.running.collectAsStateWithLifecycle()
    val config by viewModel.settings.collectAsStateWithLifecycle()
    val cellStatus by viewModel.cellStatus.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = 12.dp)) {
            val order = listOf(0, 4, 1, 2, 3, 5)
            Choices(listOf("Wi-Fi", stringResource(R.string.wifi_spectrum), "Bluetooth", "Cell", "Remote ID", "Security"),
                order.indexOf(tab)) { tab = order[it] }
        }
        when (tab) {
            4 -> ChannelScreen(viewModel)
            5 -> WifiSecuritySummary(snapshot.wifi)
            0 -> WifiChannelsSummary(snapshot.wifi) { s ->
                selected = "w" + s.id
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (tab) {
                    1 -> {
                        item { BluetoothPanel(config.bluetooth) }
                        item { Text("BLE advertisements", color = BleColor, fontWeight = FontWeight.Bold) }
                        item { Text(if (config.bluetooth) bleStatus else "Off", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)) }
                        items(snapshot.ble, key = { it.id }) { s ->
                            SignalCard(s.name.ifBlank { "Unnamed BLE device" }, (if (s.paired) "Paired · " else "") + (if (s.extended) "Extended" else "Legacy") + " · ${s.serviceUuids.size} services", "${s.rssi} dBm", BleColor, iconHint(s.name, bleIcon(s.serviceUuids))) {
                                selected = "b" + s.id
                            }
                        }
                    }
                    2 -> {
                        item { CellSummary(snapshot.cell, config.cellular, running, cellStatus, enableCell) }
                        items(snapshot.cell, key = { it.id }) { s ->
                            val label = when {
                                s.signalOnly -> "Signal only · no cell identity"
                                else -> listOf(s.role, s.band, s.metric,
                                    if (s.cid >= 0) "CID ${s.cid}" else "Partial ID").filter { it.isNotBlank() }.joinToString(" · ")
                            }
                            SignalCard(s.heading, label, "${s.powerDbm} dBm", CellColor) {
                                selected = "c" + s.id
                            }
                        }
                    }
                    3 -> {
                        item {
                            FieldPanel("Remote ID · BLE") {
                                Text(if (config.bluetooth) bleStatus else "Enable Bluetooth in Settings", color = BleColor)
                                Text("${snapshot.ble.size} BLE readings · ${snapshot.drones.size} Remote ID hints", color = TextPrimary)
                                Text("Looks for compatible Bluetooth frames. Wi-Fi broadcasts are unsupported. A frame category cannot verify a drone or its position.",
                                    color = TextDim, fontSize = 12.sp)
                            }
                        }
                        items(snapshot.drones, key = { it.id }) { s ->
                            SignalCard(s.model, "Unverified BLE frame category", "${s.rssi} dBm", DroneColor) {
                                selected = "d" + s.id
                            }
                        }
                    }
                }
                val empty = when (tab) { 1 -> snapshot.ble.isEmpty(); 2 -> snapshot.cell.isEmpty(); 3 -> snapshot.drones.isEmpty(); else -> false }
                if (empty) item { Text(when (tab) {
                    1 -> "No recent BLE advertisements"
                    3 -> "No compatible Remote ID frames received"
                    else -> "No recent cell readings"
                }, color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(20.dp)) }
            }
        }
    }

    LaunchedEffect(running) { if (!running) selected = null }
    selected?.let { key -> RadioDetails(snapshot, key, config.pairedAudio, { viewModel.configure(config.copy(pairedAudio = it)) }) { selected = null } }
}

private fun details(snapshot: ScanSnapshot, key: String): Detail? = when (key.firstOrNull()) {
    'w' -> snapshot.wifi.find { it.id == key.drop(1) }?.let { s ->
        Detail(s.ssid.ifBlank { "Hidden Wi-Fi network" }, "Wi-Fi · access point", listOf(
            "Device hint" to iconHint(s.ssid, RadioIcon.WIFI).hintLabel(),
            "SSID" to s.ssid.ifBlank { "Hidden" }, "BSSID" to s.bssid, "Advertised ciphers" to s.ciphers,
            "Frequency" to "${s.frequency} MHz", "Channel" to (s.channel.takeIf { it > 0 }?.toString() ?: "Unavailable"),
            "Band" to s.band, "Standard" to (s.standard ?: "Not reported"),
            "Channel width" to (if (s.secondCenterMhz != null) "80 + 80 MHz" else s.channelWidthMhz?.let { "$it MHz" } ?: "Not reported"),
            "Center frequency" to spectrumSegments(s).joinToString(" + ") { "${it.center} MHz" }.ifEmpty { "Not reported" },
            "Security" to s.security, "RSSI" to "${s.rssi} dBm", "Last seen" to formatTimestamp(s.lastSeen)
        ))
    }
    'b' -> snapshot.ble.find { it.id == key.drop(1) }?.let { s ->
        Detail(s.name.ifBlank { "Unnamed BLE device" }, "BLE · Bluetooth LE", listOf(
            "Device hint" to iconHint(s.name, bleIcon(s.serviceUuids)).hintLabel(),
            "Name" to s.name.ifBlank { "Not advertised" }, "Address" to s.address,
            "Paired here" to if (s.paired) "Yes" else "No bond reported",
            "Format" to if (s.extended) "Extended" else "Legacy",
            "Service hint" to bleIcon(s.serviceUuids).hintLabel(),
            "RSSI" to "${s.rssi} dBm", "TX power" to (s.txPower?.let { "$it dBm" } ?: "Not advertised"),
            "Advertised services" to s.serviceUuids.joinToString(", ").ifBlank { "None in advertisement" },
            "Advertised company IDs" to s.companyIds.joinToString(" · ") { "0x%04X".format(it) + " · " + ManufacturerIdRegistry.resolve(it).substringBefore(" (") }.ifBlank { "None in advertisement" },
            "Connectable" to (s.connectable?.toString() ?: "Not exposed"),
            "Last seen" to formatTimestamp(s.lastSeen)
        ))
    }
    'c' -> snapshot.cell.find { it.id == key.drop(1) }?.let { s ->
        val legacy = s.type in listOf("GSM", "WCDMA", "TD-SCDMA")
        val physical = when (s.type) { "GSM" -> "BSIC"; "WCDMA" -> "PSC"; "TD-SCDMA" -> "CPID"; else -> "PCI" }
        val channel = when (s.type) { "LTE" -> "EARFCN"; "NR 5G" -> "NR-ARFCN"; "GSM" -> "ARFCN"; else -> "UARFCN" }
        Detail(s.heading, "CELLULAR", buildList {
            add("Measurement" to s.role)
            add("Technology" to s.type)
            add("Operator" to s.operator.ifBlank { "Unavailable" })
            add("MCC + MNC" to s.plmn.ifBlank { "Unavailable" })
            add(s.metric to "${s.powerDbm} dBm")
            if (s.type == "CDMA" && !s.signalOnly) {
                add("Base station ID" to displayCell(s.cid))
                add("System ID" to displayCell(s.tac.toLong()))
                add("Network ID" to displayCell(s.pci.toLong()))
            } else if (!s.signalOnly) {
                add("Cell ID" to displayCell(s.cid))
                add((if (legacy) "LAC" else "TAC") to displayCell(s.tac.toLong()))
                add(physical to displayCell(s.pci.toLong()))
                add(channel to displayCell(s.channelNumber.toLong()))
                if (!legacy) {
                    add("Band" to s.band.ifBlank { "Unavailable" })
                    add("RSRQ" to displaySignal(s.rsrq).let { if (it == "Unavailable") it else "$it dB" })
                }
            } else add("Source" to "Recent modem signal · identity unavailable")
            add("Last seen" to formatTimestamp(s.lastSeen))
        })
    }
    'd' -> snapshot.drones.find { it.id == key.drop(1) }?.let { s ->
        Detail("Remote ID hint", "BLE · Bluetooth LE", listOf(
            "Device hint" to iconHint(s.name, bleIcon(s.serviceUuids)).hintLabel(),
            "Frame" to s.model, "RSSI" to "${s.rssi} dBm",
            "Last seen" to formatTimestamp(s.lastSeen),
            "Identity" to "Unverified · no position or serial retained"
        ))
    }
    else -> null
}

@Composable
internal fun RadioDetails(snapshot: ScanSnapshot, key: String, sound: Boolean, toggle: (Boolean) -> Unit, close: () -> Unit) {
    var locate by remember(key) { mutableStateOf(false) }
    if (locate) {
        SignalPanel(snapshot,key,sound,toggle) { locate = false }
        return
    }
    val detail = remember(snapshot, key) { details(snapshot, key) }
    LaunchedEffect(detail == null) { if (detail == null) close() }
    if (detail != null) {
        AlertDialog(onDismissRequest = close, containerColor = Panel,
            title = { Column {
                Text(detail.title, maxLines = 2, overflow = TextOverflow.Ellipsis, color = TextPrimary, fontWeight = FontWeight.Bold)
                Text(detail.category, color = Accent, fontSize = 12.sp)
            } },
            text = { LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 420.dp)) {
                items(detail.fields) { (label, value) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, color = TextMuted, fontSize = 12.sp, modifier = Modifier.weight(.8f))
                        Spacer(Modifier.width(10.dp))
                        Text(value, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    }
                }
            } },
            dismissButton = {
                Button(onClick = { locate = true }) { Text("Signal beep") }
            },
            confirmButton = { TextButton(onClick = close) { Text("CLOSE", color = Accent) } })
    }
}


private fun formatTimestamp(value: Long): String = try {
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(value))
} catch (_: Exception) { value.toString() }

@Composable
private fun WifiChannelsSummary(networks: List<WifiSignal>, onSelect: (WifiSignal) -> Unit) {
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text(if (networks.isEmpty()) "No recent readings. Check Radar for source status." else "${networks.size} recent readings", color = TextMuted, fontSize = 11.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(networks, key = { it.id }) { s ->
                WifiCard(s) { onSelect(s) }
            }
        }
    }
}

@Composable
private fun WifiSecuritySummary(networks: List<WifiSignal>) {
    val groups = networks.groupingBy { it.security }.eachCount().toList().sortedByDescending { it.second }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("ADVERTISED SECURITY", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        if (groups.isEmpty()) item { Text("No recent Wi-Fi readings", color = TextDim) }
        items(groups) { (security, count) ->
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(8.dp)).padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(security, color = TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(count.toString(), color = Accent, fontWeight = FontWeight.Bold)
            }
        }
        item {
            FieldPanel("Configuration review") {
                if (networks.any { it.security == "OPEN" }) Text("Open access advertised. Review guest isolation and encryption on your own network.", color = WarningColor)
                if (networks.any { "WEP" in it.security || "TKIP" in it.ciphers })
                    Text("Legacy WEP or TKIP advertised. Check your router configuration.", color = WarningColor)
                Text("Android reports advertised capabilities. The negotiated cipher and actual configuration are unverified.", color = TextDim, fontSize = 13.sp)
            }
        }
    }
}

private fun displayCell(value: Long): String =
    if (value < 0 || value == Int.MAX_VALUE.toLong() || value == Long.MAX_VALUE) "Unavailable" else value.toString()

private fun displaySignal(value: Int): String =
    if (value == Int.MAX_VALUE || value == Int.MIN_VALUE) "Unavailable" else value.toString()


@Composable
private fun SignalCard(title: String, detail: String, metric: String, accent: androidx.compose.ui.graphics.Color,
    icon: RadioIcon = if (accent == CellColor) RadioIcon.CELL else RadioIcon.DRONE, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp))
        .border(1.dp, Border, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioGlyph(icon, accent, Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(metric, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WifiCard(sig: WifiSignal, onClick: () -> Unit) {
    val accent = WifiColor
    Row(modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp))
        .border(1.dp, Border, RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(36.dp).background(Panel2, RoundedCornerShape(8.dp))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            RadioGlyph(iconHint(sig.ssid, RadioIcon.WIFI), accent)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(sig.ssid.ifBlank { "Hidden network" }, color = TextPrimary, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${sig.bssid} · CH ${sig.channel.takeIf { it > 0 } ?: "—"} · ${sig.security}", color = TextMuted, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("${sig.rssi} dBm", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun CellSummary(cells: List<CellSignal>, enabled: Boolean, running: Boolean, status: String,
    enable: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val phoneAccess = context.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    FieldPanel("Cellular reception") {
        Text(when {
            !enabled -> "Cellular is off"
            !running -> "Allow precise location and resume the survey"
            else -> status
        }, color = TextDim, fontSize = 13.sp)
        if (enabled && running) {
            val serving = cells.count { it.registered }
            val levels = cells.count { it.signalOnly }
            Text("$serving serving  ·  ${cells.size-serving-levels} neighbor  ·  $levels signal only",
                color = CellColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        if (!enabled || !running || !phoneAccess) {
            TextButton(onClick = enable) {
                Text(when {
                    !enabled -> "Enable cellular"
                    !running -> "Allow cellular access"
                    else -> "Allow SIM labels"
                })
            }
        }
        Text("Radar shows serving cells only. Scan includes neighbors even without a SIM when reported. Tower count and positions are unknown.",
            color = TextDim, fontSize = 12.sp)
    }
}
