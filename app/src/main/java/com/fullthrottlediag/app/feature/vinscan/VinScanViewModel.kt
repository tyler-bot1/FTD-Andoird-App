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
import timber.log.Timber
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

    /**
     * Called with either a raw barcode value (already extracted 17-char VIN from barcode scanner)
     * or a full OCR text block (legacy path, uses VinParser to find a candidate VIN).
     */
    fun onOcrText(input: String) {
        if (
            _ui.value is VinScanUiState.Decoded ||
            _ui.value is VinScanUiState.Decoding ||
            _ui.value is VinScanUiState.DecodeError
        ) {
            return
        }
        // If input is already a 17-char VIN (barcode path), use it directly; otherwise run regex
        val vin = if (com.fullthrottlediag.app.core.vin.VinParser.isValidVin(input)) {
            input.uppercase()
        } else {
            com.fullthrottlediag.app.core.vin.VinParser.findFirstVin(input) ?: return
        }
        val now = System.currentTimeMillis()
        if (vin == lastDecodeAttemptVin && now - lastDecodeTimeMs < 2500L) return

        lastDecodeAttemptVin = vin
        lastDecodeTimeMs = now
        Timber.tag("VinScan").i("VIN detected vin=***${vin.takeLast(4)}")
        viewModelScope.launch {
            _ui.value = VinScanUiState.Decoding(vin)
            when (val r = nhtsaVinRepository.decodeVin(vin)) {
                is FtdResult.Success -> {
                    Timber.tag("VinScan").i("NHTSA decode success make=${r.data.make} model=${r.data.model} year=${r.data.modelYear}")
                    _ui.value = VinScanUiState.Decoded(r.data)
                }
                is FtdResult.Error -> {
                    Timber.tag("VinScan").w("NHTSA decode failed vin=***${vin.takeLast(4)} msg=${r.message}")
                    _ui.value = VinScanUiState.DecodeError(vin, r.message)
                }
                else -> {
                    _ui.value = VinScanUiState.Previewing
                }
            }
        }
    }

    fun resumePreview() {
        Timber.tag("VinScan").i("scan resumed / retrying")
        _ui.value = VinScanUiState.Previewing
        lastDecodeAttemptVin = null
    }

    fun clear() {
        _ui.value = VinScanUiState.Previewing
        lastDecodeAttemptVin = null
    }
}
