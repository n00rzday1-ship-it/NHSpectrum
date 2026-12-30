package com.noorzzz.nhspectrum.hardware

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class SerialReadTest {
    @Test fun transientCh340StatusErrorKeepsSamePort() {
        var attempts = 0
        val count = readSerial(0x1a86, 0x7523, { true }, {}) {
            if (++attempts < 3) throw IOException(STATUS_ERROR)
            27
        }
        assertEquals(27, count)
        assertEquals(3, attempts)
    }

    @Test fun disconnectDuringBackoffStopsImmediately() {
        var present = true
        var attempts = 0
        assertThrows(IOException::class.java) {
            readSerial(0x1a86, 0x7523, { present }, { present = false }) {
                attempts++
                throw IOException(STATUS_ERROR)
            }
        }
        assertEquals(1, attempts)
    }

    @Test fun persistentOrOtherFailuresAreSurfaced() {
        fun attempts(pid: Int, reason: String): Int {
            var count = 0
            assertThrows(IOException::class.java) {
                readSerial(0x1a86, pid, { true }, {}) {
                    count++
                    throw IOException(reason)
                }
            }
            return count
        }
        assertEquals(3, attempts(0x7523, STATUS_ERROR))
        assertEquals(1, attempts(0x7523, "port closed"))
        assertEquals(1, attempts(0x1234, STATUS_ERROR))
    }
}
