package com.noorzzz.nhspectrum.hardware

import android.os.SystemClock
import com.hoho.android.usbserial.driver.UsbSerialPort
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.ceil
import kotlin.math.min

data class Esp32Image(val name: String, val offset: Int, val bytes: ByteArray)

class Esp32RomFlasher(private val port: UsbSerialPort) {
    companion object {
        private const val SLIP_END = 0xC0
        private const val SLIP_ESC = 0xDB
        private const val SLIP_ESC_END = 0xDC
        private const val SLIP_ESC_ESC = 0xDD
        private const val CMD_FLASH_BEGIN = 0x02
        private const val CMD_FLASH_DATA = 0x03
        private const val CMD_FLASH_END = 0x04
        private const val CMD_SYNC = 0x08
        private const val CMD_SPI_FLASH_MD5 = 0x13
        private const val BLOCK_SIZE = 16 * 1024
        private const val ERASE_SECTOR = 4096
        private const val ASSUMED_FLASH_SIZE = 4 * 1024 * 1024
    }

    fun flash(images: List<Esp32Image>, eraseEntireFlash: Boolean, progress: (String, Int) -> Unit) {
        require(images.any { it.offset == 0x1000 && it.name == "bootloader.bin" }) { "Package is missing bootloader.bin" }
        require(images.any { it.offset == 0x8000 && it.name == "partitions.bin" }) { "Package is missing partitions.bin" }
        require(images.any { it.offset == 0x10000 && it.name == "firmware.bin" }) { "Package is missing firmware.bin" }
        images.forEach {
            require(it.bytes.isNotEmpty()) { "${it.name} is empty" }
            require(it.offset >= 0 && it.offset + it.bytes.size <= ASSUMED_FLASH_SIZE) { "${it.name} exceeds the supported 4 MB flash layout" }
        }

        enterBootloader()
        sync()
        progress("ESP32 ROM bootloader connected", 2)

        if (eraseEntireFlash) {
            progress("Erasing 4 MB flash (this also clears NVS/settings)", 3)
            flashRegion(0, ByteArray(ASSUMED_FLASH_SIZE) { 0xFF.toByte() }, ASSUMED_FLASH_SIZE) { done ->
                progress("Full erase · ${done / 10}%", 3 + (done * 32 / 100))
            }
        }

        val ordered = images.sortedBy { it.offset }
        ordered.forEachIndexed { index, image ->
            val start = 38 + (index * 19)
            progress("Writing ${image.name}", start)
            flashRegion(image.offset, image.bytes, image.bytes.size) { done ->
                progress("Writing ${image.name} · ${done / 10}%", start + done * 17 / 1000)
            }
            progress("Verifying ${image.name} checksum", start + 17)
            verifyMd5(image)
        }

        progress("Restarting ESP32", 98)
        command(CMD_FLASH_END, intLe(0), 0, 5000)
        progress("Firmware written and checksum verified", 100)
    }

    private fun enterBootloader() {
        try {
            // ESP32 DevKit auto-reset sequence (esptool-compatible):
            // DTR=false: GPIO0 high; RTS=true: hold EN low; then pull GPIO0 low
            // while EN is held; release EN; finally release GPIO0. Do NOT assert
            // DTR and RTS together: the DevKit transistor circuit suppresses that state.
            port.setDTR(false)
            port.setRTS(true)
            SystemClock.sleep(100)
            port.setDTR(true)
            SystemClock.sleep(50)
            port.setRTS(false)
            SystemClock.sleep(50)
            port.setDTR(false)
            SystemClock.sleep(400)
        } catch (e: Exception) {
            throw IOException("Could not toggle CH340 DTR/RTS for bootloader mode. Hold BOOT, tap EN, then retry.", e)
        }
    }

    private fun sync() {
        val payload = byteArrayOf(0x07, 0x07, 0x12, 0x20) + ByteArray(32) { 0x55 }
        var last: Exception? = null
        repeat(8) {
            try {
                command(CMD_SYNC, payload, 0, 1800)
                return
            } catch (e: Exception) {
                last = e
                SystemClock.sleep(120)
            }
        }
        throw IOException("ESP32 ROM sync failed. Check BOOT/EN buttons, OTG cable and CH340 power.", last)
    }

