package com.noorzzz.nhspectrum.hardware

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class ClassicRomTest {
    @Test fun classicStatusStartsFourBytesFromEnd() {
        val payload = "0123456789abcdef0123456789abcdef".toByteArray()
        assertArrayEquals(payload, ClassicRom.responseData(payload + ByteArray(4)))
        assertThrows(IOException::class.java) { ClassicRom.responseData(byteArrayOf(1, 7, 0, 0)) }
        assertThrows(IOException::class.java) { ClassicRom.responseData(byteArrayOf(0, 0)) }
    }

    @Test fun romBlockPaddingCannotCrossASectorBoundary() {
        assertEquals(0, ClassicRom.SECTOR_BYTES % ClassicRom.BLOCK_BYTES)
        val parameters = ByteBuffer.wrap(ClassicRom.spiParameters(2097152)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(listOf(0,2097152,65536,4096,256,65535), List(6) { parameters.int })
        assertThrows(IllegalArgumentException::class.java) { ClassicRom.spiParameters(0) }
    }
}
