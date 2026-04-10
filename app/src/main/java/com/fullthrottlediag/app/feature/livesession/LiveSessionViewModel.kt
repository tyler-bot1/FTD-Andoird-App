package com.fullthrottlediag.app.feature.livesession

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.core.api.TuningAdvisorStreamClient
import com.fullthrottlediag.app.core.collaboration.CollaborationController
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.NhtsaRecallResult
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LiveSessionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val diagnosticRepository: DiagnosticRepository,
    private val api: FtdApiService,
    private val tuningStream: TuningAdvisorStreamClient,
    private val collaborationController: CollaborationController,
) : ViewModel() {

    val sessionId: Int = savedStateHandle.get<Int>("sessionId")!!

    private val _session = MutableStateFlow<DiagnosticSession?>(null)
    val session: StateFlow<DiagnosticSession?> = _session.asStateFlow()

    private val _recalls = MutableStateFlow<NhtsaRecallResult?>(null)
    val recalls: StateFlow<NhtsaRecallResult?> = _recalls.asStateFlow()

    private val _tuningText = MutableStateFlow("")
    val tuningText: StateFlow<String> = _tuningText.asStateFlow()

    private val _tuningLoading = MutableStateFlow(false)
    val tuningLoading: StateFlow<Boolean> = _tuningLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val collaboration = collaborationController.state

    init {
        collaborationController.activate(sessionId)
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            when (val r = diagnosticRepository.getSession(sessionId)) {
                is FtdResult.Success -> {
                    _session.value = r.data
                    loadRecalls(r.data)
                }
                is FtdResult.Error -> _error.value = r.message
                else -> {}
            }
        }
    }

    private suspend fun loadRecalls(s: DiagnosticSession) {
        val year = s.vehicleYear ?: return
        val make = s.vehicleMake ?: return
        val model = s.vehicleModel ?: return
        try {
            val res = api.nhtsaRecalls(make = make, model = model, year = year)
            if (res.isSuccessful) _recalls.value = res.body()
        } catch (_: Exception) { }
    }

    fun runTuningAdvisor() {
        viewModelScope.launch {
            _tuningLoading.value = true
            _tuningText.value = ""
            tuningStream.stream(
                sessionId = sessionId,
                onChunk = { chunk -> _tuningText.value += chunk },
                onDone = { _tuningLoading.value = false },
                onError = { msg ->
                    _error.value = msg
                    _tuningLoading.value = false
                },
            )
        }
    }

    fun clearError() {
        _error.value = null
    }

    override fun onCleared() {
        super.onCleared()
        collaborationController.deactivate()
    }
}
