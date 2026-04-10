package com.fullthrottlediag.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.User
import com.fullthrottlediag.app.core.repository.AuthRepository
import com.fullthrottlediag.app.core.sync.ClientSyncCoordinator
import com.fullthrottlediag.app.core.util.AgentDebugLog
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepo: AuthRepository,
    private val clientSync: ClientSyncCoordinator,
) : ViewModel() {

    private val _authChecked = MutableStateFlow(false)
    val authChecked: StateFlow<Boolean> = _authChecked.asStateFlow()

    val isLoggedIn: StateFlow<Boolean> = authRepo.loggedIn

    val currentUser: StateFlow<User?> = authRepo.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        checkSession()
    }

    private fun checkSession() {
        viewModelScope.launch {
            // #region agent log
            AgentDebugLog.log(
                hypothesisId = "H2",
                location = "AuthViewModel.kt:checkSession",
                message = "check_session_start",
                data = mapOf("hadLocalSession" to authRepo.isLoggedIn),
            )
            // #endregion
            if (authRepo.isLoggedIn) {
                when (val me = authRepo.fetchMe()) {
                    is FtdResult.Success -> {
                        // #region agent log
                        AgentDebugLog.log(
                            hypothesisId = "H5",
                            location = "AuthViewModel.kt:checkSession",
                            message = "fetchMe_result",
                            data = mapOf("result" to "success"),
                        )
                        // #endregion
                        clientSync.onAuthenticated()
                    }
                    else -> {
                        // #region agent log
                        AgentDebugLog.log(
                            hypothesisId = "H5",
                            location = "AuthViewModel.kt:checkSession",
                            message = "fetchMe_result",
                            data = mapOf(
                                "result" to (me::class.simpleName ?: "other"),
                            ),
                        )
                        // #endregion
                    }
                }
            }
            _authChecked.value = true
            // #region agent log
            AgentDebugLog.log(
                hypothesisId = "H2",
                location = "AuthViewModel.kt:checkSession",
                message = "auth_checked_set_true",
                data = mapOf("isLoggedInAfter" to authRepo.isLoggedIn),
            )
            // #endregion
        }
    }

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            _uiState.value = AuthUiState.Error("Username and password are required")
            return
        }
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            when (val result = authRepo.login(username.trim(), password)) {
                is FtdResult.Success -> {
                    clientSync.onAuthenticated()
                    _uiState.value = AuthUiState.Success(result.data)
                }
                is FtdResult.Error -> _uiState.value = AuthUiState.Error(result.message)
                else -> {}
            }
        }
    }

    fun googleLogin(credential: String) {
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            when (val result = authRepo.googleLogin(credential)) {
                is FtdResult.Success -> {
                    clientSync.onAuthenticated()
                    _uiState.value = AuthUiState.Success(result.data)
                }
                is FtdResult.Error -> _uiState.value = AuthUiState.Error(result.message)
                else -> {}
            }
        }
    }

    fun logout() {
        clientSync.onLoggedOut()
        authRepo.logout()
        _uiState.value = AuthUiState.Idle
    }

    fun clearError() {
        if (_uiState.value is AuthUiState.Error) _uiState.value = AuthUiState.Idle
    }

    fun setError(message: String) {
        _uiState.value = AuthUiState.Error(message)
    }
}

sealed class AuthUiState {
    data object Idle    : AuthUiState()
    data object Loading : AuthUiState()
    data class  Success(val user: User) : AuthUiState()
    data class  Error(val message: String) : AuthUiState()
}
