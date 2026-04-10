package com.fullthrottlediag.app.core.bt.transport

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * ELM327 over BLE using **Nordic UART Service** (used by many ELM327 BLE adapters including OBDLink).
 */
class BleUartTransport(
    private val context: Context,
) : ObdTransport {

    companion object {
        private const val TAG = "FtdObdBle"
        private val NUS_SERVICE: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        private val RX_CHAR: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
        private val TX_CHAR: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
    }

    private var gatt: BluetoothGatt? = null
    private var rxChar: BluetoothGattCharacteristic? = null
    private var txChar: BluetoothGattCharacteristic? = null
    private val responseBuffer = StringBuilder()
    private val ioMutex = Mutex()

    @Volatile
    private var connected = false

    override val isActive: Boolean
        get() = connected && gatt != null

    suspend fun connect(device: BluetoothDevice): Result<Unit> = withContext(Dispatchers.Main) {
        close()
        suspendCoroutine { cont ->
            val finished = AtomicBoolean(false)
            fun finish(r: Result<Unit>) {
                if (finished.compareAndSet(false, true)) cont.resume(r)
            }

            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                    when (newState) {
                        BluetoothProfile.STATE_CONNECTED -> g.discoverServices()
                        BluetoothProfile.STATE_DISCONNECTED -> {
                            connected = false
                            if (status != BluetoothGatt.GATT_SUCCESS && status != 0) {
                                finish(Result.failure(IllegalStateException("BLE disconnect status=$status")))
                            } else {
                                finish(Result.failure(IllegalStateException("BLE disconnected")))
                            }
                        }
                    }
                }

                override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        finish(Result.failure(IllegalStateException("service discovery failed: $status")))
                        return
                    }
                    val svc = g.getService(NUS_SERVICE)
                    if (svc == null) {
                        finish(Result.failure(IllegalStateException("Nordic UART service not found")))
                        return
                    }
                    rxChar = svc.getCharacteristic(RX_CHAR)
                    txChar = svc.getCharacteristic(TX_CHAR)
                    val tx = txChar
                    val rx = rxChar
                    if (tx == null || rx == null) {
                        finish(Result.failure(IllegalStateException("NUS characteristics missing")))
                        return
                    }
                    g.setCharacteristicNotification(tx, true)
                    val desc = tx.getDescriptor(CCCD)
                    if (desc != null) {
                        desc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        g.writeDescriptor(desc)
                    } else {
                        gatt = g
                        connected = true
                        finish(Result.success(Unit))
                    }
                }

                override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                    if (characteristic.uuid == TX_CHAR) {
                        val bytes = characteristic.value ?: return
                        val s = bytes.toString(Charsets.US_ASCII)
                        synchronized(responseBuffer) { responseBuffer.append(s) }
                    }
                }

                override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        finish(Result.failure(IllegalStateException("CCCD write failed: $status")))
                        return
                    }
                    gatt = g
                    connected = true
                    finish(Result.success(Unit))
                }
            }

            val g = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context.applicationContext, false, callback, BluetoothDevice.TRANSPORT_LE)
            } else {
                @Suppress("DEPRECATION")
                device.connectGatt(context.applicationContext, false, callback)
            }
            gatt = g
        }
    }

    override suspend fun sendLine(command: String, timeoutMs: Long): String? = ioMutex.withLock {
        withContext(Dispatchers.Main) {
            val g = gatt ?: return@withContext null
            val rx = rxChar ?: return@withContext null
            synchronized(responseBuffer) { responseBuffer.clear() }
            val payload = "$command\r".toByteArray(Charsets.US_ASCII)
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(rx, payload, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            } else {
                @Suppress("DEPRECATION")
                rx.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                rx.value = payload
                @Suppress("DEPRECATION")
                g.writeCharacteristic(rx)
            }
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                val done = synchronized(responseBuffer) { responseBuffer.contains('>') }
                if (done) break
                delay(10)
            }
            synchronized(responseBuffer) { responseBuffer.toString().trim() }.ifBlank { null }
        }
    }

    override fun close() {
        connected = false
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (e: Exception) {
            Log.w(TAG, "close: ${e.message}")
        }
        gatt = null
        rxChar = null
        txChar = null
        synchronized(responseBuffer) { responseBuffer.clear() }
    }
}
