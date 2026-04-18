package com.fullthrottlediag.app.feature.specialty

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.MockDataManager
import com.fullthrottlediag.app.core.bt.MockObdFrameSource
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class DynoPullSample(
    val timestamp: Long,
    val rpm: Double,
    val load: Double,
    val timingAdvance: Double,
    val maf: Double,
    val tps: Double,
    val torqueProxy: Double,
)

data class TuneParameters(
    val timingTarget: String = "",
    val fuelTrimTarget: String = "",
    val boostTarget: String = "",
    val notes: String = "",
)

sealed interface DynoUiState {
    data class Ready(
        val connected: Boolean = false,
        val currentRpm: Double? = null,
        val currentLoad: Double? = null,
        val currentTiming: Double? = null,
        val currentStft: Double? = null,
        val currentLtft: Double? = null,
        val currentMaf: Double? = null,
    ) : DynoUiState

    data class Capturing(
        val elapsedMs: Long = 0,
        val samples: List<DynoPullSample> = emptyList(),
        val peakRpm: Double = 0.0,
        val peakTorqueProxy: Double = 0.0,
    ) : DynoUiState

    data class PullComplete(
        val samples: List<DynoPullSample>,
        val peakRpm: Double,
        val peakTorqueProxy: Double,
        val durationMs: Long,
        val sessionId: Int? = null,
        val creatingSession: Boolean = false,
    ) : DynoUiState

    data class CustomTune(
        val params: TuneParameters = TuneParameters(),
        val currentRpm: Double? = null,
        val currentTiming: Double? = null,
        val currentStft: Double? = null,
        val currentLtft: Double? = null,
        val currentMaf: Double? = null,
        val saved: Boolean = false,
    ) : DynoUiState
}

