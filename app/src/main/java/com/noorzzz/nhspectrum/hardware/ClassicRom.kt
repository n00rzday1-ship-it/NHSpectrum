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
