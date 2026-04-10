package com.fullthrottlediag.app.core.bt

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.util.Log
import com.fullthrottlediag.app.core.bt.discovery.TransportKind
import com.fullthrottlediag.app.core.debug.DebugNdjson
import com.fullthrottlediag.app.core.bt.transport.BleUartTransport
import com.fullthrottlediag.app.core.bt.transport.ClassicRfcommTransport
import com.fullthrottlediag.app.core.bt.transport.ObdTransport
import com.fullthrottlediag.app.core.repository.ObdDevicePreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates Classic/BLE transports, ELM session, favorites, and reconnection.
 */
@Singleton
class ObdConnectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: ObdDevicePreferencesRepository,
    bluetoothManager: BluetoothManager,
) {

    companion object {
        private const val TAG = "FtdObdConn"
        private const val MAX_RECONNECT_ATTEMPTS = 8
    }

    private val adapter = bluetoothManager.adapter
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var reconnectJob: Job? = null

    /** Single-writer mutex for [ObdTransport] — shared with [ObdSession] and workshop raw commands. */
    private val transportIoMutex = Mutex()

    private val _state = MutableStateFlow(ObdBluetoothService.BtState.Disconnected)
    val state: StateFlow<ObdBluetoothService.BtState> = _state.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _frameFlow = MutableSharedFlow<ObdFrame>(replay = 1, extraBufferCapacity = 32)
    val frameFlow: SharedFlow<ObdFrame> = _frameFlow.asSharedFlow()

    private var session: ObdSession? = null
    private var transport: ObdTransport? = null
    private var reconnectAttempts = 0
    private var targetAddress: String? = null
    private var targetHint: TransportKind = TransportKind.AUTO
    private var lastDisplayName: String? = null

    suspend fun tryAutoConnect() {
        if (_state.value == ObdBluetoothService.BtState.Connected ||
            _state.value == ObdBluetoothService.BtState.Connecting ||
            _state.value == ObdBluetoothService.BtState.Reconnecting
        ) {
            return
        }
        val saved = prefs.lastDevice.first() ?: return
        userInitiatedConnect(saved.address, saved.transport)
    }

    suspend fun connect(deviceAddress: String, transportHint: TransportKind = TransportKind.AUTO) {
        userInitiatedConnect(deviceAddress.trim(), transportHint)
    }

    private suspend fun userInitiatedConnect(address: String, hint: TransportKind) {
        reconnectJob?.cancel()
        reconnectAttempts = 0
        attemptConnect(address, hint, isUserInitiated = true)
    }

    private suspend fun attemptConnect(
        address: String,
        hint: TransportKind,
        isUserInitiated: Boolean,
    ) = withContext(Dispatchers.IO) {
        if (address.isBlank()) {
            _lastError.value = "No OBD adapter address"
            _state.value = ObdBluetoothService.BtState.Error
            return@withContext
        }

        stopSession()

        if (adapter == null || !adapter.isEnabled) {
            // #region agent log
            DebugNdjson.log(
                location = "ObdConnectionManager.kt:attemptConnect",
                message = "bt_adapter_unavailable",
                hypothesisId = "H1",
                data = mapOf(
                    "adapterNull" to (adapter == null),
                    "enabled" to (adapter?.isEnabled == true),
                    "addressLen" to address.length,
                ),
            )
            // #endregion
            _lastError.value = "Bluetooth is off"
            _state.value = ObdBluetoothService.BtState.Error
            return@withContext
        }

        _state.value = ObdBluetoothService.BtState.Connecting
        if (isUserInitiated) _lastError.value = null

        targetAddress = address
        targetHint = hint

        val device = adapter.getRemoteDevice(address)
        val t = openTransport(device, hint)
        if (t == null) {
            // #region agent log
            DebugNdjson.log(
                location = "ObdConnectionManager.kt:attemptConnect",
                message = "open_transport_failed",
                hypothesisId = "H2",
                data = mapOf(
                    "hint" to hint.name,
                    "addressLen" to address.length,
                ),
            )
            // #endregion
            val msg = "Could not open serial link (try pairing in system settings)"
            Log.e(TAG, msg)
            _lastError.value = msg
            _state.value = ObdBluetoothService.BtState.Error
            return@withContext
        }
        transport = t

        val obdSession = ObdSession(
            transport = t,
            scope = scope,
            transportIoMutex = transportIoMutex,
            onFrame = { frame -> _frameFlow.emit(frame) },
            onIoFailure = { scheduleReconnectAfterIoFailure() },
        )
        session = obdSession
        obdSession.start()
        _state.value = ObdBluetoothService.BtState.Connected
        reconnectAttempts = 0
        // #region agent log
        DebugNdjson.log(
            location = "ObdConnectionManager.kt:attemptConnect",
            message = "connected",
            hypothesisId = "H2",
            data = mapOf(
                "transport" to t::class.simpleName,
                "hint" to hint.name,
            ),
        )
        // #endregion

        val kindForPrefs = when (t) {
            is ClassicRfcommTransport -> TransportKind.CLASSIC
            is BleUartTransport -> TransportKind.BLE
            else -> TransportKind.AUTO
        }
        prefs.saveLastDevice(address, kindForPrefs, lastDisplayName ?: device.name)
    }

    private fun scheduleReconnectAfterIoFailure() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            stopSession()
            reconnectAttempts++
            if (reconnectAttempts > MAX_RECONNECT_ATTEMPTS) {
                _lastError.value = "OBD connection lost (max retries)"
                _state.value = ObdBluetoothService.BtState.Error
                return@launch
            }
            _state.value = ObdBluetoothService.BtState.Reconnecting
            val backoff = minOf(4000L, 500L shl (reconnectAttempts - 1))
            delay(backoff)
            val addr = targetAddress ?: return@launch
            attemptConnect(addr, targetHint, isUserInitiated = false)
        }
    }

    private suspend fun openTransport(device: BluetoothDevice, hint: TransportKind): ObdTransport? {
        return when (hint) {
            TransportKind.CLASSIC -> tryClassic(device)
            TransportKind.BLE -> tryBle(device)
            TransportKind.AUTO -> tryClassic(device) ?: tryBle(device)
        }
    }

    private suspend fun tryClassic(device: BluetoothDevice): ObdTransport? {
        val c = ClassicRfcommTransport()
        val r = c.connect(device)
        return if (r.isSuccess) c else {
            c.close()
            null
        }
    }

    private suspend fun tryBle(device: BluetoothDevice): ObdTransport? {
        val b = BleUartTransport(context)
        val r = b.connect(device)
        return if (r.isSuccess) b else {
            b.close()
            null
        }
    }

    fun disconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
        reconnectAttempts = 0
        targetAddress = null
        stopSession()
        _state.value = ObdBluetoothService.BtState.Disconnected
        _lastError.value = null
    }

    private fun stopSession() {
        session?.stop()
        session = null
        transport?.close()
        transport = null
    }

    fun onAclDisconnected(deviceAddress: String?) {
        if (deviceAddress == null || deviceAddress != targetAddress) return
        if (_state.value != ObdBluetoothService.BtState.Connected &&
            _state.value != ObdBluetoothService.BtState.Reconnecting
        ) {
            return
        }
        scheduleReconnectAfterIoFailure()
    }

    fun setDisplayNameForNextConnect(name: String?) {
        lastDisplayName = name
    }

    fun isTransportConnected(): Boolean =
        transport != null && _state.value == ObdBluetoothService.BtState.Connected

    /**
     * Send one ELM/ASCII line (e.g. `ATI`, `AT SH ...`, hex UDS) with the same serialization as live PID polling.
     * Returns null if not connected or I/O failed.
     */
    suspend fun sendRawLine(line: String, timeoutMs: Long = 2000L): String? = withContext(Dispatchers.IO) {
        val t = transport ?: return@withContext null
        if (_state.value != ObdBluetoothService.BtState.Connected) return@withContext null
        transportIoMutex.withLock {
            try {
                t.sendLine(line.trim(), timeoutMs)
            } catch (e: Exception) {
                Log.e(TAG, "sendRawLine: ${e.message}")
                null
            }
        }
    }
}
