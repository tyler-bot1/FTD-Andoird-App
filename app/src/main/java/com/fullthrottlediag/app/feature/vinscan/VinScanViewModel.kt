package com.fullthrottlediag.app.feature.vinscan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.repository.NhtsaVinRepository
import com.fullthrottlediag.app.core.repository.VinDecodeResult
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class VinScanUiState {
    data object Previewing : VinScanUiState()
    data class Decoding(val vin: String) : VinScanUiState()
    data class DecodeError(val vin: String, val message: String) : VinScanUiState()
    data class Decoded(val result: VinDecodeResult) : VinScanUiState()
}

@HiltViewModel
class VinScanViewModel @Inject constructor(
    private val nhtsaVinRepository: NhtsaVinRepository,
) : ViewModel() {

    private val _ui = MutableStateFlow<VinScanUiState>(VinScanUiState.Previewing)
    val ui: StateFlow<VinScanUiState> = _ui.asStateFlow()

    private var lastDecodeAttemptVin: String? = null
    private var lastDecodeTimeMs: Long = 0L

    fun onOcrText(fullText: String) {
        if (
            _ui.value is VinScanUiState.Decoded ||
            _ui.value is VinScanUiState.Decoding ||
            _ui.value is VinScanUiState.DecodeError
        ) {
            return
        }
        val vin = com.fullthrottlediag.app.core.vin.VinParser.findFirstVin(fullText) ?: return
        val now = System.currentTimeMillis()
        if (vin == lastDecodeAttemptVin && now - lastDecodeTimeMs < 2500L) return

        lastDecodeAttemptVin = vin
        lastDecodeTimeMs = now
        viewModelScope.launch {
            _ui.value = VinScanUiState.Decoding(vin)
            when (val r = nhtsaVinRepository.decodeVin(vin)) {
                is FtdResult.Success -> {
                    _ui.value = VinScanUiState.Decoded(r.data)
                }
                is FtdResult.Error -> {
                    _ui.value = VinScanUiState.DecodeError(vin, r.message)
                }
                else -> {
                    _ui.value = VinScanUiState.Previewing
                }
            }
        }
    }

    fun resumePreview() {
        _ui.value = VinScanUiState.Previewing
        lastDecodeAttemptVin = null
    }

    fun clear() {
        _ui.value = VinScanUiState.Previewing
        lastDecodeAttemptVin = null
    }
}
