package com.noorzzz.nhspectrum.hardware

import android.os.SystemClock
import com.hoho.android.usbserial.driver.UsbSerialPort
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.min

data class Esp32Image(val name: String, val offset: Int, val bytes: ByteArray)

/** ESP32 classic ROM UART downloader. */
internal interface RomWire {
    fun read(data: ByteArray, timeoutMs: Int): Int
    fun write(data: ByteArray, timeoutMs: Int)
    fun setDTR(value: Boolean)
    fun setRTS(value: Boolean)
    fun attached(): Boolean
}

internal class Esp32RomFlasher(
    private val port: RomWire,
    private val manualBoot: Boolean,
    private val sleep: (Long) -> Unit = { SystemClock.sleep(it) }
) {
    constructor(serial: UsbSerialPort, manualBoot: Boolean,
                connection: android.hardware.usb.UsbDeviceConnection?, present: () -> Boolean) :
        this(object : RomWire {
            override fun read(data: ByteArray, timeoutMs: Int) =
                serial.readWithRecovery(data, timeoutMs, connection, present)
            override fun write(data: ByteArray, timeoutMs: Int) { serial.write(data, timeoutMs) }
            override fun setDTR(value: Boolean) { serial.setDTR(value) }
            override fun setRTS(value: Boolean) { serial.setRTS(value) }
            override fun attached() = present()
        }, manualBoot)

    private fun now() = System.nanoTime() / 1_000_000L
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
        private const val CMD_SPI_ATTACH = 0x0D
        private const val CMD_SPI_SET_PARAMS = 0x0B
        private const val BLOCK_SIZE = ClassicRom.BLOCK_BYTES
        private const val ERASE_SECTOR = ClassicRom.SECTOR_BYTES
        private const val MAX_SLIP_PACKET = 64 * 1024
    }

    private var registerValue = 0
    private val incoming = ByteArray(1024)
    private var cursor = 0
    private var available = 0

    private var synced = false

    fun probe(): Int {
        if (!synced) {
            // Preserve a manually entered download session, even in automatic mode.
            if (manualBoot) sync() else {
                try {
                    sync(attempts = 1, timeout = 400)
                } catch (e: IOException) {
                    if (!port.attached() || e.cause?.message == STATUS_ERROR) throw e
                    enterBootloader()
                    sync()
                }
            }
            synced = true
        }
        // Read the device and protection flags again just before writing.
        return ClassicProbe.identify(
            read = { address ->
                command(0x0a, intLe(address),0,2000)
                registerValue
            },
            attach = { command(CMD_SPI_ATTACH, ByteArray(8),0,5000) },
            write = { address,value ->
                command(0x09,intLe(address)+intLe(value)+intLe(-1)+intLe(0),0,2000)
            }
        )
    }

    fun resetBoard() {
        port.setDTR(false)
        port.setRTS(true)
        sleep(100)
        port.setRTS(false)
    }

    fun flash(
        expectedId: Int,
        images: List<Esp32Image>,
        eraseEntireFlash: Boolean,
        progress: (String, Int) -> Unit
    ) {
        require(!eraseEntireFlash) {
            "Full-chip erase is disabled in this ROM-only flasher. Standard flashing erases only image sectors."
        }
        val flashSizeBytes = ClassicProbe.capacity(expectedId)
        require(flashSizeBytes >= 1 * 1024 * 1024 && flashSizeBytes % ERASE_SECTOR == 0) {
            "ESP32 did not report a valid flash size. Reconnect and read device diagnostics before flashing."
        }
        validateImages(images, flashSizeBytes)
        val parameters = ClassicRom.spiParameters(flashSizeBytes)

        require(probe() == expectedId) { "Flash ID changed. Detect the board again." }
        command(CMD_SPI_SET_PARAMS, parameters, 0, 5000)
        progress("ESP32 ROM bootloader connected · verified flash ${flashSizeBytes / (1024 * 1024)} MB", 3)

        val ordered = images.sortedBy { it.offset }
        ordered.forEachIndexed { index, image ->
            val start = 8 + (index * 28)
            progress("Writing ${image.name}", start)
            flashRegion(image.offset, image.bytes) { done ->
                progress("Writing ${image.name} · ${done / 10}%", start + done * 20 / 1000)
            }
            progress("Verifying ${image.name} checksum", start + 21)
            verifyMd5(image)
        }

        progress("Restarting ESP32", 98)
        // Stay in the loader until the bridge performs one hardware reset.
        command(CMD_FLASH_END, intLe(1), 0, 5000)
        progress("Firmware written and checksum verified", 100)
    }

    private fun validateImages(images: List<Esp32Image>, flashSizeBytes: Int) {
        require(images.size == 3) { "Firmware package must contain exactly three images." }
        val expected = mapOf(
            "bootloader.bin" to 0x1000,
            "partitions.bin" to 0x8000,
            "firmware.bin" to 0x10000
        )
        val names = images.map { it.name }
        require(names.toSet().size == names.size) { "Firmware package contains duplicate image names." }
        require(names.toSet() == expected.keys) {
            "Firmware package must contain bootloader.bin, partitions.bin and firmware.bin."
        }

        images.forEach { image ->
            require(image.offset == expected[image.name]) {
                "Invalid flash offset for ${image.name}: expected 0x${expected.getValue(image.name).toString(16)}."
            }
            require(image.bytes.isNotEmpty()) { "${image.name} is empty." }
            val endExclusive = image.offset.toLong() + image.bytes.size.toLong()
            require(image.offset >= 0 && endExclusive <= flashSizeBytes.toLong()) {
                "${image.name} ends at 0x${endExclusive.toString(16)}, beyond detected ${flashSizeBytes / (1024 * 1024)} MB flash."
            }
        }

        val ordered = images.sortedBy { it.offset }
        ordered.zipWithNext().forEach { (left, right) ->
            val leftEnd = left.offset.toLong() + left.bytes.size.toLong()
            require(leftEnd <= right.offset.toLong()) {
                "Firmware images overlap: ${left.name} and ${right.name}."
            }
        }
    }

    private fun enterBootloader() {
        try {
            // ESP32 DevKit auto-reset sequence used by esptool-compatible UART bridges.
            port.setDTR(false)
            port.setRTS(true)
            sleep(100)
            port.setDTR(true)
            port.setRTS(false)
            sleep(50)
            port.setDTR(false)
            sleep(400)
        } catch (e: Exception) {
            throw IOException(
                "Could not toggle CH340 DTR/RTS for bootloader mode. Hold BOOT, tap EN, then retry.",
                e
            )
        }
    }

    private fun sync(attempts: Int = 10, timeout: Int = 850) {
        val payload = byteArrayOf(0x07, 0x07, 0x12, 0x20) + ByteArray(32) { 0x55 }
        var last: Exception? = null
        repeat(attempts) {
            try {
                command(CMD_SYNC, payload, 0, timeout)
                return
            } catch (e: Exception) {
                if (!port.attached() || e.cause?.message == STATUS_ERROR) throw e
                last = e
                sleep(120)
            }
        }
        throw IOException("ROM sync failed. Turn on Manual BOOT. Hold BOOT, tap EN, release BOOT, then tap Detect ESP32.", last)
    }

    private fun flashRegion(offset: Int, data: ByteArray, onProgress: (Int) -> Unit) {
        val eraseSize = align(data.size, ERASE_SECTOR)
        val blocks = (data.size + BLOCK_SIZE - 1) / BLOCK_SIZE
        val begin = intLe(eraseSize) + intLe(blocks) + intLe(BLOCK_SIZE) + intLe(offset)
        command(CMD_FLASH_BEGIN, begin, 0, 20_000)

        var position = 0
        for (sequence in 0 until blocks) {
            val chunk = ByteArray(BLOCK_SIZE) { 0xFF.toByte() }
            val count = min(BLOCK_SIZE, data.size - position)
            data.copyInto(chunk, 0, position, position + count)
            val payload = intLe(BLOCK_SIZE) + intLe(sequence) + intLe(0) + intLe(0) + chunk
            command(CMD_FLASH_DATA, payload, checksum(chunk), 20_000)
            position += count
            onProgress(((sequence + 1) * 1000 / blocks).coerceIn(0, 1000))
        }
    }

    private fun verifyMd5(image: Esp32Image) {
        val request = intLe(image.offset) + intLe(image.bytes.size) + intLe(0) + intLe(0)
        val response = command(CMD_SPI_FLASH_MD5, request, 0, 15_000)
        // ESP32 ROM (not the downloaded stub) returns 32 ASCII hex characters.
        val actual = response.toString(Charsets.US_ASCII).lowercase()
        val expected = MessageDigest.getInstance("MD5").digest(image.bytes)
            .joinToString("") { "%02x".format(it) }
        if (actual.length != 32 || actual != expected) {
            throw IOException("Checksum mismatch for ${image.name}: expected $expected, got $actual")
        }
    }

    private fun command(opcode: Int, payload: ByteArray, checksum: Int, timeoutMs: Int): ByteArray {
        return try {
            exchange(opcode, payload, checksum, timeoutMs)
        } catch (e: IOException) {
            throw IOException("ROM 0x${opcode.toString(16)} · ${e.message}", e)
        }
    }

    private fun exchange(opcode: Int, payload: ByteArray, checksum: Int, timeoutMs: Int): ByteArray {
        val header = byteArrayOf(
            0, opcode.toByte(), payload.size.toByte(), (payload.size ushr 8).toByte()
        ) + intLe(checksum)
        port.write(slipEncode(header + payload), 12_000)

        val deadline = now() + timeoutMs
        var packet: ByteArray? = null
        while (now() < deadline) {
            val remaining = (deadline - now()).coerceAtLeast(1).toInt()
            val candidate = readSlipPacket(remaining)
            if (candidate.size < 8) continue
            if ((candidate[0].toInt() and 0xFF) != 1) continue
            if ((candidate[1].toInt() and 0xFF) != opcode) continue
            packet = candidate
            break
        }
        val response = packet ?: throw IOException(
            "Timed out waiting for ESP32 ROM response to command 0x${opcode.toString(16)}"
        )

        val declared = (response[2].toInt() and 0xFF) or ((response[3].toInt() and 0xFF) shl 8)
        if (response.size != 8 + declared) throw IOException("Malformed ESP32 response length")
        val body = ClassicRom.responseData(response.copyOfRange(8, response.size))
        registerValue = java.nio.ByteBuffer.wrap(response).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(4)
        return body
    }

    private fun readSlipPacket(timeoutMs: Int): ByteArray {
        val deadline = now() + timeoutMs
        val output = ByteArrayOutputStream()
        var started = false
        var escaped = false
        while (now() < deadline) {
            val remaining = (deadline - now()).coerceAtLeast(1).toInt()
            // Preserve subsequent replies when several ROM packets arrive together.
            if (cursor >= available) {
                available = port.read(incoming, min(remaining, 250))
                cursor = 0
            }
            while (cursor < available) {
                val value = incoming[cursor++].toInt() and 0xFF
                if (value == SLIP_END) {
                    if (started && output.size() > 0) return output.toByteArray()
                    started = true
                    escaped = false
                    output.reset()
                } else if (started) {
                    if (escaped) {
                        output.write(
                            when (value) {
                                SLIP_ESC_END -> SLIP_END
                                SLIP_ESC_ESC -> SLIP_ESC
                                else -> throw IOException("Invalid SLIP escape in ESP32 response")
                            }
                        )
                        escaped = false
                    } else if (value == SLIP_ESC) {
                        escaped = true
                    } else {
                        output.write(value)
                    }
                    if (output.size() > MAX_SLIP_PACKET) {
                        throw IOException("ESP32 ROM response exceeded the packet safety limit")
                    }
                }
            }
        }
        throw IOException("Timed out waiting for ESP32 ROM packet")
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

internal fun UsbSerialPort.readWithRecovery(buffer: ByteArray, timeout: Int,
    connection: android.hardware.usb.UsbDeviceConnection?, attached: () -> Boolean): Int {
    val adapter = driver.device
    // CH340 has raw UART payloads. Read one endpoint packet at a time, so an
    // exact 64-byte packet doesn't wait for a short packet or a control probe.
    // Other USB chips may add headers and must stay on their driver path.
    if (adapter.vendorId == 0x1a86 && adapter.productId == 0x7523 && connection != null) {
        val endpoint = checkNotNull(readEndpoint) { "Missing CH340 input endpoint" }
        val length = minOf(buffer.size, endpoint.maxPacketSize)
        return readCh340(timeout, attached, { SystemClock.elapsedRealtime() }, { SystemClock.sleep(40) }) {
            connection.bulkTransfer(endpoint, buffer, length, timeout)
        }
    }
    return readSerial(adapter.vendorId, adapter.productId, attached, { SystemClock.sleep(60) }) {
        read(buffer, timeout)
    }
}
