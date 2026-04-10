package com.fullthrottlediag.app.core.telemetry

import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber

/**
 * OkHttp interceptor that logs every API call with method, path, HTTP status,
 * and round-trip duration.  Query params are intentionally omitted to avoid
 * leaking tokens or PII into logs.
 *
 * Log levels:
 *   5xx / network error → ERROR
 *   4xx                 → WARN
 *   2xx / 3xx           → INFO
 */
class ApiInstrumentInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request  = chain.request()
        val method   = request.method
        val path     = request.url.encodedPath
        val start    = System.currentTimeMillis()

        return try {
            val response   = chain.proceed(request)
            val durationMs = System.currentTimeMillis() - start
            val status     = response.code
            val msg        = "API $method $path → $status (${durationMs}ms)"

            when {
                status >= 500 -> Timber.tag("API").e(msg)
                status >= 400 -> Timber.tag("API").w(msg)
                else          -> Timber.tag("API").i(msg)
            }

            response
        } catch (e: Exception) {
            val durationMs = System.currentTimeMillis() - start
            Timber.tag("API").e(e, "API $method $path → NETWORK_ERROR (${durationMs}ms)")
            throw e
        }
    }
}
