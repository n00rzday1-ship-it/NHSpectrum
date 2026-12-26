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
        val levelOnly = signalOnly || (registered && id < 0 && physical < 0)
        val key = when {
            levelOnly -> "bars:$slot:$tech:$code"
            tech == "CDMA" && id >= 0 -> "cdma:$region:$physical:$id"
            id >= 0 && code.isEmpty() -> "$tech:unknown:$region:$id:$physical:$frequency"
            id >= 0 -> "$tech:$code:${if (tech in setOf("GSM","WCDMA","TD-SCDMA")) region else 0}:$id"
            physical >= 0 && (frequency >= 0 || registered) -> "partial:$tech:$code:$frequency:$physical"
            else -> return null
        }
        return CellSignal(key, tech, network.trim().take(54), id, region, physical, dbm,
            quality.takeIf { it in -60..30 } ?: Int.MIN_VALUE, band, seen, frequency,
            registered && !levelOnly, metric, code, slot.takeIf { registered || levelOnly }, levelOnly)
    }

    fun merge(rows: List<CellSignal>, now: Long): List<CellSignal> {
        val grouped = rows.filter { MeasurementTime.recent(it.lastSeen, now) }.groupBy { it.id }
        val cells = grouped.values.map { copies ->
            val best = copies.maxWith(compareBy<CellSignal> { it.lastSeen }.thenBy { it.registered }
                .thenBy { it.slot != null })
            val knownSlots = copies.mapNotNull { it.slot }.distinct()
            best.copy(slot = knownSlots.singleOrNull()?.takeIf { best.registered || best.signalOnly },
                operator = best.operator.ifBlank { copies.firstOrNull { it.operator.isNotBlank() }?.operator.orEmpty() })
        }
        return cells.filterNot { bars ->
            bars.signalOnly && cells.any { cell ->
                val sameRadio = bars.slot != null && cell.slot == bars.slot
                val sameNetwork = cell.type == bars.type && bars.plmn.isNotEmpty() &&
                    cell.plmn == bars.plmn && (cell.slot == null || bars.slot == null)
                (cell.registered && (sameRadio || sameNetwork)) ||
                    (cell.signalOnly && sameNetwork && bars.slot == null && cell.slot != null)
            }
        }.sortedWith(compareByDescending<CellSignal> { it.registered }.thenBy { it.signalOnly }
            .thenByDescending { it.powerDbm })
    }
}
