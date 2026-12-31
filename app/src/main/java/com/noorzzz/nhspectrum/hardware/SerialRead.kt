package com.noorzzz.nhspectrum.hardware

import java.io.IOException

internal const val STATUS_ERROR = "USB get_status request failed"

// Some CH340 hosts intermittently fail the driver's status check on an idle read.
// Retry reads only. Never replay a flash command or follow a re-enumerated port.
internal inline fun readSerial(vid: Int, pid: Int, attached: () -> Boolean,
                               backoff: () -> Unit, read: () -> Int): Int {
    var retries = 0
    while (true) {
        try {
            return read()
        } catch (error: IOException) {
            if (vid != 0x1a86 || pid != 0x7523 || error.message != STATUS_ERROR ||
                retries++ >= 2 || !attached()) throw error
            backoff()
            if (!attached()) throw error
        }
    }
}

// Android returns -1 for a normal elapsed bulk timeout as well as for failures.
// Only idle reads on the original, still-attached port may continue indefinitely.
internal fun readCh340(timeout: Int, present: () -> Boolean, now: () -> Long,
                       backoff: () -> Unit, read: () -> Int): Int {
    repeat(3) { attempt ->
        val start = now()
        val count = read()
        if (count > 0) return count
        val elapsed = now() - start
        if (!present()) throw IOException("CH340 USB disconnected")
        if (elapsed >= timeout - minOf(20, timeout / 5)) return 0
        if (attempt < 2) {
            backoff()
            if (!present()) throw IOException("CH340 USB disconnected")
        }
    }
    throw IOException("CH340 read failed repeatedly. Check power and reconnect USB.")
}
