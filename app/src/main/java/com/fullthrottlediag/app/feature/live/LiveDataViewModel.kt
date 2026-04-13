package com.fullthrottlediag.app.feature.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LiveDataViewModel @Inject constructor(
    private val obdService: ObdBluetoothService,
) : ViewModel() {

    val bluetoothState: StateFlow<ObdBluetoothService.BtState> = obdService.state
    val connectError: StateFlow<String?> = obdService.lastError

    private val _liveFrame = MutableStateFlow<ObdFrame?>(null)
    val liveFrame: StateFlow<ObdFrame?> = _liveFrame.asStateFlow()

    private val _frameHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frameHistory: StateFlow<List<ObdFrame>> = _frameHistory.asStateFlow()

    private var collectJob: Job? = null

    fun connect(deviceAddress: String) {
        _liveFrame.value = null
        viewModelScope.launch { obdService.connect(deviceAddress) }
        startCollecting()
    }

    fun disconnect() {
        collectJob?.cancel()
        viewModelScope.launch { obdService.disconnect() }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        collectJob = viewModelScope.launch {
            obdService.frameFlow.collect { frame ->
                _liveFrame.value = frame
                _frameHistory.value = (_frameHistory.value + frame).takeLast(100)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        disconnect()
    }
}
