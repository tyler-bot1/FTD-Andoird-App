package com.fullthrottlediag.app.feature.hub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.bt.toAddReadingRequest
import com.fullthrottlediag.app.core.diagnostics.BaselineScanSnapshot
import com.fullthrottlediag.app.core.diagnostics.DataQualityFilter
import com.fullthrottlediag.app.core.diagnostics.DiagnosticAlert
import com.fullthrottlediag.app.core.diagnostics.DiagnosticFact
import com.fullthrottlediag.app.core.diagnostics.DiagnosticFeatureSet
import com.fullthrottlediag.app.core.diagnostics.DiagnosticRuleEngine
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.diagnostics.EngineeredFeaturesCalculator
import com.fullthrottlediag.app.core.diagnostics.OperatingStateClassifier
import com.fullthrottlediag.app.core.diagnostics.WorkflowState
import com.fullthrottlediag.app.core.diagnostics.sessionId
import com.fullthrottlediag.app.core.model.PastRepair
import com.fullthrottlediag.app.core.model.StreamAnalysisRequest
import com.fullthrottlediag.app.core.model.StructuredDiagnosis
import com.fullthrottlediag.app.core.model.VehicleContext
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import timber.log.Timber
import javax.inject.Inject

private const val READING_POST_INTERVAL_MS = 5_000L

sealed class AiSummaryState {
    data object Idle : AiSummaryState()
    data object Loading : AiSummaryState()
    data class Streaming(val partialText: String) : AiSummaryState()
    data class Ready(val diagnosis: StructuredDiagnosis) : AiSummaryState()
    data class Error(val message: String) : AiSummaryState()
}

data class PidDescriptor(
    val key: String,
    val label: String,
    val unit: String,
    val extractor: (ObdFrame) -> Double?,
)

val ALL_PIDS = listOf(
    PidDescriptor("rpm", "ENGINE RPM", "rpm") { it.rpm },
    PidDescriptor("speed", "SPEED", "mph") { it.speed },
    PidDescriptor("coolant", "COOLANT", "°C") { it.coolantTemp },
    PidDescriptor("load", "ENGINE LOAD", "%") { it.engineLoad },
    PidDescriptor("throttle", "THROTTLE", "%") { it.throttlePos },
    PidDescriptor("voltage", "BATTERY", "V") { it.voltage },
    PidDescriptor("o2", "O2 SENSOR", "V") { it.o2Voltage },
    PidDescriptor("fuelTrim", "FUEL TRIM", "%") { it.fuelTrim },
    PidDescriptor("maf", "MAF", "g/s") { it.mafRate },
    PidDescriptor("intake", "INTAKE TEMP", "°C") { it.intakeTemp },
    PidDescriptor("map", "MAP", "kPa") { it.fuelPressure },
    PidDescriptor("timing", "TIMING ADV", "°") { it.timingAdvance },
)

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

@OptIn(ExperimentalSerializationApi::class)
private val snakeCaseJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    namingStrategy = JsonNamingStrategy.SnakeCase
}

