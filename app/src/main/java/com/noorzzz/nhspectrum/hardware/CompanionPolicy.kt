package com.noorzzz.nhspectrum.hardware

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class CompanionProfile(val chip: String, val firmware: String, val capacity: Int?) {
    val allowsWroomUpdate: Boolean get() =
        chip == "ESP32-WROOM-32" && firmware.startsWith("huntware-wroom32-") &&
            (capacity == 2 * MIB || capacity == 4 * MIB)

    companion object {
        const val MIB = 1024 * 1024

        fun parse(version: Int, chip: String, firmware: String, bytes: Long): CompanionProfile? {
            if (version != 1 || firmware.length !in 1..96 || !firmware.matches(Regex("[a-zA-Z0-9._-]+"))) return null
            val known = when (chip) {
                "ESP32-WROOM-32" -> firmware.startsWith("huntware-wroom32-")
                "ESP32-S3" -> firmware.startsWith("huntware-esp32-passive-")
                else -> false
            }
            if (!known) return null
            return CompanionProfile(chip, firmware, bytes.takeIf { it in MIB.toLong()..64L*MIB }?.toInt())
        }
    }
}

/** Discard the entire oversize line, including any valid-looking suffix. */
internal class SerialLines(private val maxBytes: Int = 4096) {
    private val buffer = ByteArrayOutputStream()
    private var discard = false

    fun reset() { buffer.reset(); discard = false }

    fun accept(bytes: ByteArray, onOverflow: () -> Unit, onLine: (String) -> Unit) {
        for (b in bytes) when {
            b.toInt() == 10 -> {
                if (!discard && buffer.size() > 0) {
                    val text = buffer.toByteArray().toString(Charsets.UTF_8).trim()
                    if (text.isNotEmpty()) onLine(text)
                }
                reset()
            }
            discard || b.toInt() == 13 -> Unit
            buffer.size() >= maxBytes -> {
                buffer.reset()
                discard = true
                onOverflow()
            }
            else -> buffer.write(b.toInt())
        }
    }
}

/** Layout checks are independent of the board's post-write integrity check. */
internal object FirmwareLayout {
    fun validate(boot: ByteArray, table: ByteArray, app: ByteArray, capacity: Int) {
        require(capacity == 2 * CompanionProfile.MIB || capacity == 4 * CompanionProfile.MIB) { "Unknown WROOM capacity" }
        for (image in listOf(boot, app)) {
            require(image.size >= 24 && image[0] == 0xE9.toByte() && image[1].toInt() in 1..16) { "Invalid ESP image header" }
            require((image[3].toInt() and 0xf0) == (boot[3].toInt() and 0xf0)) { "Mixed-capacity images" }
            require(image[12].toInt() == 0 && image[13].toInt() == 0) { "Image is for a different ESP chip" }
        }
        val sizeCode = (boot[3].toInt() and 0xff) ushr 4
        require(sizeCode in 1..2 && (CompanionProfile.MIB shl sizeCode) == capacity) { "Bootloader capacity mismatch" }
        require(boot.size <= 0x7000 && table.size in 32..4096 && table.size % 32 == 0) { "Invalid bootloader or partition size" }
        val entries = ByteBuffer.wrap(table).order(ByteOrder.LITTLE_ENDIAN)
        var end = 0x9000L
        var appFits = false
        for (i in table.indices step 32) {
            val magic = entries.getShort(i).toInt() and 0xffff
            if (magic == 0xffff || magic == 0xebeb) break
            require(magic == 0x50aa) { "Invalid partition entry" }
            val offset = entries.getInt(i+4).toLong()
            val size = entries.getInt(i+8).toLong()
            require(offset >= end && offset % 4096 == 0L && size > 0 && size % 4096 == 0L && offset + size <= capacity) {
                "Overlapping or out-of-range partition"
            }
            if (offset == 0x10000L && table[i+2].toInt() == 0 &&
                table[i+3].toInt() in listOf(0, 0x10)) appFits = app.size <= size
            end = offset + size
        }
        require(appFits) { "No matching application partition at 0x10000" }
    }
}

/** The reader drives retries so they cannot outlive the active USB session. */
internal class HelloWindow {
    private val attempts = longArrayOf(0, 600, 1500, 3300, 6100)
    private var started = 0L
    private var next = attempts.size
    private var lastRequest = -30000L
    var hint = ""
        private set

    fun restart(now: Long) {
        started = now
        next = 0
        hint = "Checking HUNTWARE…"
    }

    fun finish(message: String) {
        next = attempts.size
        hint = message
    }

    fun poll(now: Long): Boolean {
        if (next >= attempts.size) return false
        if (now - started < attempts[next]) return false
        lastRequest = now
        next++
        if (next == attempts.size) hint = "No identity yet. Release BOOT, tap EN once and retry."
        return true
    }

    // Old firmware broadcasts anonymous status every five seconds. Ask once per
    // interval for a full hello. A status frame alone never grants identity.
    fun onStatus(now: Long): Boolean {
        if (next < attempts.size || now - lastRequest < 15000L) return false
        lastRequest = now
        return true
    }
}

internal fun org.json.JSONObject.companionIdentity(): CompanionProfile? {
    if (optString("type") !in setOf("hello_ack", "status")) return null
    return CompanionProfile.parse(optInt("v", -1), optString("chip"), optString("firmware"),
        optLong("flash_size_bytes", 0L))
}
