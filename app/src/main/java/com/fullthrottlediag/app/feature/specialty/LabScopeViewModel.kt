package com.fullthrottlediag.app.feature.specialty

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.MockDataManager
import com.fullthrottlediag.app.core.bt.MockObdFrameSource
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.diagnostics.sessionId
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ScopeChannel(
    val label: String,
    val unit: String,
    val color: Color,
    val extract: (ObdFrame) -> Double?,
    val rangeMin: Double,
    val rangeMax: Double,
) {
    RPM("RPM", "rpm", Color(0xFF31D8F0), { it.rpm }, 0.0, 8000.0),
    O2("O2 Sensor", "V", Color(0xFF23C96B), { it.o2Voltage }, 0.0, 1.2),
    MAF("MAF", "g/s", Color(0xFFD7A63A), { it.mafRate }, 0.0, 250.0),
    TPS("Throttle", "%", Color(0xFFE03A4A), { it.throttlePos }, 0.0, 100.0),
    TIMING("Timing Adv", "°", Color(0xFFAB47BC), { it.timingAdvance }, -10.0, 60.0),
    IAT("Intake Temp", "°F", Color(0xFF26A69A), { it.intakeTemp }, -20.0, 250.0),
}

data class ScopeSample(val timestamp: Long, val values: Map<ScopeChannel, Double>)

data class LabScopeUiState(
    val enabledChannels: Set<ScopeChannel> = setOf(ScopeChannel.RPM, ScopeChannel.O2),
    val timeWindowMs: Long = 5_000L,
    val frozen: Boolean = false,
    val samples: List<ScopeSample> = emptyList(),
    val connected: Boolean = false,
)

@HiltViewModel
class LabScopeViewModel @Inject constructor(
    private val obdService: ObdBluetoothService,
    private val mockDataManager: MockDataManager,
    private val workflowManager: com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LabScopeUiState())
    val uiState: StateFlow<LabScopeUiState> = _uiState.asStateFlow()

    private val maxSamples = 600
    private var mockJob: Job? = null
    private var realJob: Job? = null

    private fun isEffectivelyConnected(): Boolean =
        mockDataManager.isEnabled || obdService.state.value == ObdBluetoothService.BtState.Connected

    private fun ingestFrame(frame: ObdFrame) {
        if (_uiState.value.frozen) return
        val values = mutableMapOf<ScopeChannel, Double>()
        for (ch in _uiState.value.enabledChannels) {
            ch.extract(frame)?.let { values[ch] = it }
        }
        if (values.isEmpty()) return
        val sample = ScopeSample(frame.timestamp, values)
        _uiState.update { state ->
            val windowStart = sample.timestamp - state.timeWindowMs
            val trimmed = state.samples
                .filter { it.timestamp >= windowStart }
                .takeLast(maxSamples - 1) + sample
            state.copy(samples = trimmed)
        }
    }

    private fun startMockLoop() {
        if (mockJob?.isActive == true) return
        mockJob = viewModelScope.launch {
            while (true) {
                ingestFrame(MockObdFrameSource.nextFrame())
                delay(800L)
            }
        }
    }

    private fun stopMockLoop() {
        mockJob?.cancel()
        mockJob = null
    }

    init {
        _uiState.update { it.copy(connected = isEffectivelyConnected()) }

        viewModelScope.launch {
            obdService.state.collect { _->
                _uiState.update { it.copy(connected = isEffectivelyConnected()) }
            }
        }

        realJob = viewModelScope.launch {
            obdService.frameFlow.collect { frame -> ingestFrame(frame) }
        }

        viewModelScope.launch {
            mockDataManager.isMockEnabled.collect { mockOn ->
                _uiState.update { it.copy(connected = isEffectivelyConnected()) }
                if (mockOn && obdService.state.value != ObdBluetoothService.BtState.Connected) {
                    startMockLoop()
                } else {
                    stopMockLoop()
                }
            }
        }
    }

    fun toggleChannel(channel: ScopeChannel) {
        _uiState.update { state ->
            val updated = state.enabledChannels.toMutableSet()
            if (channel in updated) updated.remove(channel) else updated.add(channel)
            state.copy(enabledChannels = updated)
        }
    }

    fun setTimeWindow(ms: Long) {
        _uiState.update { it.copy(timeWindowMs = ms) }
    }

    fun toggleFreeze() {
        _uiState.update { it.copy(frozen = !it.frozen) }
    }

    fun getOrCreateSessionId(): Int {
        return workflowManager.state.value.sessionId ?: -1
    }
}
