package com.fullthrottlediag.app.feature.live

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.diagnostics.DiagnosticAlert
import com.fullthrottlediag.app.core.diagnostics.DiagnosticRuleEngine
import com.fullthrottlediag.app.core.diagnostics.DiagnosticWorkflowManager
import com.fullthrottlediag.app.core.diagnostics.DtcGroupSuggestions
import com.fullthrottlediag.app.core.diagnostics.WorkflowState
import com.fullthrottlediag.app.core.diagnostics.resolveVehicleLabel
import com.fullthrottlediag.app.core.diagnostics.sessionId
import com.fullthrottlediag.app.core.repository.DiagnosticRepository
import com.fullthrottlediag.app.core.telemetry.FtdTelemetry
import com.fullthrottlediag.app.feature.hub.ALL_PIDS
import com.fullthrottlediag.app.feature.hub.PendingGraphGroupBus
import com.fullthrottlediag.app.feature.hub.PidCategory
import com.fullthrottlediag.app.feature.hub.PidGroup
import com.fullthrottlediag.app.feature.hub.PidGroups
import com.fullthrottlediag.app.feature.hub.availablePidKeys
import com.hoho.android.usbserial.driver.UsbSerialProber
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

private const val FIRST_FRAME_TIMEOUT_MS = 20_000L
private const val LIVE_HISTORY_WINDOW_MS = 60_000L

/** Max frames kept per clip (memory + UI). */
private const val MAX_RECORDED_FRAMES = 2_000

sealed class PidStatus {
    data object Waiting : PidStatus()
    data object Responding : PidStatus()
    data object NoData : PidStatus()
    data object Unsupported : PidStatus()
}

private val MODE_01_PID_BY_KEY: Map<String, String> = mapOf(
    "load" to "04",
    "coolant" to "05",
    "fuelTrim" to "06",
    "ltftBank1" to "07",
    "stftBank2" to "08",
    "ltftBank2" to "09",
    "fuelGauge" to "0A",
    "map" to "0B",
    "rpm" to "0C",
    "speed" to "0D",
    "timing" to "0E",
    "intake" to "0F",
    "maf" to "10",
    "throttle" to "11",
    "o2" to "14",
    "o2DownB1S2" to "15",
    "o2UpB2S1" to "18",
    "o2DownB2S2" to "19",
    "runTime" to "1F",
    "fuelRailVac" to "22",
    "fuelRailGauge" to "23",
    "commandedEgr" to "2C",
    "egrError" to "2D",
    "commandedPurge" to "2E",
    "fuelLevel" to "2F",
    "evapVaporPressure" to "32",
    "barometric" to "33",
    "voltage" to "42",
    "absoluteLoad" to "43",
    "commandedAfr" to "44",
    "relativeThrottle" to "45",
    "ambientTemp" to "46",
    "absoluteThrottleB" to "47",
    "absoluteThrottleC" to "48",
    "accelPedal" to "49",
    "accelPedalD" to "4A",
    "accelPedalF" to "4B",
    "commandedThrottleActuator" to "4C",
    "ethanol" to "52",
    "absoluteEvapVaporPressure" to "53",
    "shortTrimSecondaryB1B3" to "55",
    "longTrimSecondaryB1B3" to "56",
    "shortTrimSecondaryB2B4" to "57",
    "longTrimSecondaryB2B4" to "58",
    "fuelRailAbs" to "59",
    "relativeAccelPedal" to "5A",
    "hybridBatteryLife" to "5B",
    "oilTemp" to "5C",
    "fuelTiming" to "5D",
    "fuelRate" to "5E",
    "driverDemandTorque" to "61",
    "actualEngineTorque" to "62",
    "boostPressureCommanded" to "70",
    "boostPressureActual" to "70",
    "wastegateControl" to "72",
    "exhaustPressure" to "73",
    "turboRpm" to "74",
    "chargeAirCoolerTemp" to "77",
    "dpfTemp" to "7C",
    "throttlePosG" to "8D",
    "hybridBatteryVoltage" to "9A",
    "dieselExhaustFluid" to "9B",
    "cylinderFuelRate" to "A2",
    "transmissionGear" to "A4",
    "odometer" to "A6",
)

