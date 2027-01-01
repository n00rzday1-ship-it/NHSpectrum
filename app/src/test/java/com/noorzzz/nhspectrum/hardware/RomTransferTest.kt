package com.noorzzz.nhspectrum.hardware

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Test

/** Exercises archived ROM framing, register probe, byte transfer and verification
 * against a test-only ROM peer. Never used by the app or a hardware connection. */
class RomTransferTest {
    private class Peer(val mib: Int, val corrupt: Boolean = false) : RomWire {
        val storage = ByteArray(mib * 1048576)
        var syncs = 0
        var completed = false
        var verifications = 0
        val erases = mutableListOf<Int>()
        private var replies = byteArrayOf()
        private var pos = 0
        private var address = 0
        private var block = 0
        private var id = 0
        override fun attached() = true
        override fun setDTR(value: Boolean) = fail("Unexpected reset")
        override fun setRTS(value: Boolean) = fail("Unexpected reset")
        override fun read(data: ByteArray, timeoutMs: Int): Int {
            val n = minOf(37, replies.size - pos)
            check(n > 0)
            replies.copyInto(data, 0, pos, pos+n)
            pos += n
            return n
        }
        override fun write(data: ByteArray, timeoutMs: Int) {
            val raw = ByteArrayOutputStream()
            var escape = false
            assertEquals(192, data.first().toInt() and 255)
            assertEquals(192, data.last().toInt() and 255)
            for (i in 1 until data.lastIndex) {
                val v = data[i].toInt() and 255
                if (escape) {
                    raw.write(when(v) { 220 -> 192; 221 -> 219; else -> error("Bad escape") })
                    escape = false
                } else if (v == 219) escape = true
                else { check(v != 192); raw.write(v) }
            }
            val b = ByteBuffer.wrap(raw.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(0, b.get().toInt())
            val op = b.get().toInt()
            assertEquals(b.capacity()-8,b.short.toInt())
            val checkByte = b.int
            var value = 0
            var extra = ByteArray(0)
            when (op) {
                8 -> { syncs++; assertEquals(36,b.remaining()) }
                10 -> value = when (b.int) {
                    0x40001000 -> 0xf01d83
                    0x3ff42080 -> id
                    else -> 0
                }
                9 -> if (b.int == 0x3ff42000) id = if (mib == 2) 0x1540ef else 0x1640ef
                13 -> assertEquals(8,b.remaining())
                11 -> assertEquals(storage.size,b.getInt(4+8))
                2 -> {
                    val n = b.int
                    assertTrue(n >= b.int*1024)
                    assertEquals(1024,b.int)
                    address = b.int
                    erases.add(address)
                    storage.fill((-1).toByte(),address,address+n)
                    block = 0
                }
                3 -> {
                    assertEquals(1024,b.int)
                    assertEquals(block++,b.int)
                    assertEquals(0L,b.long)
                    val bytes = ByteArray(1024)
                    b.get(bytes)
                    assertEquals(checkByte,bytes.fold(0xef) { a,v -> a xor (v.toInt() and 255) })
                    bytes.copyInto(storage,address)
                    address += bytes.size
                }
                19 -> {
                    val start = b.int
                    val bytes = storage.copyOfRange(start,start+b.int)
                    if (corrupt) bytes[0] = 0
                    extra = MessageDigest.getInstance("MD5").digest(bytes)
                        .joinToString("") { "%02x".format(it) }.toByteArray()
                    verifications++
                }
                4 -> { assertEquals(1,b.int); completed = true }
                else -> error("Unexpected opcode $op")
            }
            val response = ByteBuffer.allocate(12+extra.size).order(ByteOrder.LITTLE_ENDIAN)
                .put(1).put(op.toByte()).putShort((extra.size+4).toShort()).putInt(value).put(extra).array()
            val out = ByteArrayOutputStream()
            out.write(replies,pos,replies.size-pos)
            repeat(if (op == 8) 8 else 1) {
                out.write(192)
                response.forEach {
                    when (val v = it.toInt() and 255) {
                        192 -> { out.write(219); out.write(220) }
                        219 -> { out.write(219); out.write(221) }
                        else -> out.write(v)
                    }
                }
                out.write(192)
            }
            replies = out.toByteArray()
            pos = 0
        }
    }

    private fun packageFor(mib: Int): List<Esp32Image> {
        val path = File("../build/desktop-packages/huntware-$mib.zip")
        if (System.getenv("GITHUB_ACTIONS") != "true") org.junit.Assume.assumeTrue(path.exists())
        return ZipFile(path).use { zip ->
            val images = listOf("bootloader.bin" to 0x1000,"partitions.bin" to 0x8000,"firmware.bin" to 0x10000)
                .map { (name, offset) -> Esp32Image(name, offset, zip.getInputStream(zip.getEntry(name)).use { it.readBytes() }) }
            FirmwareLayout.validate(images[0].bytes,images[1].bytes,images[2].bytes,mib*1048576)
            images
        }
    }

    @Test fun bothWebArchivesRoundTripThroughOneRomSession() {
        for (mib in listOf(2,4)) {
            val images = packageFor(mib)
            val peer = Peer(mib)
            val loader = Esp32RomFlasher(peer,mib == 2) {}
            val id = loader.probe()
            assertTrue(peer.erases.isEmpty())
            loader.flash(id,images,false) { _,_ -> }
            assertEquals(1,peer.syncs)
            assertEquals(3,peer.verifications)
            assertTrue(peer.completed)
            assertEquals(images.map { it.offset },peer.erases)
            for (file in images) assertArrayEquals(file.bytes,
                peer.storage.copyOfRange(file.offset,file.offset+file.bytes.size))
        }
    }

    @Test fun badDigestStopsBeforeNextErase() {
        val images = packageFor(4)
        val peer = Peer(4, true)
        val loader = Esp32RomFlasher(peer,true) {}
        val id = loader.probe()
        assertThrows(IOException::class.java) { loader.flash(id,images,false) { _,_ -> } }
        assertEquals(listOf(4096),peer.erases)
        assertFalse(peer.completed)
    }
}
