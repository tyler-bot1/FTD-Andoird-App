package com.fullthrottlediag.app.feature.leroy

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.model.LeroyAnalysisState
import com.fullthrottlediag.app.core.model.LeroyEvent
import com.fullthrottlediag.app.core.model.LeroyQuestionOption
import com.fullthrottlediag.app.core.model.LeroyResponseType
import com.fullthrottlediag.app.core.model.LeroyStartRequest
import com.fullthrottlediag.app.core.model.PastRepair
import com.fullthrottlediag.app.core.model.VehicleContext
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import javax.inject.Inject

// ── Conversation log entry ──────────────────────────────────────────────

data class ConversationEntry(
    val icon: ConversationIcon,
    val text: String,
    val isError: Boolean = false,
    val isInternal: Boolean = false,
)

enum class ConversationIcon { INFO, PROGRESS, TOOL, QUESTION, ERROR }

private val INTERNAL_PATTERNS = listOf(
    "Determining next diagnostic step",
    "Reviewing vehicle context",
    "Reviewing current vehicle context",
    "Determining diagnostic approach",
    "Starting diagnostic analysis",
    "Building diagnostic report",
    "Processing your response",
    "Resuming analysis",
)

// ── UI State ────────────────────────────────────────────────────────────

sealed class LeroyUiState {
    data object Idle : LeroyUiState()
    data object Starting : LeroyUiState()
    data class Workspace(
        val analysis: LeroyAnalysisState,
        val conversationLog: List<ConversationEntry>,
        val pendingQuestion: LeroyEvent.Question? = null,
        val isStreaming: Boolean = true,
    ) : LeroyUiState()
    data class Error(
        val message: String,
        val lastAnalysis: LeroyAnalysisState?,
        val conversationLog: List<ConversationEntry>,
    ) : LeroyUiState()
}

// ── ViewModel ───────────────────────────────────────────────────────────

