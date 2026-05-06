package com.fullthrottlediag.app.feature.leroy.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.security.TokenStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Lightweight ElevenLabs playback helper.
 *
 * The Android client never talks to ElevenLabs directly — it POSTs the reply
 * text to our `/api/voice/tts` proxy, which streams audio/mpeg back signed
 * with the server-side API key. We cache the downloaded bytes to a temp
 * cache file and hand it to [MediaPlayer] for playback. A brand-new
 * [MediaPlayer] is created per utterance; ElevenLabs turns are short enough
 * that pooling isn't worth the lifecycle headaches.
 *
 * Call [shutdown] when the owning screen leaves the composition to release
 * any in-flight playback.
 */
class TtsPlayer(
    private val context: Context,
    private val tokenStore: TokenStore,
) {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var mediaPlayer: MediaPlayer? = null
    @Volatile private var currentFile: File? = null

    /**
     * Fetch audio for [text] from the backend and start playback.
     *
     * This is a suspending function so the caller can coroutine-scope the
     * network + playback together. Any prior utterance is stopped first so
     * overlapping Leroy messages don't stack on top of each other.
     */
    suspend fun speak(text: String, voiceId: String? = null): Boolean {
        if (text.isBlank()) return false
        stop()

        val url = BuildConfig.API_BASE_URL.trimEnd('/') + "/voice/tts"
        val body = buildJsonObject {
            put("text", text.take(2800))
            if (!voiceId.isNullOrBlank()) put("voiceId", voiceId)
        }.toString().toRequestBody("application/json".toMediaType())

        val reqBuilder = Request.Builder()
            .url(url)
            .post(body)
            .header("Accept", "audio/mpeg")
        tokenStore.getToken()?.let { token ->
            reqBuilder.header("Authorization", "Bearer $token")
        }
        val req = reqBuilder.build()

        val file = File.createTempFile("leroy_tts_", ".mp3", context.cacheDir)
        currentFile = file

        val ok = try {
            client.newCall(req).execute().use { response: Response ->
                if (!response.isSuccessful) {
                    Timber.tag("TtsPlayer").w("tts fetch failed ${response.code}")
                    return@use false
                }
                val source = response.body ?: return@use false
                FileOutputStream(file).use { out ->
                    source.byteStream().use { it.copyTo(out) }
                }
                true
            }
        } catch (e: IOException) {
            Timber.tag("TtsPlayer").e(e, "tts fetch exploded")
            false
        }

        if (!ok || !file.exists() || file.length() == 0L) {
            runCatching { file.delete() }
            return false
        }

        return try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener { runCatching { it.release() }; cleanupFile() }
                setOnErrorListener { player, what, extra ->
                    Timber.tag("TtsPlayer").w("MediaPlayer error what=$what extra=$extra")
                    runCatching { player.release() }
                    cleanupFile()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            true
        } catch (e: Exception) {
            Timber.tag("TtsPlayer").e(e, "MediaPlayer setup failed")
            cleanupFile()
            false
        }
    }

    /** Immediately halt any in-flight playback. */
    fun stop() {
        mediaPlayer?.runCatching {
            if (isPlaying) stop()
            release()
        }
        mediaPlayer = null
        cleanupFile()
    }

    fun shutdown() = stop()

    private fun cleanupFile() {
        currentFile?.runCatching { delete() }
        currentFile = null
    }
}