@HiltViewModel
class DynoTuningViewModel @Inject constructor(
    private val obdService: ObdBluetoothService,
    private val diagRepo: DiagnosticRepository,
    private val mockDataManager: MockDataManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow<DynoUiState>(DynoUiState.Ready())
    val uiState: StateFlow<DynoUiState> = _uiState.asStateFlow()

    private var captureJob: Job? = null
    private var mockLiveJob: Job? = null
    private val maxCaptureDurationMs = 60_000L

    private fun isEffectivelyConnected(): Boolean =
        mockDataManager.isEnabled || obdService.state.value == ObdBluetoothService.BtState.Connected

    private fun handleLiveFrame(frame: ObdFrame) {
        val state = _uiState.value
        if (state is DynoUiState.Ready) {
            _uiState.value = state.copy(
                connected = isEffectivelyConnected(),
                currentRpm = frame.rpm,
                currentLoad = frame.engineLoad,
                currentTiming = frame.timingAdvance,
                currentStft = frame.fuelTrim,
                currentLtft = frame.ltftBank1,
                currentMaf = frame.mafRate,
            )
        } else if (state is DynoUiState.CustomTune) {
            _uiState.value = state.copy(
                currentRpm = frame.rpm,
                currentTiming = frame.timingAdvance,
                currentStft = frame.fuelTrim,
                currentLtft = frame.ltftBank1,
                currentMaf = frame.mafRate,
            )
        }
    }

    private fun startMockLiveLoop() {
        if (mockLiveJob?.isActive == true) return
        mockLiveJob = viewModelScope.launch {
            while (true) {
                handleLiveFrame(MockObdFrameSource.nextFrame())
                delay(800L)
            }
        }
    }

    private fun stopMockLiveLoop() {
        mockLiveJob?.cancel()
        mockLiveJob = null
    }

    init {
        _uiState.update { (it as? DynoUiState.Ready)?.copy(connected = isEffectivelyConnected()) ?: it }

        viewModelScope.launch {
            obdService.state.collect { _ ->
                val state = _uiState.value
                if (state is DynoUiState.Ready) {
                    _uiState.value = state.copy(connected = isEffectivelyConnected())
                }
            }
        }

        viewModelScope.launch {
            obdService.frameFlow.collect { frame -> handleLiveFrame(frame) }
        }

        viewModelScope.launch {
            mockDataManager.isMockEnabled.collect { mockOn ->
                val state = _uiState.value
                if (state is DynoUiState.Ready) {
                    _uiState.value = state.copy(connected = isEffectivelyConnected())
                }
                if (mockOn && obdService.state.value != ObdBluetoothService.BtState.Connected) {
                    startMockLiveLoop()
                } else {
                    stopMockLiveLoop()
                }
            }
        }
    }

    private fun processCapturFrame(frame: ObdFrame, startTime: Long) {
        val state = _uiState.value
        if (state !is DynoUiState.Capturing) return
        val elapsed = System.currentTimeMillis() - startTime
        if (elapsed > maxCaptureDurationMs) {
            finishCapture(state)
            return
        }
        val rpm = frame.rpm ?: return
        val load = frame.engineLoad ?: 0.0
        val timing = frame.timingAdvance ?: 0.0
        val maf = frame.mafRate ?: 0.0
        val tps = frame.throttlePos ?: 0.0
        val torqueProxy = if (rpm > 0) (maf * 14.7 * 0.33 / (rpm / 5252.0)) else 0.0

        val sample = DynoPullSample(
            timestamp = frame.timestamp,
            rpm = rpm,
            load = load,
            timingAdvance = timing,
            maf = maf,
            tps = tps,
            torqueProxy = torqueProxy,
        )
        val newSamples = state.samples + sample
        _uiState.value = state.copy(
            elapsedMs = elapsed,
            samples = newSamples,
            peakRpm = maxOf(state.peakRpm, rpm),
            peakTorqueProxy = maxOf(state.peakTorqueProxy, torqueProxy),
        )
    }

    fun startCapture() {
        val startTime = System.currentTimeMillis()
        stopMockLiveLoop()
        _uiState.value = DynoUiState.Capturing()

        captureJob = viewModelScope.launch {
            if (mockDataManager.isEnabled && obdService.state.value != ObdBluetoothService.BtState.Connected) {
                while (true) {
                    processCapturFrame(MockObdFrameSource.nextFrame(), startTime)
                    if (_uiState.value !is DynoUiState.Capturing) break
                    delay(800L)
                }
            } else {
                obdService.frameFlow.collect { frame ->
                    processCapturFrame(frame, startTime)
                }
            }
        }
    }

    fun stopCapture() {
        val state = _uiState.value
        if (state is DynoUiState.Capturing) {
            finishCapture(state)
        }
        captureJob?.cancel()
        captureJob = null
    }

    private fun finishCapture(state: DynoUiState.Capturing) {
        captureJob?.cancel()
        captureJob = null
        _uiState.value = DynoUiState.PullComplete(
            samples = state.samples,
            peakRpm = state.peakRpm,
            peakTorqueProxy = state.peakTorqueProxy,
            durationMs = state.elapsedMs,
        )
    }

    fun analyzeWithLeroy(onSessionCreated: (Int) -> Unit) {
        val state = _uiState.value
        if (state !is DynoUiState.PullComplete) return
        if (state.creatingSession) return
        // If session was already created for this pull, reuse it
        if (state.sessionId != null) {
            onSessionCreated(state.sessionId)
            return
        }

        _uiState.value = state.copy(creatingSession = true)

        viewModelScope.launch {
            val cachedSession = diagRepo.observeSessionsSnapshot()
                .firstOrNull { it.status == "active" }
            val vehicleMake = cachedSession?.vehicleMake ?: "Unknown"
            val vehicleModel = cachedSession?.vehicleModel ?: "Unknown"
            val vehicleYear = cachedSession?.vehicleYear ?: 2024
            val vehicleVin = cachedSession?.vehicleVin

            val request = CreateSessionRequest(
                title = "Dyno Pull Analysis",
                vehicleMake = vehicleMake,
                vehicleModel = vehicleModel,
                vehicleYear = vehicleYear,
                vehicleVin = vehicleVin,
                customerConcern = buildDynoPullSummary(state),
            )
            when (val result = diagRepo.createSession(request)) {
                is FtdResult.Success -> {
                    val sessionId = result.data.id
                    pushDynoReadings(sessionId, state.samples)
                    _uiState.value = state.copy(sessionId = sessionId, creatingSession = false)
                    onSessionCreated(sessionId)
                }
                is FtdResult.Error -> {
                    Timber.tag("DynoTuning").e("Failed to create session: ${result.message}")
                    _uiState.value = state.copy(creatingSession = false)
                }
                is FtdResult.Loading -> {}
            }
        }
    }

    private suspend fun pushDynoReadings(sessionId: Int, samples: List<DynoPullSample>) {
        val sampled = if (samples.size > 30) {
            val step = samples.size / 30
            samples.filterIndexed { i, _ -> i % step == 0 }.take(30)
        } else samples
        for (s in sampled) {
            val reading = com.fullthrottlediag.app.core.model.AddReadingRequest(
                rpm = s.rpm,
                engineLoad = s.load,
                mafRate = s.maf,
                throttlePos = s.tps,
                timingAdvance = s.timingAdvance,
            )
            diagRepo.addReading(sessionId, reading)
        }
    }

    private fun buildDynoPullSummary(state: DynoUiState.PullComplete): String {
        val sb = StringBuilder()
        sb.appendLine("[DYNO PULL DATA - AI TUNE ANALYSIS REQUESTED]")
        sb.appendLine("Duration: %.1f seconds".format(state.durationMs / 1000.0))
        sb.appendLine("Peak RPM: %.0f".format(state.peakRpm))
        sb.appendLine("Peak Torque Proxy: %.1f".format(state.peakTorqueProxy))
        sb.appendLine("Samples: ${state.samples.size}")
        sb.appendLine()
        sb.appendLine("Please analyze this dyno pull data and recommend an engine tune path.")
        sb.appendLine("Consider timing advance curve, fuel trim behavior, and airflow patterns.")
        sb.appendLine()
        sb.appendLine("RPM sweep data (timestamp, rpm, load%, timing°, maf g/s, tps%):")
        state.samples.takeLast(50).forEach { s ->
            sb.appendLine("  %.0f, %.1f, %.1f, %.1f, %.1f".format(s.rpm, s.load, s.timingAdvance, s.maf, s.tps))
        }
        return sb.toString()
    }

    fun enterCustomTune() {
        _uiState.value = DynoUiState.CustomTune()
    }

    fun exitCustomTune() {
        _uiState.value = DynoUiState.Ready(connected = isEffectivelyConnected())
    }

    fun updateTuneParams(params: TuneParameters) {
        val state = _uiState.value
        if (state is DynoUiState.CustomTune) {
            _uiState.value = state.copy(params = params, saved = false)
        }
    }

    fun saveTuneNotes() {
        val state = _uiState.value
        if (state is DynoUiState.CustomTune) {
            _uiState.value = state.copy(saved = true)
        }
    }

    fun buildShareSummary(): String {
        val state = _uiState.value
        if (state !is DynoUiState.CustomTune) return ""
        val p = state.params
        return buildString {
            appendLine("=== FTD Custom Tune Summary ===")
            if (p.timingTarget.isNotBlank()) appendLine("Timing Target: ${p.timingTarget} °BTDC")
            if (p.fuelTrimTarget.isNotBlank()) appendLine("Fuel Trim Target: ${p.fuelTrimTarget}%")
            if (p.boostTarget.isNotBlank()) appendLine("Boost Target: ${p.boostTarget} psi")
            appendLine()
            state.currentRpm?.let { appendLine("Current RPM: %.0f".format(it)) }
            state.currentTiming?.let { appendLine("Current Timing: %.1f°".format(it)) }
            state.currentStft?.let { appendLine("Current STFT: %.1f%%".format(it)) }
            state.currentLtft?.let { appendLine("Current LTFT: %.1f%%".format(it)) }
            if (p.notes.isNotBlank()) {
                appendLine()
                appendLine("Notes: ${p.notes}")
            }
        }
    }

    fun resetToReady() {
        _uiState.value = DynoUiState.Ready(connected = isEffectivelyConnected())
    }
}
