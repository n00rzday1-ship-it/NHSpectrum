package com.noorzzz.nhspectrum.data.repo

import android.content.SharedPreferences
import com.noorzzz.nhspectrum.data.models.SeenCount
import com.noorzzz.nhspectrum.data.models.Source
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keep only four aggregate counters and their overflow flags between app sessions.
 * The session ID sets and their key are never persisted.
 */
internal class CountLog(private val store: SharedPreferences) {
    private val sources = Source.values()
    private var baseline = sources.map {
        SeenCount(store.getInt(it.name, 0).coerceAtLeast(0), store.getBoolean(it.name + "_cap", false))
    }
    private val stored = MutableStateFlow(baseline)
    val counts = stored.asStateFlow()

    fun update(session: List<SeenCount>) {
        val next = baseline.mapIndexed { i, earlier ->
            val total = earlier.count.toLong() + session[i].count
            SeenCount(total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                earlier.capped || session[i].capped || total > Int.MAX_VALUE)
        }
        if (next == stored.value) return
        val edit = store.edit()
        sources.forEachIndexed { i, source ->
            edit.putInt(source.name, next[i].count)
            edit.putBoolean(source.name + "_cap", next[i].capped)
        }
        edit.apply()
        stored.value = next
    }

    fun clear() {
        baseline = sources.map { SeenCount() }
        store.edit().clear().apply()
        stored.value = baseline
    }
}