fun statusForPidReading(
    pidHex: String?,
    value: Double?,
    supportedMode01Pids: Set<Int>,
    hasFrame: Boolean,
): PidStatus {
    val pid = pidHex?.toIntOrNull(16)
    if (pid != null && supportedMode01Pids.isNotEmpty() && pid !in supportedMode01Pids) {
        return PidStatus.Unsupported
    }
    if (!hasFrame) return PidStatus.Waiting
    return if (value != null) PidStatus.Responding else PidStatus.NoData
}

fun trimFramesToWindow(frames: List<ObdFrame>, windowMs: Long = LIVE_HISTORY_WINDOW_MS): List<ObdFrame> {
    val newest = frames.lastOrNull()?.timestamp ?: return emptyList()
    val cutoff = newest - windowMs
    return frames.filter { it.timestamp >= cutoff }
}

private fun latestPidValues(frame: ObdFrame?): Map<String, Double?> =
    ALL_PIDS.associate { it.key to frame?.let(it::extract) }

private fun pidStatusesForFrame(
    frame: ObdFrame?,
    supportedMode01Pids: Set<Int>,
): Map<String, PidStatus> =
    ALL_PIDS.associate { pid ->
        pid.key to statusForPidReading(
            pidHex = MODE_01_PID_BY_KEY[pid.key],
            value = frame?.let(pid::extract),
            supportedMode01Pids = supportedMode01Pids,
            hasFrame = frame != null,
        )
    }

