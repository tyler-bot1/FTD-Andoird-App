package com.fullthrottlediag.app.core.util

sealed class FtdResult<out T> {
    data class Success<T>(val data: T) : FtdResult<T>()
    data class Error(val message: String, val code: Int? = null) : FtdResult<Nothing>()
    data object Loading : FtdResult<Nothing>()
}

inline fun <T> FtdResult<T>.onSuccess(block: (T) -> Unit): FtdResult<T> {
    if (this is FtdResult.Success) block(data)
    return this
}

inline fun <T> FtdResult<T>.onError(block: (String) -> Unit): FtdResult<T> {
    if (this is FtdResult.Error) block(message)
    return this
}
