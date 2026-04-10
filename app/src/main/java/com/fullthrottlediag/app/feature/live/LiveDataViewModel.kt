package com.fullthrottlediag.app.feature.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.bt.discovery.BluetoothObdDeviceRepository
import com.fullthrottlediag.app.core.bt.discovery.DiscoveredObdDevice
import com.fullthrottlediag.app.core.bt.discovery.TransportKind
import com.fullthrottlediag.app.core.collaboration.CollaborationController
import com.fullthrottlediag.app.core.debug.DebugNdjson
import com.fullthrottlediag.app.core.collaboration.CollaborationUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LiveDataViewModel @Inject constructor(
    private val obdService: ObdBluetoothService,
    private val deviceRepository: BluetoothObdDeviceRepository,
    private val collaborationController: CollaborationController,
) : ViewModel() {

    val bluetoothState: StateFlow<ObdBluetoothService.BtState> = obdService.state
    val lastError: StateFlow<String?> = obdService.lastError
    val discoveredDevices: StateFlow<List<DiscoveredObdDevice>> = deviceRepository.devices

    private val _liveFrame = MutableStateFlow<ObdFrame?>(null)
    val liveFrame: StateFlow<ObdFrame?> = _liveFrame.asStateFlow()

    private val _frameHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frameHistory: StateFlow<List<ObdFrame>> = _frameHistory.asStateFlow()

    private val _collabBroadcastSessionId = MutableStateFlow<Int?>(null)
    val collabBroadcastSessionId: StateFlow<Int?> = _collabBroadcastSessionId.asStateFlow()

    val collabUi: StateFlow<CollaborationUiState> = collaborationController.state

    private var lastCollabSendMs: Long = 0L
    private var autoConnectJob: Job? = null

    init {
        viewModelScope.launch {
            obdService.frameFlow.collect { frame ->
                _liveFrame.value = frame
                _frameHistory.value = (_frameHistory.value + frame).takeLast(100)
                maybeBroadcastCollab(frame)
            }
        }
    }

    /**
     * Called when Live Data screen is shown: scan for dongles and auto-connect to the saved adapter when possible.
     */
    fun onLiveScreenEntered(bluetoothPermissionReady: Boolean) {
        // #region agent log
        DebugNdjson.log(
            location = "LiveDataViewModel.kt:onLiveScreenEntered",
            message = "live_screen_entered",
            hypothesisId = "H3",
            data = mapOf("bluetoothPermissionReady" to bluetoothPermissionReady),
        )
        // #endregion
        autoConnectJob?.cancel()
        autoConnectJob = viewModelScope.launch {
            if (!bluetoothPermissionReady) return@launch
            deviceRepository.startScanning()
            delay(900)
            obdService.tryAutoConnect()
        }
    }

    fun onLiveScreenDisposed() {
        autoConnectJob?.cancel()
        deviceRepository.stopScanning()
    }

    fun connect(device: DiscoveredObdDevice) {
        obdService.setDisplayNameForNextConnect(device.name)
        viewModelScope.launch {
            obdService.connect(device.address, device.transportKind)
        }
    }

    fun connectAutoOrLast() {
        viewModelScope.launch {
            obdService.tryAutoConnect()
        }
    }

    fun connectManual(address: String, transport: TransportKind = TransportKind.AUTO) {
        obdService.setDisplayNameForNextConnect(null)
        viewModelScope.launch {
            obdService.connect(address, transport)
        }
    }

    fun disconnect() {
        viewModelScope.launch { obdService.disconnect() }
    }

    fun setCollabBroadcastSession(sessionId: Int?) {
        val id = sessionId?.takeIf { it > 0 }
        _collabBroadcastSessionId.value = id
        if (id != null) {
            collaborationController.activate(id)
        }
    }

    private fun maybeBroadcastCollab(frame: ObdFrame) {
        if (_collabBroadcastSessionId.value == null) return
        val now = System.currentTimeMillis()
        if (now - lastCollabSendMs < 250) return
        lastCollabSendMs = now
        collaborationController.sendReading(frame)
    }

    override fun onCleared() {
        _collabBroadcastSessionId.value = null
        runBlocking { obdService.disconnect() }
        super.onCleared()
    }
}
