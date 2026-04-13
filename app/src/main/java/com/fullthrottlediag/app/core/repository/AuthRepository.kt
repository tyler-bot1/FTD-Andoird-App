package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.api.GoogleAuthRequest
import com.fullthrottlediag.app.core.api.LoginRequest
import com.fullthrottlediag.app.core.model.User
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import com.fullthrottlediag.app.core.security.TokenStore
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val api: FtdApiService,
    private val tokenStore: TokenStore,
) {
    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    val isLoggedIn get() = tokenStore.hasToken()

    suspend fun login(username: String, password: String): FtdResult<User> {
        Timber.tag("Auth").i("login attempt user=$username")
        return try {
            val response = api.login(LoginRequest(username, password))
            if (response.isSuccessful) {
                val body = response.body()!!
                tokenStore.saveToken(body.token)
                _currentUser.value = body.user
                syncTelemetryUser(body.user)
                Timber.tag("Auth").i("login success user=$username role=${body.user.role}")
                FtdResult.Success(body.user)
            } else {
                val error = parseError(response.errorBody()?.string())
                Timber.tag("Auth").w("login failed user=$username status=${response.code()} error=$error")
                FtdResult.Error(error, response.code())
            }
        } catch (e: Exception) {
            Timber.tag("Auth").e(e, "login network error user=$username")
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun googleLogin(credential: String): FtdResult<User> {
        return try {
            val response = api.googleAuth(GoogleAuthRequest(credential))
            if (response.isSuccessful) {
                val body = response.body()!!
                tokenStore.saveToken(body.token)
                _currentUser.value = body.user
                syncTelemetryUser(body.user)
                FtdResult.Success(body.user)
            } else {
                FtdResult.Error(parseError(response.errorBody()?.string()), response.code())
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun fetchMe(): FtdResult<User> {
        return try {
            val response = api.me()
            if (response.isSuccessful) {
                val user = response.body()!!
                _currentUser.value = user
                syncTelemetryUser(user)
                FtdResult.Success(user)
            } else {
                if (response.code() == 401) {
                    logout()
                }
                FtdResult.Error(parseError(response.errorBody()?.string()), response.code())
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun refresh(): Boolean {
        return try {
            val response = api.refresh()
            if (response.isSuccessful) {
                tokenStore.saveToken(response.body()!!.token)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun logout() {
        Timber.tag("Auth").i("logout user=${_currentUser.value?.username ?: "unknown"}")
        tokenStore.clearToken()
        _currentUser.value = null
        syncTelemetryUser(null)
    }

    private fun syncTelemetryUser(user: User?) {
        if (user == null) {
            FtdTelemetry.currentUser = "anonymous"
            FtdTelemetry.currentShopId = ""
            FtdTelemetry.currentShopName = ""
        } else {
            FtdTelemetry.currentUser = user.username
            FtdTelemetry.currentShopId = user.shopId?.toString().orEmpty()
            FtdTelemetry.currentShopName = user.shopName.orEmpty()
        }
    }

    private fun parseError(body: String?): String {
        if (body.isNullOrBlank()) return "Unknown error"
        return try {
            // Pull "error" field from JSON if present
            val match = Regex("\"error\"\\s*:\\s*\"([^\"]+)\"").find(body)
            match?.groupValues?.get(1) ?: body
        } catch (_: Exception) {
            body
        }
    }
}
