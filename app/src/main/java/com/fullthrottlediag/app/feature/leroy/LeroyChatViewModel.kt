package com.fullthrottlediag.app.feature.leroy

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.toLiveSnapshotPayload
import com.fullthrottlediag.app.core.diagnostics.VehicleContextBuilder
import com.fullthrottlediag.app.core.model.LeroyAnalysisState
import com.fullthrottlediag.app.core.model.LeroyDtcItem
import com.fullthrottlediag.app.core.model.LeroyEvent
import com.fullthrottlediag.app.core.model.LeroyMessageItem
import com.fullthrottlediag.app.core.model.LeroyQuestionOption
import com.fullthrottlediag.app.core.model.LeroyResponseType
import com.fullthrottlediag.app.core.model.LeroyStartRequest
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.repository.LeroyStreamRepository
import com.fullthrottlediag.app.core.util.FtdResult
import com.fullthrottlediag.app.core.voice.VoiceCallManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val role: String,
    val text: String,
    val isThinking: Boolean = false,
    val isError: Boolean = false,
    val toolName: String? = null,
)

sealed class ChatUiState {
    data object Idle : ChatUiState()
    data class Active(
        val messages: List<ChatMessage>,
        val isStreaming: Boolean = false,
        val pendingQuestion: LeroyEvent.Question? = null,
    ) : ChatUiState()
}

