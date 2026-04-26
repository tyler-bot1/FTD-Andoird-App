package com.fullthrottlediag.app.core.net

import okhttp3.Interceptor
import okhttp3.Response
import timber.log.Timber
import java.io.IOException

/**
 * Retries GET requests once on 5xx responses or transient network errors.
 * POST/PUT/PATCH/DELETE are never retried — they may not be idempotent.
 */
class RetryInterceptor : Interceptor {

    private val retryableStatusCodes = setOf(500, 502, 503, 504)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        if (request.method != "GET") {
            return chain.proceed(request)
        }

        return try {
            val response = chain.proceed(request)
            if (response.code in retryableStatusCodes) {
                Timber.tag("Retry").w("${response.code} on GET ${request.url.encodedPath} — retrying once")
                response.close()
                chain.proceed(request)
            } else {
                response
            }
        } catch (e: IOException) {
            Timber.tag("Retry").w(e, "IOException on GET ${request.url.encodedPath} — retrying once")
            chain.proceed(request)
        }
    }
}
