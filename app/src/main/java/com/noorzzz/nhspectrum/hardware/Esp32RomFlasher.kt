package com.noorzzz.nhspectrum.hardware

import android.os.SystemClock
import com.hoho.android.usbserial.driver.UsbSerialPort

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
