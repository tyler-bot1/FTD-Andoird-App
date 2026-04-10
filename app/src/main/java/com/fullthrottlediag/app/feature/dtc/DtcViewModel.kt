package com.fullthrottlediag.app.feature.dtc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.core.repository.DtcRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DtcViewModel @Inject constructor(
    private val dtcRepo: DtcRepository,
) : ViewModel() {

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

    /** From dashboard `/dtc/P0300` parity — load once when route provides a code. */
    fun setInitialFromRoute(code: String) {
        val c = code.trim().uppercase()
        if (c.isBlank()) return
        _query.value = c
        lookup()
    }

    fun lookup() {
        val code = _query.value.trim()
        if (code.isBlank()) return
        viewModelScope.launch {
            _result.value = DtcUiState.Loading
            when (val r = dtcRepo.lookup(code)) {
                is FtdResult.Success -> _result.value = DtcUiState.Found(r.data)
                is FtdResult.Error   -> _result.value = DtcUiState.Error(r.message)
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
