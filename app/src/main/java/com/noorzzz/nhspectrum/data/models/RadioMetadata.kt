package com.noorzzz.nhspectrum.data.models

import com.noorzzz.nhspectrum.data.wifi.WifiBandClassifier
import java.util.Locale

object RadioMetadata {
    fun channelFromFrequency(frequencyMhz: Int) =
        WifiBandClassifier.classify(frequencyMhz).channel ?: 0

    fun securityFromCapabilities(capabilities: String): String {
        val cap = capabilities.uppercase(Locale.ROOT).trim()
        if (cap.isBlank()) return "Unknown"
        val groups = cap.split('[', ']').filter { it.isNotBlank() }
        val schemes = buildList {
            if ("SAE" in cap) add("WPA3-SAE")
            if (groups.any { ("WPA2" in it || "RSN" in it) && "PSK" in it }) add("WPA2-PSK")
            if (groups.any { it.startsWith("WPA-") && "PSK" in it }) add("WPA-PSK")
            if ("SUITE_B_192" in cap || "WPA3-EAP" in cap) add("WPA3-Enterprise")
            else if ("EAP" in cap) add("802.1X/EAP")
            if ("OWE_TRANSITION" in cap) add("OWE transition")
            else if ("OWE" in cap) add("OWE")
            if ("WEP" in cap) add("WEP")
            if ("WAPI" in cap) add("WAPI")
        }
        if (schemes.isNotEmpty()) return schemes.joinToString(" + ")
        if (listOf("PRIVACY", "RSN", "WPA", "CCMP", "TKIP", "GCMP", "DPP").any { it in cap })
            return "Protected · unknown suite"
        return if ("ESS" in groups && groups.all { it in setOf("ESS", "WPS") }) "OPEN" else "Unknown"
    }

    fun ciphers(capabilities: String): String {
        val tokens = capabilities.uppercase(Locale.ROOT).split(Regex("[^A-Z0-9]+"))
        return listOf("CCMP", "GCMP", "TKIP", "WEP").filter { it in tokens }
            .joinToString(" · ").ifBlank { "Not reported" }
    }

    fun validSignalDbm(value: Int): Int? = value.takeIf { it in -160..0 }
}
