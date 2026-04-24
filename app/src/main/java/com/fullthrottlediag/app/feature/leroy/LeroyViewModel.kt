package com.fullthrottlediag.app.feature.leroy

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.diagnostics.OperatingStateWindowAccumulator
import com.fullthrottlediag.app.core.model.AiCause
import com.fullthrottlediag.app.core.model.FindingSeverity
import com.fullthrottlediag.app.core.model.ImportAiFindingsRequest
import com.fullthrottlediag.app.core.model.LeroyAnalysisState
import com.fullthrottlediag.app.core.tracking.ActiveLeroyTracker
import com.fullthrottlediag.app.core.tracking.LeroyStateCache
import com.fullthrottlediag.app.core.model.LeroyDtcItem
import com.fullthrottlediag.app.core.model.LeroyEvent
import com.fullthrottlediag.app.core.model.LeroyMessageItem
import com.fullthrottlediag.app.core.model.LeroyQuestionOption
import com.fullthrottlediag.app.core.model.LeroyResponseType
import com.fullthrottlediag.app.core.model.LeroySessionSummary
import com.fullthrottlediag.app.core.model.LeroySuggestedGraphGroup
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
        /** Phase 5 — chart graph group suggested by the agent. The Leroy screen
         *  surfaces an "Open <label> graph" CTA that nav's back to live data. */
        val suggestedGraphGroup: LeroySuggestedGraphGroup? = null,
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
    private val shopRepository: com.fullthrottlediag.app.core.repository.ShopRepository,
    private val authRepository: com.fullthrottlediag.app.core.repository.AuthRepository,
    private val workflowManager: DiagnosticWorkflowManager,
    private val obdService: ObdBluetoothService,
    private val activeTracker: ActiveLeroyTracker,
    private val stateCache: LeroyStateCache,
    private val operatingStateWindows: OperatingStateWindowAccumulator,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val sessionId: Int = savedStateHandle["sessionId"] ?: -1

    private val _uiState = MutableStateFlow<LeroyUiState>(LeroyUiState.Idle)
    val uiState: StateFlow<LeroyUiState> = _uiState.asStateFlow()

    private val _repairOrderId = MutableStateFlow<Int?>(null)
    val repairOrderId: StateFlow<Int?> = _repairOrderId.asStateFlow()

    private val _roDetail = MutableStateFlow<com.fullthrottlediag.app.core.model.RepairOrderDetail?>(null)
    val roDetail: StateFlow<com.fullthrottlediag.app.core.model.RepairOrderDetail?> = _roDetail.asStateFlow()

    sealed class RoCreateState {
        data object Idle : RoCreateState()
        data object Creating : RoCreateState()
        data class Success(val roId: Int) : RoCreateState()
        data class Failed(val message: String) : RoCreateState()
    }

    private val _roCreateState = MutableStateFlow<RoCreateState>(RoCreateState.Idle)
    val roCreateState: StateFlow<RoCreateState> = _roCreateState.asStateFlow()

    /** Compact rolling list of user-safe progress phrases shown in the ThinkingStrip. */
    private val _progressMessages = MutableStateFlow<List<String>>(emptyList())
    val progressMessages: StateFlow<List<String>> = _progressMessages.asStateFlow()

    /** Streaming LLM reasoning tokens — formatted for display as thinking events arrive. */
    private val _thinkingStream = MutableStateFlow("")
    val thinkingStream: StateFlow<String> = _thinkingStream.asStateFlow()

    private val _rawThinkingBuffer = StringBuilder()

    /**
     * When true, any incoming question from the server is automatically skipped
     * without surfacing it to the user. Set after the first manual skip so the
     * agent concludes on its own rather than looping through follow-up questions.
     */
    private var skipAllQuestions = false

    private var leroyId: String? = null
    private var streamJob: Job? = null

    /**
     * Tracks whether we've received a terminal event (final_answer or error) on the
     * current run. The Python backend closes the SSE stream on every pause (interrupt
     * waiting on technician input) the same way it closes on completion, so we can't
     * use stream-end alone to decide whether to finalize. If we hit stream-end without
     * having seen a terminal event, we treat it as "paused, awaiting reply".
     */
    private var hasReceivedTerminal = false

    /**
     * The leroyId for which we've already pushed findings to the linked RO.
     * Prevents duplicate pushes if `onStreamEnded` fires twice for the same
     * terminal event (e.g. reconnect after background).
     */
    private var findingsPushedForLeroyId: String? = null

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
        lookupLinkedRepairOrder()
    }

    private fun lookupLinkedRepairOrder() {
        if (sessionId <= 0) return
        viewModelScope.launch {
            shopRepository.findRepairOrderBySessionId(sessionId)
                .onSuccess { ro ->
                    if (ro != null) {
                        _repairOrderId.value = ro.id
                        loadRoDetail(ro.id)
                    }
                }
                .onFailure { Timber.tag("Leroy").w("RO lookup failed: ${it.message}") }
        }
    }

    private fun loadRoDetail(roId: Int) {
        viewModelScope.launch {
            shopRepository.getRepairOrder(roId)
                .onSuccess { detail -> _roDetail.value = detail }
                .onFailure { Timber.tag("Leroy").w("RO detail load failed: ${it.message}") }
        }
    }

    fun createRepairOrderForSession() {
        if (sessionId <= 0 || _repairOrderId.value != null) return
        if (_roCreateState.value is RoCreateState.Creating) return
        _roCreateState.value = RoCreateState.Creating
        viewModelScope.launch {
            val session = runCatching { repository.getCachedSession(sessionId) }.getOrNull()
            val resolvedShopId = session?.shopId ?: authRepository.currentUser.value?.shopId
            val request = com.fullthrottlediag.app.core.model.CreateRepairOrderRequest(
                shopId = resolvedShopId,
                sessionId = sessionId,
                customerConcern = session?.customerConcern ?: currentAnalysis.customerSummary,
            )
            shopRepository.createRepairOrder(request)
                .onSuccess { ro ->
                    _repairOrderId.value = ro.id
                    _roCreateState.value = RoCreateState.Success(ro.id)
                    loadRoDetail(ro.id)
                    Timber.tag("Leroy").i("Created RO ${ro.id} for session $sessionId")
                    if (hasReceivedTerminal) {
                        pushAiFindingsToRepairOrder()
                    }
                }
                .onFailure {
                    _roCreateState.value = RoCreateState.Failed(it.message)
                    Timber.tag("Leroy").w("RO creation failed: ${it.message}")
                }
        }
    }

    fun resetRoCreateState() {
        _roCreateState.value = RoCreateState.Idle
    }

    fun refreshRoDetail() {
        val roId = _repairOrderId.value ?: return
        loadRoDetail(roId)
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
                                    // Completed run restored from history — make sure any stale
                                    // "needs input" / "analyzing" banner from the tracker is cleared
                                    // so the user doesn't see the indicator after returning. Keep
                                    // the state cache intact so downstream shop screens can
                                    // auto-fill from the last completed analysis.
                                    if (activeTracker.infoFor(sessionId) != null) {
                                        activeTracker.finish()
                                    }
                                    emitWorkspace(pendingQuestion = null, isStreaming = false)
                                    saveToCache()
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

    /**
     * Returns true if an active/paused Leroy run exists for this session and we kicked
     * off a reconnect instead of needing to start fresh. Lets the UI skip the auto-start
     * branch when the technician returned from another screen.
     *
     * Uses a snapshot-first strategy:
     *  - "paused" with a pending question → restore UI immediately (no stream needed)
     *  - "running" → open a live SSE stream to catch events in flight
     *  - "completed" / "cancelled" / not found → return false so startLeroy() runs
     */
    fun tryReconnectToActiveRun(): Boolean {
        val active = activeTracker.infoFor(sessionId) ?: return false
        val activeLeroyId = active.leroyId ?: return false
        if (_uiState.value !is LeroyUiState.Idle && _uiState.value !is LeroyUiState.Error) return true

        // ── Fast path: restore full local state from the singleton cache ──
        // This gives the user an instant return to exactly the screen they left
        // (thinking tokens, conversation, analysis cards — everything).
        val restoredFromCache = restoreFromCache()
        if (restoredFromCache) {
            Timber.tag("Leroy").d("Cache hit — UI restored instantly for session=$sessionId")
            workflowManager.notifyAiAnalysisStarted()

            // Always reconcile with the server snapshot on return — the cached
            // pendingQuestion may be stale if Leroy already completed while the
            // technician was on another screen (stream was cancelled in onCleared).
            if (!hasReceivedTerminal) {
                streamJob = viewModelScope.launch {
                    try {
                        val snapshot = when (val r = leroyRepository.fetchLeroySnapshot(sessionId, activeLeroyId)) {
                            is FtdResult.Success -> r.data
                            else -> null
                        }
                        if (snapshot?.status == "running") {
                            leroyRepository.openLeroyStream(sessionId, activeLeroyId).collect { rawJson ->
                                handleSseEvent(rawJson)
                            }
                            onStreamEnded()
                        } else if (snapshot?.status == "paused") {
                            val pq = snapshot.pendingQuestion
                            if (pq != null && pq.prompt.isNotBlank()) {
                                activeTracker.setNeedsInput()
                                emitWorkspace(
                                    pendingQuestion = LeroyEvent.Question(pq.prompt, LeroyResponseType.from(pq.responseType), pq.options),
                                    isStreaming = false,
                                )
                            } else {
                                // No pending question on server — clear any stale cached one.
                                activeTracker.clearNeedsInput()
                                emitWorkspace(pendingQuestion = null, isStreaming = false)
                            }
                        } else if (snapshot?.status == "completed" || snapshot?.status == "cancelled") {
                            // Server says we're done — clear any stale pendingQuestion
                            // left over in the cache, then finalize (clears banner).
                            hasReceivedTerminal = true
                            emitWorkspace(pendingQuestion = null, isStreaming = false)
                            onStreamEnded()
                        }
                    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag("Leroy").w(e, "Background reconnect stream failed (cached UI still showing)")
                    } finally {
                        if (hasReceivedTerminal) workflowManager.notifyAiAnalysisComplete()
                    }
                }
            }
            return true
        }

        // ── Slow path: no cache, fetch snapshot from server ──────────────
        Timber.tag("Leroy").d("No cache — reconnecting via snapshot for leroyId=$activeLeroyId")
        leroyId = activeLeroyId
        hasReceivedTerminal = false
        _uiState.value = LeroyUiState.Starting
        _progressMessages.value = listOf(active.statusMessage)
        workflowManager.notifyAiAnalysisStarted()

        streamJob = viewModelScope.launch {
            try {
                val snapshot = when (val r = leroyRepository.fetchLeroySnapshot(sessionId, activeLeroyId)) {
                    is FtdResult.Success -> r.data
                    else -> null
                }

                when (snapshot?.status) {
                    "paused" -> {
                        Timber.tag("Leroy").d("Reconnect: snapshot is paused, restoring UI")
                        val pq = snapshot.pendingQuestion
                        val question = if (pq != null && pq.prompt.isNotBlank()) {
                            LeroyEvent.Question(pq.prompt, LeroyResponseType.from(pq.responseType), pq.options)
                        } else null
                        if (question != null) activeTracker.setNeedsInput()
                        emitWorkspace(pendingQuestion = question, isStreaming = false)
                    }
                    "running" -> {
                        Timber.tag("Leroy").d("Reconnect: snapshot is running, opening stream")
                        activeTracker.updateMessage("Reconnecting…")
                        leroyRepository.openLeroyStream(sessionId, activeLeroyId).collect { rawJson ->
                            handleSseEvent(rawJson)
                        }
                        onStreamEnded()
                    }
                    else -> {
                        Timber.tag("Leroy").d("Reconnect: snapshot status=${snapshot?.status} — starting fresh")
                        activeTracker.finish()
                        _uiState.value = LeroyUiState.Idle
                        startLeroy()
                    }
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("Leroy").e(e, "Leroy reconnect error")
                _uiState.value = LeroyUiState.Idle
                startLeroy()
            } finally {
                if (hasReceivedTerminal) {
                    workflowManager.notifyAiAnalysisComplete()
                }
            }
        }
        return true
    }

    fun startLeroy() {
        if (_uiState.value !is LeroyUiState.Idle && _uiState.value !is LeroyUiState.Error) return
        val isContinuation = currentAnalysis.currentAssessment.summary.isNotBlank()
        _uiState.value = LeroyUiState.Starting
        if (!isContinuation) {
            currentAnalysis = LeroyAnalysisState()
            conversationLog.clear()
            skipAllQuestions = false
            findingsPushedForLeroyId = null
            currentSuggestedGraphGroup = null
        }
        _progressMessages.value = if (isContinuation) listOf("Continuing analysis…") else emptyList()
        if (!isContinuation) {
            _thinkingStream.value = ""
            _rawThinkingBuffer.clear()
        }
        hasReceivedTerminal = false

        activeTracker.start(sessionId, if (isContinuation) "Continuing analysis…" else "Starting analysis…")
        workflowManager.notifyAiAnalysisStarted()

        streamJob = viewModelScope.launch {
            try {
                val request = withContext(Dispatchers.IO) { buildRequest() }
                leroyRepository.startLeroy(sessionId, request).collect { rawJson ->
                    handleSseEvent(rawJson)
                }
                onStreamEnded()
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
                activeTracker.finish()
            } finally {
                if (hasReceivedTerminal) {
                    workflowManager.notifyAiAnalysisComplete()
                }
            }
        }
    }

    fun submitReply(answer: String, replyType: String = "technician_answer", statusHint: String = "Processing your response…") {
        Timber.tag("Leroy").d("submitReply called answer='${answer.take(50)}' replyType=$replyType leroyId=$leroyId")
        val currentLeroyId = leroyId
        if (currentLeroyId == null) {
            Timber.tag("Leroy").w("submitReply: leroyId is null, cannot reply")
            addConversation(ConversationIcon.ERROR, "Cannot submit — no active Leroy session", isError = true)
            emitWorkspace(pendingQuestion = null)
            return
        }
        addConversation(ConversationIcon.INFO, "You: $answer")
        activeTracker.updateMessage(statusHint)

        // Reset thinking state so a fresh ThinkingStrip appears (like initial start)
        _rawThinkingBuffer.clear()
        _thinkingStream.value = ""
        _progressMessages.value = listOf(statusHint)

        emitWorkspace(pendingQuestion = null, isStreaming = true)

        // Cancel any lingering stream job (it should already be ended because the backend
        // closed the SSE on pause, but guard against races).
        streamJob?.cancel()

        // POST the reply and IMMEDIATELY open a fresh SSE stream to receive resumed events.
        // The Python agent closes the prior stream on every interrupt, so without this
        // reconnect the UI hangs with no feedback.
        streamJob = viewModelScope.launch {
            try {
                Timber.tag("Leroy").d("POSTing reply + resuming stream leroyId=$currentLeroyId")
                leroyRepository.replyToLeroy(sessionId, currentLeroyId, answer, replyType)
                    .collect { rawJson -> handleSseEvent(rawJson) }
                onStreamEnded()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("Leroy").e(e, "Leroy reply+resume error")
                addConversation(ConversationIcon.ERROR, e.message ?: "Reply failed", isError = true)
                _uiState.value = LeroyUiState.Error(
                    message = e.message ?: "Reply failed",
                    lastAnalysis = currentAnalysis.takeIf { it.currentAssessment.summary.isNotBlank() },
                    conversationLog = conversationLog.toList(),
                )
                activeTracker.finish()
            } finally {
                if (hasReceivedTerminal) {
                    workflowManager.notifyAiAnalysisComplete()
                }
            }
        }
    }

    fun skipQuestion() {
        Timber.tag("Leroy").d("skipQuestion called — auto-skip mode enabled")
        skipAllQuestions = true
        activeTracker.clearNeedsInput()
        submitReply(
            "skip — no additional information available. Please conclude the diagnosis with the data you have.",
            "technician_answer",
            statusHint = "Concluding with available data…",
        )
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

        if (currentLeroyId != null && hasActiveOrPausedRun()) {
            // Reply via the submitReply path — handles POST + stream reopen uniformly.
            submitReply(message, "technician_question")
        } else {
            _uiState.value = LeroyUiState.Starting
            currentAnalysis = currentAnalysis.copy(status = "analyzing")
            _progressMessages.value = listOf("Continuing analysis…")
            hasReceivedTerminal = false

            activeTracker.start(sessionId, "Continuing analysis…")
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
                    onStreamEnded()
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
                    activeTracker.finish()
                } finally {
                    if (hasReceivedTerminal) {
                        workflowManager.notifyAiAnalysisComplete()
                    }
                }
            }
        }
    }

    /**
     * Fetch a short-lived Deepgram access token for streaming STT.
     *
     * Returns `null` on any error so the caller can gracefully fall back to
     * the platform [android.speech.SpeechRecognizer]. We intentionally don't
     * throw — voice is a nice-to-have and must never block the rest of the
     * Leroy UI.
     */
    suspend fun fetchDeepgramToken(): String? {
        return try {
            leroyRepository.getDeepgramToken().token
        } catch (e: Exception) {
            Timber.tag("Leroy").w(e, "deepgram token fetch failed — falling back to platform STT")
            null
        }
    }

    /**
     * Submit a technician photo as evidence for the active Leroy run.
     *
     * The image is already JPEG-compressed on the UI side (see
     * [com.fullthrottlediag.app.feature.leroy.PhotoCapture]) — we just base64
     * it and POST it through the repository. The backend forwards it to Leroy
     * as a `photo_submission` reply; Leroy resumes on its existing stream,
     * which this VM is already subscribed to, and will decide whether to call
     * the `analyze_photo` vision tool.
     */
    fun submitPhoto(imageBase64: String, mimeType: String = "image/jpeg", caption: String? = null) {
        val currentLeroyId = leroyId
        if (currentLeroyId == null) {
            addConversation(
                ConversationIcon.ERROR,
                "Cannot submit photo — no active Leroy session",
                isError = true,
            )
            return
        }
        val label = caption?.takeIf { it.isNotBlank() } ?: "photo attached"
        addConversation(ConversationIcon.INFO, "You: [${label}]")
        activeTracker.updateMessage("Reviewing your photo…")

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    leroyRepository.submitLeroyPhoto(
                        sessionId = sessionId,
                        leroyId = currentLeroyId,
                        imageBase64 = imageBase64,
                        mimeType = mimeType,
                        caption = caption,
                    )
                }
            } catch (e: Exception) {
                Timber.tag("Leroy").e(e, "submitPhoto failed")
                addConversation(
                    ConversationIcon.ERROR,
                    "Photo upload failed: ${e.message ?: "unknown error"}",
                    isError = true,
                )
            }
        }
    }

    private fun hasActiveOrPausedRun(): Boolean {
        val state = _uiState.value as? LeroyUiState.Workspace ?: return false
        return !hasReceivedTerminal || state.pendingQuestion != null
    }

    fun cancelLeroy() {
        val lid = leroyId
        streamJob?.cancel()
        streamJob = null
        leroyId = null
        hasReceivedTerminal = false
        activeTracker.finish()
        stateCache.clear(sessionId)
        workflowManager.notifyAiAnalysisComplete()

        _uiState.value = LeroyUiState.Error(
            message = "Analysis cancelled.",
            lastAnalysis = currentAnalysis.takeIf { it.currentAssessment.summary.isNotBlank() },
            conversationLog = conversationLog.toList(),
        )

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
                    if (parsed.status == "question-for-tech") {
                        val q = parsed.questionsForTechnician.firstOrNull()
                        if (q != null) {
                            if (skipAllQuestions) {
                                // Auto-reply so the agent concludes without bothering the user
                                Timber.tag("Leroy").d("Auto-skipping follow-up question (skipAll=true)")
                                addConversation(ConversationIcon.INFO, "Auto-skip: ${q.question}")
                                emitWorkspace(pendingQuestion = null)
                                submitReply("skip — no additional information available. Please conclude now.", "technician_answer")
                            } else {
                                activeTracker.setNeedsInput()
                                emitWorkspace(pendingQuestion = LeroyEvent.Question(q.question, LeroyResponseType.FREE_TEXT, null))
                            }
                        } else {
                            emitWorkspace()
                        }
                    } else {
                        emitWorkspace()
                    }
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
                    } else if (skipAllQuestions) {
                        // Auto-reply without surfacing to user
                        Timber.tag("Leroy").d("Auto-skipping question event (skipAll=true): $prompt")
                        addConversation(ConversationIcon.INFO, "Auto-skip: $prompt")
                        emitWorkspace(pendingQuestion = null)
                        submitReply("skip — please conclude with available data.", "technician_answer")
                    } else {
                        activeTracker.setNeedsInput()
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
                    } else {
                        currentAnalysis = currentAnalysis.copy(status = "complete")
                    }
                    // Phase 5 — pull the optional graph group routing out of the
                    // final SSE event. snake_case → Kotlin nullable; an absent
                    // field (legacy server) just leaves the CTA hidden.
                    val groupObj = obj["suggested_graph_group"] as? kotlinx.serialization.json.JsonObject
                    if (groupObj != null) {
                        val key = groupObj["group_key"]?.jsonPrimitive?.contentOrNull
                        val label = groupObj["label"]?.jsonPrimitive?.contentOrNull
                        if (!key.isNullOrBlank() && !label.isNullOrBlank()) {
                            currentSuggestedGraphGroup = LeroySuggestedGraphGroup(
                                groupKey = key,
                                label = label,
                                reason = groupObj["reason"]?.jsonPrimitive?.contentOrNull ?: "",
                            )
                        }
                    }
                    hasReceivedTerminal = true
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
                    hasReceivedTerminal = true
                    activeTracker.finish()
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
        activeTracker.updateMessage(phrase)
    }

    private fun emitWorkspace(
        pendingQuestion: LeroyEvent.Question? = (_uiState.value as? LeroyUiState.Workspace)?.pendingQuestion,
        isStreaming: Boolean = true,
        suggestedGraphGroup: LeroySuggestedGraphGroup? =
            (_uiState.value as? LeroyUiState.Workspace)?.suggestedGraphGroup
                ?: currentSuggestedGraphGroup,
    ) {
        _uiState.value = LeroyUiState.Workspace(
            analysis = currentAnalysis,
            conversationLog = conversationLog.toList(),
            pendingQuestion = pendingQuestion,
            isStreaming = isStreaming,
            suggestedGraphGroup = suggestedGraphGroup,
        )
        saveToCache()
    }

    /** Phase 5 — sticky between SSE events; cleared on a fresh start. */
    private var currentSuggestedGraphGroup: LeroySuggestedGraphGroup? = null

    /**
     * Called when the SSE stream terminates naturally. The Python backend closes the
     * stream both on full completion and on every interrupt boundary (ask_technician),
     * so we branch on whether we actually saw a terminal event (final_answer/error):
     *
     * - Terminal seen → this is a real completion: finalize UI and clear the banner.
     * - No terminal → backend paused mid-flight waiting on user input. Keep the banner
     *   alive (needsInput if we have a pending question, otherwise working) so the
     *   technician can see it from other screens, like a call-in-progress indicator.
     */
    /**
     * Pushes the completed analysis to the linked repair order as persistent
     * DiagnosticFinding rows (source = ai_leroy). This is what makes the
     * estimate / invoice / inspection editors able to prefill — those screens
     * read `RepairOrderDetail.findings` and `aiConclusion` from the server, and
     * without this call those fields stay empty even after Leroy finishes.
     *
     * No-ops if:
     *  - there's no linked RO (session isn't attached to shop flow)
     *  - we've already pushed for this same leroyId (avoids dupes on reconnect)
     *  - the analysis has no meaningful content yet
     */
    private fun pushAiFindingsToRepairOrder() {
        val roId = _repairOrderId.value ?: return
        val lid = leroyId ?: return
        if (findingsPushedForLeroyId == lid) return

        val causes = currentAnalysis.likelyCauses.mapNotNull { cause ->
            val title = cause.label.trim()
            if (title.isBlank()) return@mapNotNull null
            AiCause(
                title = title,
                description = cause.explanation.ifBlank { null },
                severity = severityForAnalysis(),
                category = null,
                confidence = cause.confidence.takeIf { it > 0.0 },
            )
        }

        val recommendations = currentAnalysis.recommendedNextChecks
            .mapNotNull { it.action.trim().ifBlank { null } }
            .take(12)

        val signals = currentAnalysis.observedSignals
            .mapNotNull {
                val lbl = it.label.trim()
                if (lbl.isBlank()) null
                else if (it.value.isNullOrBlank()) lbl else "$lbl: ${it.value}"
            }
            .take(20)

        if (causes.isEmpty() && recommendations.isEmpty() && signals.isEmpty()) {
            Timber.tag("Leroy").d("Skipping findings push — no analysis content for roId=$roId")
            return
        }

        findingsPushedForLeroyId = lid
        Timber.tag("Leroy").i(
            "Pushing ${causes.size} causes / ${recommendations.size} recs to RO #$roId (leroyId=$lid)",
        )
        viewModelScope.launch {
            shopRepository.importAiFindings(
                roId,
                ImportAiFindingsRequest(
                    causes = causes,
                    recommendations = recommendations,
                    signals = signals,
                    sessionId = sessionId.takeIf { it > 0 },
                ),
            ).onSuccess { resp ->
                Timber.tag("Leroy").i("Imported ${resp.created} findings to RO #$roId")
                loadRoDetail(roId)
            }.onFailure { err ->
                findingsPushedForLeroyId = null
                Timber.tag("Leroy").w("Failed to push findings: ${err.message}")
            }
        }
    }

    private fun severityForAnalysis(): String {
        if (currentAnalysis.safetyRisk) return FindingSeverity.SAFETY
        return when (currentAnalysis.urgency?.lowercase()) {
            "immediate", "within_48_hours" -> FindingSeverity.URGENT
            "within_month" -> FindingSeverity.MONITOR
            "informational" -> FindingSeverity.OK
            else -> FindingSeverity.MONITOR
        }
    }

    private fun onStreamEnded() {
        val current = _uiState.value as? LeroyUiState.Workspace ?: return

        if (hasReceivedTerminal) {
            if (currentAnalysis.status != "complete") {
                currentAnalysis = currentAnalysis.copy(status = "complete")
            }
            _uiState.value = current.copy(
                analysis = currentAnalysis,
                isStreaming = false,
            )
            activeTracker.finish()
            // NOTE: Intentionally do NOT clear stateCache here. Downstream shop
            // screens (estimate / invoice / inspection editors) read the cached
            // structured analysis (likelyCauses, recommendedNextChecks) to
            // pre-fill their forms. Clearing on completion would leave those
            // forms empty. The cache is keyed by sessionId and is always
            // overwritten when a new Leroy run starts, so stale data can't
            // leak into a fresh session.
            saveToCache()
            pushAiFindingsToRepairOrder()
            viewModelScope.launch {
                repository.syncSessions()
                when (val result = leroyRepository.fetchLeroyHistory(sessionId)) {
                    is FtdResult.Success -> _priorSessions.value = result.data
                    else -> {}
                }
            }
        } else {
            // Stream closed for a pause — keep analysis "in progress" in UI state and
            // keep the global tracker alive so the banner persists on other screens.
            _uiState.value = current.copy(
                analysis = currentAnalysis,
                isStreaming = false,
            )
            if (current.pendingQuestion != null) {
                activeTracker.setNeedsInput()
            } else {
                activeTracker.updateMessage("Leroy paused — tap to continue")
            }
            Timber.tag("Leroy").d("Stream ended at pause (no terminal event) — awaiting reply")
        }
    }

    private fun persistLeroyRunId(runId: String) {
        // Mirror to the app-scoped tracker immediately so the banner (and any return
        // visit) can reconnect to the running agent instead of starting a new one.
        activeTracker.setLeroyId(runId)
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
            operatingStateWindows = operatingStateWindows.snapshot(),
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

    // ── State cache for navigation persistence ────────────────────────────

    private fun saveToCache() {
        val lid = leroyId ?: return
        val ws = _uiState.value as? LeroyUiState.Workspace ?: return
        stateCache.save(
            LeroyStateCache.CachedLeroyState(
                sessionId = sessionId,
                leroyId = lid,
                analysis = currentAnalysis,
                conversationLog = conversationLog.map { entry ->
                    LeroyStateCache.ConversationSnapshot(
                        iconName = entry.icon.name,
                        text = entry.text,
                        isError = entry.isError,
                        isInternal = entry.isInternal,
                    )
                },
                progressMessages = _progressMessages.value,
                thinkingStream = _thinkingStream.value,
                rawThinkingBuffer = _rawThinkingBuffer.toString(),
                pendingQuestion = ws.pendingQuestion,
                isStreaming = ws.isStreaming,
                hasReceivedTerminal = hasReceivedTerminal,
                skipAllQuestions = skipAllQuestions,
                priorSessions = _priorSessions.value,
            ),
        )
    }

    private fun restoreFromCache(): Boolean {
        val cached = stateCache.restore(sessionId) ?: return false
        Timber.tag("Leroy").d("Restoring cached state for session=$sessionId leroyId=${cached.leroyId}")

        leroyId = cached.leroyId
        currentAnalysis = cached.analysis
        hasReceivedTerminal = cached.hasReceivedTerminal
        skipAllQuestions = cached.skipAllQuestions
        _priorSessions.value = cached.priorSessions

        conversationLog.clear()
        conversationLog.addAll(cached.conversationLog.map { snap ->
            ConversationEntry(
                icon = ConversationIcon.valueOf(snap.iconName),
                text = snap.text,
                isError = snap.isError,
                isInternal = snap.isInternal,
            )
        })

        _progressMessages.value = cached.progressMessages
        _rawThinkingBuffer.clear()
        _rawThinkingBuffer.append(cached.rawThinkingBuffer)
        _thinkingStream.value = cached.thinkingStream

        _uiState.value = LeroyUiState.Workspace(
            analysis = cached.analysis,
            conversationLog = conversationLog.toList(),
            pendingQuestion = cached.pendingQuestion,
            isStreaming = cached.isStreaming,
        )
        return true
    }

    override fun onCleared() {
        // Snapshot the full analysis state so the technician sees exactly what
        // they left when they navigate back via the persistent banner.
        saveToCache()

        streamJob?.cancel()
        streamJob = null
        workflowManager.notifyAiAnalysisComplete()
        super.onCleared()
    }
}
