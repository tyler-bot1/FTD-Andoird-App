package com.fullthrottlediag.app.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Shared helper for consuming a plain `data:`-prefixed SSE stream over OkHttp.
 *
 * Both [com.fullthrottlediag.app.core.repository.DiagnosticRepository.streamAnalysis] and
 * [com.fullthrottlediag.app.core.repository.LeroyStreamRepository.startLeroy] follow the
 * same flow: execute a request on the SSE-tuned [OkHttpClient], iterate the response body
 * line-by-line, skip keep-alive/empty lines, strip the `data:` prefix, and forward each
 * payload to a consumer. Centralizing this means both repositories share one transport
 * implementation and behave identically on edge cases (network timeouts, early close).
 *
 * This helper deliberately does NOT parse JSON payloads — analyze and Leroy have different
 * payload shapes (`{"token": ..., "usage": ...}` vs. raw LeroyEvent JSON) so parsing
 * belongs in the caller.
 */
internal object OkHttpSse {
    /**
     * @param onStatus invoked with the HTTP status code after the connection is established,
     *   before the body is read. Use this to record the status for telemetry.
     * @param onEvent invoked for each data line (without the `data:` prefix). Return `false`
     *   to stop reading (e.g. on the `[DONE]` sentinel). Return `true` to continue.
     */
    suspend fun readEventStream(
        client: OkHttpClient,
        request: Request,
        onStatus: (status: Int) -> Unit = {},
        onEvent: suspend (data: String) -> Boolean,
    ) {
        withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                onStatus(response.code)
                if (!response.isSuccessful) {
                    throw IOException("SSE request failed: HTTP ${response.code}")
                }
                val source = response.body?.source()
                    ?: throw IOException("Empty response body")
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty()) continue
                    val shouldContinue = onEvent(data)
                    if (!shouldContinue) break
                }
            }
        }
    }
}
