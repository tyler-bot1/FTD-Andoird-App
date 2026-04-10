package com.fullthrottlediag.app.core.util

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Session debug: POST NDJSON to host ingest (requires `adb reverse tcp:7524 tcp:7524` when using USB device).
 */
object AgentDebugLog {
    private const val TAG = "FTD_AGENT"
    private const val ENDPOINT =
        "http://127.0.0.1:7524/ingest/9fd72888-6bfb-48a4-9618-ccf6f2910c08"
    private const val SESSION_ID = "a885b0"

    fun log(
        hypothesisId: String,
        location: String,
        message: String,
        data: Map<String, Any?> = emptyMap(),
        runId: String = "pre-fix",
    ) {
        // #region agent log
        val payload = JSONObject().apply {
            put("sessionId", SESSION_ID)
            put("runId", runId)
            put("hypothesisId", hypothesisId)
            put("location", location)
            put("message", message)
            put("timestamp", System.currentTimeMillis())
            put("data", JSONObject().apply { data.forEach { (k, v) -> putSafe(k, v) } })
        }
        val line = payload.toString()
        Log.d(TAG, line)
        Thread {
            try {
                val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("X-Debug-Session-Id", SESSION_ID)
                    doOutput = true
                    connectTimeout = 3000
                    readTimeout = 3000
                }
                conn.outputStream.use { it.write(line.toByteArray(Charsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            } catch (e: Exception) {
                Log.d(TAG, "ingest_fail: ${e.javaClass.simpleName}")
            }
        }.start()
        // #endregion
    }

    private fun JSONObject.putSafe(k: String, v: Any?) {
        when (v) {
            null -> put(k, JSONObject.NULL)
            is Boolean -> put(k, v)
            is Int -> put(k, v)
            is Long -> put(k, v)
            is Double -> put(k, v)
            is Float -> put(k, v.toDouble())
            is String -> put(k, v)
            else -> put(k, v.toString())
        }
    }
}
