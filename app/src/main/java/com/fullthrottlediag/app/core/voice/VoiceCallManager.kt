package com.fullthrottlediag.app.core.voice

import android.content.Context
import io.elevenlabs.ConversationClient
import io.elevenlabs.ConversationConfig
import io.elevenlabs.ConversationSession
import com.fullthrottlediag.app.core.repository.LeroyStreamRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

enum class VoiceCallState { IDLE, CONNECTING, LISTENING, SPEAKING, ERROR }

data class VoiceTranscriptMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val role: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
)

@Singleton
class VoiceCallManager @Inject constructor(
    private val leroyRepository: LeroyStreamRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(VoiceCallState.IDLE)
    val state: StateFlow<VoiceCallState> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _transcript = MutableStateFlow<List<VoiceTranscriptMessage>>(emptyList())
    val transcript: StateFlow<List<VoiceTranscriptMessage>> = _transcript.asStateFlow()

    private val _callDurationSec = MutableStateFlow(0)
    val callDurationSec: StateFlow<Int> = _callDurationSec.asStateFlow()

    private var session: ConversationSession? = null
    private var timerJob: kotlinx.coroutines.Job? = null
    private var callStartMs: Long = 0

    val isActive: Boolean get() = _state.value != VoiceCallState.IDLE && _state.value != VoiceCallState.ERROR

    fun startCall(context: Context) {
        if (isActive) return
        _state.value = VoiceCallState.CONNECTING
        _error.value = null
        _callDurationSec.value = 0
        callStartMs = System.currentTimeMillis()

        Timber.tag("VoiceCall").i("──── STARTING VOICE CALL ────")

        scope.launch {
            try {
                Timber.tag("VoiceCall").d("fetching voice token...")
                val tToken = System.currentTimeMillis()
                val token = withContext(Dispatchers.IO) {
                    leroyRepository.getVoiceToken()
                }
                Timber.tag("VoiceCall").i("token fetched in ${System.currentTimeMillis() - tToken}ms, len=${token.length}")

                val config = ConversationConfig(
                    conversationToken = token,

                    onConnect = { conversationId ->
                        Timber.tag("VoiceCall").i("onConnect conversationId=$conversationId latency=${System.currentTimeMillis() - callStartMs}ms")
                    },

                    onDisconnect = { reason ->
                        Timber.tag("VoiceCall").i("onDisconnect reason=$reason callDuration=${_callDurationSec.value}s")
                        stopTimer()
                        _state.value = VoiceCallState.IDLE
                        addTranscript("system", "Call ended.")
                    },

                    onStatusChange = { status ->
                        val statusStr = status.toString()
                        Timber.tag("VoiceCall").i("onStatusChange status=$statusStr elapsed=${System.currentTimeMillis() - callStartMs}ms")
                        when (statusStr.uppercase()) {
                            "CONNECTED" -> {
                                if (_state.value == VoiceCallState.CONNECTING) {
                                    _state.value = VoiceCallState.LISTENING
                                    startTimer()
                                }
                                addTranscript("system", "Connected. Listening...")
                            }
                            "DISCONNECTED" -> {
                                stopTimer()
                                _state.value = VoiceCallState.IDLE
                            }
                            "ERROR" -> {
                                Timber.tag("VoiceCall").e("status=ERROR from ElevenLabs")
                                _state.value = VoiceCallState.ERROR
                                _error.value = "Connection error from ElevenLabs"
                            }
                            else -> Timber.tag("VoiceCall").d("unhandled status: $statusStr")
                        }
                    },

                    onModeChange = { mode ->
                        val modeStr = mode.toString()
                        Timber.tag("VoiceCall").d("onModeChange mode=$modeStr")
                        _state.value = when (modeStr.uppercase()) {
                            "SPEAKING" -> VoiceCallState.SPEAKING
                            else -> VoiceCallState.LISTENING
                        }
                    },

                    onUserTranscript = { transcript ->
                        Timber.tag("VoiceCall").i("onUserTranscript: \"${transcript.take(120)}\"")
                        if (transcript.isNotBlank()) {
                            addTranscript("user", transcript)
                        }
                    },

                    onAgentResponse = { response ->
                        Timber.tag("VoiceCall").i("onAgentResponse: \"${response.take(120)}\"")
                        if (response.isNotBlank()) {
                            addTranscript("leroy", response)
                        }
                    },

                    onAgentResponseCorrection = { original, corrected ->
                        Timber.tag("VoiceCall").i("onAgentResponseCorrection original=\"${original.take(60)}\" corrected=\"${corrected.take(60)}\"")
                        correctLastAgentTranscript(corrected)
                    },

                    onInterruption = { eventId ->
                        Timber.tag("VoiceCall").d("onInterruption eventId=$eventId")
                    },

                    onMessage = { source, messageJson ->
                        Timber.tag("VoiceCall").d("onMessage source=$source json=${messageJson.take(200)}")
                    },

                    onVadScore = { score ->
                        if (score > 0.5f) {
                            Timber.tag("VoiceCall").v("VAD score=$score (speech detected)")
                        }
                    },
                )

                Timber.tag("VoiceCall").d("starting ElevenLabs session...")
                session = ConversationClient.startSession(config, context)
                Timber.tag("VoiceCall").i("session started id=${session?.getId()} totalSetup=${System.currentTimeMillis() - callStartMs}ms")
            } catch (e: Throwable) {
                val elapsed = System.currentTimeMillis() - callStartMs
                Timber.tag("VoiceCall").e(e, "start FAILED after ${elapsed}ms: ${e.message}")
                _error.value = when {
                    e.message?.contains("503") == true -> "Voice not configured on server."
                    e.message?.contains("401") == true -> "Auth error. Log out and back in."
                    e.message?.contains("timeout", ignoreCase = true) == true -> "Connection timed out."
                    else -> "Voice call failed: ${e.message?.take(100) ?: "Unknown error"}"
                }
                _state.value = VoiceCallState.ERROR
            }
        }
    }

    fun endCall() {
        Timber.tag("VoiceCall").i("──── ENDING VOICE CALL ──── duration=${_callDurationSec.value}s transcripts=${_transcript.value.size}")
        stopTimer()
        scope.launch { runCatching { session?.endSession() } }
        session = null
        _state.value = VoiceCallState.IDLE
    }

    fun clearError() { _error.value = null; _state.value = VoiceCallState.IDLE }

    fun clearTranscript() { _transcript.value = emptyList() }

    private fun addTranscript(role: String, text: String) {
        _transcript.value = _transcript.value + VoiceTranscriptMessage(role = role, text = text)
        Timber.tag("VoiceCall").d("transcript [${_transcript.value.size}] $role: \"${text.take(80)}\"")
    }

    private fun correctLastAgentTranscript(corrected: String) {
        val current = _transcript.value.toMutableList()
        val lastAgentIdx = current.indexOfLast { it.role == "leroy" }
        if (lastAgentIdx >= 0 && corrected.isNotBlank()) {
            current[lastAgentIdx] = current[lastAgentIdx].copy(text = corrected)
            _transcript.value = current
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        _callDurationSec.value = 0
        timerJob = scope.launch {
            while (true) {
                kotlinx.coroutines.delay(1000)
                _callDurationSec.value++
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }
}
