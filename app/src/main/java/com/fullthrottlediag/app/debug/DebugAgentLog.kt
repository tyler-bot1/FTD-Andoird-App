package com.fullthrottlediag.app.debug

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Session debug ingest (emulator: host loopback is [10.0.2.2]). Falls back to [Log] if POST fails.
 */
// #region agent log
object DebugAgentLog {
    private const val TAG = "FTD_DEBUG"
    private const val SESSION = "4a97bf"
    private const val INGEST =
        "http://10.0.2.2:7524/ingest/9fd72888-6bfb-48a4-9618-ccf6f2910c08"
    private val http = OkHttpClient()

    fun emit(hypothesisId: String, location: String, message: String, data: Map<String, Any?> = emptyMap()) {
        val dataObj = JSONObject()
        data.forEach { (k, v) ->
            when (v) {
                null -> dataObj.put(k, JSONObject.NULL)
                is Int -> dataObj.put(k, v)
                is Long -> dataObj.put(k, v)
                is Double -> dataObj.put(k, v)
                is Float -> dataObj.put(k, v.toDouble())
                is Boolean -> dataObj.put(k, v)
                else -> dataObj.put(k, v.toString())
            }
        }
        val payload = JSONObject().apply {
            put("sessionId", SESSION)
            put("timestamp", System.currentTimeMillis())
            put("hypothesisId", hypothesisId)
            put("location", location)
            put("message", message)
            put("data", dataObj)
        }
        val line = payload.toString()
        Log.i(TAG, line)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val req = Request.Builder()
                    .url(INGEST)
                    .addHeader("X-Debug-Session-Id", SESSION)
                    .post(line.toRequestBody("application/json".toMediaType()))
                    .build()
                http.newCall(req).execute().close()
            } catch (e: Exception) {
                Log.w(TAG, "ingest_fail ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }
}
// #endregion
