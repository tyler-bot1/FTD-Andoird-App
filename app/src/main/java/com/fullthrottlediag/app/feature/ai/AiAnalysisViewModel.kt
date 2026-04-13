package com.fullthrottlediag.app.feature.ai

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.diagnostics.DataQualityFilter
import com.fullthrottlediag.app.core.diagnostics.DiagnosticRuleEngine
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.diagnostics.EngineeredFeaturesCalculator
import com.fullthrottlediag.app.core.diagnostics.OperatingStateClassifier
import com.fullthrottlediag.app.core.model.PastRepair
import com.fullthrottlediag.app.core.model.StreamAnalysisRequest
import com.fullthrottlediag.app.core.model.StructuredDiagnosis
import com.fullthrottlediag.app.core.model.VehicleContext
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

@HiltViewModel
class AiAnalysisViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val diagRepo: DiagnosticRepository,
    private val obdService: ObdBluetoothService,
    private val workflowManager: DiagnosticWorkflowManager,
) : ViewModel() {

    private val sessionId: Int = savedStateHandle.get<Int>("sessionId")
        ?: error("sessionId required")

    private val _streamedText = MutableStateFlow("")
    val streamedText: StateFlow<String> = _streamedText.asStateFlow()

    private val _diagnosis = MutableStateFlow<StructuredDiagnosis?>(null)
    val diagnosis: StateFlow<StructuredDiagnosis?> = _diagnosis.asStateFlow()

    private val _streaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _streaming.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var streamJob: Job? = null

    fun startStream() {
        if (_streaming.value) return
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            _streaming.value = true
            _error.value = null
            _streamedText.value = ""
            _diagnosis.value = null
            try {
                val req = buildLiveSnapshotRequest()
                diagRepo.streamAnalysis(sessionId, req).collect { token ->
                    _streamedText.value += token
                }
                _diagnosis.value = tryParseStructured(_streamedText.value)
                when (val r = diagRepo.getSession(sessionId)) {
                    is FtdResult.Success -> Timber.tag("AiAnalysis").i("session refreshed id=$sessionId")
                    is FtdResult.Error -> Timber.tag("AiAnalysis").w("post-stream refresh: ${r.message}")
                    else -> {}
                }
            } catch (e: Exception) {
                Timber.tag("AiAnalysis").e(e, "stream failed")
                _error.value = e.message ?: "Stream failed"
            } finally {
                _streaming.value = false
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    private fun tryParseStructured(raw: String): StructuredDiagnosis {
        val trimmed = raw.trim()
        val jsonCandidate = if (trimmed.startsWith("{")) {
            trimmed
        } else {
            val start = trimmed.indexOf("```json")
            val end = trimmed.lastIndexOf("```")
            if (start >= 0 && end > start) {
                trimmed.substring(start + 7, end).trim()
            } else null
        }
        if (jsonCandidate != null) {
            try {
                return lenientJson.decodeFromString<StructuredDiagnosis>(jsonCandidate)
                    .copy(rawMarkdown = raw)
            } catch (e: Exception) {
                Timber.tag("AiAnalysis").d("Structured parse failed, falling back to markdown: ${e.message}")
            }
        }
        return parseMarkdownHeuristic(raw)
    }

    private fun parseMarkdownHeuristic(raw: String): StructuredDiagnosis {
        val lines = raw.lines()
        val causes = mutableListOf<com.fullthrottlediag.app.core.model.DiagnosisCause>()
        val steps = mutableListOf<String>()
        var summary = ""

        lines.forEach { line ->
            val trimmed = line.trim()
            val percentMatch = Regex("""(\d{1,3})%""").find(trimmed)
            if (percentMatch != null && (trimmed.startsWith("-") || trimmed.startsWith("*") || trimmed.matches(Regex("""^\d+\..+""")))) {
                val desc = trimmed.removePrefix("-").removePrefix("*").replaceFirst(Regex("""^\d+\.\s*"""), "").trim()
                causes.add(
                    com.fullthrottlediag.app.core.model.DiagnosisCause(
                        description = desc,
                        confidence = percentMatch.groupValues[1].toDouble() / 100.0,
                    ),
                )
            } else if (trimmed.lowercase().startsWith("step") || (trimmed.startsWith("-") && steps.isNotEmpty())) {
                steps.add(trimmed.removePrefix("-").removePrefix("*").trim())
            }
        }

        if (summary.isBlank()) {
            summary = lines.firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim() ?: ""
        }

        return StructuredDiagnosis(
            summary = summary,
            likelyCauses = causes,
            nextSteps = steps,
            rawMarkdown = raw,
        )
    }

    private fun buildLiveSnapshotRequest(): StreamAnalysisRequest {
        val base = StreamAnalysisRequest()

        val session = runCatching { diagRepo.getCachedSession(sessionId) }.getOrNull()
        val vehicleContext = session?.let {
            VehicleContext(
                make = it.vehicleMake,
                model = it.vehicleModel,
                year = it.vehicleYear,
                vin = it.vehicleVin,
            )
        }

        val pastRepairs = session?.vehicleVin?.let { vin ->
            runCatching {
                diagRepo.getPastRepairsByVin(vin, sessionId).map { s ->
                    PastRepair(
                        sessionTitle = s.title,
                        repairActions = s.repairActions,
                        resolved = s.repairResolved ?: false,
                        notes = s.repairNotes,
                    )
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

    private fun computeTrends(frames: List<com.fullthrottlediag.app.core.bt.ObdFrame>): Map<String, String> {
        if (frames.size < 5) return emptyMap()
        val recent = frames.takeLast(20)
        val trends = mutableMapOf<String, String>()

        fun trend(label: String, extractor: (com.fullthrottlediag.app.core.bt.ObdFrame) -> Double?) {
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
}
