package com.fullthrottlediag.app.core.repository

import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.api.GoogleAuthRequest
import com.fullthrottlediag.app.core.api.LoginRequest
import com.fullthrottlediag.app.core.model.User
import com.fullthrottlediag.app.core.telemetry.CrashReporter
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import com.fullthrottlediag.app.core.security.TokenStore
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val api: FtdApiService,
    private val tokenStore: TokenStore,
    private val crashReporter: CrashReporter,
) {
    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _isLoggedIn = MutableStateFlow(tokenStore.hasToken())
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    /** Synchronous check used during app startup before flows are observed. */
    val hasStoredToken get() = tokenStore.hasToken()

    suspend fun login(username: String, password: String): FtdResult<User> {
        Timber.tag("Auth").i("login attempt user=$username")
        return try {
            val response = api.login(LoginRequest(username, password))
            if (response.isSuccessful) {
                val body = response.body()!!
                tokenStore.saveToken(body.token)
                _currentUser.value = body.user
                _isLoggedIn.value = true
                syncTelemetryUser(body.user)
                Timber.tag("Auth").i("login success user=$username role=${body.user.role}")
                // Drain any crash reports captured before this login.
                crashReporter.drainAsync()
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
        Timber.tag("Auth").i("google login attempt")
        return try {
            val response = api.googleAuth(GoogleAuthRequest(credential))
            if (response.isSuccessful) {
                val body = response.body()!!
                tokenStore.saveToken(body.token)
                _currentUser.value = body.user
                _isLoggedIn.value = true
                syncTelemetryUser(body.user)
                Timber.tag("Auth").i("google login success user=${body.user.username} role=${body.user.role}")
                crashReporter.drainAsync()
                FtdResult.Success(body.user)
            } else {
                Timber.tag("Auth").w("google login failed status=${response.code()}")
                FtdResult.Error(parseError(response.errorBody()?.string()), response.code())
            }
        } catch (e: Exception) {
            Timber.tag("Auth").e(e, "google login network error")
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
                Timber.tag("Auth").i("fetchMe success user=${user.username}")
                // Drain any queued crash reports — fetchMe runs at startup
                // when the user is already authenticated from a previous run.
                crashReporter.drainAsync()
                FtdResult.Success(user)
            } else {
                val code = response.code()
                val errBody = response.errorBody()?.string()
                val reason = parseError(errBody)
                Timber.tag("Auth").w("fetchMe failed status=$code reason=$reason")
                if (code == 401 || code == 403) {
                    // Token expired, invalidated, or account suspended.
                    // OkHttp Authenticator has already tried refresh + called logout().
                    // Calling logout() here is a safety net for cases where the Authenticator
                    // was bypassed (e.g. the path is an auth path or refresher gave up early).
                    Timber.tag("Auth").w("token no longer valid (code=$code reason=$reason) — ensuring logout")
                    logout()
                }
                FtdResult.Error(reason, code = code)
            }
        } catch (e: Exception) {
            Timber.tag("Auth").e(e, "fetchMe network error")
            // Network unreachable — fall back to JWT claims so role-based nav
            // and feature flags still work correctly while offline.
            if (_currentUser.value == null) {
                parseJwtUser()?.let {
                    _currentUser.value = it
                    syncTelemetryUser(it)
                    Timber.tag("Auth").i("fetchMe offline fallback — using JWT claims for user=${it.username} role=${it.role}")
                }
            }
            FtdResult.Error(e.message ?: "Network error")
        }
    }

    /**
     * Decode the stored JWT payload (no signature verification needed — we only
     * use it as a UI fallback when the network is unavailable). Returns null if
     * the token is missing or unparseable.
     */
    private fun parseJwtUser(): User? {
        return try {
            val token = tokenStore.getToken() ?: return null
            val parts = token.split(".")
            if (parts.size < 2) return null
            val payloadBytes = android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING,
            )
            val json = org.json.JSONObject(String(payloadBytes))
            User(
                id       = json.getInt("id"),
                shopId   = if (json.isNull("shopId")) null else json.getInt("shopId"),
                username = json.getString("username"),
                displayName = json.optString("displayName").takeIf { it.isNotBlank() },
                role     = json.getString("role"),
                // shopFeatures not in JWT; let the User model / MainActivity override handle it
            )
        } catch (e: Exception) {
            Timber.tag("Auth").w(e, "JWT payload parse failed — currentUser stays null")
            null
        }
    }

    suspend fun refresh(): Boolean {
        return try {
            val response = api.refresh()
            if (response.isSuccessful) {
                tokenStore.saveToken(response.body()!!.token)
                Timber.tag("Auth").i("token refreshed")
                true
            } else {
                Timber.tag("Auth").w("token refresh failed status=${response.code()}")
                false
            }
        } catch (e: Exception) {
            Timber.tag("Auth").e(e, "token refresh network error")
            false
        }
    }

    /** Debug-only: bypasses real auth and sets a mock logged-in state. No-op in release. */
    fun mockLogin() {
        if (!BuildConfig.DEBUG) return
        tokenStore.saveToken("DEBUG_MOCK_TOKEN")
        _currentUser.value = User(
            id = 0, shopId = null, shopName = "Debug Shop",
            username = "debug_user", displayName = "Debug User", role = "shop_admin",
        )
        _isLoggedIn.value = true
        Timber.tag("Auth").i("MOCK LOGIN — debug mode, auth bypassed")
    }

    fun logout() {
        Timber.tag("Auth").i("logout user=${_currentUser.value?.username ?: "unknown"}")
        tokenStore.clearToken()
        _currentUser.value = null
        _isLoggedIn.value = false
        syncTelemetryUser(null)
    }

    private fun syncTelemetryUser(user: User?) {
        if (user == null) {
            FtdTelemetry.currentUser = "anonymous"
            FtdTelemetry.currentUserId = null
            FtdTelemetry.currentShopId = ""
            FtdTelemetry.currentShopName = ""
        } else {
            FtdTelemetry.currentUser = user.username
            FtdTelemetry.currentUserId = user.id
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
