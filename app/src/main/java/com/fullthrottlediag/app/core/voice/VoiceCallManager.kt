package com.fullthrottlediag.app.core.voice

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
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

enum class VoiceCallState { IDLE, CONNECTING, LISTENING, THINKING, SPEAKING, ERROR }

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

    /** Index of the currently spoken word in the last Leroy response. -1 = not speaking. */
    private val _speakingWordIndex = MutableStateFlow(-1)
    val speakingWordIndex: StateFlow<Int> = _speakingWordIndex.asStateFlow()

    /** Words of the current/last spoken Leroy response. */
    private val _speakingWords = MutableStateFlow<List<String>>(emptyList())
    val speakingWords: StateFlow<List<String>> = _speakingWords.asStateFlow()

    private var appContext: Context? = null
    private var session: ConversationSession? = null
    private var timerJob: kotlinx.coroutines.Job? = null
    private var wordHighlightJob: kotlinx.coroutines.Job? = null
    private var callStartMs: Long = 0

    /** Text of the current in-progress Leroy response. Grows with onAgentResponse extensions. */
    private var currentResponseText: String = ""

    /** True once highlighting has started for the current response (prevents multiple starts). */
    private var highlightingActive: Boolean = false

    private var toneGenerator: ToneGenerator? = null

    val isActive: Boolean get() = _state.value != VoiceCallState.IDLE && _state.value != VoiceCallState.ERROR

    fun startCall(context: Context) {
        if (isActive) return
        appContext = context.applicationContext
        _state.value = VoiceCallState.CONNECTING
        _error.value = null
        _callDurationSec.value = 0
        callStartMs = System.currentTimeMillis()
        currentResponseText = ""
        highlightingActive = false

        Timber.tag("VoiceCall").i("──── STARTING VOICE CALL ────")

        // Load the Android system sound pool so playSoundEffect works
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.loadSoundEffects()
        } catch (e: Throwable) {
            Timber.tag("VoiceCall").w("loadSoundEffects failed: ${e.message}")
        }

        // Fallback: ToneGenerator on NOTIFICATION stream
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
        } catch (e: Throwable) {
            Timber.tag("VoiceCall").w("ToneGenerator unavailable: ${e.message}")
        }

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
                        Timber.tag("VoiceCall").i("onConnect id=$conversationId latency=${System.currentTimeMillis() - callStartMs}ms")
                    },

                    onDisconnect = { reason ->
                        val reasonStr = reason.toString()
                        Timber.tag("VoiceCall").e("onDisconnect reason=$reasonStr class=${reason::class.simpleName} duration=${_callDurationSec.value}s")
                        // Extract exception if DisconnectionDetails.Error
                        try {
                            val errorField = reason::class.java.declaredFields.firstOrNull { it.name == "exception" || it.name == "error" || it.name == "cause" }
                            if (errorField != null) {
                                errorField.isAccessible = true
                                val ex = errorField.get(reason) as? Throwable
                                if (ex != null) {
                                    Timber.tag("VoiceCall").e(ex, "onDisconnect ERROR exception: ${ex.message}")
                                    _error.value = "Call dropped: ${ex.message?.take(100) ?: "unknown error"}"
                                }
                            }
                        } catch (e: Throwable) {
                            Timber.tag("VoiceCall").w("could not extract disconnect error: ${e.message}")
                        }
                        stopTimer()
                        stopWordHighlight()
                        _state.value = VoiceCallState.IDLE
                        addTranscript("system", "Call ended: $reasonStr")
                    },

                    onStatusChange = { status ->
                        val s = status.toString().uppercase()
                        Timber.tag("VoiceCall").i("onStatusChange status=$s elapsed=${System.currentTimeMillis() - callStartMs}ms")
                        when (s) {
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
                            else -> Timber.tag("VoiceCall").d("unhandled status: $s")
                        }
                    },

                    onModeChange = { mode ->
                        val m = mode.toString().uppercase()
                        Timber.tag("VoiceCall").d("onModeChange mode=$m")
                        when (m) {
                            "SPEAKING" -> {
                                _state.value = VoiceCallState.SPEAKING
                                // Only start highlighting once per turn, using whatever text we have now
                                if (!highlightingActive && currentResponseText.isNotBlank()) {
                                    startWordHighlight(currentResponseText)
                                }
                            }
                            else -> {
                                // User is talking or idle — end of turn
                                _state.value = VoiceCallState.LISTENING
                                stopWordHighlight()
                                currentResponseText = ""
                                highlightingActive = false
                            }
                        }
                    },

                    onUserTranscript = { transcript ->
                        Timber.tag("VoiceCall").i("onUserTranscript: \"${transcript.take(120)}\"")
                        if (transcript.isNotBlank()) {
                            addTranscript("user", transcript)
                            // Enter THINKING state + play sound — user finished, waiting for Leroy
                            if (_state.value == VoiceCallState.LISTENING) {
                                _state.value = VoiceCallState.THINKING
                                playThinkingSound()
                                Timber.tag("VoiceCall").d("→ THINKING state")
                            }
                        }
                    },

                    onAgentResponse = { response ->
                        handleAgentResponse(response)
                    },

                    onAgentResponseCorrection = { original, corrected ->
                        Timber.tag("VoiceCall").i("onAgentResponseCorrection \"${original.take(40)}\" → \"${corrected.take(40)}\"")
                        correctLastAgentTranscript(corrected)
                    },

                    onInterruption = { eventId ->
                        Timber.tag("VoiceCall").d("onInterruption eventId=$eventId")
                        stopWordHighlight()
                        currentResponseText = ""
                        highlightingActive = false
                    },

                    onMessage = { source, messageJson ->
                        Timber.tag("VoiceCall").d("onMessage source=$source json=${messageJson.take(200)}")
                    },

                    onVadScore = { score ->
                        if (score > 0.5f) {
                            Timber.tag("VoiceCall").v("VAD score=$score")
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

    /**
     * Handle onAgentResponse callback. ElevenLabs may fire this multiple times during
     * a single turn with incrementally longer responses (chunk 1, chunk 1+2, chunk 1+2+3, ...).
     *
     * Behavior:
     * - First response in turn: add transcript bubble + start highlighting.
     * - Extension (new starts with current): update transcript bubble in place + extend words.
     * - Completely new response: treat as new turn.
     */
    private fun handleAgentResponse(response: String) {
        if (response.isBlank()) return

        val previous = currentResponseText
        Timber.tag("VoiceCall").i("onAgentResponse len=${response.length} prev=${previous.length}: \"${response.take(120)}\"")

        when {
            // First response of the turn
            previous.isBlank() -> {
                currentResponseText = response
                addTranscript("leroy", response)
                // If already speaking, start highlighting now
                if (_state.value == VoiceCallState.SPEAKING) {
                    startWordHighlight(response)
                }
            }

            // Extension of previous response (prefix match) — update in place
            response.startsWith(previous) -> {
                currentResponseText = response
                updateLastAgentTranscript(response)
                // Extend word list WITHOUT resetting the highlight index
                val newWords = tokenize(response)
                _speakingWords.value = newWords
                Timber.tag("VoiceCall").d("extended response to ${newWords.size} words, highlight idx=${_speakingWordIndex.value}")
            }

            // Completely different response — treat as new (rare)
            else -> {
                Timber.tag("VoiceCall").w("non-prefix response change — treating as new")
                currentResponseText = response
                addTranscript("leroy", response)
                stopWordHighlight()
                if (_state.value == VoiceCallState.SPEAKING) {
                    startWordHighlight(response)
                }
            }
        }
    }

    fun endCall() {
        Timber.tag("VoiceCall").i("──── ENDING VOICE CALL ──── duration=${_callDurationSec.value}s")
        stopTimer()
        stopWordHighlight()
        toneGenerator?.release()
        toneGenerator = null
        scope.launch { runCatching { session?.endSession() } }
        session = null
        _state.value = VoiceCallState.IDLE
    }

    /** Split response into visual words (preserves punctuation with adjacent word). */
    private fun tokenize(text: String): List<String> =
        text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

    /**
     * Start word-by-word highlight animation using the given text.
     * Uses the text param directly — avoids stale state race.
     */
    private fun startWordHighlight(text: String) {
        stopWordHighlight()
        if (text.isBlank()) return

        val words = tokenize(text)
        if (words.isEmpty()) return

        _speakingWords.value = words
        _speakingWordIndex.value = 0
        highlightingActive = true

        Timber.tag("VoiceCall").d("startWordHighlight ${words.size} words")

        // ~160 wpm spoken = ~375ms/word, tweak per word length for natural feel
        wordHighlightJob = scope.launch {
            var i = 0
            while (isCoroutineActive()) {
                // Re-read latest words each iteration (in case list was extended)
                val currentWords = _speakingWords.value
                if (i >= currentWords.size) {
                    // All done; wait briefly in case extension arrives
                    _speakingWordIndex.value = currentWords.size
                    kotlinx.coroutines.delay(200)
                    if (i >= _speakingWords.value.size) break
                    continue
                }
                _speakingWordIndex.value = i
                val word = currentWords[i]
                val delayMs = (280L + word.length * 22L).coerceIn(220L, 520L)
                kotlinx.coroutines.delay(delayMs)
                i++
            }
            Timber.tag("VoiceCall").d("highlight complete at idx=$i total=${_speakingWords.value.size}")
        }
    }

    private suspend fun isCoroutineActive(): Boolean {
        return try {
            kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive ?: true
        } catch (e: Throwable) {
            true
        }
    }

    private fun stopWordHighlight() {
        wordHighlightJob?.cancel()
        wordHighlightJob = null
        _speakingWordIndex.value = -1
        highlightingActive = false
    }

    /**
     * Play a distinctive "Leroy is thinking" chime.
     * Uses multiple sound strategies to ensure it's audible during an active voice call:
     *   1. AudioManager.playSoundEffect — routed through STREAM_SYSTEM, always audible
     *   2. ToneGenerator on STREAM_NOTIFICATION — backup
     */
    private fun playThinkingSound() {
        Timber.tag("VoiceCall").d("playThinkingSound()")

        // Strategy 1: AudioManager system sound effect (very reliable)
        try {
            val ctx = appContext ?: return
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            // Try FX_KEYPRESS_STANDARD first, fallback to FX_KEY_CLICK
            scope.launch(Dispatchers.IO) {
                am.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 1.0f)
                kotlinx.coroutines.delay(220)
                am.playSoundEffect(AudioManager.FX_KEYPRESS_RETURN, 1.0f)
            }
            Timber.tag("VoiceCall").d("playSoundEffect dispatched")
        } catch (e: Throwable) {
            Timber.tag("VoiceCall").w("playSoundEffect failed: ${e.message}")
        }

        // Strategy 2: ToneGenerator as backup (different audio path)
        try {
            val tg = toneGenerator ?: return
            scope.launch(Dispatchers.IO) {
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
                kotlinx.coroutines.delay(250)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
            }
        } catch (e: Throwable) {
            Timber.tag("VoiceCall").w("ToneGenerator play failed: ${e.message}")
        }
    }

    fun clearError() {
        _error.value = null
        _state.value = VoiceCallState.IDLE
    }

    fun clearTranscript() { _transcript.value = emptyList() }

    private fun addTranscript(role: String, text: String) {
        _transcript.value = _transcript.value + VoiceTranscriptMessage(role = role, text = text)
        Timber.tag("VoiceCall").d("transcript+ [${_transcript.value.size}] $role: \"${text.take(80)}\"")
    }

    /** Update the most recent "leroy" transcript entry (for prefix extensions). */
    private fun updateLastAgentTranscript(newText: String) {
        val current = _transcript.value.toMutableList()
        val lastIdx = current.indexOfLast { it.role == "leroy" }
        if (lastIdx >= 0 && newText.isNotBlank()) {
            current[lastIdx] = current[lastIdx].copy(text = newText)
            _transcript.value = current
        }
    }

    private fun correctLastAgentTranscript(corrected: String) {
        updateLastAgentTranscript(corrected)
        currentResponseText = corrected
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
