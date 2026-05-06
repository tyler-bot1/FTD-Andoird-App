package com.fullthrottlediag.app.feature.dtc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ClearDtcResult
import com.fullthrottlediag.app.core.bt.DtcReadResult
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.VehicleInfo
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.diagnostics.WorkflowState
import com.fullthrottlediag.app.core.diagnostics.resolveVehicleLabel
import com.fullthrottlediag.app.core.diagnostics.sessionId
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.repository.DtcRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class DtcViewModel @Inject constructor(
    private val dtcRepo: DtcRepository,
    private val diagRepo: DiagnosticRepository,
    private val obdService: ObdBluetoothService,
    private val workflowManager: DiagnosticWorkflowManager,
) : ViewModel() {

    /** Live adapter link + last ECU DTC scan (modes 03 / 07 / 0A). */
    val bluetoothState: StateFlow<ObdBluetoothService.BtState> = obdService.state
    val dtcReadResult: StateFlow<DtcReadResult> = obdService.dtcResult
    val vehicleInfo: StateFlow<VehicleInfo> = obdService.vehicleInfo

    /**
     * Year + Make + Model derived from the workflow manager's sticky
     * identified-vehicle cache. Stays populated across every session phase so
     * the DTC header doesn't blink back to a placeholder when we transition
     * from `VehicleIdentified` → `SessionCreated` → `LiveDataActive`.
     */
    val vehicleLabel: String
        get() = resolveVehicleLabel(workflowManager, diagRepo)

    /** Reactive sticky identified-vehicle stream for the top bar. */
    val identifiedVehicle: StateFlow<com.fullthrottlediag.app.core.diagnostics.IdentifiedVehicle?> =
        workflowManager.identifiedVehicle

    private val _clearStatus = MutableStateFlow<ClearDtcStatus>(ClearDtcStatus.Idle)
    val clearStatus: StateFlow<ClearDtcStatus> = _clearStatus.asStateFlow()

    fun clearCodes() {
        if (_clearStatus.value is ClearDtcStatus.Running) return
        _clearStatus.value = ClearDtcStatus.Running
        viewModelScope.launch {
            Timber.tag("DTC").i("clearCodes() — issuing Mode 04")
            when (val r = obdService.clearDtcs()) {
                is ClearDtcResult.Success -> {
                    _clearStatus.value = ClearDtcStatus.Success
                    // Re-read so the UI reflects the actual ECU state — permanent
                    // codes (Mode 0A) don't go away from a clear request.
                    runCatching { withContext(Dispatchers.IO) { obdService.fetchDtcs() } }
                }
                is ClearDtcResult.Failure -> {
                    _clearStatus.value = ClearDtcStatus.Error(r.message)
                }
            }
        }
    }

    fun acknowledgeClearStatus() {
        _clearStatus.value = ClearDtcStatus.Idle
    }

    fun refreshDtcs() {
        if (obdService.state.value != ObdBluetoothService.BtState.Connected) return
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { obdService.fetchDtcs() } }
        }
    }

    private val _freezeFrameData = MutableStateFlow<Map<String, Double>>(emptyMap())
    val freezeFrameData: StateFlow<Map<String, Double>> = _freezeFrameData.asStateFlow()

    fun loadFreezeFrame() {
        if (obdService.state.value != ObdBluetoothService.BtState.Connected) return
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) { obdService.readFreezeFrame() }
            _freezeFrameData.value = data
        }
    }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _result = MutableStateFlow<DtcUiState>(DtcUiState.Idle)
    val result: StateFlow<DtcUiState> = _result.asStateFlow()

    /**
     * Previously-seen codes for the currently-connected VIN, aggregated from past
     * sessions' readings. "Historical" means the code appeared in a prior scan for
     * this same vehicle but is NOT in the current ECU read — useful for spotting
     * intermittent faults that cleared themselves.
     */
    val historicalCodes: StateFlow<HistoricalDtcState> = combine(
        obdService.vehicleInfo,
        obdService.dtcResult,
    ) { info, live ->
        val vin = info.vin?.trim().orEmpty()
        if (vin.isBlank()) {
            HistoricalDtcState(vin = null, codes = emptyList())
        } else {
            val liveCodes = live.all.toSet()
            val past = withContext(Dispatchers.IO) {
                diagRepo.getPastDtcCodesByVin(vin)
            }.filter { it.code !in liveCodes }
            HistoricalDtcState(vin = vin, codes = past)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoricalDtcState(vin = null, codes = emptyList()),
    )

    fun onQueryChange(value: String) {
        _query.value = value
        if (_result.value is DtcUiState.Error || _result.value is DtcUiState.Found) {
            _result.value = DtcUiState.Idle
        }
    }

    /** Prefill search and run API lookup (definitions + server AI analysis for that code). */
    fun lookupCode(code: String) {
        val normalized = code.trim().uppercase()
        if (normalized.isBlank()) return
        _query.value = normalized
        lookup()
    }

    fun lookup() {
        val code = _query.value.trim()
        if (code.isBlank()) return
        Timber.tag("DTC").i("lookup initiated code=$code")
        viewModelScope.launch {
            _result.value = DtcUiState.Loading
            when (val r = dtcRepo.lookup(code)) {
                is FtdResult.Success -> {
                    Timber.tag("DTC").i("lookup result code=$code hasAi=${!r.data.aiAnalysis.isNullOrBlank()}")
                    _result.value = DtcUiState.Found(r.data)
                }
                is FtdResult.Error -> {
                    Timber.tag("DTC").w("lookup error code=${r.code} msg=${r.message}")
                    if (!r.isAuthError()) _result.value = DtcUiState.Error(r.message)
                }
                else -> {}
            }
        }
    }
}

/** Snapshot of historical DTCs seen for this vehicle's VIN in prior sessions. */
data class HistoricalDtcState(
    val vin: String?,
    val codes: List<HistoricalDtc>,
)

/** A code seen in a previous session for this VIN, along with when it was last observed. */
data class HistoricalDtc(
    val code: String,
    val lastSeenAt: String?,   // ISO timestamp from ReadingEntity.timestamp
    val lastSeenSessionId: Int,
)

sealed class DtcUiState {
    data object Idle    : DtcUiState()
    data object Loading : DtcUiState()
    data class  Found(val result: DtcLookupResult) : DtcUiState()
    data class  Error(val message: String) : DtcUiState()
}

/** UI state for the "Clear Codes" (Mode 04) operation. */
sealed class ClearDtcStatus {
    data object Idle    : ClearDtcStatus()
    data object Running : ClearDtcStatus()
    data object Success : ClearDtcStatus()
    data class  Error(val message: String) : ClearDtcStatus()
}
