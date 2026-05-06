package com.fullthrottlediag.app.core.usb

import com.hoho.android.usbserial.driver.UsbSerialPort
import java.io.InputStream
import java.io.OutputStream

/**
 * Adapts [UsbSerialPort.read] into a standard [InputStream] so the shared
 * ELM327 send/receive loop in [ObdBluetoothService] can work over USB OTG
 * without any changes to the polling engine.
 *
 * Bytes are drained from the port in short (20 ms) bursts and queued in
 * memory. The [available] call triggers a drain first, which lets the
 * existing `if (available > 0) { repeat(available) { read() } }` polling
 * pattern return accurate counts.
 */
class UsbSerialInputStream(private val port: UsbSerialPort) : InputStream() {

    private val readBuf = ByteArray(4096)
    private val queue = ArrayDeque<Byte>()

    private fun drain() {
        try {
            val n = port.read(readBuf, 20)
            for (i in 0 until n) queue.addLast(readBuf[i])
        } catch (_: Exception) {
            // Port may not have data yet — suppress and let the caller retry.
        }
    }

    override fun available(): Int {
        drain()
        return queue.size
    }

    override fun read(): Int {
        if (queue.isEmpty()) drain()
        return if (queue.isEmpty()) -1 else queue.removeFirst().toInt() and 0xFF
    }
}

/**
 * Adapts [UsbSerialPort.write] into a standard [OutputStream].
 */
class UsbSerialOutputStream(private val port: UsbSerialPort) : OutputStream() {
    override fun write(b: Int) = port.write(byteArrayOf(b.toByte()), 500)
    override fun write(b: ByteArray) = port.write(b, 500)
    override fun write(b: ByteArray, off: Int, len: Int) =
        port.write(b.copyOfRange(off, off + len), 500)
}
