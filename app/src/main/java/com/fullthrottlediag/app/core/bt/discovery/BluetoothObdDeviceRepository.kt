package com.fullthrottlediag.app.core.bt.discovery

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.fullthrottlediag.app.core.bt.BluetoothPermissions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Merges bonded adapters, Classic discovery, and BLE scan results (industry pattern: one unified list).
 */
@Singleton
class BluetoothObdDeviceRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    bluetoothManager: BluetoothManager,
) {

    companion object {
        private const val TAG = "FtdObdDevices"

        fun looksLikeObdAdapter(name: String?): Boolean {
            if (name.isNullOrBlank()) return false
            val n = name.uppercase()
            val hints = listOf(
                "OBD", "ELM", "OBDII", "OBDLINK", "VGATE", "VLINK", "327",
                "MX+", "MX ", "CARISTA", "VEEPEAK", "BAFX", "V-LINK", "SCAN",
                "ADAPTER", "OBD2", "OBD 2",
            )
            return hints.any { n.contains(it) }
        }
    }

    private val adapter = bluetoothManager.adapter
    private val merged = ConcurrentHashMap<String, DiscoveredObdDevice>()
    private val _devices = MutableStateFlow<List<DiscoveredObdDevice>>(emptyList())
    val devices: StateFlow<List<DiscoveredObdDevice>> = _devices.asStateFlow()

    private var classicReceiver: BroadcastReceiver? = null
    private var leScanner: BluetoothLeScanner? = null
    private var bleCallback: ScanCallback? = null

    private fun emit() {
        _devices.value = merged.values.sortedWith(
            compareByDescending<DiscoveredObdDevice> { it.bonded }
                .thenByDescending { it.rssi ?: Int.MIN_VALUE },
        )
    }

    @SuppressLint("MissingPermission")
    fun startScanning() {
        if (!BluetoothPermissions.canScanAndConnect(context)) {
            Log.w(TAG, "startScanning: missing Bluetooth permissions")
            return
        }
        if (adapter == null || !adapter.isEnabled) return

        merged.clear()
        addBondedDevices()
        emit()

        // Classic discovery
        try {
            adapter.cancelDiscovery()
        } catch (_: Exception) { }

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val dev: BluetoothDevice? =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                        dev?.let { putClassicCandidate(it, rssi) }
                    }
                    android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        Log.d(TAG, "Classic discovery finished")
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        classicReceiver = receiver
        try {
            adapter.startDiscovery()
        } catch (e: SecurityException) {
            Log.e(TAG, "startDiscovery: ${e.message}")
        }

        // BLE scan
        leScanner = adapter.bluetoothLeScanner
        bleCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                putBleCandidate(result.device, result.rssi)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                results?.forEach { putBleCandidate(it.device, it.rssi) }
            }
        }
        try {
            leScanner?.startScan(
                null,
                ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build(),
                bleCallback!!,
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "BLE scan: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        classicReceiver?.let {
            try {
                context.unregisterReceiver(it)
            } catch (_: Exception) { }
        }
        classicReceiver = null
        try {
            adapter?.cancelDiscovery()
        } catch (_: Exception) { }
        try {
            bleCallback?.let { leScanner?.stopScan(it) }
        } catch (_: Exception) { }
        bleCallback = null
        leScanner = null
    }

    @SuppressLint("MissingPermission")
    private fun addBondedDevices() {
        val bonded = try {
            adapter?.bondedDevices.orEmpty()
        } catch (e: SecurityException) {
            emptySet()
        }
        for (d in bonded) {
            val name = d.name
            if (!looksLikeObdAdapter(name) && name.isNullOrBlank()) continue
            merged[d.address] = DiscoveredObdDevice(
                address = d.address,
                name = name,
                rssi = null,
                transportKind = TransportKind.AUTO,
                supportsClassic = true,
                supportsBle = true,
                bonded = true,
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun putClassicCandidate(d: BluetoothDevice, rssi: Int) {
        val name = d.name
        if (!looksLikeObdAdapter(name)) return
        val existing = merged[d.address]
        merged[d.address] = DiscoveredObdDevice(
            address = d.address,
            name = name ?: existing?.name,
            rssi = rssi.takeIf { it != Short.MIN_VALUE.toInt() } ?: existing?.rssi,
            transportKind = TransportKind.CLASSIC,
            supportsClassic = true,
            supportsBle = existing?.supportsBle ?: false,
            bonded = existing?.bonded == true,
        )
        emit()
    }

    @SuppressLint("MissingPermission")
    private fun putBleCandidate(d: BluetoothDevice, rssi: Int) {
        val name = d.name
        val existing = merged[d.address]
        when {
            looksLikeObdAdapter(name) -> { /* keep */ }
            existing != null -> { /* update RSSI for known device */ }
            else -> return
        }
        merged[d.address] = DiscoveredObdDevice(
            address = d.address,
            name = name ?: existing?.name,
            rssi = rssi,
            transportKind = TransportKind.BLE,
            supportsClassic = existing?.supportsClassic ?: false,
            supportsBle = true,
            bonded = existing?.bonded == true,
        )
        emit()
    }
}
