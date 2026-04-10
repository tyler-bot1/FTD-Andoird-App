package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.api.GoogleAuthRequest
import com.fullthrottlediag.app.core.api.LoginRequest
import com.fullthrottlediag.app.core.model.User
import com.fullthrottlediag.app.core.security.TokenStore
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val api: FtdApiService,
    private val tokenStore: TokenStore,
) {
    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _loggedIn = MutableStateFlow(tokenStore.hasToken())
    /** Reflects token presence; stays in sync when [logout] is called from anywhere (e.g. device revoke). */
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    val isLoggedIn get() = tokenStore.hasToken()

    suspend fun login(username: String, password: String): FtdResult<User> {
        return try {
            val response = api.login(LoginRequest(username, password))
            if (response.isSuccessful) {
                val body = response.body()!!
                tokenStore.saveToken(body.token)
                _loggedIn.value = true
                _currentUser.value = body.user
                FtdResult.Success(body.user)
            } else {
                FtdResult.Error(parseError(response.errorBody()?.string()), response.code())
            }
        } catch (e: Exception) {
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun googleLogin(credential: String): FtdResult<User> {
        return try {
            val response = api.googleAuth(GoogleAuthRequest(credential))
            if (response.isSuccessful) {
                val body = response.body()!!
                tokenStore.saveToken(body.token)
                _loggedIn.value = true
                _currentUser.value = body.user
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
                _loggedIn.value = true
                _currentUser.value = user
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
                _loggedIn.value = true
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun logout() {
        tokenStore.clearToken()
        _loggedIn.value = false
        _currentUser.value = null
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