@HiltViewModel
class DiagnosticHubViewModel @Inject constructor(
    private val workflowManager: DiagnosticWorkflowManager,
    private val obdService: ObdBluetoothService,
    private val diagRepo: DiagnosticRepository,
) : ViewModel() {

    // ── Re-exposed workflow state ────────────────────────────────────────────

    val workflowState: StateFlow<WorkflowState> = workflowManager.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkflowState.Idle)

    val baselineScan: StateFlow<BaselineScanSnapshot?> = workflowManager.baselineScan
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val hasLeroyAnalysis: StateFlow<Boolean> = combine(
        workflowState,
        diagRepo.observeSessions(),
    ) { state, sessions ->
        val sid = state.sessionId ?: return@combine false
        sessions.find { it.id == sid }?.aiSummary?.isNotBlank() == true
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val btState: StateFlow<ObdBluetoothService.BtState> = obdService.state

    /** User-visible error from the BT layer (e.g. "no paired adapter", "permission denied").
     *  Surfaced in IdleHubContent so a silent connect failure never leaves the
     *  "Connect to Vehicle" button looking unresponsive. */
    val lastConnectError: StateFlow<String?> = obdService.lastError

    val vehicleLabel: String
        get() {
            val ws = workflowManager.state.value
            return when (ws) {
                is WorkflowState.VehicleIdentified -> "${ws.year} ${ws.make} ${ws.model}"
                is WorkflowState.LiveDataActive,
                is WorkflowState.AiAnalysisRunning,
                is WorkflowState.SessionReview,
                is WorkflowState.SessionClosed -> {
                    val sid = ws.sessionId ?: return "Vehicle"
                    runCatching { diagRepo.getCachedSession(sid) }.getOrNull()?.let { s ->
                        "${s.vehicleYear} ${s.vehicleMake} ${s.vehicleModel}".trim()
                            .ifBlank { s.title }
                    } ?: "Session #$sid"
                }
                else -> "Vehicle"
            }
        }

    // ── Live OBD data ────────────────────────────────────────────────────────

    private val _liveFrame = MutableStateFlow<ObdFrame?>(null)
    val liveFrame: StateFlow<ObdFrame?> = _liveFrame.asStateFlow()

    private val _frameHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frameHistory: StateFlow<List<ObdFrame>> = _frameHistory.asStateFlow()

    // ── Diagnostics ──────────────────────────────────────────────────────────

    private val _activeAlerts = MutableStateFlow<List<DiagnosticAlert>>(emptyList())
    val activeAlerts: StateFlow<List<DiagnosticAlert>> = _activeAlerts.asStateFlow()

    private val _operatingState = MutableStateFlow("unknown")
    val operatingState: StateFlow<String> = _operatingState.asStateFlow()

    private val _dataQuality = MutableStateFlow<DataQualityFilter.QualityResult?>(null)
    val dataQuality: StateFlow<DataQualityFilter.QualityResult?> = _dataQuality.asStateFlow()

    private val _featureSet = MutableStateFlow<DiagnosticFeatureSet?>(null)
    private val _diagnosticFacts = MutableStateFlow<List<DiagnosticFact>>(emptyList())
    private val _operatingStateHistory = MutableStateFlow<List<String>>(emptyList())

    private val dismissedAlertIds = mutableSetOf<String>()

    // ── AI summary ───────────────────────────────────────────────────────────

    private val _aiSummary = MutableStateFlow<AiSummaryState>(AiSummaryState.Idle)
    val aiSummary: StateFlow<AiSummaryState> = _aiSummary.asStateFlow()

    // ── Priority hints for PID ordering ─────────────────────────────────────

    val priorityHints: List<String>
        get() {
            val hints = mutableListOf<String>()
            val sid = workflowState.value.sessionId
            if (sid != null) {
                runCatching { diagRepo.getCachedSession(sid) }.getOrNull()?.customerConcern?.let { concern ->
                    concern.split(",", ";", "|").map { it.trim().lowercase() }.filter { it.isNotBlank() }
                        .forEach { hints.add(it) }
                }
            }
            baselineScan.value?.let { scan ->
                (scan.dtcStored + scan.dtcPending + scan.dtcPermanent)
                    .map { it.lowercase() }
                    .forEach { hints.add(it) }
            }
            return hints
        }

    // ── Chart PID selection ──────────────────────────────────────────────────

    private val _selectedChartPids = MutableStateFlow(setOf("rpm", "speed"))
    val selectedChartPids: StateFlow<Set<String>> = _selectedChartPids.asStateFlow()

    // ── Timeline / playback ──────────────────────────────────────────────────

    private val _timelinePosition = MutableStateFlow(-1) // -1 = live
    val timelinePosition: StateFlow<Int> = _timelinePosition.asStateFlow()

    private val _isLiveMode = MutableStateFlow(true)
    val isLiveMode: StateFlow<Boolean> = _isLiveMode.asStateFlow()

    // ── Focus PID ────────────────────────────────────────────────────────────

    private val _focusedPid = MutableStateFlow<String?>(null)
    val focusedPid: StateFlow<String?> = _focusedPid.asStateFlow()

    // ── Recording ────────────────────────────────────────────────────────────

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingSampleCount = MutableStateFlow(0)
    val recordingSampleCount: StateFlow<Int> = _recordingSampleCount.asStateFlow()

    // ── Internal jobs ────────────────────────────────────────────────────────

    private var frameCollectionJob: Job? = null
    private var aiRefreshJob: Job? = null
    private var lastPostAt = 0L

    init {
        viewModelScope.launch {
            workflowManager.resumeToLiveDataIfSessionStillActive()
            startFrameCollectionIfNeeded()
        }
    }

    private fun startFrameCollectionIfNeeded() {
        val ws = workflowManager.state.value
        val needsFrames = ws is WorkflowState.LiveDataActive ||
            ws is WorkflowState.AiAnalysisRunning ||
            ws is WorkflowState.InitialScanRunning
        if (needsFrames && obdService.state.value == ObdBluetoothService.BtState.Connected) {
            startCollecting()
        }
    }

    // ── Workflow delegation ──────────────────────────────────────────────────

    fun connectAdapter(address: String = "") {
        val ws = workflowManager.state.value
        val isStuck = ws is WorkflowState.LiveDataActive ||
            ws is WorkflowState.SessionReview ||
            ws is WorkflowState.SessionClosed ||
            ws is WorkflowState.AiAnalysisRunning
        viewModelScope.launch {
            if (isStuck || obdService.state.value != ObdBluetoothService.BtState.Disconnected) {
                Timber.tag("DiagHub").i("Disconnecting before reconnect (workflow=${ws::class.simpleName} bt=${obdService.state.value})")
                workflowManager.returnToIdle()
                obdService.disconnect() // suspend — completes before connect() runs
            }
            obdService.connect(address)
        }
        startCollecting()
    }

    fun disconnectAdapter() {
        frameCollectionJob?.cancel()
        viewModelScope.launch { obdService.disconnect() }
    }

    fun confirmVehicle(make: String, model: String, year: Int, vin: String?) {
        workflowManager.confirmVehicle(make, model, year, vin)
    }

    fun endSession() {
        frameCollectionJob?.cancel()
        aiRefreshJob?.cancel()
        _isRecording.value = false
        workflowManager.endSession()
    }

    fun closeSession() {
        workflowManager.closeSession()
    }

    fun returnToIdle() {
        frameCollectionJob?.cancel()
        aiRefreshJob?.cancel()
        _liveFrame.value = null
        _frameHistory.value = emptyList()
        _activeAlerts.value = emptyList()
        _isRecording.value = false
        _recordingSampleCount.value = 0
        _aiSummary.value = AiSummaryState.Idle
        workflowManager.returnToIdle()
    }

    fun retryConnection() {
        workflowManager.retryConnection()
    }

    // ── Alert management ─────────────────────────────────────────────────────

    fun dismissAlert(alertId: String) {
        dismissedAlertIds.add(alertId)
        _activeAlerts.value = _activeAlerts.value.filter { it.id !in dismissedAlertIds }
    }

    // ── Chart PID selection ──────────────────────────────────────────────────

    fun toggleChartPid(pid: String) {
        val current = _selectedChartPids.value
        _selectedChartPids.value = if (pid in current) current - pid else current + pid
    }

    // ── Timeline ─────────────────────────────────────────────────────────────

    fun seekTimeline(index: Int) {
        val maxIdx = _frameHistory.value.size - 1
        if (index >= maxIdx || index < 0) {
            _timelinePosition.value = -1
            _isLiveMode.value = true
        } else {
            _timelinePosition.value = index
            _isLiveMode.value = false
        }
    }

    fun returnToLive() {
        _timelinePosition.value = -1
        _isLiveMode.value = true
    }

    // ── Focus mode ───────────────────────────────────────────────────────────

    fun openFocusPid(pid: String) {
        _focusedPid.value = pid
    }

    fun closeFocusPid() {
        _focusedPid.value = null
    }

    // ── AI summary ───────────────────────────────────────────────────────────

    fun runAnalysis() {
        val current = _aiSummary.value
        if (current is AiSummaryState.Loading || current is AiSummaryState.Streaming) return
        val sessionId = workflowState.value.sessionId ?: return
        aiRefreshJob?.cancel()
        aiRefreshJob = viewModelScope.launch {
            _aiSummary.value = AiSummaryState.Loading
            try {
                val req = buildLiveSnapshotRequest()
                val sb = StringBuilder()
                var agentStructuredJson: String? = null
                diagRepo.streamAnalysis(sessionId, req).collect { token ->
                    if (token.startsWith(DiagnosticRepository.STRUCTURED_MARKER)) {
                        agentStructuredJson = token.removePrefix(DiagnosticRepository.STRUCTURED_MARKER)
                    } else {
                        sb.append(token)
                        _aiSummary.value = AiSummaryState.Streaming(sb.toString())
                    }
                }
                val parsed = agentStructuredJson?.let { tryParseStructuredJson(it, sb.toString()) }
                    ?: tryParseStructured(sb.toString())
                _aiSummary.value = AiSummaryState.Ready(parsed)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) {
                    _aiSummary.value = AiSummaryState.Idle
                    return@launch
                }
                Timber.tag("HubAI").e(e, "AI analysis failed")
                _aiSummary.value = AiSummaryState.Error(
                    e.message?.take(120) ?: "Analysis failed",
                )
            }
        }
    }

    fun cancelAnalysis() {
        aiRefreshJob?.cancel()
        _aiSummary.value = AiSummaryState.Idle
    }

    // ── Frame collection (mirrors WorkflowViewModel) ─────────────────────────

    private fun startCollecting() {
        frameCollectionJob?.cancel()
        frameCollectionJob = viewModelScope.launch {
            obdService.frameFlow.collect { frame ->
                _liveFrame.value = frame
                val history = (_frameHistory.value + frame).takeLast(100)
                _frameHistory.value = history

                if (_isRecording.value) {
                    _recordingSampleCount.value = _recordingSampleCount.value + 1
                }

                val opState = OperatingStateClassifier.classify(
                    frame, history, workflowManager.currentSessionStartMs,
                )
                _operatingState.value = opState

                val opHistory = (_operatingStateHistory.value + opState).takeLast(100)
                _operatingStateHistory.value = opHistory

                val quality = DataQualityFilter.evaluate(frame, history)
                _dataQuality.value = quality

                val features = EngineeredFeaturesCalculator.compute(history, opHistory)
                _featureSet.value = features

                val (alerts, facts) = DiagnosticRuleEngine.evaluate(
                    frame, history, features, opState,
                )
                _activeAlerts.value = alerts.filter { it.id !in dismissedAlertIds }
                _diagnosticFacts.value = facts

                val sessionId = workflowState.value.sessionId
                if (sessionId != null) {
                    _isRecording.value = true
                    val analysisActive = _aiSummary.value.let {
                        it is AiSummaryState.Loading || it is AiSummaryState.Streaming
                    }
                    if (!analysisActive) {
                        val now = System.currentTimeMillis()
                        if (now - lastPostAt >= READING_POST_INTERVAL_MS) {
                            lastPostAt = now
                            when (diagRepo.addReading(sessionId, frame.toAddReadingRequest())) {
                                is FtdResult.Success -> workflowManager.onReadingPosted()
                                is FtdResult.Error -> Timber.tag("Hub").w("addReading failed")
                                else -> {}
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Build AI request (same pattern as AiAnalysisViewModel) ───────────────

    private fun buildLiveSnapshotRequest(): StreamAnalysisRequest {
        val base = StreamAnalysisRequest()
        val sessionId = workflowState.value.sessionId ?: return base

        val session = runCatching { diagRepo.getCachedSession(sessionId) }.getOrNull()
        val vehicleContext = session?.let {
            VehicleContext(make = it.vehicleMake, model = it.vehicleModel, year = it.vehicleYear, vin = it.vehicleVin)
        }
        val pastRepairs = session?.vehicleVin?.let { vin ->
            runCatching {
                diagRepo.getPastRepairsByVin(vin, sessionId).map { s ->
                    PastRepair(sessionTitle = s.title, repairActions = s.repairActions, resolved = s.repairResolved ?: false, notes = s.repairNotes)
                }
            }.getOrDefault(emptyList())
        } ?: emptyList()

        if (obdService.state.value != ObdBluetoothService.BtState.Connected) {
            return base.copy(vehicleContext = vehicleContext, pastRepairs = pastRepairs)
        }

        val frame = obdService.frameFlow.replayCache.lastOrNull()
            ?: return base.copy(vehicleContext = vehicleContext)

        val recentFrames = obdService.frameFlow.replayCache
        val opStates = recentFrames.map { f ->
            OperatingStateClassifier.classify(f, recentFrames, workflowManager.currentSessionStartMs)
        }
        val currentOpState = opStates.lastOrNull() ?: OperatingStateClassifier.UNKNOWN
        val quality = DataQualityFilter.evaluate(frame, recentFrames)
        val features = EngineeredFeaturesCalculator.compute(recentFrames, opStates)
        val (alerts, facts) = DiagnosticRuleEngine.evaluate(frame, recentFrames, features, currentOpState)
        val trends = computeTrends(recentFrames)
        val featureMap = buildMap {
            features.totalTrimBank1?.let { put("totalTrimBank1", it) }
            features.totalTrimBank2?.let { put("totalTrimBank2", it) }
            features.trimDeltaIdleVsCruise?.let { put("trimDeltaIdleVsCruise", it) }
            features.mafPerLiter?.let { put("mafPerLiter", it) }
            features.coolantWarmupSlope?.let { put("coolantWarmupSlope", it) }
            features.o2SwitchRatePerMin?.let { put("o2SwitchRatePerMin", it) }
            features.voltageSagUnderLoad?.let { put("voltageSagUnderLoad", it) }
            features.rpmStabilityIndex?.let { put("rpmStabilityIndex", it) }
            features.loadAtWarmIdle?.let { put("loadAtWarmIdle", it) }
        }

        return StreamAnalysisRequest(
            currentRpm = frame.rpm,
            currentSpeed = frame.speed,
            currentCoolantTemp = frame.coolantTemp,
            currentVoltage = frame.voltage,
            currentDtcCodes = frame.dtcCodes,
            sensorTrends = trends,
            triggeredAlerts = alerts.map { "${it.title}: ${it.message}" },
            vehicleContext = vehicleContext,
            pastRepairs = pastRepairs,
            diagnosticFacts = facts.map { it.statement },
            engineeredFeatures = featureMap,
            operatingStates = opStates.distinct(),
            dataQualityScore = quality.score,
            staleSensors = quality.staleSensors,
            ltftBank1 = frame.ltftBank1,
            stftBank2 = frame.stftBank2,
            ltftBank2 = frame.ltftBank2,
        )
    }

    private fun computeTrends(frames: List<ObdFrame>): Map<String, String> {
        if (frames.size < 5) return emptyMap()
        val recent = frames.takeLast(20)
        val trends = mutableMapOf<String, String>()
        fun trend(label: String, extractor: (ObdFrame) -> Double?) {
            val values = recent.mapNotNull(extractor)
            if (values.size < 3) return
            val first = values.take(values.size / 2).average()
            val second = values.drop(values.size / 2).average()
            val diff = second - first
            trends[label] = when {
                diff > 2.0 -> "rising"
                diff < -2.0 -> "falling"
                else -> "stable"
            }
        }
        trend("rpm") { it.rpm }
        trend("fuelTrim") { it.fuelTrim }
        trend("coolantTemp") { it.coolantTemp }
        trend("o2Voltage") { it.o2Voltage }
        trend("engineLoad") { it.engineLoad }
        trend("mafRate") { it.mafRate }
        return trends
    }

    private fun tryParseStructuredJson(json: String, rawText: String): StructuredDiagnosis? {
        if (json.isBlank()) return null
        return try {
            snakeCaseJson.decodeFromString<StructuredDiagnosis>(json)
                .copy(rawMarkdown = rawText.ifBlank { null })
        } catch (e: Exception) {
            Timber.tag("HubAI").w("Agent structured JSON parse failed: ${e.message}")
            null
        }
    }

    private fun tryParseStructured(raw: String): StructuredDiagnosis {
        val trimmed = raw.trim()
        val jsonCandidate = if (trimmed.startsWith("{")) {
            trimmed
        } else {
            val start = trimmed.indexOf("```json")
            val end = trimmed.lastIndexOf("```")
            if (start >= 0 && end > start) trimmed.substring(start + 7, end).trim() else null
        }
        if (jsonCandidate != null) {
            try {
                return lenientJson.decodeFromString<StructuredDiagnosis>(jsonCandidate)
                    .copy(rawMarkdown = raw)
            } catch (_: Exception) { }
        }
        val lines = raw.lines()
        val summary = lines.firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim() ?: ""
        return StructuredDiagnosis(summary = summary, rawMarkdown = raw)
    }

    override fun onCleared() {
        frameCollectionJob?.cancel()
        aiRefreshJob?.cancel()
        super.onCleared()
    }
}
