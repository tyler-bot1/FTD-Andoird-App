package com.fullthrottlediag.app.feature.sessions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.MockObdConfig
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.toAddReadingRequest
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.SessionOutcomeRequest
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.repository.NhtsaVinRepository
import com.fullthrottlediag.app.core.repository.VinDecodeResult
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import timber.log.Timber
import java.time.Instant
import javax.inject.Inject

private const val READING_POST_INTERVAL_MS = 5_000L
/** After live data (OBD frames) stops, complete the session on the server so it leaves the active list. */
private const val LIVE_DATA_IDLE_COMPLETE_MS = 5 * 60 * 1000L
private const val STALE_ACTIVE_SESSION_COMPLETE_MS = 2 * 60 * 60 * 1000L

@HiltViewModel
class SessionsViewModel @Inject constructor(
    private val diagRepo: DiagnosticRepository,
    private val obdService: ObdBluetoothService,
    private val nhtsaVinRepository: NhtsaVinRepository,
) : ViewModel() {

    val sessions: StateFlow<List<DiagnosticSession>> = diagRepo.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        autoCloseStaleActiveSessions()
    }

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

    private val _obdVinState = MutableStateFlow<ObdVinState>(ObdVinState.Idle)
    val obdVinState: StateFlow<ObdVinState> = _obdVinState.asStateFlow()

    private val _authorizations = MutableStateFlow<List<com.fullthrottlediag.app.core.model.AuthorizationSummary>>(emptyList())
    val authorizations: StateFlow<List<com.fullthrottlediag.app.core.model.AuthorizationSummary>> = _authorizations.asStateFlow()

    /** Successful addReading posts during the current recording session (UI feedback). */
    private val _recordingSampleCount = MutableStateFlow(0)
    val recordingSampleCount: StateFlow<Int> = _recordingSampleCount.asStateFlow()

    private val _lastRecordingPostedAtMs = MutableStateFlow<Long?>(null)
    val lastRecordingPostedAtMs: StateFlow<Long?> = _lastRecordingPostedAtMs.asStateFlow()

    private var recordingJob: Job? = null
    /** Fires [completeSessionIfStillActive] after [LIVE_DATA_IDLE_COMPLETE_MS] once recording stops. */
    private var expireAfterLiveDataStoppedJob: Job? = null

    private fun cancelExpireAfterLiveDataStopped() {
        expireAfterLiveDataStoppedJob?.cancel()
        expireAfterLiveDataStoppedJob = null
    }

    private fun scheduleExpireAfterLiveDataStopped(sessionId: Int) {
        cancelExpireAfterLiveDataStopped()
        expireAfterLiveDataStoppedJob = viewModelScope.launch {
            delay(LIVE_DATA_IDLE_COMPLETE_MS)
            Timber.tag("Sessions").i("recording stopped; idle timeout completing session id=$sessionId")
            completeSessionIfStillActive(sessionId)
        }
    }

    private fun completeSessionIfStillActive(sessionId: Int, markAutoClose: Boolean = false) {
        viewModelScope.launch {
            when (val cur = diagRepo.getSession(sessionId)) {
                is FtdResult.Success -> {
                    if (cur.data.status == "complete") return@launch
                    when (val done = diagRepo.completeSession(sessionId)) {
                        is FtdResult.Success -> {
                            val result = if (markAutoClose) {
                                diagRepo.markAutoClosed(sessionId)
                                done.data.copy(autoClosedAt = System.currentTimeMillis())
                            } else done.data
                            Timber.tag("Sessions").i("session auto-completed id=$sessionId autoClose=$markAutoClose")
                            refresh()
                            if (_selectedSession.value?.id == sessionId) {
                                _selectedSession.value = result
                            }
                        }
                        is FtdResult.Error -> Timber.tag("Sessions").w("auto-complete failed: ${done.message}")
                        else -> {}
                    }
                }
                else -> {}
            }
        }
    }

    private fun autoCloseStaleActiveSessions() {
        viewModelScope.launch {
            val snapshot = diagRepo.observeSessionsSnapshot()
            val now = System.currentTimeMillis()
            val staleThresholdMs = STALE_ACTIVE_SESSION_COMPLETE_MS
            snapshot.filter { it.status == "active" }.forEach { session ->
                val createdMs = session.createdAt?.runCatching {
                    Instant.parse(this).toEpochMilli()
                }?.getOrNull() ?: return@forEach
                if (now - createdMs > staleThresholdMs) {
                    Timber.tag("Sessions").i(
                        "auto-closing stale active session id=${session.id} age=${(now - createdMs) / 60_000}min"
                    )
                    completeSessionIfStillActive(session.id, markAutoClose = true)
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = SessionsUiState.Loading
            when (val r = diagRepo.syncSessions()) {
                is FtdResult.Error -> {
                    if (r.isAuthError()) {
                        // Auth expired — OkHttp Authenticator already called logout().
                        // isLoggedIn StateFlow will navigate to Login; do not flash an error.
                        Timber.tag("Sessions").w("auth error on sessions load (${r.code}) — awaiting login redirect")
                    } else {
                        _uiState.value = SessionsUiState.Error(r.message)
                    }
                }
                else -> _uiState.value = SessionsUiState.Idle
            }
        }
    }

    fun loadSession(id: Int, silentRefresh: Boolean = false) {
        viewModelScope.launch {
            if (!silentRefresh) {
                if (_selectedSession.value?.id != id) _selectedSession.value = null
                _uiState.value = SessionsUiState.Loading
            }
            // Load authorizations in parallel
            launch {
                when (val authResult = diagRepo.getAuthorizations(id)) {
                    is FtdResult.Success -> _authorizations.value = authResult.data
                    else -> {}
                }
            }
            when (val r = diagRepo.getSession(id)) {
                is FtdResult.Success -> {
                    _selectedSession.value = r.data
                    if (!silentRefresh) _uiState.value = SessionsUiState.Idle
                }
                is FtdResult.Error -> {
                    if (r.isAuthError()) {
                        Timber.tag("Sessions").w("auth error on loadSession id=$id (${r.code})")
                    } else if (!silentRefresh) {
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
                is FtdResult.Error -> {
                    if (r.isAuthError()) {
                        // Auth expired — OkHttp Authenticator already called logout().
                        // Reset to Idle so the spinner clears; isLoggedIn StateFlow will
                        // navigate to Login on the next composition cycle.
                        Timber.tag("Sessions").w("auth error on createSession (${r.code}) — awaiting login redirect")
                        _uiState.value = SessionsUiState.Idle
                    } else {
                        _uiState.value = SessionsUiState.Error(r.message)
                    }
                }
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
                    if (!r.isAuthError()) _uiState.value = SessionsUiState.Error(r.message)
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
                    is FtdResult.Error -> {
                        if (!r.isAuthError()) _uiState.value = SessionsUiState.Error(r.message)
                    }
                    else -> {}
                }
            } finally {
                _isAnalyzing.value = false
            }
        }
    }

    fun completeSession(id: Int) {
        cancelExpireAfterLiveDataStopped()
        viewModelScope.launch {
            when (val r = diagRepo.completeSession(id)) {
                is FtdResult.Success -> _selectedSession.value = r.data
                else -> {}
            }
        }
    }

    fun submitOutcome(id: Int, request: SessionOutcomeRequest, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _uiState.value = SessionsUiState.Loading
            when (val completeResult = diagRepo.completeSession(id)) {
                is FtdResult.Success -> {
                    when (val r = diagRepo.submitOutcome(id, request)) {
                        is FtdResult.Success -> {
                            _selectedSession.value = r.data
                            _uiState.value = SessionsUiState.Idle
                            FtdTelemetry.log(
                                FtdTelemetry.SEVERITY_INFO, "Sessions",
                                "Repair outcome submitted: sessionId=$id resolved=${request.resolved}" +
                                    " actions=${request.repairActions.size}",
                                attributes = mapOf(
                                    "sessionId" to id.toString(),
                                    "resolved"  to request.resolved.toString(),
                                    "actionCount" to request.repairActions.size.toString(),
                                ),
                            )
                            refresh()
                            onDone(true)
                        }
                        is FtdResult.Error -> {
                            _selectedSession.value = completeResult.data
                            if (!r.isAuthError()) _uiState.value = SessionsUiState.Error(r.message)
                            onDone(false)
                        }
                        else -> onDone(false)
                    }
                }
                is FtdResult.Error -> {
                    if (!completeResult.isAuthError()) {
                        _uiState.value = SessionsUiState.Error(completeResult.message)
                    }
                    onDone(false)
                }
                else -> onDone(false)
            }
        }
    }

    /**
     * Posts throttled readings from [ObdBluetoothService.frameFlow] to the given session.
     * Requires an active OBD link (e.g. user connected from Live Data).
     *
     * If no OBD frames arrive for [LIVE_DATA_IDLE_COMPLETE_MS] while recording, the session is
     * completed automatically (live data stopped). After [stopRecording], the same idle window
     * applies before completing, so abandoned sessions do not stay "active" forever.
     */
    fun startRecording(sessionId: Int) {
        stopRecording(clearSampleStats = false)
        cancelExpireAfterLiveDataStopped()
        _recordingSampleCount.value = 0
        _lastRecordingPostedAtMs.value = null
        recordingJob = viewModelScope.launch {
            if (MockObdConfig.enabled && obdService.state.value == ObdBluetoothService.BtState.Disconnected) {
                Timber.tag("Sessions").i("mock OBD: auto-connect before recording session=$sessionId")
                obdService.connect("")
            }
            val parentJob = this.coroutineContext[Job]!!
            _recordingState.value = RecordingState.Recording(sessionId)
            var lastPostAt = 0L
            var liveDataIdleJob: Job? = null
            try {
                obdService.frameFlow.collect { frame ->
                    liveDataIdleJob?.cancel()
                    liveDataIdleJob = launch {
                        delay(LIVE_DATA_IDLE_COMPLETE_MS)
                        Timber.tag("Sessions").i("no live OBD frames for 5m; completing session id=$sessionId")
                        completeSessionIfStillActive(sessionId)
                        parentJob.cancel()
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastPostAt < READING_POST_INTERVAL_MS) return@collect
                    lastPostAt = now
                    when (val r = diagRepo.addReading(sessionId, frame.toAddReadingRequest())) {
                        is FtdResult.Success -> {
                            _recordingSampleCount.value = _recordingSampleCount.value + 1
                            _lastRecordingPostedAtMs.value = now
                            loadSession(sessionId, silentRefresh = true)
                        }
                        is FtdResult.Error -> Timber.tag("Sessions").w("addReading failed: ${r.message}")
                        else -> {}
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag("Sessions").w(e, "recording job ended")
            } finally {
                liveDataIdleJob?.cancel()
                _recordingState.value = RecordingState.Idle
            }
        }
    }

    fun stopRecording(clearSampleStats: Boolean = true) {
        val sessionId = (_recordingState.value as? RecordingState.Recording)?.sessionId
        recordingJob?.cancel()
        recordingJob = null
        _recordingState.value = RecordingState.Idle
        if (clearSampleStats) {
            _recordingSampleCount.value = 0
            _lastRecordingPostedAtMs.value = null
        }
        if (sessionId != null) {
            scheduleExpireAfterLiveDataStopped(sessionId)
        }
    }

    fun readVinFromObd() {
        if (_obdVinState.value is ObdVinState.Scanning) return
        val currentState = obdService.state.value
        if (currentState != ObdBluetoothService.BtState.Connected) {
            _obdVinState.value = ObdVinState.NotConnected
            return
        }
        viewModelScope.launch {
            _obdVinState.value = ObdVinState.Scanning
            Timber.tag("VinScan").i("Reading VIN from OBD adapter")
            val vin = withContext(Dispatchers.IO) { obdService.readVin() }
            if (vin == null) {
                Timber.tag("VinScan").w("OBD VIN read returned null — vehicle may not support Mode 09 PID 02")
                _obdVinState.value = ObdVinState.Error(
                    "VIN not available from this vehicle. Try the camera scan instead, or enter manually."
                )
                return@launch
            }
            Timber.tag("VinScan").i("OBD VIN read ok, decoding via NHTSA vin=***${vin.takeLast(4)}")
            when (val r = nhtsaVinRepository.decodeVin(vin)) {
                is FtdResult.Success -> {
                    Timber.tag("VinScan").i("NHTSA decode ok make=${r.data.make} model=${r.data.model} year=${r.data.modelYear}")
                    _obdVinState.value = ObdVinState.Decoded(r.data)
                }
                is FtdResult.Error -> {
                    Timber.tag("VinScan").w("NHTSA decode failed: ${r.message}")
                    _obdVinState.value = ObdVinState.Decoded(VinDecodeResult(vin = vin, make = null, model = null, modelYear = null))
                }
                else -> _obdVinState.value = ObdVinState.Error("Decode failed. Enter vehicle details manually.")
            }
        }
    }

    fun clearObdVinState() {
        _obdVinState.value = ObdVinState.Idle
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
        cancelExpireAfterLiveDataStopped()
        recordingJob?.cancel()
        recordingJob = null
        _recordingState.value = RecordingState.Idle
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

sealed class ObdVinState {
    data object Idle         : ObdVinState()
    data object Scanning     : ObdVinState()
    data object NotConnected : ObdVinState()
    data class  Decoded(val result: VinDecodeResult) : ObdVinState()
    data class  Error(val message: String)           : ObdVinState()
}
