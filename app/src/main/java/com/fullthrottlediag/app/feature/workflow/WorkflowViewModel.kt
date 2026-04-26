package com.fullthrottlediag.app.feature.workflow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.bt.toAddReadingRequest
import com.fullthrottlediag.app.core.diagnostics.BaselineScanSnapshot
import com.fullthrottlediag.app.core.diagnostics.DataQualityFilter
import com.fullthrottlediag.app.core.diagnostics.DiagnosticAlert
import com.fullthrottlediag.app.core.diagnostics.DiagnosticFact
import com.fullthrottlediag.app.core.diagnostics.DiagnosticFeatureSet
import com.fullthrottlediag.app.core.diagnostics.DiagnosticRuleEngine
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.diagnostics.EngineeredFeaturesCalculator
import com.fullthrottlediag.app.core.diagnostics.OperatingStateClassifier
import com.fullthrottlediag.app.core.diagnostics.WorkflowState
import com.fullthrottlediag.app.core.diagnostics.sessionId
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.util.FtdResult
import dagger.hilt.android.lifecycle.HiltViewModel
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
class WorkflowViewModel @Inject constructor(
    private val workflowManager: DiagnosticWorkflowManager,
    private val obdService: ObdBluetoothService,
    private val diagRepo: DiagnosticRepository,
) : ViewModel() {

    val workflowState: StateFlow<WorkflowState> = workflowManager.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkflowState.Idle)

    val baselineScan: StateFlow<BaselineScanSnapshot?> = workflowManager.baselineScan
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val btState: StateFlow<ObdBluetoothService.BtState> = obdService.state

    private val _liveFrame = MutableStateFlow<ObdFrame?>(null)
    val liveFrame: StateFlow<ObdFrame?> = _liveFrame.asStateFlow()

    private val _frameHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frameHistory: StateFlow<List<ObdFrame>> = _frameHistory.asStateFlow()

    private val _activeAlerts = MutableStateFlow<List<DiagnosticAlert>>(emptyList())
    val activeAlerts: StateFlow<List<DiagnosticAlert>> = _activeAlerts.asStateFlow()

    private val _operatingState = MutableStateFlow("unknown")
    val operatingState: StateFlow<String> = _operatingState.asStateFlow()

    private val _dataQuality = MutableStateFlow<DataQualityFilter.QualityResult?>(null)
    val dataQuality: StateFlow<DataQualityFilter.QualityResult?> = _dataQuality.asStateFlow()

    private val _featureSet = MutableStateFlow<DiagnosticFeatureSet?>(null)
    val featureSet: StateFlow<DiagnosticFeatureSet?> = _featureSet.asStateFlow()

    private val _diagnosticFacts = MutableStateFlow<List<DiagnosticFact>>(emptyList())
    val diagnosticFacts: StateFlow<List<DiagnosticFact>> = _diagnosticFacts.asStateFlow()

    private val _operatingStateHistory = MutableStateFlow<List<String>>(emptyList())
    val operatingStateHistory: StateFlow<List<String>> = _operatingStateHistory.asStateFlow()

    private var recordingJob: Job? = null
    private var lastPostAt = 0L

    init {
        viewModelScope.launch {
            workflowManager.resumeToLiveDataIfSessionStillActive()
            startFrameCollectionIfWorkflowNeedsFrames()
        }
    }

    /** After navigation back to Diagnostics, OBD may still be connected — resume frame collection. */
    private fun startFrameCollectionIfWorkflowNeedsFrames() {
        val ws = workflowManager.state.value
        val needsFrames = ws is WorkflowState.LiveDataActive ||
            ws is WorkflowState.AiAnalysisRunning ||
            ws is WorkflowState.InitialScanRunning
        if (needsFrames && obdService.state.value == ObdBluetoothService.BtState.Connected) {
            startCollecting()
        }
    }

    fun connectAdapter(address: String = "") {
        viewModelScope.launch { obdService.connect(address) }
        startCollecting()
    }

    fun disconnectAdapter() {
        recordingJob?.cancel()
        viewModelScope.launch { obdService.disconnect() }
    }

    fun confirmVehicle(make: String, model: String, year: Int, vin: String?) {
        workflowManager.confirmVehicle(make, model, year, vin)
    }

    fun endSession() {
        recordingJob?.cancel()
        workflowManager.endSession()
    }

    fun closeSession() {
        workflowManager.closeSession()
    }

    fun returnToIdle() {
        recordingJob?.cancel()
        _liveFrame.value = null
        _frameHistory.value = emptyList()
        _activeAlerts.value = emptyList()
        workflowManager.returnToIdle()
    }

    fun retryConnection() {
        workflowManager.retryConnection()
    }

    private fun startCollecting() {
        recordingJob?.cancel()
        recordingJob = viewModelScope.launch {
            obdService.frameFlow.collect { frame ->
                _liveFrame.value = frame
                val history = (_frameHistory.value + frame).takeLast(100)
                _frameHistory.value = history

                val opState = OperatingStateClassifier.classify(
                    frame, history, workflowManager.currentSessionStartMs,
                )
                _operatingState.value = opState

                val opHistory = (_operatingStateHistory.value + opState).takeLast(100)
                _operatingStateHistory.value = opHistory

                val quality = DataQualityFilter.evaluate(frame, history)
                _dataQuality.value = quality

                val features = EngineeredFeaturesCalculator.compute(history, opHistory)
                _featureSet.value = features

                val (alerts, facts) = DiagnosticRuleEngine.evaluate(
                    frame, history, features, opState,
                )
                _activeAlerts.value = alerts
                _diagnosticFacts.value = facts

                val sessionId = workflowState.value.sessionId
                if (sessionId != null) {
                    val now = System.currentTimeMillis()
                    if (now - lastPostAt >= READING_POST_INTERVAL_MS) {
                        lastPostAt = now
                        val readiness = baselineScan.value?.readinessMonitors
                        when (diagRepo.addReading(sessionId, frame.toAddReadingRequest(readiness))) {
                            is FtdResult.Success -> workflowManager.onReadingPosted()
                            is FtdResult.Error -> Timber.tag("Workflow").w("addReading failed")
                            else -> {}
                        }
                    }
                }
            }
        }
    }

    override fun onCleared() {
        recordingJob?.cancel()
        super.onCleared()
    }
}
