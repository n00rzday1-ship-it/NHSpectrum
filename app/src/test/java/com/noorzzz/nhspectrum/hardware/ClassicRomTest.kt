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

    @Test fun unsupportedAndProtectedChipsCannotReachSpi() {
        for (block in listOf(0x40001000,0x3ff5a000,0x3ff5a018)) {
            assertThrows(IllegalArgumentException::class.java) {
                ClassicProbe.identify({ address ->
                    if (address == block) -1 else if (address == 0x40001000) 0xf01d83 else 0
                }, { fail("Unexpected SPI attach") }, { _,_ -> fail("Unexpected write") })
            }
        }
    }

    @Test fun firstInstallChecksThePhysicalFlashAndRestoresRegisters() {
        val spi = 0x3ff42000
        for (id in listOf(0x1540ef,0x1640c8)) {
            val registers = mutableMapOf(spi+28 to 1234, spi+36 to 4321, spi+44 to 30, spi+128 to 42)
            val old = registers.toMap()
            var commands = 0
            val result = ClassicProbe.identify({ address ->
                if (address == 0x40001000) 0xf01d83 else registers[address] ?: 0
            }, {}, { address,value ->
                if (address == spi) {
                    assertEquals(0x7000009f,registers[spi+36])
                    registers[spi+128] = id
                    commands++
                } else registers[address] = value
            })
            assertEquals(2,commands)
            assertEquals(old,registers)
            assertEquals(id,result)
            assertEquals(if (id == 0x1540ef) 2 else 4,BootReport(7,result).mib)
        }
    }

    @Test fun badOrChangingIdBlocksInstall() {
        assertThrows(IllegalArgumentException::class.java) { ClassicProbe.capacity(0x1640ff) }
        assertThrows(IllegalStateException::class.java) { ClassicProbe.capacity(0x1740ef) }
        var reads = 0
        assertThrows(IllegalArgumentException::class.java) {
            ClassicProbe.identify({ address -> when (address) {
                0x40001000 -> 0xf01d83
                0x3ff42080 -> 0x1640ef + reads++
                else -> 0
            } }, {}, { _,_ -> })
        }
    }
}
