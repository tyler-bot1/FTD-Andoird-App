package com.fullthrottlediag.app.feature.sessions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.toAddReadingRequest
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

private const val READING_POST_INTERVAL_MS = 5_000L

@HiltViewModel
class SessionsViewModel @Inject constructor(
    private val diagRepo: DiagnosticRepository,
    private val obdService: ObdBluetoothService,
) : ViewModel() {

    val sessions: StateFlow<List<DiagnosticSession>> = diagRepo.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val obdBluetoothState: StateFlow<ObdBluetoothService.BtState> = obdService.state
    val obdConnectError: StateFlow<String?> = obdService.lastError

    private val _uiState = MutableStateFlow<SessionsUiState>(SessionsUiState.Idle)
    val uiState: StateFlow<SessionsUiState> = _uiState.asStateFlow()

    private val _selectedSession = MutableStateFlow<DiagnosticSession?>(null)
    val selectedSession: StateFlow<DiagnosticSession?> = _selectedSession.asStateFlow()

    private val _recordingState = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private var recordingJob: Job? = null

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = SessionsUiState.Loading
            when (val r = diagRepo.syncSessions()) {
                is FtdResult.Error -> _uiState.value = SessionsUiState.Error(r.message)
                else               -> _uiState.value = SessionsUiState.Idle
            }
        }
    }

    fun loadSession(id: Int, silentRefresh: Boolean = false) {
        viewModelScope.launch {
            if (!silentRefresh) {
                if (_selectedSession.value?.id != id) _selectedSession.value = null
                _uiState.value = SessionsUiState.Loading
            }
            when (val r = diagRepo.getSession(id)) {
                is FtdResult.Success -> {
                    _selectedSession.value = r.data
                    if (!silentRefresh) _uiState.value = SessionsUiState.Idle
                }
                is FtdResult.Error -> {
                    if (!silentRefresh) {
                        _selectedSession.value = null
                        _uiState.value = SessionsUiState.Error(r.message)
                    } else {
                        Timber.tag("Sessions").w("silent loadSession failed: ${r.message}")
                    }
                }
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

    fun deleteSession(id: Int, onFinished: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            when (val r = diagRepo.deleteSession(id)) {
                is FtdResult.Success -> {
                    refresh()
                    onFinished?.invoke(true)
                }
                is FtdResult.Error -> {
                    _uiState.value = SessionsUiState.Error(r.message)
                    onFinished?.invoke(false)
                }
                else -> onFinished?.invoke(false)
            }
        }
    }

    fun analyzeSession(id: Int) {
        viewModelScope.launch {
            _isAnalyzing.value = true
            try {
                when (val r = diagRepo.analyzeSession(id)) {
                    is FtdResult.Success -> loadSession(id, silentRefresh = true)
                    is FtdResult.Error -> _uiState.value = SessionsUiState.Error(r.message)
                    else -> {}
                }
            } finally {
                _isAnalyzing.value = false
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

    /**
     * Posts throttled readings from [ObdBluetoothService.frameFlow] to the given session.
     * Requires an active OBD link (e.g. user connected from Live Data).
     */
    fun startRecording(sessionId: Int) {
        stopRecording()
        recordingJob = viewModelScope.launch {
            _recordingState.value = RecordingState.Recording(sessionId)
            var lastPostAt = 0L
            try {
                obdService.frameFlow.collect { frame ->
                    val now = System.currentTimeMillis()
                    if (now - lastPostAt < READING_POST_INTERVAL_MS) return@collect
                    lastPostAt = now
                    when (val r = diagRepo.addReading(sessionId, frame.toAddReadingRequest())) {
                        is FtdResult.Success -> loadSession(sessionId, silentRefresh = true)
                        is FtdResult.Error -> Timber.tag("Sessions").w("addReading failed: ${r.message}")
                        else -> {}
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("Sessions").w(e, "recording job ended")
            }
        }
    }

    fun stopRecording() {
        recordingJob?.cancel()
        recordingJob = null
        _recordingState.value = RecordingState.Idle
    }

    fun connectObd(deviceAddress: String = "") {
        viewModelScope.launch { obdService.connect(deviceAddress) }
    }

    fun disconnectObd() {
        viewModelScope.launch { obdService.disconnect() }
    }

    fun clearError() {
        if (_uiState.value is SessionsUiState.Error) _uiState.value = SessionsUiState.Idle
    }

    override fun onCleared() {
        stopRecording()
        super.onCleared()
    }
}

sealed class RecordingState {
    data object Idle : RecordingState()
    data class Recording(val sessionId: Int) : RecordingState()
}

sealed class SessionsUiState {
    data object Idle    : SessionsUiState()
    data object Loading : SessionsUiState()
    data class  Error(val message: String) : SessionsUiState()
}
