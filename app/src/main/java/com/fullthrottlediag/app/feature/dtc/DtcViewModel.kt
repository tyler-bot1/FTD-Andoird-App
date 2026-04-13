package com.fullthrottlediag.app.feature.dtc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.DtcReadResult
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.core.repository.DtcRepository
import com.fullthrottlediag.app.core.util.FtdResult
import com.fullthrottlediag.app.core.util.isAuthError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class DtcViewModel @Inject constructor(
    private val dtcRepo: DtcRepository,
    obdService: ObdBluetoothService,
) : ViewModel() {

    /** Live adapter link + last ECU DTC scan (modes 03 / 07 / 0A). */
    val bluetoothState: StateFlow<ObdBluetoothService.BtState> = obdService.state
    val dtcReadResult: StateFlow<DtcReadResult> = obdService.dtcResult

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _result = MutableStateFlow<DtcUiState>(DtcUiState.Idle)
    val result: StateFlow<DtcUiState> = _result.asStateFlow()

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

sealed class DtcUiState {
    data object Idle    : DtcUiState()
    data object Loading : DtcUiState()
    data class  Found(val result: DtcLookupResult) : DtcUiState()
    data class  Error(val message: String) : DtcUiState()
}
