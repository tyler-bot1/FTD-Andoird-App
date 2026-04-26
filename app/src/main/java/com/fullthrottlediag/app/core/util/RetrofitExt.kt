package com.fullthrottlediag.app.core.util

import retrofit2.Response

/**
 * Wraps a Retrofit [Response]-returning lambda in the standard
 * try / isSuccessful / body-null-check / catch boilerplate,
 * returning an [FtdResult].
 *
 * Optional [errorPrefix] is prepended to the HTTP status code on failure
 * (e.g. "Failed to delete session").
 */
suspend fun <T> safeApiCall(
    errorPrefix: String = "Request failed",
    block: suspend () -> Response<T>,
): FtdResult<T> {
    return try {
        val response = block()
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null) {
                FtdResult.Success(body)
            } else {
                FtdResult.Error("Empty response body")
            }
        } else {
            val code = response.code()
            FtdResult.Error("$errorPrefix: $code", code = code)
        }
    } catch (e: Exception) {
        FtdResult.Error(e.message ?: "Network error")
    }
}

/**
 * Like [safeApiCall] but maps a successful body to a different type via [transform].
 * Useful when the Retrofit return type differs from the desired [FtdResult] type
 * (e.g. `Response<GenericOkResponse>` → `FtdResult<Unit>`).
 */
suspend fun <T, R> safeApiCall(
    errorPrefix: String = "Request failed",
    transform: (T) -> R,
    block: suspend () -> Response<T>,
): FtdResult<R> {
    return try {
        val response = block()
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null) {
                FtdResult.Success(transform(body))
            } else {
                FtdResult.Error("Empty response body")
            }
        } else {
            val code = response.code()
            FtdResult.Error("$errorPrefix: $code", code = code)
        }
    } catch (e: Exception) {
        FtdResult.Error(e.message ?: "Network error")
    }
}
