package com.fullthrottlediag.app.core.diagnostics

import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdBluetoothService.BtState
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.repository.NhtsaVinRepository
import com.fullthrottlediag.app.core.util.FtdResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Central state machine that coordinates the diagnostic workflow from adapter
 * connect through session close. Observes [ObdBluetoothService] state and
 * drives automatic transitions matching real technician behavior.
 */
@Singleton
class DiagnosticWorkflowManager @Inject constructor(
    private val obdService: ObdBluetoothService,
    private val diagRepo: DiagnosticRepository,
    private val vinRepo: NhtsaVinRepository,
) {
    companion object {
        private const val TAG = "Workflow"
        private const val RECONNECT_TIMEOUT_MS = 5 * 60 * 1000L
        private const val RECONNECT_RETRY_INTERVAL_MS = 5_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<WorkflowState>(WorkflowState.Idle)
    val state: StateFlow<WorkflowState> = _state.asStateFlow()

    private val _baselineScan = MutableStateFlow<BaselineScanSnapshot?>(null)
    val baselineScan: StateFlow<BaselineScanSnapshot?> = _baselineScan.asStateFlow()

    /**
     * Sticky identified-vehicle snapshot. Set the moment the workflow enters
     * [WorkflowState.VehicleIdentified] (either via VIN auto-decode or manual
     * confirm) and held for the lifetime of the session — including through
     * `SessionCreated`, `InitialScanRunning`, `LiveDataActive`, `Paused`, etc.
     * UI screens (DTC, Live Data, Hub) read this for the "YYYY MAKE MODEL"
     * header so it stays visible regardless of which workflow phase you're in.
     */
    private val _identifiedVehicle = MutableStateFlow<IdentifiedVehicle?>(null)
    val identifiedVehicle: StateFlow<IdentifiedVehicle?> = _identifiedVehicle.asStateFlow()

    private var lastAdapterAddress: String? = null
    private var lastVin: String? = null
    private var sessionStartMs: Long = 0L
    private var reconnectJob: Job? = null
    private var btObserverJob: Job? = null
    private var readingCount = 0

    init {
        observeBtState()
    }

    private fun observeBtState() {
        btObserverJob?.cancel()
        btObserverJob = scope.launch {
            obdService.state.collect { btState ->
                onBtStateChanged(btState)
            }
        }
    }

    private fun onBtStateChanged(btState: BtState) {
        val current = _state.value
        Timber.tag(TAG).d("BT state=$btState, workflow state=${current::class.simpleName}")

        when (btState) {
            BtState.Connecting -> {
                if (current is WorkflowState.Idle || current is WorkflowState.ConnectionError) {
                    val addr = obdService.connectedAdapterAddress.value ?: ""
                    val name = obdService.connectedAdapterName.value ?: "OBD Adapter"
                    _state.value = WorkflowState.AdapterDetected(name, addr)
                }
            }
            BtState.Handshaking -> {
                val addr = obdService.connectedAdapterAddress.value ?: ""
                if (current is WorkflowState.AdapterDetected || current is WorkflowState.Idle) {
                    _state.value = WorkflowState.VehiclePowerDetected(addr, null)
                }
            }
            BtState.Connected -> {
                reconnectJob?.cancel()
                when (current) {
                    is WorkflowState.VehiclePowerDetected,
                    is WorkflowState.AdapterDetected,
                    is WorkflowState.Idle -> {
                        scope.launch {
                            // Let the poll loop get 2-3 frames through before VIN read grabs the adapter lock
                            delay(2_000)
                            identifyVehicle()
                        }
                    }
                    is WorkflowState.Reconnecting, is WorkflowState.Paused -> {
                        scope.launch { resumeSession() }
                    }
                    else -> { /* already in an active workflow state */ }
                }
            }
            BtState.Error, BtState.Disconnected -> {
                when (current) {
                    is WorkflowState.LiveDataActive,
                    is WorkflowState.AiAnalysisRunning,
                    is WorkflowState.LeroyActive,
                    is WorkflowState.InitialScanRunning -> {
                        val sid = current.sessionId ?: return
                        if (obdService.consumeUserRequestedDisconnect()) {
                            reconnectJob?.cancel()
                            Timber.tag(TAG).i("User-requested adapter disconnect, moving session $sid to review")
                            _state.value = WorkflowState.SessionReview(sid)
                            return
                        }
                        _state.value = WorkflowState.Paused(sid, PauseReason.BT_LOST)
                        lastAdapterAddress?.let { startReconnectLoop(sid) }
                    }
                    is WorkflowState.VehiclePowerDetected,
                    is WorkflowState.AdapterDetected -> {
                        val msg = obdService.lastError.value ?: "Connection failed"
                        _state.value = WorkflowState.ConnectionError(msg)
                    }
                    else -> { /* Idle or already handled */ }
                }
            }
        }
    }

    private suspend fun identifyVehicle() {
        val addr = obdService.connectedAdapterAddress.value ?: ""
        lastAdapterAddress = addr

        _state.value = WorkflowState.VehiclePowerDetected(addr, null, ConnectingPhase.READING_VIN)
        Timber.tag(TAG).i("Attempting VIN read via OBD...")
        val vin = obdService.readVin()

        if (vin == null) {
            Timber.tag(TAG).i("VIN not available via OBD, prompting manual selection")
            _state.value = WorkflowState.ManualVehicleSelection(addr)
            return
        }

        _state.value = WorkflowState.VehiclePowerDetected(addr, null, ConnectingPhase.DECODING_VIN)
        Timber.tag(TAG).i("VIN read OK (***${vin.takeLast(4)}), decoding via backend...")
        lastVin = vin
        val decoded = vinRepo.decodeVin(vin)
        if (decoded !is FtdResult.Success) {
            val errMsg = if (decoded is FtdResult.Error) decoded.message else "unknown"
            Timber.tag(TAG).w("VIN decode failed ($errMsg) — falling back to manual selection (vin=***${vin.takeLast(4)})")
            _state.value = WorkflowState.ManualVehicleSelection(addr)
            return
        }

        val d = decoded.data
        val make = d.make?.takeIf { it.isNotBlank() }
        val model = d.model?.takeIf { it.isNotBlank() }
        val year = d.modelYear?.toIntOrNull()?.takeIf { it in 1980..2100 }

        if (make == null || model == null || year == null) {
            Timber.tag(TAG).w(
                "VIN decode incomplete (make=${d.make} model=${d.model} year=${d.modelYear}) — falling back to manual selection"
            )
            _state.value = WorkflowState.ManualVehicleSelection(addr)
            return
        }

        Timber.tag(TAG).i("Vehicle identified: $year $make $model")
        _identifiedVehicle.value = IdentifiedVehicle(year, make, model, vin)
        obdService.upgradeOemProvider(vin, make, model, year)

        // Background OTA check for newer OEM PID database — fail-open, non-blocking
        scope.launch {
            try {
                com.fullthrottlediag.app.core.bt.oem.db.OemPidDatabase.checkForUpdate(
                    com.fullthrottlediag.app.BuildConfig.API_BASE_URL
                )
            } catch (e: Exception) {
                Timber.tag(TAG).d(e, "OEM PID DB OTA check failed (non-fatal)")
            }
        }

        _state.value = WorkflowState.VehicleIdentified(
            vin = vin, make = make, model = model, year = year, adapterAddress = addr,
        )
        autoCreateSession()
    }

    /**
     * Called from UI when tech manually selects vehicle info (VIN read failed).
     */
    fun confirmVehicle(make: String, model: String, year: Int, vin: String?) {
        val addr = lastAdapterAddress ?: ""
        lastVin = vin
        _identifiedVehicle.value = IdentifiedVehicle(year, make, model, vin)
        if (vin != null) obdService.upgradeOemProvider(vin, make, model, year)
        _state.value = WorkflowState.VehicleIdentified(vin, make, model, year, addr)
        scope.launch { autoCreateSession() }
    }

    private suspend fun autoCreateSession() {
        val identified = _state.value as? WorkflowState.VehicleIdentified ?: return

        // Guard against submitting placeholders that the backend rejects with 400.
        // (vehicleYear must be > 0 — backend uses `!vehicleYear` which treats 0 as missing.)
        if (
            identified.year <= 0 ||
            identified.make.isBlank() || identified.make.equals("Unknown", ignoreCase = true) ||
            identified.model.isBlank() || identified.model.equals("Unknown", ignoreCase = true)
        ) {
            Timber.tag(TAG).w(
                "Refusing to auto-create session with placeholder vehicle (year=${identified.year} make=${identified.make} model=${identified.model}) — routing to manual selection"
            )
            _state.value = WorkflowState.ManualVehicleSelection(identified.adapterAddress)
            return
        }

        Timber.tag(TAG).i("Auto-creating session for ${identified.year} ${identified.make} ${identified.model}")
        val request = CreateSessionRequest(
            title = "${identified.year} ${identified.make} ${identified.model}",
            vehicleMake = identified.make,
            vehicleModel = identified.model,
            vehicleYear = identified.year,
            vehicleVin = identified.vin,
        )
        when (val result = diagRepo.createSession(request)) {
            is FtdResult.Success -> {
                val sessionId = result.data.id
                sessionStartMs = System.currentTimeMillis()
                readingCount = 0
                _state.value = WorkflowState.SessionCreated(sessionId, identified.vin)
                Timber.tag(TAG).i("Session auto-created id=$sessionId")
                runInitialScan(sessionId)
            }
            is FtdResult.Error -> {
                Timber.tag(TAG).w("Auto-create session failed: code=${result.code} msg=${result.message}")
                if (result.isAuthError()) {
                    // Auth expired — OkHttp Authenticator already called logout().
                    // Set a non-recoverable error so the spinner clears while waiting for
                    // the isLoggedIn StateFlow to navigate to Login.
                    _state.value = WorkflowState.ConnectionError(
                        "Session expired. Please log in again.", recoverable = false,
                    )
                } else {
                    _state.value = WorkflowState.ConnectionError(
                        "Session creation failed: ${result.message}", recoverable = true,
                    )
                }
            }
            else -> {}
        }
    }

    private suspend fun runInitialScan(sessionId: Int) {
        Timber.tag(TAG).i("Running initial health scan for session=$sessionId")

        _state.value = WorkflowState.InitialScanRunning(sessionId)

        val dtcResult = obdService.dtcResult.value
        _state.value = WorkflowState.InitialScanRunning(
            sessionId,
            ScanProgress(dtcsRead = true),
        )

        val baselineVoltage = obdService.frameFlow.replayCache.lastOrNull()?.voltage
        _state.value = WorkflowState.InitialScanRunning(
            sessionId,
            ScanProgress(dtcsRead = true, baselineVoltageRead = baselineVoltage != null),
        )

        _baselineScan.value = BaselineScanSnapshot(
            dtcStored = dtcResult.stored,
            dtcPending = dtcResult.pending,
            dtcPermanent = dtcResult.permanent,
            readinessMonitors = emptyMap(),
            baselineVoltage = baselineVoltage,
        )

        _state.value = WorkflowState.LiveDataActive(sessionId)
        Timber.tag(TAG).i("Live data active for session=$sessionId, reading readiness in background")

        scope.launch {
            val readiness = obdService.readReadiness()
            _baselineScan.value = _baselineScan.value?.copy(readinessMonitors = readiness)
            Timber.tag(TAG).i(
                "Initial scan complete: dtcs=${dtcResult.all.size} monitors=${readiness.size} voltage=$baselineVoltage"
            )
        }
    }

    fun onReadingPosted() {
        readingCount++
        val current = _state.value
        if (current is WorkflowState.LiveDataActive) {
            _state.value = current.copy(readingCount = readingCount)
        }
    }

    fun notifyAiAnalysisStarted() {
        val current = _state.value
        val sid = current.sessionId ?: return
        if (current is WorkflowState.LiveDataActive || current is WorkflowState.AiAnalysisRunning) {
            _state.value = WorkflowState.AiAnalysisRunning(sid, readingCount)
        }
    }

    fun notifyAiAnalysisComplete() {
        val current = _state.value
        val sid = current.sessionId ?: return
        if (current is WorkflowState.AiAnalysisRunning) {
            _state.value = WorkflowState.LiveDataActive(sid, readingCount)
        }
    }

    fun endSession() {
        val sid = _state.value.sessionId ?: return
        reconnectJob?.cancel()
        _state.value = WorkflowState.SessionReview(sid)
        Timber.tag(TAG).i("Session $sid moved to review")
    }

    /**
     * If the workflow is in [WorkflowState.SessionReview] or [WorkflowState.Paused] but the
     * session is still active in local storage, restore [WorkflowState.LiveDataActive] so
     * returning to Diagnose resumes the in-progress session instead of showing review/paused.
     */
    suspend fun resumeToLiveDataIfSessionStillActive() = withContext(Dispatchers.IO) {
        val current = _state.value
        val sid = when (current) {
            is WorkflowState.SessionReview -> current.sid
            is WorkflowState.Paused -> current.sid
            else -> return@withContext
        }
        val session = diagRepo.getCachedSession(sid) ?: return@withContext
        if (session.status == "complete") return@withContext
        reconnectJob?.cancel()
        val dbReadingCount = session.readings.size
        readingCount = dbReadingCount
        _state.value = WorkflowState.LiveDataActive(sid, dbReadingCount)
        Timber.tag(TAG).i("Resumed LiveDataActive for session $sid (from ${current::class.simpleName}, readings=$dbReadingCount)")
    }

    fun closeSession() {
        val sid = _state.value.sessionId ?: return
        scope.launch {
            diagRepo.completeSession(sid)
            _state.value = WorkflowState.SessionClosed(sid)
            Timber.tag(TAG).i("Session $sid closed")
        }
    }

    fun returnToIdle() {
        reconnectJob?.cancel()
        readingCount = 0
        sessionStartMs = 0L
        lastVin = null
        _baselineScan.value = null
        _identifiedVehicle.value = null
        _state.value = WorkflowState.Idle
    }

    fun retryConnection() {
        val current = _state.value
        if (current is WorkflowState.ConnectionError || current is WorkflowState.Idle) {
            _state.value = WorkflowState.Idle
        }
    }

    val currentSessionStartMs: Long get() = sessionStartMs

    private fun startReconnectLoop(sessionId: Int) {
        reconnectJob?.cancel()
        val pausedAt = System.currentTimeMillis()
        reconnectJob = scope.launch {
            var attempt = 0
            while (true) {
                if (System.currentTimeMillis() - pausedAt > RECONNECT_TIMEOUT_MS) {
                    Timber.tag(TAG).i("Reconnect timeout, moving session $sessionId to review")
                    _state.value = WorkflowState.SessionReview(sessionId)
                    return@launch
                }
                attempt++
                _state.value = WorkflowState.Reconnecting(sessionId, attempt)
                Timber.tag(TAG).i("Reconnect attempt $attempt for session $sessionId")
                lastAdapterAddress?.let { addr -> obdService.connect(addr) }
                delay(RECONNECT_RETRY_INTERVAL_MS)
                if (obdService.state.value == BtState.Connected) return@launch
            }
        }
    }

    private suspend fun resumeSession() {
        val current = _state.value
        val sid = when (current) {
            is WorkflowState.Paused -> current.sid
            is WorkflowState.Reconnecting -> current.sid
            else -> return
        }
        Timber.tag(TAG).i("Resuming session $sid after reconnect")
        _state.value = WorkflowState.LiveDataActive(sid, readingCount)
    }
}
