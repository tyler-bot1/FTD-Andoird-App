package com.fullthrottlediag.app.core.debug

import android.os.Build
import com.fullthrottlediag.app.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Session debug: POST NDJSON-shaped payloads to the host ingest (emulator: 10.0.2.2 → dev machine).
 * Physical device: `adb reverse tcp:7524 tcp:7524` so 10.0.2.2 still reaches host when using emulator;
 * on real device use reverse to map host port 7524.
 */
object DebugNdjson {
    private val client = OkHttpClient()
    private val executor = Executors.newSingleThreadExecutor()
    private const val INGEST_PATH = "/ingest/9fd72888-6bfb-48a4-9618-ccf6f2910c08"

    /** Emulator: 10.0.2.2 → host loopback. Physical device: 127.0.0.1 with `adb reverse tcp:7524 tcp:7524`. */
    private fun ingestBaseUrl(): String {
        val emulator = Build.FINGERPRINT.startsWith("generic")
            || Build.FINGERPRINT.startsWith("unknown")
            || Build.MODEL.contains("google_sdk")
            || Build.MODEL.contains("Emulator")
            || Build.MODEL.contains("Android SDK built for x86")
            || (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"))
        val host = if (emulator) "10.0.2.2" else "127.0.0.1"
        return "http://$host:7524$INGEST_PATH"
    }

    fun log(
        location: String,
        message: String,
        hypothesisId: String,
        data: Map<String, Any?> = emptyMap(),
    ) {
        if (!BuildConfig.DEBUG) return
        executor.execute {
            try {
                val dataJson = JSONObject()
                data.forEach { (k, v) ->
                    when (v) {
                        null -> dataJson.put(k, JSONObject.NULL)
                        is Boolean -> dataJson.put(k, v)
                        is Int -> dataJson.put(k, v)
                        is Long -> dataJson.put(k, v)
                        else -> dataJson.put(k, v.toString())
                    }
                }
                val json = JSONObject().apply {
                    put("sessionId", "032194")
                    put("location", location)
                    put("message", message)
                    put("hypothesisId", hypothesisId)
                    put("timestamp", System.currentTimeMillis())
                    put("runId", "android-smoke")
                    put("data", dataJson)
                }
                val body = json.toString().toRequestBody("application/json".toMediaType())
                val req = Request.Builder()
                    .url(ingestBaseUrl())
                    .header("X-Debug-Session-Id", "032194")
                    .post(body)
                    .build()
                client.newCall(req).execute().close()
            } catch (_: Exception) {
                // ingest optional; never crash app
            }
        }
    }
}
