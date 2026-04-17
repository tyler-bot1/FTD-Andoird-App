package com.fullthrottlediag.app.feature.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.diagnostics.DiagnosticAlert
import com.fullthrottlediag.app.core.diagnostics.DiagnosticRuleEngine
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.diagnostics.sessionId
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import com.fullthrottlediag.app.feature.hub.PidDescriptor
import com.fullthrottlediag.app.feature.hub.ALL_PIDS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

private const val FIRST_FRAME_TIMEOUT_MS = 20_000L

/** Max frames kept per clip (memory + UI). */
private const val MAX_RECORDED_FRAMES = 2_000

@HiltViewModel
class LiveDataViewModel @Inject constructor(
    private val obdService: ObdBluetoothService,
    private val workflowManager: DiagnosticWorkflowManager,
    private val diagRepo: DiagnosticRepository,
) : ViewModel() {

    val bluetoothState: StateFlow<ObdBluetoothService.BtState> = obdService.state
    val connectError: StateFlow<String?> = obdService.lastError

    private val _liveFrame = MutableStateFlow<ObdFrame?>(null)
    val liveFrame: StateFlow<ObdFrame?> = _liveFrame.asStateFlow()

    private val _frameHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frameHistory: StateFlow<List<ObdFrame>> = _frameHistory.asStateFlow()

    private val _activeAlerts = MutableStateFlow<List<DiagnosticAlert>>(emptyList())
    val activeAlerts: StateFlow<List<DiagnosticAlert>> = _activeAlerts.asStateFlow()

    private val _dismissedAlertIds = MutableStateFlow<Set<String>>(emptySet())

    private val _loadingTimedOut = MutableStateFlow(false)
    val loadingTimedOut: StateFlow<Boolean> = _loadingTimedOut.asStateFlow()

    // ── Priority hints for intelligent PID ordering ────────────────────────

    val priorityHints: List<String>
        get() {
            val hints = mutableListOf<String>()
            val sid = workflowManager.state.value.sessionId
            if (sid != null) {
                runCatching { diagRepo.getCachedSession(sid) }.getOrNull()?.customerConcern?.let { concern ->
                    concern.split(",", ";", "|").map { it.trim().lowercase() }.filter { it.isNotBlank() }
                        .forEach { hints.add(it) }
                }
            }
            workflowManager.baselineScan.value?.let { scan ->
                (scan.dtcStored + scan.dtcPending + scan.dtcPermanent)
                    .map { it.lowercase() }
                    .forEach { hints.add(it) }
            }
            return hints
        }

    // ── PID selection ────────────────────────────────────────────────────────

    private val _selectedPids = MutableStateFlow(setOf("rpm", "speed"))
    val selectedPids: StateFlow<Set<String>> = _selectedPids.asStateFlow()

    // ── Recording & Freeze ───────────────────────────────────────────────────

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordedFrames = MutableStateFlow<List<ObdFrame>>(emptyList())
    val recordedFrames: StateFlow<List<ObdFrame>> = _recordedFrames.asStateFlow()

    private val _isFrozen = MutableStateFlow(false)
    val isFrozen: StateFlow<Boolean> = _isFrozen.asStateFlow()

    private val _frozenFrame = MutableStateFlow<ObdFrame?>(null)
    val frozenFrame: StateFlow<ObdFrame?> = _frozenFrame.asStateFlow()

    private val _frozenHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frozenHistory: StateFlow<List<ObdFrame>> = _frozenHistory.asStateFlow()

    // ── Timeline scrubbing ──────────────────────────────────────────────────

    private val _timelinePosition = MutableStateFlow(0)
    val timelinePosition: StateFlow<Int> = _timelinePosition.asStateFlow()

    private val _isTimelineLive = MutableStateFlow(true)
    val isTimelineLive: StateFlow<Boolean> = _isTimelineLive.asStateFlow()

    fun seekTimeline(position: Int) {
        _timelinePosition.value = position
        _isTimelineLive.value = false
    }

    fun returnToLive() {
        _isTimelineLive.value = true
        _timelinePosition.value = (_frameHistory.value.size - 1).coerceAtLeast(0)
    }

    private var collectJob: Job? = null
    private var firstFrameTimeoutJob: Job? = null
    private val loggedAlertIds = mutableSetOf<String>()

    init {
        if (obdService.state.value == ObdBluetoothService.BtState.Connected) {
            startCollecting()
        }
    }

    fun connect(deviceAddress: String) {
        Timber.tag("ObdBt").i("LiveData connect requested addr=${deviceAddress.takeLast(5)}")
        _liveFrame.value = null
        _loadingTimedOut.value = false
        loggedAlertIds.clear()
        viewModelScope.launch { obdService.connect(deviceAddress) }
        startCollecting()
    }

    fun disconnect() {
        Timber.tag("ObdBt").i("LiveData disconnect requested")
        cancelFirstFrameTimeout()
        collectJob?.cancel()
        viewModelScope.launch { obdService.disconnect() }
    }

    fun dismissAlert(alertId: String) {
        _dismissedAlertIds.value = _dismissedAlertIds.value + alertId
    }

    fun clearLoadingTimeout() {
        _loadingTimedOut.value = false
    }

    // ── PID selection ────────────────────────────────────────────────────────

    fun togglePidSelection(pid: String) {
        val current = _selectedPids.value
        _selectedPids.value = if (pid in current) current - pid else current + pid
    }

    fun selectAllPids() {
        _selectedPids.value = ALL_PIDS.map { it.key }.toSet()
    }

    fun clearPidSelection() {
        _selectedPids.value = emptySet()
    }

    // ── Recording ────────────────────────────────────────────────────────────

    fun toggleRecording() {
        if (_isRecording.value) {
            _isRecording.value = false
            Timber.tag("LiveData").i("Recording stopped — ${_recordedFrames.value.size} frames captured")
        } else {
            _recordedFrames.value = emptyList()
            _isRecording.value = true
            Timber.tag("LiveData").i("Recording started")
        }
    }

    /** Clears the in-memory clip from the Live Data screen (next Record starts fresh). */
    fun clearRecordedClip() {
        _recordedFrames.value = emptyList()
        Timber.tag("LiveData").i("Recorded clip cleared")
    }

    // ── Freeze ───────────────────────────────────────────────────────────────

    fun toggleFreeze() {
        if (_isFrozen.value) {
            _isFrozen.value = false
            _frozenFrame.value = null
            _frozenHistory.value = emptyList()
        } else {
            _frozenFrame.value = _liveFrame.value
            _frozenHistory.value = _frameHistory.value.toList()
            _isFrozen.value = true
        }
    }

    // ── Internal ─────────────────────────────────────────────────────────────

    private fun cancelFirstFrameTimeout() {
        firstFrameTimeoutJob?.cancel()
        firstFrameTimeoutJob = null
    }

    private fun scheduleFirstFrameTimeout() {
        cancelFirstFrameTimeout()
        firstFrameTimeoutJob = viewModelScope.launch {
            delay(FIRST_FRAME_TIMEOUT_MS)
            if (_liveFrame.value == null &&
                obdService.state.value == ObdBluetoothService.BtState.Connected
            ) {
                Timber.tag("ObdBt").w("LiveData: no frame within ${FIRST_FRAME_TIMEOUT_MS}ms while Connected")
                _loadingTimedOut.value = true
            }
        }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        _loadingTimedOut.value = false
        scheduleFirstFrameTimeout()
        collectJob = viewModelScope.launch {
            var firstFrame = true
            obdService.frameFlow.collect { frame ->
                cancelFirstFrameTimeout()
                if (firstFrame) {
                    firstFrame = false
                    Timber.tag("ObdBt").i("LiveData first frame — rpm=${frame.rpm} speed=${frame.speed}")
                }

                if (!_isFrozen.value) {
                    _liveFrame.value = frame
                }

                val history = (_frameHistory.value + frame).takeLast(100)
                _frameHistory.value = history

                if (_isTimelineLive.value) {
                    _timelinePosition.value = (history.size - 1).coerceAtLeast(0)
                }

                if (_isRecording.value) {
                    _recordedFrames.value = (_recordedFrames.value + frame).takeLast(MAX_RECORDED_FRAMES)
                }

                val (alerts, _) = DiagnosticRuleEngine.evaluate(frame, history)
                val dismissed = _dismissedAlertIds.value
                _activeAlerts.value = alerts.filter { it.id !in dismissed }

                alerts.forEach { alert ->
                    if (alert.id !in loggedAlertIds) {
                        loggedAlertIds.add(alert.id)
                        Timber.tag("Diag").w("Alert triggered: ${alert.id} — ${alert.title}")
                        FtdTelemetry.log(
                            FtdTelemetry.SEVERITY_WARN, "Diag",
                            "Rule alert: ${alert.title} — ${alert.message}",
                            attributes = mapOf("alert_id" to alert.id, "severity" to alert.severity.name),
                        )
                    }
                }
            }
        }
    }

    override fun onCleared() {
        Timber.tag("ObdBt").i("LiveDataViewModel cleared — disconnecting")
        cancelFirstFrameTimeout()
        super.onCleared()
        disconnect()
    }
}
