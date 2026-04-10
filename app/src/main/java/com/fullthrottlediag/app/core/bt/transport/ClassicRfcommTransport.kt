package com.fullthrottlediag.app.core.bt.transport

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/**
 * ELM327 over Bluetooth Classic SPP (RFCOMM). Tries secure RFCOMM first, then insecure
 * (some OEM / tablet stacks require insecure for certain adapters).
 */
class ClassicRfcommTransport : ObdTransport {

    companion object {
        private const val TAG = "FtdObdClassic"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private val ioMutex = Mutex()

    override val isActive: Boolean
        get() = socket?.isConnected == true

    suspend fun connect(device: BluetoothDevice): Result<Unit> = withContext(Dispatchers.IO) {
        close()
        val s = try {
            device.createRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Secure RFCOMM failed (${e.message}), trying insecure…")
            try {
                device.createInsecureRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
            } catch (e2: Exception) {
                if (e2 is CancellationException) throw e2
                return@withContext Result.failure(e2)
            }
        }
        socket = s
        inputStream = s.inputStream
        outputStream = s.outputStream
        Result.success(Unit)
    }

    override suspend fun sendLine(command: String, timeoutMs: Long): String? = ioMutex.withLock {
        withContext(Dispatchers.IO) {
            val out = outputStream ?: return@withContext null
            val inp = inputStream ?: return@withContext null
            try {
                out.write("$command\r".toByteArray(Charsets.US_ASCII))
                out.flush()
                val buf = StringBuilder()
                val start = System.currentTimeMillis()
                while (System.currentTimeMillis() - start < timeoutMs) {
                    if (inp.available() > 0) {
                        val b = inp.read()
                        if (b == '>'.code) break
                        if (b >= 0) buf.append(b.toChar())
                    } else {
                        Thread.sleep(10)
                    }
                }
                buf.toString().trim()
            } catch (e: IOException) {
                Log.e(TAG, "sendLine failed: ${e.message}")
                null
            }
        }
    }

    override fun close() {
        try {
            inputStream?.close()
        } catch (_: Exception) { }
        try {
            outputStream?.close()
        } catch (_: Exception) { }
        try {
            socket?.close()
        } catch (_: Exception) { }
        inputStream = null
        outputStream = null
        socket = null
    }
}
