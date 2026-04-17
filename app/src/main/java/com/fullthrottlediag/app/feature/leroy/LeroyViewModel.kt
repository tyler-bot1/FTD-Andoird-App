package com.fullthrottlediag.app.feature.leroy

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.model.LeroyAnalysisState
import com.fullthrottlediag.app.core.model.LeroyDtcItem
import com.fullthrottlediag.app.core.model.LeroyEvent
import com.fullthrottlediag.app.core.model.LeroyMessageItem
import com.fullthrottlediag.app.core.model.LeroyQuestionOption
import com.fullthrottlediag.app.core.model.LeroyResponseType
import com.fullthrottlediag.app.core.model.LeroySessionSummary
import com.fullthrottlediag.app.core.diagnostics.VehicleContextBuilder
import com.fullthrottlediag.app.core.model.LeroyStartRequest
import com.fullthrottlediag.app.core.util.FtdResult
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.repository.LeroyStreamRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    private val leroyRepository: LeroyStreamRepository,
    private val workflowManager: DiagnosticWorkflowManager,
    private val obdService: ObdBluetoothService,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val sessionId: Int = savedStateHandle["sessionId"] ?: -1

    private val _uiState = MutableStateFlow<LeroyUiState>(LeroyUiState.Idle)
    val uiState: StateFlow<LeroyUiState> = _uiState.asStateFlow()

    /** Compact rolling list of user-safe progress phrases shown in the ThinkingStrip. */
    private val _progressMessages = MutableStateFlow<List<String>>(emptyList())
    val progressMessages: StateFlow<List<String>> = _progressMessages.asStateFlow()

    /** Streaming LLM reasoning tokens — formatted for display as thinking events arrive. */
    private val _thinkingStream = MutableStateFlow("")
    val thinkingStream: StateFlow<String> = _thinkingStream.asStateFlow()

    private val _rawThinkingBuffer = StringBuilder()

    private var leroyId: String? = null
    private var streamJob: Job? = null

    private var currentAnalysis = LeroyAnalysisState()
    private val conversationLog = mutableListOf<ConversationEntry>()

    /** Server-persisted prior sessions for this diagnostic session. */
    private val _priorSessions = MutableStateFlow<List<LeroySessionSummary>>(emptyList())
    val priorSessions: StateFlow<List<LeroySessionSummary>> = _priorSessions.asStateFlow()

    /** Server-persisted messages from a prior Leroy session (loaded on init). */
    private val _priorMessages = MutableStateFlow<List<LeroyMessageItem>>(emptyList())
    val priorMessages: StateFlow<List<LeroyMessageItem>> = _priorMessages.asStateFlow()

    private val _historyLoaded = MutableStateFlow(false)
    val historyLoaded: StateFlow<Boolean> = _historyLoaded.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    init {
        loadPriorHistory()
    }

    private fun loadPriorHistory() {
        viewModelScope.launch {
            try {
                when (val result = leroyRepository.fetchLeroyHistory(sessionId)) {
                    is FtdResult.Success -> {
                        _priorSessions.value = result.data
                        Timber.tag("Leroy").d("Loaded ${result.data.size} prior sessions for sessionId=$sessionId")

                        val lastCompleted = result.data.firstOrNull { it.status == "completed" }
                        if (lastCompleted != null) {
                            when (val msgResult = leroyRepository.fetchLeroyMessages(sessionId, lastCompleted.leroyId)) {
                                is FtdResult.Success -> {
                                    _priorMessages.value = msgResult.data
                                    // Pre-populate conversation log with prior messages
                                    for (msg in msgResult.data) {
                                        // Thinking tokens are raw LLM output — display as collapsible
                                        // internal reasoning entry so technicians can inspect Leroy's logic
                                        if (msg.eventType == "thinking") {
                                            val truncated = if (msg.content.length > 3000)
                                                msg.content.take(3000) + "\n…[truncated]"
                                            else msg.content
                                            conversationLog.add(
                                                ConversationEntry(
                                                    ConversationIcon.PROGRESS,
                                                    "🧠 Leroy's reasoning:\n$truncated",
                                                    isInternal = true,
                                                ),
                                            )
                                            continue
                                        }
                                        val icon = when (msg.role) {
                                            "technician" -> ConversationIcon.INFO
                                            "system" -> ConversationIcon.ERROR
                                            else -> when (msg.eventType) {
                                                "tool_result_summary" -> ConversationIcon.TOOL
                                                "question" -> ConversationIcon.QUESTION
                                                "progress" -> ConversationIcon.PROGRESS
                                                else -> ConversationIcon.INFO
                                            }
                                        }
                                        val prefix = if (msg.role == "technician") "You: " else ""
                                        conversationLog.add(
                                            ConversationEntry(icon, "$prefix${msg.content}", isInternal = msg.eventType == "progress"),
                                        )
                                    }
                                    if (lastCompleted.conclusion != null) {
                                        currentAnalysis = currentAnalysis.copy(
                                            status = "complete",
                                            currentAssessment = currentAnalysis.currentAssessment.copy(
                                                summary = lastCompleted.conclusion,
                                                confidence = "high",
                                            ),
                                        )
                                    }
                                    emitWorkspace(isStreaming = false)
                                }
                                is FtdResult.Error -> {
                                    Timber.tag("Leroy").w("Failed to load prior messages: ${msgResult.message}")
                                }
                                else -> {}
                            }
                        }
                        _historyLoaded.value = true
                    }
                    is FtdResult.Error -> {
                        Timber.tag("Leroy").w("Failed to load prior history: ${result.message}")
                        _historyLoaded.value = true
                    }
                    else -> { _historyLoaded.value = true }
                }
            } catch (e: Exception) {
                Timber.tag("Leroy").w(e, "loadPriorHistory error")
                _historyLoaded.value = true
            }
        }
    }

    fun startLeroy() {
        if (_uiState.value !is LeroyUiState.Idle && _uiState.value !is LeroyUiState.Error) return
        val isContinuation = currentAnalysis.currentAssessment.summary.isNotBlank()
        _uiState.value = LeroyUiState.Starting
        if (!isContinuation) {
            currentAnalysis = LeroyAnalysisState()
            conversationLog.clear()
        }
        _progressMessages.value = if (isContinuation) listOf("Continuing analysis…") else emptyList()
        if (!isContinuation) {
            _thinkingStream.value = ""
            _rawThinkingBuffer.clear()
        }

        workflowManager.notifyAiAnalysisStarted()

        streamJob = viewModelScope.launch {
            try {
                val request = withContext(Dispatchers.IO) { buildRequest() }
                leroyRepository.startLeroy(sessionId, request).collect { rawJson ->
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
        // Clear the question and show streaming indicator — the existing streamJob (still open
        // on the original SSE connection) will receive resumed events automatically.
        emitWorkspace(pendingQuestion = null, isStreaming = true)

        viewModelScope.launch {
            try {
                Timber.tag("Leroy").d("POSTing reply leroyId=$currentLeroyId")
                leroyRepository.replyToLeroy(sessionId, currentLeroyId, answer, replyType)
                // No new stream opened here. The graph resumes on the server and events flow
                // through the already-open SSE connection from startLeroy().
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("Leroy").e(e, "Leroy reply POST error")
                addConversation(ConversationIcon.ERROR, e.message ?: "Reply failed", isError = true)
                _uiState.value = LeroyUiState.Error(
                    message = e.message ?: "Reply failed",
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

    /**
     * Technician-initiated free-form message — sent at any time, not just
     * in response to a Leroy question. If Leroy has completed analysis,
     * this effectively continues the diagnostic conversation.
     */
    fun sendMessage(message: String) {
        if (message.isBlank()) return
        Timber.tag("Leroy").d("sendMessage called: '${message.take(80)}'")
        val currentLeroyId = leroyId

        addConversation(ConversationIcon.INFO, "You: $message")

        if (currentLeroyId != null && streamJob?.isActive == true) {
            emitWorkspace(pendingQuestion = null, isStreaming = true)
            viewModelScope.launch {
                try {
                    leroyRepository.replyToLeroy(sessionId, currentLeroyId, message, "technician_question")
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag("Leroy").e(e, "sendMessage reply failed")
                    addConversation(ConversationIcon.ERROR, e.message ?: "Send failed", isError = true)
                    emitWorkspace()
                }
            }
        } else {
            _uiState.value = LeroyUiState.Starting
            currentAnalysis = currentAnalysis.copy(status = "analyzing")
            _progressMessages.value = listOf("Continuing analysis…")

            workflowManager.notifyAiAnalysisStarted()
            streamJob = viewModelScope.launch {
                try {
                    val request = withContext(Dispatchers.IO) {
                        buildRequest().copy(
                            customerConcern = message,
                            diagnosticFacts = listOf("Technician follow-up: $message"),
                            continuationContext = message,
                        )
                    }
                    leroyRepository.startLeroy(sessionId, request).collect { rawJson ->
                        handleSseEvent(rawJson)
                    }
                    markStreamComplete()
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag("Leroy").e(e, "sendMessage new stream error")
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
    }

    fun cancelLeroy() {
        val lid = leroyId
        streamJob?.cancel()
        streamJob = null
        workflowManager.notifyAiAnalysisComplete()
        if (lid != null) {
            viewModelScope.launch(NonCancellable) {
                runCatching { leroyRepository.cancelLeroy(sessionId, lid) }
                    .onFailure { Timber.tag("Leroy").w(it, "Server cancel failed (non-critical)") }
            }
        }
    }

    // ── SSE event handling ───────────────────────────────────────────────

    private fun handleSseEvent(rawJson: String) {
        try {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return

            // Extract leroyId from ANY event that carries it + persist to local DB
            obj["leroy_id"]?.jsonPrimitive?.contentOrNull?.let {
                if (leroyId == null) {
                    Timber.tag("Leroy").d("leroyId set from $type event: $it")
                    persistLeroyRunId(it)
                }
                leroyId = it
            }

            when (type) {
                "status" -> {
                    val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: ""
                    addProgressMessage(msg)
                    addConversation(ConversationIcon.INFO, msg)
                    emitWorkspace()
                }
                "progress" -> {
                    val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: ""
                    addProgressMessage(msg)
                    addConversation(ConversationIcon.PROGRESS, msg)
                    emitWorkspace()
                }
                "thinking" -> {
                    val text = obj["thinking_text"]?.jsonPrimitive?.contentOrNull ?: ""
                    if (text.isNotEmpty()) {
                        _rawThinkingBuffer.append(text)
                        _thinkingStream.value = formatThinkingForDisplay(_rawThinkingBuffer.toString())
                    }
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

    // Merge logic lives in [LeroyStateMerger].

    private fun mergeAnalysis(incoming: LeroyAnalysisState) {
        currentAnalysis = LeroyStateMerger.merge(currentAnalysis, incoming)
    }

    // ── Helpers ──────────────────────────────────────────────────────────

    private fun addConversation(icon: ConversationIcon, text: String, isError: Boolean = false) {
        val internal = icon == ConversationIcon.PROGRESS ||
            INTERNAL_PATTERNS.any { text.contains(it, ignoreCase = true) }
        conversationLog.add(ConversationEntry(icon, text, isError, isInternal = internal))
    }

    /**
     * Converts a raw backend progress string into a short, user-safe phrase
     * suitable for display in the ThinkingStrip.  Never exposes internal
     * reasoning or tool call details.
     */
    private fun toUserSafePhrase(raw: String): String {
        val r = raw.trim().trimEnd('.')
        return when {
            r.contains("Starting analysis", ignoreCase = true) -> r.ifBlank { "Starting analysis…" }
            r.contains("Reviewing vehicle", ignoreCase = true) -> "Reviewing vehicle data…"
            r.contains("fault code", ignoreCase = true) || r.contains("DTC", ignoreCase = true) -> r
            r.contains("Comparing live sensor", ignoreCase = true) -> "Comparing live sensor readings…"
            r.contains("repair history", ignoreCase = true) -> "Checking repair history…"
            r.contains("Building likely causes", ignoreCase = true) -> "Building likely causes…"
            r.contains("fault signature", ignoreCase = true) -> "Reviewing fault signatures…"
            r.contains("Evaluating evidence", ignoreCase = true) -> "Evaluating evidence…"
            r.contains("matching fault", ignoreCase = true) -> "Looking for matching patterns…"
            r.contains("Ranking", ignoreCase = true) -> "Ranking diagnostic possibilities…"
            r.contains("Planning next", ignoreCase = true) -> "Planning next diagnostic step…"
            r.contains("Synthesizing", ignoreCase = true) -> "Synthesizing findings…"
            r.contains("Preparing technician", ignoreCase = true) -> "Preparing technician guidance…"
            r.contains("Preparing findings", ignoreCase = true) -> "Preparing findings…"
            r.contains("Building diagnostic report", ignoreCase = true) -> "Building diagnostic report…"
            r.contains("Determining diagnostic", ignoreCase = true) -> "Determining approach…"
            r.contains("Analyzing diagnostic", ignoreCase = true) -> "Analyzing diagnostic data…"
            r.contains("Determining next", ignoreCase = true) -> "Planning next step…"
            r.contains("Resuming analysis", ignoreCase = true) -> "Resuming analysis…"
            r.contains("Reviewing current", ignoreCase = true) -> "Reviewing vehicle context…"
            r.contains("Pulling live sensor", ignoreCase = true) -> "Pulling live sensor data…"
            r.contains("Checking recent", ignoreCase = true) -> "Checking recent sensor history…"
            r.contains("vehicle history", ignoreCase = true) -> "Checking vehicle history…"
            r.contains("Technical Service Bulletin", ignoreCase = true) ||
                r.contains("TSB", ignoreCase = true) -> "Searching for TSBs…"
            r.contains("knowledge base", ignoreCase = true) -> "Searching knowledge base…"
            r.contains("Processing", ignoreCase = true) -> "Processing response…"
            r.contains("Starting diagnostic analysis", ignoreCase = true) -> "Starting analysis…"
            r.isBlank() -> return ""
            else -> if (r.endsWith("…") || r.endsWith("...")) r else "$r…"
        }
    }

    /**
     * Formats raw LLM thinking tokens for display.  When the LLM is producing
     * JSON, strips structural syntax and extracts just the human-readable
     * values so the ThinkingStrip shows clean text instead of raw JSON.
     */
    private fun formatThinkingForDisplay(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""

        val looksLikeJson = trimmed.startsWith("{") || trimmed.startsWith("[") ||
            trimmed.startsWith("```json") || trimmed.contains("\":")

        if (!looksLikeJson) return trimmed

        return trimmed
            .replace("```json", "")
            .replace("```", "")
            .replace(Regex("""[\{\}\[\]]"""), "")
            .replace(Regex(""""(\w[\w_]*)"\s*:\s*""")) { match ->
                val key = match.groupValues[1]
                    .replace("_", " ")
                    .replaceFirstChar { it.uppercase() }
                "$key: "
            }
            .replace(Regex("""^"|"$"""), "")
            .replace(Regex(""",\s*$""", RegexOption.MULTILINE), "")
            .replace(Regex("""(?m)^\s*"([^"]*?)"\s*$""")) { it.groupValues[1] }
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }

    private fun addProgressMessage(raw: String) {
        val phrase = toUserSafePhrase(raw)
        if (phrase.isBlank()) return
        _progressMessages.update { prev ->
            (prev + phrase).takeLast(10)
        }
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
            viewModelScope.launch {
                repository.syncSessions()
                // Refresh Leroy history to backfill token usage data
                when (val result = leroyRepository.fetchLeroyHistory(sessionId)) {
                    is FtdResult.Success -> _priorSessions.value = result.data
                    else -> {}
                }
            }
        }
    }

    private fun persistLeroyRunId(runId: String) {
        viewModelScope.launch {
            try {
                repository.updateLeroyRunId(sessionId, runId)
                Timber.tag("Leroy").d("Persisted leroyRunId=$runId for session=$sessionId")
            } catch (e: Exception) {
                Timber.tag("Leroy").w(e, "Failed to persist leroyRunId")
            }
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

        val vehicleContext = session?.let { VehicleContextBuilder.fromSession(it) }
        val pastRepairs = VehicleContextBuilder.pastRepairs(repository, session?.vehicleVin, sessionId)

        val frame = obdService.frameFlow.replayCache.lastOrNull()
        val sessionDtcs = session?.readings?.flatMap { it.dtcCodes }?.distinct() ?: emptyList()
        val allDtcCodes = frame?.dtcCodes?.takeIf { it.isNotEmpty() } ?: sessionDtcs

        val btState = obdService.state.value
        val btConnected = btState == ObdBluetoothService.BtState.Connected ||
            btState == ObdBluetoothService.BtState.Handshaking

        // Read freeze frame data (Mode 02) if DTCs are present
        val freezeFrame = if (allDtcCodes.isNotEmpty() && btConnected) {
            runCatching { obdService.readFreezeFrame() }.getOrDefault(emptyMap())
        } else emptyMap()

        val dtcItems = allDtcCodes.map { code ->
            val status = when {
                obdService.dtcResult.value.permanent.contains(code) -> "permanent"
                obdService.dtcResult.value.pending.contains(code) -> "pending"
                else -> "active"
            }
            LeroyDtcItem(
                code = code,
                status = status,
                freezeFrame = freezeFrame.takeIf { it.isNotEmpty() },
            )
        }

        val capabilities = buildList {
            add("live_data")
            add("freeze_frame")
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
            currentDtcCodes = allDtcCodes,
            dtcItems = dtcItems,
            ltftBank1 = frame?.ltftBank1,
            stftBank2 = frame?.stftBank2,
            ltftBank2 = frame?.ltftBank2,
            deviceCapabilities = capabilities,
            isVehicleConnected = btConnected,
        )
    }

    // ── Report generation ──────────────────────────────────────────────────

    private val _reportJson = MutableStateFlow<String?>(null)
    val reportJson: StateFlow<String?> = _reportJson.asStateFlow()

    private val _reportLoading = MutableStateFlow(false)
    val reportLoading: StateFlow<Boolean> = _reportLoading.asStateFlow()

    fun fetchReport() {
        if (_reportLoading.value) return
        _reportLoading.value = true
        viewModelScope.launch {
            when (val result = repository.fetchReportJson(sessionId)) {
                is com.fullthrottlediag.app.core.util.FtdResult.Success -> {
                    _reportJson.value = result.data
                    Timber.tag("Leroy").i("Report fetched for sessionId=$sessionId")
                }
                is com.fullthrottlediag.app.core.util.FtdResult.Error -> {
                    Timber.tag("Leroy").e("Report fetch failed: ${result.message}")
                }
                else -> {}
            }
            _reportLoading.value = false
        }
    }

    // ── Confirmed fix feedback ──────────────────────────────────────────────

    private val _feedbackSubmitted = MutableStateFlow(false)
    val feedbackSubmitted: StateFlow<Boolean> = _feedbackSubmitted.asStateFlow()

    private val _feedbackError = MutableStateFlow<String?>(null)
    val feedbackError: StateFlow<String?> = _feedbackError.asStateFlow()

    fun submitFeedback(feedback: com.fullthrottlediag.app.core.model.LeroyFeedbackRequest) {
        val lid = leroyId ?: return
        viewModelScope.launch {
            when (val result = leroyRepository.submitLeroyFeedback(sessionId, lid, feedback)) {
                is com.fullthrottlediag.app.core.util.FtdResult.Success -> {
                    _feedbackSubmitted.value = true
                    Timber.tag("Leroy").i("Feedback submitted for leroyId=$lid correct=${feedback.diagnosisCorrect}")
                }
                is com.fullthrottlediag.app.core.util.FtdResult.Error -> {
                    _feedbackError.value = result.message
                    Timber.tag("Leroy").e("Feedback submission failed: ${result.message}")
                }
                else -> {}
            }
        }
    }

    // ── Authorize ─────────────────────────────────────────────────────────

    sealed class AuthorizeState {
        data object Idle : AuthorizeState()
        data object Sending : AuthorizeState()
        data class Sent(val authorizeUrl: String, val authId: Int) : AuthorizeState()
        data class Failed(val message: String) : AuthorizeState()
    }

    private val _authorizeState = MutableStateFlow<AuthorizeState>(AuthorizeState.Idle)
    val authorizeState: StateFlow<AuthorizeState> = _authorizeState.asStateFlow()

    fun sendToCustomer(
        quote: com.fullthrottlediag.app.core.model.RepairQuote,
        customerName: String,
        customerPhone: String,
        customerEmail: String,
    ) {
        viewModelScope.launch {
            _authorizeState.value = AuthorizeState.Sending
            val request = com.fullthrottlediag.app.core.model.CreateAuthorizationRequest(
                quote = quote,
                leroyId = leroyId,
                customerPhone = customerPhone.ifBlank { null },
                customerEmail = customerEmail.ifBlank { null },
                customerName = customerName.ifBlank { null },
            )
            when (val createResult = repository.createAuthorization(sessionId, request)) {
                is com.fullthrottlediag.app.core.util.FtdResult.Success -> {
                    val authId = createResult.data.id
                    when (val sendResult = repository.sendAuthorization(authId)) {
                        is com.fullthrottlediag.app.core.util.FtdResult.Success -> {
                            _authorizeState.value = AuthorizeState.Sent(
                                authorizeUrl = sendResult.data.authorizeUrl ?: createResult.data.authorizeUrl,
                                authId = authId,
                            )
                            Timber.tag("Leroy").i("Authorization sent id=$authId")
                        }
                        is com.fullthrottlediag.app.core.util.FtdResult.Error -> {
                            _authorizeState.value = AuthorizeState.Failed(sendResult.message)
                        }
                        else -> {}
                    }
                }
                is com.fullthrottlediag.app.core.util.FtdResult.Error -> {
                    _authorizeState.value = AuthorizeState.Failed(createResult.message)
                }
                else -> {}
            }
        }
    }

    fun resetAuthorizeState() {
        _authorizeState.value = AuthorizeState.Idle
    }

    override fun onCleared() {
        cancelLeroy()
        super.onCleared()
    }
}
