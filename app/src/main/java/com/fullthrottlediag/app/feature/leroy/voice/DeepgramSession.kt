package com.fullthrottlediag.app.feature.leroy.voice

import android.Manifest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.annotation.RequiresPermission
import com.fullthrottlediag.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Streaming speech-to-text bridge to Deepgram.
 *
 * Replaces the platform [android.speech.SpeechRecognizer] (which is slow,
 * device-dependent, and limited to short utterances) with a direct WebSocket
 * to `wss://api.deepgram.com/v1/listen`. We stream 16-bit PCM at 16 kHz from
 * [AudioRecord] and surface both interim and final transcripts through the
 * provided callbacks.
 *
 * Token flow: the caller fetches a short-lived access token from the Node
 * backend (`GET /api/voice/deepgram-token`) and passes it to [start]. We
 * never bake the root Deepgram key into the APK.
 */
class DeepgramSession(
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onClosed: () -> Unit = {},
) {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS) // ws — keep open
            .writeTimeout(10, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var streamJob: Job? = null
    @Volatile private var isStopped = false

    /**
     * Opens a WebSocket, starts capturing mic PCM, and forwards it to
     * Deepgram. Safe to call once; use [stop] to tear down.
     *
     * @param accessToken a short-lived token from our backend.
     * @param language BCP-47 language tag (default en-US).
     */
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun start(accessToken: String, language: String = "en-US") {
        if (webSocket != null || isStopped) return

        val url = buildString {
            append("wss://api.deepgram.com/v1/listen")
            append("?model=nova-2")
            append("&language=").append(language)
            append("&punctuate=true")
            append("&interim_results=true")
            append("&smart_format=true")
            append("&encoding=linear16")
            append("&sample_rate=16000")
            append("&channels=1")
            append("&endpointing=300")
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Token $accessToken")
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Timber.tag("Deepgram").d("ws open (${response.code})")
                startAudioCapture(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleTranscript(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                // Deepgram sends JSON text frames for transcripts; binary frames
                // would only appear for pass-through audio, which we don't use.
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (isStopped) return
                Timber.tag("Deepgram").e(t, "ws failure code=${response?.code}")
                onError(t.message ?: "Deepgram connection failed")
                teardownInternal(notifyClosed = true)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Timber.tag("Deepgram").d("ws closing code=$code reason=$reason")
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Timber.tag("Deepgram").d("ws closed code=$code reason=$reason")
                teardownInternal(notifyClosed = true)
            }
        })
    }

    /** Graceful stop — flushes the final transcript and closes the socket. */
    fun stop() {
        if (isStopped) return
        isStopped = true
        // Send Deepgram's "CloseStream" control message so the server flushes
        // the final transcript before closing.
        runCatching {
            webSocket?.send("{\"type\":\"CloseStream\"}")
        }
        teardownInternal(notifyClosed = true)
    }

    private fun handleTranscript(raw: String) {
        if (!BuildConfig.DEBUG && raw.length > 2000) return
        val payload = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return
        val type = payload["type"]?.jsonPrimitive?.contentOrNull
        if (type != null && type != "Results") return

        val alternatives = payload["channel"]?.jsonObject
            ?.get("alternatives")?.jsonArray
            ?: return
        val first = alternatives.firstOrNull()?.jsonObject ?: return
        val transcript = first["transcript"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (transcript.isEmpty()) return

        val isFinal = payload["is_final"]?.jsonPrimitive?.booleanOrNull == true
        val speechFinal = payload["speech_final"]?.jsonPrimitive?.booleanOrNull == true
        if (isFinal || speechFinal) onFinal(transcript) else onPartial(transcript)
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun startAudioCapture(ws: WebSocket) {
        val sampleRate = 16_000
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
        if (minBuf <= 0) {
            onError("Audio capture unsupported on this device")
            return
        }
        val bufSize = minBuf * 2
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                channelConfig,
                encoding,
                bufSize,
            )
        } catch (e: SecurityException) {
            onError("Microphone permission missing")
            return
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            onError("AudioRecord failed to initialize")
            return
        }
        audioRecord = rec
        rec.startRecording()

        streamJob = scope.launch {
            val chunk = ByteArray(bufSize)
            try {
                while (!isStopped && rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val read = rec.read(chunk, 0, chunk.size)
                    if (read > 0) {
                        // send exact slice — trailing padding confuses Deepgram's endpointing
                        val slice = chunk.copyOf(read).toByteString()
                        if (!ws.send(slice)) break
                    } else if (read < 0) {
                        Timber.tag("Deepgram").w("AudioRecord read error=$read")
                        break
                    }
                }
            } catch (e: IOException) {
                Timber.tag("Deepgram").e(e, "audio stream interrupted")
            }
        }
    }

    private fun teardownInternal(notifyClosed: Boolean) {
        streamJob?.cancel()
        streamJob = null
        audioRecord?.runCatching {
            if (recordingState == AudioRecord.RECORDSTATE_RECORDING) stop()
            release()
        }
        audioRecord = null
        webSocket?.close(1000, null)
        webSocket = null
        if (notifyClosed) onClosed()
    }

    fun dispose() {
        isStopped = true
        teardownInternal(notifyClosed = false)
        scope.cancel()
    }
}
