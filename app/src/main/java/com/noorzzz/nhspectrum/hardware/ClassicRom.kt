package com.noorzzz.nhspectrum.hardware

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Classic ESP32 ROM only. The optional RAM stub uses a different response layout. */
internal object ClassicRom {
    const val BLOCK_BYTES = 1024
    const val SECTOR_BYTES = 4096

    fun spiParameters(bytes: Int): ByteArray {
        require(bytes == 2 * CompanionProfile.MIB || bytes == 4 * CompanionProfile.MIB)
        return ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0).putInt(bytes).putInt(65536).putInt(SECTOR_BYTES).putInt(256).putInt(0xffff).array()
    }

    fun responseData(body: ByteArray): ByteArray {
        if (body.size < 4) throw IOException("Incomplete classic ROM response")
        val offset = body.size - 4
        val status = body[offset].toInt() and 255
        val error = body[offset + 1].toInt() and 255
        if (status != 0 || error != 0) throw IOException("ROM rejected operation ($status, $error)")
        return body.copyOf(offset)
    }
}

/** Classic ESP32 UART ROM only. The USB VID/PID never identifies the chip.
 * Register map: Espressif esptool v4.8.1 targets/esp32.py and loader.py.
 * No persistent writes. The only SPI command issued here is read-ID.
 */
internal object ClassicProbe {
    fun identify(read: (Int) -> Int, attach: () -> Unit, write: (Int, Int) -> Unit): Int {
        require(read(0x40001000) == 0x00f01d83) { "Unsupported chip. Only classic ESP32 is supported." }
        require((read(0x3ff5a000) and 0x07f00000) == 0 &&
            (read(0x3ff5a018) and 0x30) == 0) {
            "Flash protection detected. Use the board manufacturer's updater."
        }
        attach()
        val spi = 0x3ff42000
        val saved = listOf(0x1c,0x24,0x2c,0x80).associateWith { read(spi + it) }
        try {
            write(spi+0x1c,0x90000000.toInt()) // command and MISO
            write(spi+0x24,0x7000009f) // 8-bit JEDEC read ID
            write(spi+0x2c,23)
            fun readId(): Int {
                write(spi+0x80,0)
                write(spi,1 shl 18)
                repeat(12) {
                    if ((read(spi) and (1 shl 18)) == 0) return read(spi+0x80) and 0xffffff
                }
                throw IOException("Flash ID read timed out")
            }
            val id = readId()
            require(id == readId()) { "Inconsistent flash ID. Check USB power." }
            capacity(id)
            return id
        } finally {
            saved.forEach { (offset,value) -> write(spi+offset,value) }
        }
    }

    fun capacity(id: Int): Int {
        require((id and 255) in 1..254) { "No valid flash manufacturer ID" }
        return when (id ushr 16) {
            0x15 -> 2 * CompanionProfile.MIB
            0x16 -> 4 * CompanionProfile.MIB
            else -> error("Unknown or unsupported flash size. Only 2 and 4 MiB are supported.")
        }
    }
}

internal data class BootReport(val link: Long, val flashId: Int) {
    val capacity = ClassicProbe.capacity(flashId)
    val mib = capacity / CompanionProfile.MIB
}
