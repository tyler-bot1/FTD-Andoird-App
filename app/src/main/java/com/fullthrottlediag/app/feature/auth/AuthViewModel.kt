package com.fullthrottlediag.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.User
import com.fullthrottlediag.app.core.repository.AuthRepository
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
) : ViewModel() {

    private val _authChecked = MutableStateFlow(false)
    val authChecked: StateFlow<Boolean> = _authChecked.asStateFlow()

    // Backed by AuthRepository's StateFlow — reacts to logout() called from
    // the 401 interceptor in NetworkModule without needing a separate signal.
    val isLoggedIn: StateFlow<Boolean> = authRepo.isLoggedIn
        .stateIn(viewModelScope, SharingStarted.Eagerly, authRepo.hasStoredToken)

    val currentUser: StateFlow<User?> = authRepo.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        checkSession()
    }

    private fun checkSession() {
        viewModelScope.launch {
            if (authRepo.hasStoredToken) {
                authRepo.fetchMe()
            }
            _authChecked.value = true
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
                    _uiState.value = AuthUiState.Success(result.data)
                }
                is FtdResult.Error -> _uiState.value = AuthUiState.Error(result.message)
                else -> {}
            }
        }
    }

    /** Debug-only: sets mock login state so the app behaves as if authenticated. */
    fun mockLogin() = authRepo.mockLogin()

    fun logout() {
        authRepo.logout()  // sets _isLoggedIn = false via StateFlow in AuthRepository
        _uiState.value = AuthUiState.Idle
    }

    fun clearError() {
        if (_uiState.value is AuthUiState.Error) _uiState.value = AuthUiState.Idle
    }
}

sealed class AuthUiState {
    data object Idle    : AuthUiState()
    data object Loading : AuthUiState()
    data class  Success(val user: User) : AuthUiState()
    data class  Error(val message: String) : AuthUiState()
}
