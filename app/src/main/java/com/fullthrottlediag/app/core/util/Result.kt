package com.fullthrottlediag.app.core.util

sealed class FtdResult<out T> {
    data class Success<T>(val data: T) : FtdResult<T>()
    data class Error(val message: String, val code: Int? = null) : FtdResult<Nothing>()
    data object Loading : FtdResult<Nothing>()
}

/** Returns true when the HTTP response code was 401 or 403 (auth / session expired). */
fun FtdResult.Error.isAuthError(): Boolean = code == 401 || code == 403

inline fun <T> FtdResult<T>.onSuccess(block: (T) -> Unit): FtdResult<T> {
    if (this is FtdResult.Success) block(data)
    return this
}

inline fun <T> FtdResult<T>.onError(block: (String) -> Unit): FtdResult<T> {
    if (this is FtdResult.Error) block(message)
    return this
}