@HiltViewModel
class LeroyChatViewModel @Inject constructor(
    private val repository: DiagnosticRepository,
    private val leroyRepository: LeroyStreamRepository,
    private val obdService: ObdBluetoothService,
    val voiceCallManager: VoiceCallManager,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val sessionId: Int? = savedStateHandle.get<Int>("sessionId")?.takeIf { it != -1 }

    /**
     * Optional Leroy run id. When navigating into the chat from the Leroy Hub
     * "resume a past chat" card, this will be non-null and the VM will
     * hydrate [messages] with the persisted history so the user can keep
     * talking from where they left off.
     */
    private val initialLeroyId: String? = savedStateHandle.get<String>("leroyId")?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow<ChatUiState>(ChatUiState.Idle)
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _thinkingText = MutableStateFlow("")
    val thinkingText: StateFlow<String> = _thinkingText.asStateFlow()

    private var leroyId: String? = initialLeroyId
    private var streamJob: Job? = null
    private val messages = mutableListOf<ChatMessage>()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    init {
        emitState()
        if (initialLeroyId != null) {
            loadPriorMessages(initialLeroyId)
        }
    }

    /**
     * Hydrate UI with persisted messages for a past Leroy chat so the tech can
     * pick up where they left off. We don't re-open an SSE stream — resumption
     * is purely read-only until the user sends a new message, at which point
     * [sendMessage] will POST a reply to the existing run via `replyToLeroy`
     * (or fall back to starting a new stream if the run has already ended).
     */
    private fun loadPriorMessages(id: String) {
        viewModelScope.launch {
            when (val result = leroyRepository.fetchLeroyHubMessages(id)) {
                is FtdResult.Success -> {
                    val loaded = result.data.messages.mapNotNull(::mapToChat)
                    if (loaded.isNotEmpty()) {
                        messages.clear()
                        messages.addAll(loaded)
                    }
                    // If the run already produced a conclusion and we somehow
                    // don't have it in the message log, drop it in as the tail.
                    val conclusion = result.data.conclusion
                    if (!conclusion.isNullOrBlank() && messages.none { it.text == conclusion }) {
                        messages.add(ChatMessage(role = "leroy", text = conclusion))
                    }
                    emitState()
                }
                is FtdResult.Error -> {
                    Timber.tag("LeroyChat").w("Resume failed: ${result.message}")
                }
                FtdResult.Loading -> { /* unreachable for a suspend call */ }
            }
        }
    }

    private fun mapToChat(m: LeroyMessageItem): ChatMessage? {
        if (m.content.isBlank()) return null
        val role = if (m.role == "user" || m.role == "technician") "user" else "leroy"
        return ChatMessage(role = role, text = m.content)
    }

    fun sendMessage(text: String) {
        if (text.isBlank()) return
        Timber.tag("LeroyChat").d("sendMessage: '${text.take(80)}'")

        messages.add(ChatMessage(role = "user", text = text))
        emitState(isStreaming = true)

        val currentLeroyId = leroyId
        if (currentLeroyId != null && streamJob?.isActive == true) {
            viewModelScope.launch {
                try {
                    leroyRepository.replyToLeroy(
                        sessionId ?: 0, currentLeroyId, text, "technician_question",
                    )
                } catch (e: Exception) {
                    Timber.tag("LeroyChat").e(e, "Reply failed")
                    messages.add(ChatMessage(role = "leroy", text = e.message ?: "Send failed", isError = true))
                    emitState()
                }
            }
        } else {
            startNewStream(text)
        }
    }

    fun submitReply(answer: String) {
        if (answer.isBlank()) return
        val currentLeroyId = leroyId ?: return
        messages.add(ChatMessage(role = "user", text = answer))
        emitState(isStreaming = true, pendingQuestion = null)

        viewModelScope.launch {
            try {
                leroyRepository.replyToLeroy(sessionId ?: 0, currentLeroyId, answer, "technician_answer")
            } catch (e: Exception) {
                Timber.tag("LeroyChat").e(e, "Reply failed")
                messages.add(ChatMessage(role = "leroy", text = e.message ?: "Reply failed", isError = true))
                emitState()
            }
        }
    }

    fun skipQuestion() {
        submitReply("skip — please continue with available data and draw your best conclusion")
    }

    private fun startNewStream(concern: String) {
        streamJob?.cancel()
        _thinkingText.value = ""

        streamJob = viewModelScope.launch {
            try {
                val request = withContext(Dispatchers.IO) { buildRequest(concern) }
                val flow = if (sessionId != null) {
                    leroyRepository.startLeroy(sessionId, request)
                } else {
                    leroyRepository.startLeroyChat(request)
                }
                flow.collect { rawJson ->
                    handleSseEvent(rawJson)
                }
                emitState(isStreaming = false)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("LeroyChat").e(e, "Stream error")
                messages.add(ChatMessage(role = "leroy", text = e.message ?: "Connection error", isError = true))
                emitState()
            }
        }
    }

    private fun handleSseEvent(rawJson: String) {
        try {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return

            obj["leroy_id"]?.jsonPrimitive?.contentOrNull?.let { leroyId = it }

            when (type) {
                "status", "progress" -> {
                    val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: ""
                    if (msg.isNotBlank()) _thinkingText.value = msg
                }
                "thinking" -> {
                    val text = obj["thinking_text"]?.jsonPrimitive?.contentOrNull ?: ""
                    if (text.isNotEmpty()) _thinkingText.update { it + text }
                }
                "analysis_update" -> {
                    val analysisObj = obj["analysis"]?.jsonObject ?: return
                    val parsed = json.decodeFromJsonElement(LeroyAnalysisState.serializer(), analysisObj)
                    if (parsed.userVisibleMessage.isNotBlank()) {
                        messages.add(ChatMessage(role = "leroy", text = parsed.userVisibleMessage))
                    }
                    if (parsed.currentAssessment.summary.isNotBlank()) {
                        messages.removeAll { it.role == "leroy" && it.text.startsWith("[Assessment]") }
                        messages.add(ChatMessage(role = "leroy", text = parsed.currentAssessment.summary))
                    }
                    val pendingQ = if (parsed.status == "question-for-tech") {
                        parsed.questionsForTechnician.firstOrNull()?.let { q ->
                            LeroyEvent.Question(q.question, LeroyResponseType.FREE_TEXT, null)
                        }
                    } else null
                    emitState(isStreaming = true, pendingQuestion = pendingQ)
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
                    messages.add(ChatMessage(role = "leroy", text = prompt))
                    emitState(isStreaming = true, pendingQuestion = LeroyEvent.Question(prompt, respType, options))
                }
                "tool_result_summary" -> {
                    val toolName = obj["tool_name"]?.jsonPrimitive?.contentOrNull ?: ""
                    val summary = obj["summary"]?.jsonPrimitive?.contentOrNull ?: ""
                    messages.add(ChatMessage(role = "leroy", text = summary, toolName = toolName))
                    emitState(isStreaming = true)
                }
                "final_answer" -> {
                    val summary = obj["final_summary"]?.jsonPrimitive?.contentOrNull ?: ""
                    if (summary.isNotBlank()) {
                        messages.add(ChatMessage(role = "leroy", text = summary))
                    }
                    _thinkingText.value = ""
                    emitState(isStreaming = false)
                }
                "recommendation" -> {
                    val rec = obj["recommendation"]?.jsonPrimitive?.contentOrNull ?: ""
                    if (rec.isNotBlank()) {
                        messages.add(ChatMessage(role = "leroy", text = rec))
                    }
                    emitState(isStreaming = true)
                }
                "error" -> {
                    val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: "Unknown error"
                    messages.add(ChatMessage(role = "leroy", text = msg, isError = true))
                    emitState()
                }
            }
        } catch (e: Exception) {
            Timber.tag("LeroyChat").w(e, "Failed to parse SSE: ${rawJson.take(200)}")
        }
    }

    private fun emitState(
        isStreaming: Boolean = false,
        pendingQuestion: LeroyEvent.Question? = (_uiState.value as? ChatUiState.Active)?.pendingQuestion,
    ) {
        _uiState.value = ChatUiState.Active(
            messages = messages.toList(),
            isStreaming = isStreaming,
            pendingQuestion = pendingQuestion,
        )
    }

    private fun buildRequest(concern: String): LeroyStartRequest {
        val sid = sessionId
        val session = sid?.let { runCatching { repository.getCachedSession(it) }.getOrNull() }
        val vehicleContext = session?.let { VehicleContextBuilder.fromSession(it) }
        val pastRepairs = VehicleContextBuilder.pastRepairs(repository, session?.vehicleVin, sid ?: -1)

        val frame = obdService.frameFlow.replayCache.lastOrNull()
        val sessionDtcs = session?.readings?.flatMap { it.dtcCodes }?.distinct() ?: emptyList()
        val allDtcCodes = frame?.dtcCodes?.takeIf { it.isNotEmpty() } ?: sessionDtcs

        val btState = obdService.state.value
        val btConnected = btState == ObdBluetoothService.BtState.Connected ||
            btState == ObdBluetoothService.BtState.Handshaking

        val freezeFrame = if (allDtcCodes.isNotEmpty() && btConnected) {
            runCatching { obdService.readFreezeFrame() }.getOrDefault(emptyMap())
        } else emptyMap()

        // Mode 06 results round out the chat-mode context with the ECU's
        // own self-test numbers (catalyst efficiency, misfire counts, EVAP
        // leak decay) — useful even when the user is just asking a question.
        val mode06Results = if (btConnected) {
            runCatching { obdService.readMode06Monitors() }.getOrDefault(emptyList())
        } else emptyList()

        val dtcItems = allDtcCodes.map { code ->
            val status = when {
                obdService.dtcResult.value.permanent.contains(code) -> "permanent"
                obdService.dtcResult.value.pending.contains(code) -> "pending"
                else -> "active"
            }
            LeroyDtcItem(code = code, status = status, freezeFrame = freezeFrame.takeIf { it.isNotEmpty() })
        }

        val capabilities = buildList {
            add("live_data"); add("freeze_frame")
            if (mode06Results.isNotEmpty()) add("mode06")
            if (btConnected && frame?.oemValues?.isNotEmpty() == true) add("oem_enhanced_pids")
            if (btConnected) { add("guided_tests"); add("sensor_capture") }
        }

        val liveSnapshot = when {
            frame != null -> frame.toLiveSnapshotPayload(mode06Results)
            mode06Results.isNotEmpty() ->
                com.fullthrottlediag.app.core.bt.ObdFrame()
                    .toLiveSnapshotPayload(mode06Results)
            else -> null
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
            customerConcern = concern,
            diagnosticFacts = listOf("Technician question: $concern"),
            continuationContext = concern,
            chatMode = true,
            liveSnapshot = liveSnapshot,
        )
    }

    override fun onCleared() {
        streamJob?.cancel()
        val lid = leroyId
        if (lid != null) {
            viewModelScope.launch(kotlinx.coroutines.NonCancellable) {
                runCatching { leroyRepository.cancelLeroy(sessionId ?: 0, lid) }
            }
        }
        super.onCleared()
    }
}
