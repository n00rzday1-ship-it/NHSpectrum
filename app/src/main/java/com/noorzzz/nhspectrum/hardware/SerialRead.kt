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
