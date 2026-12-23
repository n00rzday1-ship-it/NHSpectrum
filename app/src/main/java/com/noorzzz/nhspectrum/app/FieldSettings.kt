package com.noorzzz.nhspectrum.app

import android.content.Context

data class FieldSettings(
    val wifi: Boolean = true,
    val bluetooth: Boolean = true,
    val cellular: Boolean = false,
    val economy: Boolean = false,
    val offlineMap: Boolean = false,
    val showDensity: Boolean = true,
    val quietDisplay: Boolean = false
) {
    fun save(context: Context) {
        context.getSharedPreferences("nhspectrum_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("wifi", wifi).putBoolean("ble", bluetooth).putBoolean("cell", cellular)
            .putBoolean("economy", economy).putBoolean("offlineMap", offlineMap)
            .putBoolean("density", showDensity).putBoolean("quietDisplay", quietDisplay).apply()
    }

    companion object {
        fun load(context: Context) = with(context.getSharedPreferences("nhspectrum_prefs", Context.MODE_PRIVATE)) {
            FieldSettings(getBoolean("wifi", true), getBoolean("ble", true), getBoolean("cell", false),
                getBoolean("economy", false), getBoolean("offlineMap", false), getBoolean("density", true),
                getBoolean("quietDisplay", false))
        }
    }
}
