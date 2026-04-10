package com.fullthrottlediag.app.feature.sessions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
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
class SessionsViewModel @Inject constructor(
    private val diagRepo: DiagnosticRepository,
) : ViewModel() {

    val sessions: StateFlow<List<DiagnosticSession>> = diagRepo.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow<SessionsUiState>(SessionsUiState.Idle)
    val uiState: StateFlow<SessionsUiState> = _uiState.asStateFlow()

    private val _selectedSession = MutableStateFlow<DiagnosticSession?>(null)
    val selectedSession: StateFlow<DiagnosticSession?> = _selectedSession.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = SessionsUiState.Loading
            when (val r = diagRepo.syncSessions()) {
                is FtdResult.Error -> _uiState.value = SessionsUiState.Error(r.message)
                else               -> _uiState.value = SessionsUiState.Idle
            }
        }
    }

    fun loadSession(id: Int) {
        viewModelScope.launch {
            _uiState.value = SessionsUiState.Loading
            when (val r = diagRepo.getSession(id)) {
                is FtdResult.Success -> {
                    _selectedSession.value = r.data
                    _uiState.value = SessionsUiState.Idle
                }
                is FtdResult.Error -> _uiState.value = SessionsUiState.Error(r.message)
                else -> {}
            }
        }
    }

    fun createSession(request: CreateSessionRequest, onCreated: (Int) -> Unit) {
        viewModelScope.launch {
            _uiState.value = SessionsUiState.Loading
            when (val r = diagRepo.createSession(request)) {
                is FtdResult.Success -> {
                    _uiState.value = SessionsUiState.Idle
                    onCreated(r.data.id)
                }
                is FtdResult.Error -> _uiState.value = SessionsUiState.Error(r.message)
                else -> {}
            }
        }
    }

    fun deleteSession(id: Int) {
        viewModelScope.launch {
            diagRepo.deleteSession(id)
            refresh()
        }
    }

    fun analyzeSession(id: Int) {
        viewModelScope.launch {
            _uiState.value = SessionsUiState.Loading
            when (val r = diagRepo.analyzeSession(id)) {
                is FtdResult.Success -> {
                    loadSession(id)
                }
                is FtdResult.Error -> _uiState.value = SessionsUiState.Error(r.message)
                else -> {}
            }
        }
    }

    fun completeSession(id: Int) {
        viewModelScope.launch {
            when (val r = diagRepo.completeSession(id)) {
                is FtdResult.Success -> _selectedSession.value = r.data
                else -> {}
            }
        }
    }

    fun saveNotes(id: Int, notes: String) {
        viewModelScope.launch { diagRepo.updateNotes(id, notes) }
    }

    fun maintenanceScan(id: Int, onResult: (String) -> Unit) {
        viewModelScope.launch {
            when (val r = diagRepo.maintenanceScan(id)) {
                is FtdResult.Success -> onResult(formatMaintenanceResult(r.data))
                is FtdResult.Error   -> onResult("Error: ${r.message}")
                else -> {}
            }
        }
    }

    private fun formatMaintenanceResult(data: com.fullthrottlediag.app.core.model.MaintenanceScanResult): String {
        val recs = data.recommendations
        if (recs.isEmpty()) return "No recommendations"
        return recs.joinToString("\n\n—\n\n") { m ->
            buildString {
                m.title?.let { appendLine(it) }
                m.priority?.let { appendLine("Priority: $it") }
                m.detail?.let { appendLine(it) }
                m.serviceItem?.let { appendLine("Service: $it") }
                m.estimatedValue?.let { appendLine("Est: $it") }
            }.trim()
        }
    }

    fun demoSeed(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            diagRepo.demoSeed()
            refresh()
            onDone()
        }
    }

    fun clearError() {
        if (_uiState.value is SessionsUiState.Error) _uiState.value = SessionsUiState.Idle
    }
}

sealed class SessionsUiState {
    data object Idle    : SessionsUiState()
    data object Loading : SessionsUiState()
    data class  Error(val message: String) : SessionsUiState()
}
