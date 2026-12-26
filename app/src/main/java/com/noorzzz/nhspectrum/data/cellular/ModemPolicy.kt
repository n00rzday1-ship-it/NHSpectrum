package com.noorzzz.nhspectrum.data.cellular

import com.noorzzz.nhspectrum.data.models.CellSignal
import com.noorzzz.nhspectrum.data.models.MeasurementTime

/** Keep radio measurements separate from phone signal bars or inferred tower locations. */
internal object ModemPolicy {
    fun reading(tech: String, network: String, plmn: String, slot: Int?, registered: Boolean,
                dbm: Int, metric: String, seen: Long, now: Long, cid: Long = -1, area: Int = -1,
                sector: Int = -1, channel: Int = -1, quality: Int = Int.MIN_VALUE,
                band: String = "", signalOnly: Boolean = false): CellSignal? {
        if (dbm !in -160..-1 || !MeasurementTime.recent(seen,now)) return null
        val id = cid.takeIf { it >= 0 && it != Int.MAX_VALUE.toLong() && it != Long.MAX_VALUE } ?: -1
        val region = area.takeIf { it in 0 until Int.MAX_VALUE } ?: -1
        val physical = sector.takeIf { it in 0 until Int.MAX_VALUE } ?: -1
        val frequency = channel.takeIf { it in 0 until Int.MAX_VALUE } ?: -1
        val code = plmn.takeIf { it.length in 5..6 && it.all(Char::isDigit) }.orEmpty()
        // Some modems redact the neighbor CID and area. A local physical identity
        // plus channel is enough to display a partial, short-lived observation.
        val key = when {
            signalOnly -> "bars:$slot:$tech"
            id >= 0 -> "$tech:$code:${if (tech == "GSM" || tech == "WCDMA") region else 0}:$id"
            physical >= 0 && frequency >= 0 -> "partial:$tech:$code:$frequency:$physical"
            registered -> "serving:$slot:$tech:$code"
            else -> return null
        }
        return CellSignal(key, tech, network.trim().take(54), id, region, physical, dbm,
            quality.takeIf { it in -60..30 } ?: Int.MIN_VALUE, band, seen, frequency,
            registered && !signalOnly, metric, code, slot.takeIf { registered || signalOnly }, signalOnly)
    }

    fun merge(rows: List<CellSignal>, now: Long): List<CellSignal> {
        val grouped = rows.filter { MeasurementTime.recent(it.lastSeen, now) }.groupBy { it.id }
        val cells = grouped.values.map { copies ->
            val best = copies.maxWith(compareBy<CellSignal> { it.registered }.thenBy { it.lastSeen }
                .thenBy { it.slot != null })
            val knownSlots = copies.mapNotNull { it.slot }.distinct()
            best.copy(slot = knownSlots.singleOrNull(),
                operator = best.operator.ifBlank { copies.firstOrNull { it.operator.isNotBlank() }?.operator.orEmpty() })
        }
        return cells.filterNot { bars ->
            bars.signalOnly && cells.any { cell -> cell.registered &&
                (cell.slot == bars.slot || (cell.slot == null && cell.type == bars.type &&
                    bars.plmn.isNotEmpty() && cell.plmn == bars.plmn)) }
        }.sortedWith(compareByDescending<CellSignal> { it.registered }.thenBy { it.signalOnly }
            .thenByDescending { it.powerDbm })
    }
}
