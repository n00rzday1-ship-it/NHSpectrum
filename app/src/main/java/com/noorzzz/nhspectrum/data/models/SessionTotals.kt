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
