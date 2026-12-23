package com.noorzzz.nhspectrum.hardware

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CompanionPolicyTest {
    @Test fun refuseUnknownFirmwareAndMissingCapacity() {
        val fw = "huntware-wroom32-1.0.0"
        val chip = "ESP32-WROOM-32"
        assertNull(CompanionProfile.parse(2, chip, fw, 2097152))
        assertNull(CompanionProfile.parse(1, chip, "generic", 2097152))
        assertFalse(CompanionProfile.parse(1, chip, fw, 0)!!.allowsWroomUpdate)
        assertFalse(CompanionProfile.parse(1, "ESP32-S3", "huntware-esp32-passive-1.1.0", 4194304)!!.allowsWroomUpdate)
        assertTrue(CompanionProfile.parse(1, chip, fw, 2097152)!!.allowsWroomUpdate)
    }

    @Test fun fragmentedUnicodeOversizeSuffixAndReset() {
        val lines = SerialLines(6)
        val received = mutableListOf<String>()
        var errors = 0
        for (byte in "é\r\n1234567{}\n{}\nabc".toByteArray())
            lines.accept(byteArrayOf(byte), { errors++ }, { received.add(it) })
        lines.reset()
        lines.accept("d\n".toByteArray(), { errors++ }, { received.add(it) })
        assertEquals(listOf("é", "{}", "d"), received)
        assertEquals(1, errors)
    }

    @Test fun imageAndPartitionBoundsFailClosed() {
        val boot = ByteArray(32).apply { this[0] = 0xe9.toByte(); this[1] = 2; this[3] = 0x10 }
        val app = boot.copyOf()
        val table = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(0x50aa).putShort(0).putInt(0x10000).putInt(0x1f0000).array()
        val capacity = 2097152
        FirmwareLayout.validate(boot,table,app,capacity)
        assertThrows(IllegalArgumentException::class.java) { FirmwareLayout.validate(boot,table,app,4194304) }
        assertThrows(IllegalArgumentException::class.java) { FirmwareLayout.validate(boot,table,app.copyOf(0x1f0001),capacity) }
        assertThrows(IllegalArgumentException::class.java) { FirmwareLayout.validate(boot,table+table,app,capacity) }
        assertThrows(IllegalArgumentException::class.java) { FirmwareLayout.validate(boot,table.copyOf(5),app,capacity) }
        app[12] = 9
        assertThrows(IllegalArgumentException::class.java) { FirmwareLayout.validate(boot,table,app,capacity) }
    }
}