@HiltViewModel
class LeroyViewModel @Inject constructor(
    private val repository: DiagnosticRepository,
    private val workflowManager: DiagnosticWorkflowManager,
    private val obdService: ObdBluetoothService,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val sessionId: Int = savedStateHandle["sessionId"] ?: -1

    private val _uiState = MutableStateFlow<LeroyUiState>(LeroyUiState.Idle)
    val uiState: StateFlow<LeroyUiState> = _uiState.asStateFlow()

    private var leroyId: String? = null
    private var streamJob: Job? = null

    private var currentAnalysis = LeroyAnalysisState()
    private val conversationLog = mutableListOf<ConversationEntry>()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun startLeroy() {
        if (_uiState.value !is LeroyUiState.Idle && _uiState.value !is LeroyUiState.Error) return
        _uiState.value = LeroyUiState.Starting
        currentAnalysis = LeroyAnalysisState()
        conversationLog.clear()

        workflowManager.notifyAiAnalysisStarted()

        streamJob = viewModelScope.launch {
            try {
                val request = withContext(Dispatchers.IO) { buildRequest() }
                repository.startLeroy(sessionId, request).collect { rawJson ->
                    handleSseEvent(rawJson)
                }
                markStreamComplete()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("Leroy").e(e, "Leroy stream error")
                addConversation(ConversationIcon.ERROR, e.message ?: "Connection error", isError = true)
                _uiState.value = LeroyUiState.Error(
                    message = e.message ?: "Connection error",
                    lastAnalysis = currentAnalysis.takeIf { it.currentAssessment.summary.isNotBlank() },
                    conversationLog = conversationLog.toList(),
                )
            } finally {
                workflowManager.notifyAiAnalysisComplete()
            }
        }
    }

    fun submitReply(answer: String, replyType: String = "technician_answer") {
        Timber.tag("Leroy").d("submitReply called answer='${answer.take(50)}' replyType=$replyType leroyId=$leroyId")
        val currentLeroyId = leroyId
        if (currentLeroyId == null) {
            Timber.tag("Leroy").w("submitReply: leroyId is null, cannot reply")
            addConversation(ConversationIcon.ERROR, "Cannot submit — no active Leroy session", isError = true)
            emitWorkspace(pendingQuestion = null)
            return
        }
        addConversation(ConversationIcon.INFO, "You: $answer")
        emitWorkspace(pendingQuestion = null, isStreaming = true)

        streamJob = viewModelScope.launch {
            try {
                Timber.tag("Leroy").d("Calling replyToLeroy leroyId=$currentLeroyId")
                repository.replyToLeroy(sessionId, currentLeroyId, answer, replyType).collect { rawJson ->
                    handleSseEvent(rawJson)
                }
                markStreamComplete()
            } catch (e: Exception) {
                Timber.tag("Leroy").e(e, "Leroy reply stream error")
                addConversation(ConversationIcon.ERROR, e.message ?: "Reply error", isError = true)
                _uiState.value = LeroyUiState.Error(
                    message = e.message ?: "Reply error",
                    lastAnalysis = currentAnalysis.takeIf { it.currentAssessment.summary.isNotBlank() },
                    conversationLog = conversationLog.toList(),
                )
            }
        }
    }

    fun skipQuestion() {
        Timber.tag("Leroy").d("skipQuestion called — submitting skip reply")
        submitReply("skip — please continue diagnosis with available data and draw your best conclusion from what you have", "technician_answer")
    }

    fun cancelLeroy() {
        streamJob?.cancel()
        streamJob = null
        workflowManager.notifyAiAnalysisComplete()
    }

    // ── SSE event handling ───────────────────────────────────────────────

    private fun handleSseEvent(rawJson: String) {
        try {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return

            // Extract leroyId from ANY event that carries it
            obj["leroy_id"]?.jsonPrimitive?.contentOrNull?.let {
                if (leroyId == null) Timber.tag("Leroy").d("leroyId set from $type event: $it")
                leroyId = it
            }

            when (type) {
                "status" -> {
                    val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: ""
                    addConversation(ConversationIcon.INFO, msg)
                    emitWorkspace()
                }
                "progress" -> {
                    val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: ""
                    addConversation(ConversationIcon.PROGRESS, msg)
                    emitWorkspace()
                }
                "analysis_update" -> {
                    val analysisObj = obj["analysis"]?.jsonObject ?: return
                    val parsed = json.decodeFromJsonElement(
                        LeroyAnalysisState.serializer(), analysisObj,
                    )
                    mergeAnalysis(parsed)
                    if (parsed.userVisibleMessage.isNotBlank()) {
                        addConversation(ConversationIcon.INFO, parsed.userVisibleMessage)
                    }
                    val pendingQ = if (parsed.status == "question-for-tech") {
                        parsed.questionsForTechnician.firstOrNull()?.let { q ->
                            LeroyEvent.Question(q.question, LeroyResponseType.FREE_TEXT, null)
                        }
                    } else null
                    emitWorkspace(pendingQuestion = pendingQ)
                }
                "question" -> {
                    val prompt = obj["prompt"]?.jsonPrimitive?.contentOrNull ?: ""
                    val respType = LeroyResponseType.from(obj["response_type"]?.jsonPrimitive?.contentOrNull)
                    val options = obj["options"]?.jsonArray?.map { optEl ->
                        val optObj = optEl.jsonObject
                        LeroyQuestionOption(
                            id = optObj["id"]?.jsonPrimitive?.contentOrNull ?: "",
                            label = optObj["label"]?.jsonPrimitive?.contentOrNull ?: "",
                            value = optObj["value"]?.jsonPrimitive?.contentOrNull ?: "",
                        )
                    }
                    val question = LeroyEvent.Question(prompt, respType, options)

                    if (prompt.startsWith("Awaiting capture_specific_sensor_sequence") ||
                        prompt.startsWith("Awaiting run_guided_test")
                    ) {
                        handleToolRequestEvent(prompt)
                    } else {
                        emitWorkspace(pendingQuestion = question)
                    }
                }
                "tool_result_summary" -> {
                    val toolName = obj["tool_name"]?.jsonPrimitive?.contentOrNull ?: ""
                    val summary = obj["summary"]?.jsonPrimitive?.contentOrNull ?: ""
                    addConversation(ConversationIcon.TOOL, "$toolName: $summary")
                    emitWorkspace()
                }
                "final_answer" -> {
                    val summary = obj["final_summary"]?.jsonPrimitive?.contentOrNull ?: ""
                    if (currentAnalysis.currentAssessment.summary.isBlank() && summary.isNotBlank()) {
                        currentAnalysis = currentAnalysis.copy(
                            status = "complete",
                            currentAssessment = currentAnalysis.currentAssessment.copy(
                                summary = summary,
                                confidence = "high",
                            ),
                        )
                    }
                    emitWorkspace(isStreaming = false)
                }
                "recommendation" -> {
                    val rec = obj["recommendation"]?.jsonPrimitive?.contentOrNull ?: ""
                    addConversation(ConversationIcon.INFO, rec)
                    emitWorkspace()
                }
                "error" -> {
                    val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: "Unknown error"
                    addConversation(ConversationIcon.ERROR, msg, isError = true)
                    _uiState.value = LeroyUiState.Error(
                        message = msg,
                        lastAnalysis = currentAnalysis.takeIf { it.currentAssessment.summary.isNotBlank() },
                        conversationLog = conversationLog.toList(),
                    )
                    workflowManager.notifyAiAnalysisComplete()
                }
            }
        } catch (e: Exception) {
            Timber.tag("Leroy").w(e, "Failed to parse SSE event: ${rawJson.take(200)}")
        }
    }

    // ── Merge logic ─────────────────────────────────────────────────────

    private fun mergeAnalysis(incoming: LeroyAnalysisState) {
        val merged = currentAnalysis.copy(
            mode = incoming.mode.takeIf { it.isNotBlank() } ?: currentAnalysis.mode,
            status = incoming.status.takeIf { it.isNotBlank() } ?: currentAnalysis.status,
            currentAssessment = if (incoming.currentAssessment.summary.isNotBlank()) {
                incoming.currentAssessment
            } else {
                currentAnalysis.currentAssessment
            },
            likelyCauses = mergeById(
                currentAnalysis.likelyCauses, incoming.likelyCauses,
            ) { it.id },
            recommendedNextChecks = mergeById(
                currentAnalysis.recommendedNextChecks, incoming.recommendedNextChecks,
            ) { it.id },
            observedSignals = mergeById(
                currentAnalysis.observedSignals, incoming.observedSignals,
            ) { it.id },
            questionsForTechnician = if (incoming.questionsForTechnician.isNotEmpty()) {
                incoming.questionsForTechnician
            } else {
                currentAnalysis.questionsForTechnician
            },
            changeLog = (currentAnalysis.changeLog + incoming.changeLog).distinctBy { it.id },
            userVisibleMessage = incoming.userVisibleMessage.takeIf { it.isNotBlank() }
                ?: currentAnalysis.userVisibleMessage,
            faultDomain = incoming.faultDomain?.takeIf { it.isNotBlank() }
                ?: currentAnalysis.faultDomain,
            contradictorySignals = incoming.contradictorySignals.takeIf { it.isNotEmpty() }
                ?: currentAnalysis.contradictorySignals,
            missingEvidence = incoming.missingEvidence.takeIf { it.isNotEmpty() }
                ?: currentAnalysis.missingEvidence,
            driveability = incoming.driveability?.takeIf { it.isNotBlank() }
                ?: currentAnalysis.driveability,
            urgency = incoming.urgency?.takeIf { it.isNotBlank() }
                ?: currentAnalysis.urgency,
            safetyRisk = incoming.safetyRisk || currentAnalysis.safetyRisk,
            safetyNotes = incoming.safetyNotes?.takeIf { it.isNotBlank() }
                ?: currentAnalysis.safetyNotes,
            customerSummary = incoming.customerSummary?.takeIf { it.isNotBlank() }
                ?: currentAnalysis.customerSummary,
            consequenceIfIgnored = incoming.consequenceIfIgnored?.takeIf { it.isNotBlank() }
                ?: currentAnalysis.consequenceIfIgnored,
        )
        currentAnalysis = merged
    }

    private fun <T> mergeById(
        existing: List<T>,
        incoming: List<T>,
        idExtractor: (T) -> String,
    ): List<T> {
        if (incoming.isEmpty()) return existing
        val map = existing.associateBy(idExtractor).toMutableMap()
        for (item in incoming) {
            map[idExtractor(item)] = item
        }
        return map.values.toList()
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    private fun addConversation(icon: ConversationIcon, text: String, isError: Boolean = false) {
        val internal = icon == ConversationIcon.PROGRESS ||
            INTERNAL_PATTERNS.any { text.contains(it, ignoreCase = true) }
        conversationLog.add(ConversationEntry(icon, text, isError, isInternal = internal))
    }

    private fun emitWorkspace(
        pendingQuestion: LeroyEvent.Question? = null,
        isStreaming: Boolean = true,
    ) {
        _uiState.value = LeroyUiState.Workspace(
            analysis = currentAnalysis,
            conversationLog = conversationLog.toList(),
            pendingQuestion = pendingQuestion,
            isStreaming = isStreaming,
        )
    }

    private fun markStreamComplete() {
        val current = _uiState.value
        if (current is LeroyUiState.Workspace) {
            if (currentAnalysis.status != "complete") {
                currentAnalysis = currentAnalysis.copy(status = "complete")
            }
            _uiState.value = current.copy(
                analysis = currentAnalysis,
                isStreaming = false,
            )
        }
    }

    private fun handleToolRequestEvent(prompt: String) {
        when {
            prompt.contains("capture_specific_sensor_sequence") -> {
                addConversation(ConversationIcon.TOOL, "Capturing sensor data...")
                emitWorkspace()
                viewModelScope.launch { executeSensorCapture() }
            }
            prompt.contains("run_guided_test") -> {
                val testName = extractTestName(prompt)
                addConversation(ConversationIcon.TOOL, "Running $testName test...")
                emitWorkspace()
                viewModelScope.launch { executeGuidedTest(testName) }
            }
            else -> {
                emitWorkspace(
                    pendingQuestion = LeroyEvent.Question(prompt, LeroyResponseType.FREE_TEXT, null),
                )
            }
        }
    }

    private suspend fun executeSensorCapture() {
        try {
            val result = obdService.captureSensorSequence(durationMs = 10_000L)
            val summary = buildString {
                append("Captured ${result.frames.size} frames over ${result.durationMs}ms. ")
                result.frames.lastOrNull()?.let { last ->
                    val parts = mutableListOf<String>()
                    last.rpm?.let { parts.add("RPM=%.0f".format(it)) }
                    last.coolantTemp?.let { parts.add("Coolant=%.0f°F".format(it)) }
                    last.voltage?.let { parts.add("Batt=%.1fV".format(it)) }
                    if (parts.isNotEmpty()) append("Latest: ${parts.joinToString(", ")}")
                }
            }
            addConversation(ConversationIcon.TOOL, summary)
            submitReply(summary, "sensor_capture")
        } catch (e: Exception) {
            Timber.tag("Leroy").e(e, "Sensor capture failed")
            submitReply("Sensor capture failed: ${e.message}", "sensor_capture")
        }
    }

    private suspend fun executeGuidedTest(testName: String) {
        try {
            val result = obdService.runGuidedTest(testName)
            val summary = "${result.summary} ${result.data.entries.joinToString(", ") { "${it.key}=${it.value}" }}"
            addConversation(ConversationIcon.TOOL, result.summary)
            submitReply(summary, "guided_test_result")
        } catch (e: Exception) {
            Timber.tag("Leroy").e(e, "Guided test failed")
            submitReply("Guided test '$testName' failed: ${e.message}", "guided_test_result")
        }
    }

    private fun extractTestName(prompt: String): String {
        val match = Regex("test_name['\"]?\\s*[:=]\\s*['\"]?(\\w+)").find(prompt)
        return match?.groupValues?.getOrNull(1) ?: "unknown"
    }

    private fun buildRequest(): LeroyStartRequest {
        val session = runCatching { repository.getCachedSession(sessionId) }.getOrNull()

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
                repository.getPastRepairsByVin(vin, sessionId).map { s ->
                    PastRepair(
                        sessionTitle = s.title,
                        repairActions = s.repairActions,
                        resolved = s.repairResolved ?: false,
                        notes = s.repairNotes,
                    )
                }
            }.getOrDefault(emptyList())
        } ?: emptyList()

        val frame = obdService.frameFlow.replayCache.lastOrNull()
        val sessionDtcs = session?.readings?.flatMap { it.dtcCodes }?.distinct() ?: emptyList()

        val btState = obdService.state.value
        val btConnected = btState == ObdBluetoothService.BtState.Connected ||
            btState == ObdBluetoothService.BtState.Handshaking
        val capabilities = buildList {
            add("live_data")
            if (btConnected) {
                add("guided_tests")
                add("sensor_capture")
            }
        }

        return LeroyStartRequest(
            vehicleContext = vehicleContext,
            pastRepairs = pastRepairs,
            currentRpm = frame?.rpm,
            currentSpeed = frame?.speed,
            currentCoolantTemp = frame?.coolantTemp,
            currentVoltage = frame?.voltage,
            currentDtcCodes = frame?.dtcCodes?.takeIf { it.isNotEmpty() } ?: sessionDtcs,
            ltftBank1 = frame?.ltftBank1,
            stftBank2 = frame?.stftBank2,
            ltftBank2 = frame?.ltftBank2,
            deviceCapabilities = capabilities,
            isVehicleConnected = btConnected,
        )
    }

    override fun onCleared() {
        cancelLeroy()
        super.onCleared()
    }
}
