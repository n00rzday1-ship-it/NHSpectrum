package com.noorzzz.nhspectrum.data.models

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class Source { WIFI, BLE, CELL, REMOTE_ID }

internal data class SeenCount(val count: Int = 0, val capped: Boolean = false) {
    override fun toString() = count.toString() + if (capped) "+" else ""
}

/** Distinct reported IDs only. Store no raw addresses, GPS points or timestamps. */
internal class SessionTotals(private val limit: Int = 10000) {
    private val ids = Source.values().map { HashSet<ByteBuffer>() }
    private val digest = Mac.getInstance("HmacSHA256")
    private fun newKey() {
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        digest.init(SecretKeySpec(key, "HmacSHA256"))
    }
    init { newKey() }

    private val totals = MutableStateFlow(ids.map { SeenCount() })
    val counts = totals.asStateFlow()

    @Synchronized fun record(source: Source, key: String?) {
        val id = key?.trim()?.lowercase() ?: return
        if (id.isBlank() || id == "02:00:00:00:00:00" || id == "00:00:00:00:00:00" ||
            id == "ff:ff:ff:ff:ff:ff" || id.startsWith("ble-anon-")) return
        val index = source.ordinal
        if (totals.value[index].capped) return
        val set = ids[index]
        val token = ByteBuffer.wrap(digest.doFinal(id.toByteArray()))
        if (token in set) return
        val full = set.size >= limit
        if (!full) set.add(token)
        totals.value = totals.value.toMutableList().apply { this[index] = SeenCount(set.size, full) }
    }

    fun cells(rows: List<CellSignal>) {
        rows.forEach { if (!it.signalOnly && it.cid >= 0) record(Source.CELL, it.id) }
    }

    @Synchronized fun reset() {
        ids.forEach { it.clear() }
        newKey()
        totals.value = ids.map { SeenCount() }
    }
}

/** Aggregate-only schema. No source strings, identifiers, coordinates or times. */
internal fun countsCsv(now: ScanSnapshot, totals: List<SeenCount>, logged: List<SeenCount>): String = buildString {
    require(totals.size == Source.values().size && logged.size == totals.size)
    append("category,live,seen_this_session,session_capped,logged_since_clear,logged_capped\r\n")
    val counts = listOf(now.wifi.size, now.ble.size, now.cell.count { !it.signalOnly }, now.drones.size)
    listOf("wifi","ble","cell_including_neighbors","remote_id_hints_in_ble").forEachIndexed { i, category ->
        append("$category,${counts[i]},${totals[i].count},${totals[i].capped},${logged[i].count},${logged[i].capped}\r\n")
    }
}

/** Log labels only last while the dialog is open. Never copy these into a route or an export. */
internal class LogLabels {
    private val mac = Mac.getInstance("HmacSHA256").apply {
        init(SecretKeySpec(ByteArray(32).also { SecureRandom().nextBytes(it) }, "HmacSHA256"))
    }
    fun label(group: Int, id: String): String {
        val bytes = mac.doFinal("$group/${id.lowercase()}".toByteArray())
        return ByteBuffer.wrap(bytes).int.toUInt().toString(16).padStart(8, '0').uppercase()
    }
}

internal data class LogLine(val label: String, val security: String)

internal fun ScanSnapshot.logLines(group: Int, labels: LogLabels): List<LogLine> {
    fun line(id: String, security: String) = LogLine(labels.label(group,id),security)
    return when (group) {
        0 -> wifi.map { line(it.bssid,it.security.ifBlank { "Unknown" }) }
        1 -> ble.map { line(it.id, if (it.paired) "Paired here" else "Unknown") }
        2 -> cell.filterNot { it.signalOnly }.map { line(it.id,"Unknown") }
        3 -> drones.map { line(it.id,"Unverified") }
        else -> emptyList()
    }.sortedBy { it.label }
}

/** A fixed vocabulary prevents radio-supplied text or identifiers reaching a CSV. */
internal fun ScanSnapshot.summaryCsv(): String = buildString {
    append("source,category,count,peak_dbm\r\n")
    fun row(source: String, category: String, levels: List<Int>) {
        val peak = levels.filter { it in -160..-1 }.maxOrNull() ?: ""
        append("$source,$category,${levels.size},$peak\r\n")
    }
    this@summaryCsv.wifi.groupBy {
        val security = it.security.uppercase()
        when {
            "WPA3" in security && "WPA2" in security -> "mixed_wpa2_wpa3"
            "WPA3" in security -> "wpa3"
            "WPA2" in security -> "wpa2"
            "OWE" in security -> "owe"
            "WEP" in security || "WPA" in security -> "legacy"
            security == "OPEN" -> "open"
            else -> "other"
        }
    }.toSortedMap().forEach { (key,rows) -> row("wifi",key,rows.map { it.rssi }) }
    row("ble","paired_here",ble.filter { it.paired }.map { it.rssi })
    row("ble","other",ble.filterNot { it.paired }.map { it.rssi })
    row("cell","serving",cell.servingLinks().map { it.powerDbm })
    row("cell","neighbors",cell.filter { !it.signalOnly && !it.registered }.map { it.powerDbm })
    row("rid","hints_in_ble",drones.map { it.rssi })
}
