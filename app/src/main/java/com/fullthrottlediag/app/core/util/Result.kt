package com.fullthrottlediag.app.core.util

import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Canonical result type for all network/repository work.
 *
 * Keep ONE result class app-wide — prior versions of the codebase shipped two
 * (`core.util.FtdResult` and a since-removed `core.result.FtdResult`). If you
 * find yourself writing a new one, don't — extend this.
 *
 * Design rules:
 *  - Repositories NEVER throw. They catch everything and return [Error] with a
 *    classified code via [safeCall]. Crashes from unhandled network errors are
 *    a regression.
 *  - `code` carries the HTTP status for easy [Error.isAuthError] branching.
 *    Transient failures (network, 5xx) set [Error.recoverable] = true so UIs
 *    can offer retry without the caller having to inspect `code` manually.
 *  - [Loading] is retained so existing StateFlow-based ViewModels keep working.
 *
 * Control-flow helpers ([onSuccess], [onFailure], [onError], [map], [fold],
 * [getOrNull], [getOrDefault]) are MEMBERS (not extensions) so call sites
 * don't need individual imports — kotlin.Result-style ergonomics.
 */
sealed class FtdResult<out T> {
    data class Success<T>(val data: T) : FtdResult<T>()

    /**
     * [code] is the HTTP status (or null for non-HTTP failures like IO).
     * [kind] classifies the failure so callers can decide to retry without
     * sniffing [message] strings.
     */
    data class Error(
        val message: String,
        val code: Int? = null,
        val kind: Kind = Kind.UNKNOWN,
    ) : FtdResult<Nothing>() {
        enum class Kind {
            /** 401 / 403 — re-login required. */
            AUTH,
            /** 400 / 404 / 409 / 422 — caller sent bad input. Retry won't help. */
            CLIENT,
            /** 5xx — backend failure. Retry with backoff is safe. */
            SERVER,
            /** DNS / timeout / offline / connection reset. Retry on reconnect. */
            NETWORK,
            /** Successful HTTP status but empty body or JSON decode failed. */
            EMPTY_BODY,
            /** Catch-all for bugs. */
            UNKNOWN,
        }

        /** True when the error is 401 or 403. Prefer `kind == AUTH` for new code. */
        fun isAuthError(): Boolean = kind == Kind.AUTH || code == 401 || code == 403

        /**
         * Whether it's safe to retry the exact same request. True for network
         * blips, 5xx server failures, and auth errors (after re-login). False
         * for client errors (bad data) and unknown failures.
         */
        val recoverable: Boolean
            get() = when (kind) {
                Kind.NETWORK, Kind.SERVER, Kind.AUTH -> true
                Kind.CLIENT, Kind.EMPTY_BODY, Kind.UNKNOWN -> false
            }
    }

    data object Loading : FtdResult<Nothing>()

    val isSuccess: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Error

    inline fun onSuccess(block: (T) -> Unit): FtdResult<T> {
        if (this is Success) block(data)
        return this
    }

    /**
     * Back-compat for legacy call sites that only need the error message.
     * New code should prefer [onFailure] which hands back the full [Error].
     */
    inline fun onError(block: (String) -> Unit): FtdResult<T> {
        if (this is Error) block(message)
        return this
    }

    /**
     * kotlin.Result-compatible — receives the full classified [Error] so
     * call sites can branch on `kind` / `recoverable` / `code`.
     */
    inline fun onFailure(block: (Error) -> Unit): FtdResult<T> {
        if (this is Error) block(this)
        return this
    }

    fun getOrNull(): T? = (this as? Success)?.data
    fun errorOrNull(): Error? = this as? Error

    /** kotlin.Result-compatible alias. Prefer [errorOrNull] for new code. */
    fun exceptionOrNull(): Error? = errorOrNull()

    fun getOrDefault(default: @UnsafeVariance T): T = when (this) {
        is Success -> data
        else -> default
    }

    inline fun <R> map(transform: (T) -> R): FtdResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Error -> this
        is Loading -> this
    }

    inline fun <R> fold(
        onSuccess: (T) -> R,
        onError: (Error) -> R,
        onLoading: () -> R = { error("Unhandled Loading state in fold()") },
    ): R = when (this) {
        is Success -> onSuccess(data)
        is Error -> onError(this)
        is Loading -> onLoading()
    }
}

/**
 * Wrap a Retrofit suspend call and classify the response / exceptions into
 * [FtdResult]. Never throws. Any unexpected exception becomes
 * `Error(kind = UNKNOWN)`.
 *
 * Usage:
 *   suspend fun getCustomers(): FtdResult<List<Customer>> =
 *       safeCall("getCustomers") { api.getCustomers() }
 *
 * [emptyBodyFallback] lets endpoints that return 204 / intentionally-empty
 * bodies short-circuit to a success with a caller-supplied value.
 */
suspend inline fun <T> safeCall(
    label: String,
    emptyBodyFallback: T? = null,
    crossinline block: suspend () -> Response<T>,
): FtdResult<T> {
    return try {
        val response = block()
        if (response.isSuccessful) {
            val body = response.body()
            when {
                body != null -> FtdResult.Success(body)
                response.code() == 204 && emptyBodyFallback != null ->
                    FtdResult.Success(emptyBodyFallback)
                emptyBodyFallback != null -> FtdResult.Success(emptyBodyFallback)
                else -> FtdResult.Error(
                    message = "$label: empty response body",
                    code = response.code(),
                    kind = FtdResult.Error.Kind.EMPTY_BODY,
                )
            }
        } else {
            val code = response.code()
            val serverMsg = runCatching { response.errorBody()?.string() }.getOrNull()?.take(500)
            val msg = "$label failed ($code)${if (serverMsg.isNullOrBlank()) "" else " — $serverMsg"}"
            val kind = when (code) {
                401, 403 -> FtdResult.Error.Kind.AUTH
                in 400..499 -> FtdResult.Error.Kind.CLIENT
                in 500..599 -> FtdResult.Error.Kind.SERVER
                else -> FtdResult.Error.Kind.UNKNOWN
            }
            FtdResult.Error(message = msg, code = code, kind = kind)
        }
    } catch (e: UnknownHostException) {
        FtdResult.Error(
            message = "$label: offline (${e.message ?: "no network"})",
            kind = FtdResult.Error.Kind.NETWORK,
        )
    } catch (e: SocketTimeoutException) {
        FtdResult.Error(message = "$label: timeout", kind = FtdResult.Error.Kind.NETWORK)
    } catch (e: IOException) {
        FtdResult.Error(
            message = "$label: ${e.message ?: "network error"}",
            kind = FtdResult.Error.Kind.NETWORK,
        )
    } catch (e: Throwable) {
        FtdResult.Error(
            message = "$label: ${e.message ?: e::class.simpleName ?: "unknown"}",
            kind = FtdResult.Error.Kind.UNKNOWN,
        )
    }
}