    private fun flashRegion(offset: Int, data: ByteArray, eraseLength: Int, onProgress: (Int) -> Unit) {
        val eraseSize = align(eraseLength, ERASE_SECTOR)
        val blocks = ceil(data.size.toDouble() / BLOCK_SIZE).toInt()
        val begin = intLe(eraseSize) + intLe(blocks) + intLe(BLOCK_SIZE) + intLe(offset)
        command(CMD_FLASH_BEGIN, begin, 0, 12000)

        var position = 0
        for (sequence in 0 until blocks) {
            val chunk = ByteArray(BLOCK_SIZE) { 0xFF.toByte() }
            val count = min(BLOCK_SIZE, data.size - position)
            data.copyInto(chunk, 0, position, position + count)
            val payload = intLe(BLOCK_SIZE) + intLe(sequence) + intLe(0) + intLe(0) + chunk
            command(CMD_FLASH_DATA, payload, checksum(chunk), 15000)
            position += count
            onProgress(((sequence + 1) * 1000 / blocks).coerceIn(0, 1000))
        }
    }

    private fun verifyMd5(image: Esp32Image) {
        val request = intLe(image.offset) + intLe(image.bytes.size) + intLe(0) + intLe(0)
        val response = command(CMD_SPI_FLASH_MD5, request, 0, 12000)
        val actual = response.take(32).toByteArray().toString(Charsets.US_ASCII).lowercase()
        val expected = MessageDigest.getInstance("MD5").digest(image.bytes)
            .joinToString("") { "%02x".format(it) }
        if (actual != expected) throw IOException("Checksum mismatch for ${image.name}: expected $expected, got $actual")
    }

    private fun command(opcode: Int, payload: ByteArray, checksum: Int, timeoutMs: Int): ByteArray {
        val header = byteArrayOf(0, opcode.toByte(), payload.size.toByte(), (payload.size ushr 8).toByte()) +
            intLe(checksum)
        port.write(slipEncode(header + payload), 12000)
        val packet = readSlipPacket(timeoutMs)
        if (packet.size < 8) throw IOException("Short ESP32 bootloader response")
        if ((packet[0].toInt() and 0xFF) != 1 || (packet[1].toInt() and 0xFF) != opcode) {
            throw IOException("Unexpected ESP32 response for command 0x${opcode.toString(16)}")
        }
        val declared = (packet[2].toInt() and 0xFF) or ((packet[3].toInt() and 0xFF) shl 8)
        if (packet.size != 8 + declared) throw IOException("Malformed ESP32 response length")
        val body = packet.copyOfRange(8, packet.size)
        if (body.size >= 2) {
            val status = body.takeLast(2)
            if (status[0].toInt() != 0 || status[1].toInt() != 0) {
                throw IOException("ESP32 ROM command 0x${opcode.toString(16)} rejected (status ${status[0].toInt() and 255}, ${status[1].toInt() and 255})")
            }
            return body.copyOfRange(0, body.size - 2)
        }
        return body
    }

    private fun readSlipPacket(timeoutMs: Int): ByteArray {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        var started = false
        var escaped = false
        while (SystemClock.elapsedRealtime() < deadline) {
            val remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1).toInt()
            val count = port.read(buffer, min(remaining, 200))
            for (i in 0 until count) {
                val value = buffer[i].toInt() and 0xFF
                if (value == SLIP_END) {
                    if (started && output.size() > 0) return output.toByteArray()
                    started = true
                    escaped = false
                    output.reset()
                } else if (started) {
                    if (escaped) {
                        output.write(when (value) {
                            SLIP_ESC_END -> SLIP_END
                            SLIP_ESC_ESC -> SLIP_ESC
                            else -> throw IOException("Invalid SLIP escape in ESP32 response")
                        })
                        escaped = false
                    } else if (value == SLIP_ESC) escaped = true
                    else output.write(value)
                }
            }
        }
        throw IOException("Timed out waiting for ESP32 ROM response")
    }

    private fun slipEncode(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size + 16)
        out.write(SLIP_END)
        data.forEach {
            when (it.toInt() and 0xFF) {
                SLIP_END -> { out.write(SLIP_ESC); out.write(SLIP_ESC_END) }
                SLIP_ESC -> { out.write(SLIP_ESC); out.write(SLIP_ESC_ESC) }
                else -> out.write(it.toInt())
            }
        }
        out.write(SLIP_END)
        return out.toByteArray()
    }

    private fun checksum(data: ByteArray): Int {
        var result = 0xEF
        data.forEach { result = result xor (it.toInt() and 0xFF) }
        return result
    }

    private fun intLe(value: Int): ByteArray = byteArrayOf(
        value.toByte(), (value ushr 8).toByte(), (value ushr 16).toByte(), (value ushr 24).toByte()
    )

    private fun align(value: Int, boundary: Int): Int =
        ((value + boundary - 1) / boundary) * boundary
}
