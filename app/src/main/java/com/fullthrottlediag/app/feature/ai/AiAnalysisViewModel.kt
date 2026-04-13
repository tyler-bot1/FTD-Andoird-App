package com.fullthrottlediag.app.feature.ai

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.model.StreamAnalysisRequest
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class AiAnalysisViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val diagRepo: DiagnosticRepository,
    private val obdService: ObdBluetoothService,
) : ViewModel() {

    private val sessionId: Int = savedStateHandle.get<Int>("sessionId")
        ?: error("sessionId required")

    private val _streamedText = MutableStateFlow("")
    val streamedText: StateFlow<String> = _streamedText.asStateFlow()

    private val _streaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _streaming.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var streamJob: Job? = null

    fun startStream() {
        if (_streaming.value) return
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            _streaming.value = true
            _error.value = null
            _streamedText.value = ""
            try {
                val req = buildLiveSnapshotRequest()
                diagRepo.streamAnalysis(sessionId, req).collect { token ->
                    _streamedText.value += token
                }
                when (val r = diagRepo.getSession(sessionId)) {
                    is FtdResult.Success -> Timber.tag("AiAnalysis").i("session refreshed id=$sessionId")
                    is FtdResult.Error -> Timber.tag("AiAnalysis").w("post-stream refresh: ${r.message}")
                    else -> {}
                }
            } catch (e: Exception) {
                Timber.tag("AiAnalysis").e(e, "stream failed")
                _error.value = e.message ?: "Stream failed"
            } finally {
                _streaming.value = false
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    private fun buildLiveSnapshotRequest(): StreamAnalysisRequest {
        if (obdService.state.value != ObdBluetoothService.BtState.Connected) {
            return StreamAnalysisRequest()
        }
        val frame = obdService.frameFlow.replayCache.lastOrNull()
            ?: return StreamAnalysisRequest()
        return StreamAnalysisRequest(
            currentRpm = frame.rpm,
            currentSpeed = frame.speed,
            currentCoolantTemp = frame.coolantTemp,
            currentVoltage = frame.voltage,
            currentDtcCodes = frame.dtcCodes,
        )
    }
}
