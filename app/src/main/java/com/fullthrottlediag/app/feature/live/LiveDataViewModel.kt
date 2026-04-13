package com.fullthrottlediag.app.feature.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.diagnostics.DiagnosticAlert
import com.fullthrottlediag.app.core.diagnostics.DiagnosticRuleEngine
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class LiveDataViewModel @Inject constructor(
    private val obdService: ObdBluetoothService,
) : ViewModel() {

    val bluetoothState: StateFlow<ObdBluetoothService.BtState> = obdService.state
    val connectError: StateFlow<String?> = obdService.lastError

    private val _liveFrame = MutableStateFlow<ObdFrame?>(null)
    val liveFrame: StateFlow<ObdFrame?> = _liveFrame.asStateFlow()

    private val _frameHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frameHistory: StateFlow<List<ObdFrame>> = _frameHistory.asStateFlow()

    private val _activeAlerts = MutableStateFlow<List<DiagnosticAlert>>(emptyList())
    val activeAlerts: StateFlow<List<DiagnosticAlert>> = _activeAlerts.asStateFlow()

    private val _dismissedAlertIds = MutableStateFlow<Set<String>>(emptySet())

    private var collectJob: Job? = null
    private val loggedAlertIds = mutableSetOf<String>()

    fun connect(deviceAddress: String) {
        Timber.tag("ObdBt").i("LiveData connect requested addr=${deviceAddress.takeLast(5)}")
        _liveFrame.value = null
        loggedAlertIds.clear()
        viewModelScope.launch { obdService.connect(deviceAddress) }
        startCollecting()
    }

    fun disconnect() {
        Timber.tag("ObdBt").i("LiveData disconnect requested")
        collectJob?.cancel()
        viewModelScope.launch { obdService.disconnect() }
    }

    fun dismissAlert(alertId: String) {
        _dismissedAlertIds.value = _dismissedAlertIds.value + alertId
    }

    private fun startCollecting() {
        collectJob?.cancel()
        collectJob = viewModelScope.launch {
            var firstFrame = true
            obdService.frameFlow.collect { frame ->
                if (firstFrame) {
                    firstFrame = false
                    Timber.tag("ObdBt").i("LiveData first frame — rpm=${frame.rpm} speed=${frame.speed}")
                }
                _liveFrame.value = frame
                val history = (_frameHistory.value + frame).takeLast(100)
                _frameHistory.value = history

                val (alerts, _) = DiagnosticRuleEngine.evaluate(frame, history)
                val dismissed = _dismissedAlertIds.value
                _activeAlerts.value = alerts.filter { it.id !in dismissed }

                alerts.forEach { alert ->
                    if (alert.id !in loggedAlertIds) {
                        loggedAlertIds.add(alert.id)
                        Timber.tag("Diag").w("Alert triggered: ${alert.id} — ${alert.title}")
                        FtdTelemetry.log(
                            FtdTelemetry.SEVERITY_WARN, "Diag",
                            "Rule alert: ${alert.title} — ${alert.message}",
                            attributes = mapOf("alert_id" to alert.id, "severity" to alert.severity.name),
                        )
                    }
                }
            }
        }
    }

    override fun onCleared() {
        Timber.tag("ObdBt").i("LiveDataViewModel cleared — disconnecting")
        super.onCleared()
        disconnect()
    }
}