@HiltViewModel
class LiveDataViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val obdService: ObdBluetoothService,
    private val workflowManager: DiagnosticWorkflowManager,
    private val diagRepo: DiagnosticRepository,
    private val pidPreferences: PidPreferences,
) : ViewModel() {

    private val usbManager get() = appContext.getSystemService(Context.USB_SERVICE) as UsbManager

    /** Visibility state for the LIST view tiles — respects the tech's "Manage PIDs" preset. */
    val pidVisibility: StateFlow<PidVisibilityState> = pidPreferences.state

    fun togglePidVisibility(key: String) = pidPreferences.togglePid(key)
    fun toggleCategoryVisibility(category: PidCategory) = pidPreferences.toggleCategory(category)
    fun resetPidVisibility() = pidPreferences.resetToDefault()
    fun showAllPids() = pidPreferences.showAll()

    val bluetoothState: StateFlow<ObdBluetoothService.BtState> = obdService.state
    val connectError: StateFlow<String?> = obdService.lastError

    /**
     * Year + Make + Model resolved from the workflow manager's sticky vehicle
     * cache. Shown in the Live Data top bar so the tech can confirm at a glance
     * what vehicle the stream belongs to (especially relevant in shop scenarios
     * where multiple cars are queued in the same app session).
     */
    val vehicleLabel: String
        get() = resolveVehicleLabel(workflowManager, diagRepo)

    /** Reactive sticky identified-vehicle stream for the top bar. */
    val identifiedVehicle: StateFlow<com.fullthrottlediag.app.core.diagnostics.IdentifiedVehicle?> =
        workflowManager.identifiedVehicle

    private val _liveFrame = MutableStateFlow<ObdFrame?>(null)
    val liveFrame: StateFlow<ObdFrame?> = _liveFrame.asStateFlow()

    private val _liveValues = MutableStateFlow<Map<String, Double?>>(latestPidValues(null))
    val liveValues: StateFlow<Map<String, Double?>> = _liveValues.asStateFlow()

    private val _pidStatusMap = MutableStateFlow<Map<String, PidStatus>>(pidStatusesForFrame(null, emptySet()))
    val pidStatusMap: StateFlow<Map<String, PidStatus>> = _pidStatusMap.asStateFlow()

    private val _frameHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frameHistory: StateFlow<List<ObdFrame>> = _frameHistory.asStateFlow()

    /**
     * PID keys that have produced at least one non-null reading this session.
     * Used by the LIST view to hide tiles that the ECU never answers — e.g.
     * BOOST CMD on a naturally-aspirated car, DPF TEMP on a gas car, etc.
     *
     * Accumulates monotonically: once a PID has emitted a real value we keep
     * showing it for the rest of the session even if a later frame returns
     * null (transient drop-outs are common over Bluetooth).
     */
    private val _supportedPidKeys = MutableStateFlow<Set<String>>(emptySet())
    val supportedPidKeys: StateFlow<Set<String>> = _supportedPidKeys.asStateFlow()

    /** Phase 2 — DTC-driven graph group suggestion (mirrors DiagnosticHubViewModel). */
    val suggestedGroup: StateFlow<PidGroup?> = combine(
        workflowManager.baselineScan,
        _liveFrame,
    ) { baseline, frame ->
        val dtcs = buildSet {
            baseline?.let {
                addAll(it.dtcStored)
                addAll(it.dtcPending)
                addAll(it.dtcPermanent)
            }
            frame?.dtcCodes?.let { addAll(it) }
        }
        DtcGroupSuggestions.suggest(dtcs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _activeAlerts = MutableStateFlow<List<DiagnosticAlert>>(emptyList())
    val activeAlerts: StateFlow<List<DiagnosticAlert>> = _activeAlerts.asStateFlow()

    private val _dismissedAlertIds = MutableStateFlow<Set<String>>(emptySet())

    private val _loadingTimedOut = MutableStateFlow(false)
    val loadingTimedOut: StateFlow<Boolean> = _loadingTimedOut.asStateFlow()

    // ── Priority hints for intelligent PID ordering ────────────────────────

    val priorityHints: List<String>
        get() {
            val hints = mutableListOf<String>()
            val sid = workflowManager.state.value.sessionId
            if (sid != null) {
                runCatching { diagRepo.getCachedSession(sid) }.getOrNull()?.customerConcern?.let { concern ->
                    concern.split(",", ";", "|").map { it.trim().lowercase() }.filter { it.isNotBlank() }
                        .forEach { hints.add(it) }
                }
            }
            workflowManager.baselineScan.value?.let { scan ->
                (scan.dtcStored + scan.dtcPending + scan.dtcPermanent)
                    .map { it.lowercase() }
                    .forEach { hints.add(it) }
            }
            return hints
        }

    // ── PID selection / graph group ─────────────────────────────────────────

    private val _activeGroup = MutableStateFlow(PidGroups.QUICK_TRIAGE)
    val activeGroup: StateFlow<PidGroup> = _activeGroup.asStateFlow()

    private val _selectedPids = MutableStateFlow(emptySet<String>())
    val selectedPids: StateFlow<Set<String>> = _selectedPids.asStateFlow()

    fun setActiveGroup(groupKey: String) {
        val group = PidGroups.byKey(groupKey) ?: return
        _activeGroup.value = group
    }

    fun selectPidsForGroup(groupKey: String) {
        val group = PidGroups.byKey(groupKey) ?: return
        _activeGroup.value = group
        val knownKeys = ALL_PIDS.map { it.key }.toSet()
        val supportedKeys = _supportedPidKeys.value
        val groupKeys = group.pidKeys
            .filter { it in knownKeys }
            .filter { supportedKeys.isEmpty() || it in supportedKeys }
            .toSet()
        if (groupKeys.isNotEmpty()) {
            _selectedPids.value = groupKeys
            syncGraphPidSelection()
        }
    }

    // ── Recording & Freeze ───────────────────────────────────────────────────

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordedFrames = MutableStateFlow<List<ObdFrame>>(emptyList())
    val recordedFrames: StateFlow<List<ObdFrame>> = _recordedFrames.asStateFlow()

    private val _isFrozen = MutableStateFlow(false)
    val isFrozen: StateFlow<Boolean> = _isFrozen.asStateFlow()

    private val _frozenFrame = MutableStateFlow<ObdFrame?>(null)
    val frozenFrame: StateFlow<ObdFrame?> = _frozenFrame.asStateFlow()

    private val _frozenHistory = MutableStateFlow<List<ObdFrame>>(emptyList())
    val frozenHistory: StateFlow<List<ObdFrame>> = _frozenHistory.asStateFlow()

    // ── Timeline scrubbing ──────────────────────────────────────────────────

    private val _timelinePosition = MutableStateFlow(0)
    val timelinePosition: StateFlow<Int> = _timelinePosition.asStateFlow()

    private val _isTimelineLive = MutableStateFlow(true)
    val isTimelineLive: StateFlow<Boolean> = _isTimelineLive.asStateFlow()

    fun seekTimeline(position: Int) {
        _timelinePosition.value = position
        _isTimelineLive.value = false
    }

    fun returnToLive() {
        _isTimelineLive.value = true
        _timelinePosition.value = (_frameHistory.value.size - 1).coerceAtLeast(0)
    }

    private var collectJob: Job? = null
    private var firstFrameTimeoutJob: Job? = null
    private val loggedAlertIds = mutableSetOf<String>()

    init {
        // Phase 5 — if the Leroy screen routed us here with a suggested graph group,
        // pre-select it so the chart opens on that bundle straight away.
        PendingGraphGroupBus.consume()?.let { selectPidsForGroup(it) }
        if (obdService.state.value == ObdBluetoothService.BtState.Connected) {
            startCollecting()
        }
    }

    fun connect(deviceAddress: String) {
        Timber.tag("ObdBt").i("LiveData connect requested addr=${deviceAddress.takeLast(5)}")
        _liveFrame.value = null
        _liveValues.value = latestPidValues(null)
        _pidStatusMap.value = pidStatusesForFrame(null, obdService.vehicleInfo.value.supportedMode01Pids)
        _loadingTimedOut.value = false
        _supportedPidKeys.value = emptySet()
        loggedAlertIds.clear()
        viewModelScope.launch { obdService.connect(deviceAddress) }
        startCollecting()
    }

    fun disconnect() {
        Timber.tag("ObdBt").i("LiveData disconnect requested")
        cancelFirstFrameTimeout()
        collectJob?.cancel()
        viewModelScope.launch { obdService.disconnect() }
    }

    // ── USB OTG ──────────────────────────────────────────────────────────────

    /**
     * Returns USB serial devices currently recognised by [UsbSerialProber].
     * The Screen calls this to populate the USB device picker and to check
     * whether any USB adapter is plugged in at all before showing the button.
     */
    fun availableUsbDevices(): List<UsbDevice> =
        UsbSerialProber.getDefaultProber().findAllDrivers(usbManager).map { it.device }

    /** True if the system has already granted permission for [device]. */
    fun hasUsbPermission(device: UsbDevice): Boolean =
        usbManager.hasPermission(device)

    /**
     * Connect to a USB OBD adapter. The Screen must have already obtained
     * [UsbManager] permission for [device] before calling this.
     */
    fun connectUsb(device: UsbDevice) {
        Timber.tag("UsbObd").i("connectUsb requested — ${device.productName ?: device.deviceName}")
        _liveFrame.value = null
        _liveValues.value = latestPidValues(null)
        _pidStatusMap.value = pidStatusesForFrame(null, obdService.vehicleInfo.value.supportedMode01Pids)
        _loadingTimedOut.value = false
        _supportedPidKeys.value = emptySet()
        loggedAlertIds.clear()
        viewModelScope.launch { obdService.connectUsb(device) }
        startCollecting()
    }

    fun dismissAlert(alertId: String) {
        _dismissedAlertIds.value = _dismissedAlertIds.value + alertId
    }

    fun clearLoadingTimeout() {
        _loadingTimedOut.value = false
    }

    // ── PID selection ────────────────────────────────────────────────────────

    fun togglePidSelection(pid: String) {
        val current = _selectedPids.value
        _selectedPids.value = if (pid in current) current - pid else current + pid
        syncGraphPidSelection()
    }

    fun selectAllPids() {
        _selectedPids.value = ALL_PIDS.map { it.key }.toSet()
        syncGraphPidSelection()
    }

    fun clearPidSelection() {
        _selectedPids.value = emptySet()
        syncGraphPidSelection()
    }

    // ── Recording ────────────────────────────────────────────────────────────

    fun toggleRecording() {
        if (_isRecording.value) {
            _isRecording.value = false
            Timber.tag("LiveData").i("Recording stopped — ${_recordedFrames.value.size} frames captured")
        } else {
            _recordedFrames.value = emptyList()
            _isRecording.value = true
            Timber.tag("LiveData").i("Recording started")
        }
    }

    /** Clears the in-memory clip from the Live Data screen (next Record starts fresh). */
    fun clearRecordedClip() {
        _recordedFrames.value = emptyList()
        Timber.tag("LiveData").i("Recorded clip cleared")
    }

    // ── Freeze ───────────────────────────────────────────────────────────────

    fun toggleFreeze() {
        if (_isFrozen.value) {
            _isFrozen.value = false
            _frozenFrame.value = null
            _frozenHistory.value = emptyList()
        } else {
            _frozenFrame.value = _liveFrame.value
            _frozenHistory.value = _frameHistory.value.toList()
            _isFrozen.value = true
        }
    }

    // ── Internal ─────────────────────────────────────────────────────────────

    private fun cancelFirstFrameTimeout() {
        firstFrameTimeoutJob?.cancel()
        firstFrameTimeoutJob = null
    }

    private fun scheduleFirstFrameTimeout() {
        cancelFirstFrameTimeout()
        firstFrameTimeoutJob = viewModelScope.launch {
            delay(FIRST_FRAME_TIMEOUT_MS)
            if (_liveFrame.value == null &&
                obdService.state.value == ObdBluetoothService.BtState.Connected
            ) {
                Timber.tag("ObdBt").w("LiveData: no frame within ${FIRST_FRAME_TIMEOUT_MS}ms while Connected")
                _loadingTimedOut.value = true
            }
        }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        _loadingTimedOut.value = false
        scheduleFirstFrameTimeout()
        collectJob = viewModelScope.launch {
            var firstFrame = true
            obdService.frameFlow.collect { frame ->
                cancelFirstFrameTimeout()
                if (firstFrame) {
                    firstFrame = false
                    Timber.tag("ObdBt").i("LiveData first frame — rpm=${frame.rpm} speed=${frame.speed}")
                }

                if (!_isFrozen.value) {
                    _liveFrame.value = frame
                }
                _liveValues.value = latestPidValues(frame)
                _pidStatusMap.value = pidStatusesForFrame(frame, obdService.vehicleInfo.value.supportedMode01Pids)

                val history = trimFramesToWindow(_frameHistory.value + frame)
                _frameHistory.value = history

                // Track which PIDs the ECU answers in this session. Once a PID
                // has reported at least one real value we keep its tile visible
                // for the rest of the session — drop-outs are normal on BT.
                val newlySupported = ALL_PIDS
                    .filter { it.key !in _supportedPidKeys.value && it.extract(frame) != null }
                    .map { it.key }
                if (newlySupported.isNotEmpty()) {
                    _supportedPidKeys.value = _supportedPidKeys.value + newlySupported
                }

                if (_isTimelineLive.value) {
                    _timelinePosition.value = (history.size - 1).coerceAtLeast(0)
                }

                if (_isRecording.value) {
                    _recordedFrames.value = (_recordedFrames.value + frame).takeLast(MAX_RECORDED_FRAMES)
                }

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

    private fun syncGraphPidSelection() {
        obdService.setGraphPidKeys(_selectedPids.value)
    }

    override fun onCleared() {
        Timber.tag("ObdBt").i("LiveDataViewModel cleared — disconnecting")
        cancelFirstFrameTimeout()
        super.onCleared()
        disconnect()
    }
}
