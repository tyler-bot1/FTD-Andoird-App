package com.fullthrottlediag.app.feature.live

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.bt.oem.OemPid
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
import com.fullthrottlediag.app.feature.hub.GroupCategory
import com.fullthrottlediag.app.feature.hub.PendingGraphGroupBus
import com.fullthrottlediag.app.feature.hub.PidCategory
import com.fullthrottlediag.app.feature.hub.PidDescriptor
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

private const val FIRST_FRAME_TIMEOUT_MS = 20_000L

/** Max frames kept per clip (memory + UI). */
private const val MAX_RECORDED_FRAMES = 2_000

/**
 * Safety ceiling for the in-memory session buffer. At ~2 frames/s typical
 * poll cadence this allows ~7 hours of continuous recording before the
 * oldest samples start dropping. Not tied to any display window.
 */
private const val MAX_SESSION_FRAMES = 50_000

enum class GraphTimeRange(val label: String, val windowMs: Long) {
    ONE_MIN("1m", 60_000L),
    FIVE_MIN("5m", 300_000L),
    FIFTEEN_MIN("15m", 900_000L),
    ALL_SESSION("All", Long.MAX_VALUE),
}

sealed class PidStatus {
    data object Waiting : PidStatus()
    data object Responding : PidStatus()
    data object NoData : PidStatus()
    data object Unsupported : PidStatus()
}

enum class PidAuditStatus { Responding, NoData, Unsupported, Waiting }

enum class PidNotDisplayedReason {
    NotSelected, Unsupported, NoResponse, Regressed, OemOnly, None,
}

enum class PidExpectedStatus { Expected, NotEquipped, OemOnly, Unknown }

data class PidAuditEntry(
    val pidKey: String,
    val pidHex: String?,
    val category: PidCategory? = null,
    val requestCount: Int = 0,
    val successCount: Int = 0,
    val failCount: Int = 0,
    val lastValue: Double? = null,
    val lastSuccessTimestamp: Long = 0L,
    val status: PidAuditStatus = PidAuditStatus.Waiting,
    val notDisplayedReason: PidNotDisplayedReason = PidNotDisplayedReason.None,
    val expectedStatus: PidExpectedStatus = PidExpectedStatus.Unknown,
)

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

/** Display-only filter — returns frames within the given millisecond window from the newest sample. */
fun trimFramesToWindow(frames: List<ObdFrame>, windowMs: Long = 60_000L): List<ObdFrame> {
    val newest = frames.lastOrNull()?.timestamp ?: return emptyList()
    val cutoff = newest - windowMs
    return frames.filter { it.timestamp >= cutoff }
}

/** Filters the session buffer to the selected [GraphTimeRange]. Pure function for testability. */
fun filterFramesForDisplay(frames: List<ObdFrame>, range: GraphTimeRange): List<ObdFrame> {
    if (range == GraphTimeRange.ALL_SESSION || frames.isEmpty()) return frames
    val newest = frames.last().timestamp
    val cutoff = newest - range.windowMs
    return frames.filter { it.timestamp >= cutoff }
}

fun orderedLivePids(
    visiblePidKeys: Set<String>,
    descriptors: List<PidDescriptor> = ALL_PIDS,
    liveValues: Map<String, Double?>,
    pidStatusMap: Map<String, PidStatus>,
    activeOnly: Boolean,
    activeOemKeys: Set<String> = emptySet(),
    rejectedOemKeys: Set<String> = emptySet(),
): List<PidDescriptor> {
    val visible = descriptors.filter { pid ->
        if (pid.oemKey != null && pid.oemKey in rejectedOemKeys) return@filter false
        if (pid.category == PidCategory.OemEnhanced) {
            return@filter pid.oemKey != null && pid.oemKey in activeOemKeys
        }
        if (pid.key !in visiblePidKeys) return@filter false
        if (pid.oemKey != null) return@filter pid.oemKey in activeOemKeys
        true
    }
    val filtered = if (activeOnly) {
        visible.filter { liveValues[it.key] != null }
    } else {
        visible
    }
    val originalOrder = descriptors.mapIndexed { index, pid -> pid.key to index }.toMap()
    return filtered.sortedWith(
        compareByDescending<PidDescriptor> { liveValues[it.key] != null }
            .thenBy { pidStatusRank(pidStatusMap[it.key]) }
            .thenBy { originalOrder[it.key] ?: Int.MAX_VALUE },
    )
}

data class LivePidSection(
    val category: PidCategory,
    val pids: List<PidDescriptor>,
)

fun categorizedLivePidSections(
    visiblePidKeys: Set<String>,
    descriptors: List<PidDescriptor> = ALL_PIDS,
    liveValues: Map<String, Double?>,
    pidStatusMap: Map<String, PidStatus>,
    activeOnly: Boolean,
    activeOemKeys: Set<String> = emptySet(),
    rejectedOemKeys: Set<String> = emptySet(),
): List<LivePidSection> {
    val ordered = orderedLivePids(
        visiblePidKeys = visiblePidKeys,
        descriptors = descriptors,
        liveValues = liveValues,
        pidStatusMap = pidStatusMap,
        activeOnly = activeOnly,
        activeOemKeys = activeOemKeys,
        rejectedOemKeys = rejectedOemKeys,
    )
    return PidCategory.values()
        .sortedBy { it.order }
        .mapNotNull { category ->
            val categoryPids = ordered.filter { it.category == category }
            if (categoryPids.isEmpty()) null else LivePidSection(category, categoryPids)
        }
}

data class GraphPresetSection(
    val category: GroupCategory,
    val groups: List<PidGroup>,
)

fun graphPresetSections(groups: List<PidGroup> = PidGroups.ALL): List<GraphPresetSection> =
    GroupCategory.values().mapNotNull { category ->
        val categoryGroups = groups.filter { it.category == category }
        if (categoryGroups.isEmpty()) null else GraphPresetSection(category, categoryGroups)
    }

private fun pidStatusRank(status: PidStatus?): Int = when (status) {
    PidStatus.Responding -> 0
    PidStatus.Waiting -> 1
    PidStatus.NoData -> 2
    PidStatus.Unsupported -> 3
    null -> 4
}

private fun latestPidValues(frame: ObdFrame?): Map<String, Double?> {
    val base = ALL_PIDS.associate { it.key to frame?.let(it::extract) }
    val oem: Map<String, Double?> = frame?.oemValues ?: emptyMap()
    return base + oem
}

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
    val showGraphPidPresets: StateFlow<Boolean> = pidPreferences.showGraphPidPresets

    fun togglePidVisibility(key: String) = pidPreferences.togglePid(key)
    fun toggleCategoryVisibility(category: PidCategory) = pidPreferences.toggleCategory(category)
    fun resetPidVisibility() = pidPreferences.resetToDefault()
    fun showAllPids() = pidPreferences.showAll()
    fun setShowGraphPidPresets(show: Boolean) = pidPreferences.setShowGraphPidPresets(show)

    private val _showActivePidsOnly = MutableStateFlow(false)
    val showActivePidsOnly: StateFlow<Boolean> = _showActivePidsOnly.asStateFlow()

    fun toggleActivePidsOnly() {
        _showActivePidsOnly.value = !_showActivePidsOnly.value
    }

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

    private val _graphTimeRange = MutableStateFlow(GraphTimeRange.FIVE_MIN)
    val graphTimeRange: StateFlow<GraphTimeRange> = _graphTimeRange.asStateFlow()

    private val _chartFrames = MutableStateFlow<List<ObdFrame>>(emptyList())
    val chartFrames: StateFlow<List<ObdFrame>> = _chartFrames.asStateFlow()

    private val _liveStreamStale = MutableStateFlow(false)
    val liveStreamStale: StateFlow<Boolean> = _liveStreamStale.asStateFlow()

    private val _pidAudit = MutableStateFlow<Map<String, PidAuditEntry>>(emptyMap())
    val pidAudit: StateFlow<Map<String, PidAuditEntry>> = _pidAudit.asStateFlow()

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

    /** oemKey strings supported by the active OEM provider. Empty when no provider is active.
     *  Used to filter the OEM tile list — only show tiles whose oemKey is in this set. */
    val activeOemKeys: StateFlow<Set<String>> = obdService.oemStatus
        .map { it.activeOemKeys }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** oemKeys permanently rejected via NRC or repeated NODATA. Tiles for these are hidden. */
    val rejectedOemKeys: StateFlow<Set<String>> = obdService.oemStatus
        .map { it.rejectedOemKeys }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** True while the OEM capability probe is running. UI shows "checking..." placeholder. */
    val oemProbing: StateFlow<Boolean> = obdService.oemStatus
        .map { it.probing }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * OBDb-sourced PidDescriptors synthesized at runtime for any oemKey that doesn't
     * already exist in ALL_PIDS. These cover the ~116 F-150 OBDb commands (and other
     * vehicles) whose oemKey names differ from the static hand-coded list.
     * The extractor reads straight from ObdFrame.oemValues.
     */
    val dynamicOemDescriptors: StateFlow<List<PidDescriptor>> = obdService.oemStatus
        .map { status ->
            val existingKeys = ALL_PIDS.mapNotNull { it.oemKey }.toSet()
            status.activePids
                .filter { it.oemKey !in existingKeys }
                .distinctBy { it.oemKey }
                .map { oem ->
                    PidDescriptor(
                        key = oem.oemKey,
                        label = oem.label.take(30),
                        unit = oem.unit,
                        category = PidCategory.OemEnhanced,
                        oemKey = oem.oemKey,
                        extractor = { frame -> frame.oemValues[oem.oemKey] },
                    )
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * ALL_PIDS merged with any dynamic OBDb descriptors. Use this everywhere instead
     * of ALL_PIDS directly so that OBDb vehicle coverage surfaces as live tiles.
     */
    val allDescriptors: StateFlow<List<PidDescriptor>> = dynamicOemDescriptors
        .map { dynamic -> ALL_PIDS + dynamic }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ALL_PIDS)

    /** Phase 2 — DTC-driven graph group suggestion. Only fires when the current
     *  frame carries active DTCs, and suppresses boost-related suggestions if the
     *  ECU does not advertise boost PIDs (non-turbo vehicle). */
    val suggestedGroup: StateFlow<PidGroup?> = combine(
        workflowManager.baselineScan,
        _liveFrame,
    ) { _, frame ->
        val activeDtcs = frame?.dtcCodes.orEmpty()
        if (activeDtcs.isEmpty()) return@combine null
        val supported = obdService.vehicleInfo.value.supportedMode01Pids
        val boostHexes = setOf(0x70, 0x72, 0x74, 0x77)
        val hasBoostSupport = boostHexes.any { it in supported }
        val suggested = DtcGroupSuggestions.suggest(activeDtcs)
        if (suggested?.key == PidGroups.BOOST.key && !hasBoostSupport) null else suggested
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

    // ── Graph time range ─────────────────────────────────────────────────────

    fun setGraphTimeRange(range: GraphTimeRange) {
        _graphTimeRange.value = range
        _chartFrames.value = filterFramesForDisplay(_frameHistory.value, range)
        if (_isTimelineLive.value) {
            _timelinePosition.value = (_chartFrames.value.size - 1).coerceAtLeast(0)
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
        _timelinePosition.value = (_chartFrames.value.size - 1).coerceAtLeast(0)
    }

    private var collectJob: Job? = null
    private var firstFrameTimeoutJob: Job? = null
    private val loggedAlertIds = mutableSetOf<String>()
    @Volatile private var lastFrameWallClockMs = 0L
    private var collectorGeneration = 0

    init {
        // Phase 5 — if the Leroy screen routed us here with a suggested graph group,
        // pre-select it so the chart opens on that bundle straight away.
        PendingGraphGroupBus.consume()?.let { selectPidsForGroup(it) }
        // Ensure the poll service always has a non-empty PID set to prioritise.
        // If no group was injected by the navigation bus, default to QUICK_TRIAGE.
        if (_selectedPids.value.isEmpty()) {
            Timber.tag("LiveDataVM").i("No pending graph group — defaulting to QUICK_TRIAGE")
            selectPidsForGroup(PidGroups.QUICK_TRIAGE.key)
        }
        if (obdService.state.value == ObdBluetoothService.BtState.Connected) {
            startCollecting()
        }
        viewModelScope.launch {
            obdService.state.collect { state ->
                if (state == ObdBluetoothService.BtState.Disconnected ||
                    state == ObdBluetoothService.BtState.Error
                ) {
                    resetSessionHistory()
                    _liveFrame.value = null
                    _liveValues.value = latestPidValues(null)
                    _pidStatusMap.value = pidStatusesForFrame(null, emptySet())
                }
            }
        }
        // Stale-stream watchdog — flags UI when connected but no frames arrive
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val lastMs = lastFrameWallClockMs
                if (lastMs > 0L &&
                    obdService.state.value == ObdBluetoothService.BtState.Connected &&
                    !_isFrozen.value
                ) {
                    val elapsed = System.currentTimeMillis() - lastMs
                    val wasStale = _liveStreamStale.value
                    _liveStreamStale.value = elapsed > 2_000L
                    if (!wasStale && _liveStreamStale.value) {
                        Timber.tag("LiveDataStream").w(
                            "Stream stale: no frame for ${elapsed}ms while Connected"
                        )
                    }
                } else if (lastMs == 0L || obdService.state.value != ObdBluetoothService.BtState.Connected) {
                    _liveStreamStale.value = false
                }
            }
        }
    }

    fun connect(deviceAddress: String) {
        Timber.tag("ObdBt").i("LiveData connect requested addr=${deviceAddress.takeLast(5)}")
        resetSessionHistory()
        _liveFrame.value = null
        _liveValues.value = latestPidValues(null)
        _pidStatusMap.value = pidStatusesForFrame(null, obdService.vehicleInfo.value.supportedMode01Pids)
        _loadingTimedOut.value = false
        _supportedPidKeys.value = emptySet()
        loggedAlertIds.clear()
        syncGraphPidSelection()
        viewModelScope.launch { obdService.connect(deviceAddress) }
        startCollecting()
    }

    fun disconnect() {
        Timber.tag("ObdBt").i("LiveData disconnect requested")
        cancelFirstFrameTimeout()
        collectJob?.cancel()
        resetSessionHistory()
        _liveFrame.value = null
        _liveValues.value = latestPidValues(null)
        _pidStatusMap.value = pidStatusesForFrame(null, emptySet())
        _supportedPidKeys.value = emptySet()
        _activeAlerts.value = emptyList()
        loggedAlertIds.clear()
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
        resetSessionHistory()
        _liveFrame.value = null
        _liveValues.value = latestPidValues(null)
        _pidStatusMap.value = pidStatusesForFrame(null, obdService.vehicleInfo.value.supportedMode01Pids)
        _loadingTimedOut.value = false
        _supportedPidKeys.value = emptySet()
        loggedAlertIds.clear()
        syncGraphPidSelection()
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

    fun selectAllInCategory(category: PidCategory) {
        val keys = ALL_PIDS.filter { it.category == category }.map { it.key }.toSet()
        _selectedPids.value = _selectedPids.value + keys
        syncGraphPidSelection()
    }

    fun clearCategorySelection(category: PidCategory) {
        val keys = ALL_PIDS.filter { it.category == category }.map { it.key }.toSet()
        _selectedPids.value = _selectedPids.value - keys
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
            _frozenHistory.value = _chartFrames.value.toList()
            _isFrozen.value = true
        }
    }

    // ── Internal ─────────────────────────────────────────────────────────────

    private fun cancelFirstFrameTimeout() {
        firstFrameTimeoutJob?.cancel()
        firstFrameTimeoutJob = null
    }

    private fun resetSessionHistory() {
        val wasNonEmpty = _frameHistory.value.isNotEmpty()
        _frameHistory.value = emptyList()
        _chartFrames.value = emptyList()
        _pidAudit.value = emptyMap()
        _timelinePosition.value = 0
        _isTimelineLive.value = true
        _isFrozen.value = false
        _frozenFrame.value = null
        _frozenHistory.value = emptyList()
        _liveStreamStale.value = false
        lastFrameWallClockMs = 0L
        if (wasNonEmpty) {
            Timber.tag("LiveDataStream").w("Session buffer cleared (resetSessionHistory)")
        }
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
        val prevJob = collectJob
        collectJob?.cancel()
        val gen = ++collectorGeneration
        if (prevJob != null) {
            Timber.tag("LiveDataStream").i("Collector restarted — generation=$gen")
        }
        _loadingTimedOut.value = false
        _liveStreamStale.value = false
        scheduleFirstFrameTimeout()
        collectJob = viewModelScope.launch {
            var firstFrame = true
            var lastTimestamp = 0L
            var frameCount = 0
            val nullSelectedPids = mutableSetOf<String>()   // selected PIDs currently returning null
            obdService.frameFlow.collect { frame ->
                cancelFirstFrameTimeout()
                val wallNow = System.currentTimeMillis()
                frameCount++

                if (firstFrame) {
                    firstFrame = false
                    Timber.tag("ObdBt").i("LiveData first frame — rpm=${frame.rpm} speed=${frame.speed}")
                }

                // Timestamp regression check
                if (lastTimestamp > 0L && frame.timestamp < lastTimestamp) {
                    Timber.tag("LiveDataStream").w(
                        "Timestamp regression: frame=${frame.timestamp} prev=$lastTimestamp " +
                                "delta=${frame.timestamp - lastTimestamp}ms"
                    )
                }

                // Inter-frame gap warning
                val prevWall = lastFrameWallClockMs
                if (prevWall > 0L) {
                    val dtMs = wallNow - prevWall
                    if (dtMs > 2_000L && obdService.state.value == ObdBluetoothService.BtState.Connected) {
                        Timber.tag("LiveDataStream").w(
                            "Frame gap: dtMs=$dtMs gen=$gen bufferSize=${_frameHistory.value.size} " +
                                    "btState=${obdService.state.value}"
                        )
                    }
                }

                lastTimestamp = frame.timestamp
                lastFrameWallClockMs = wallNow
                _liveStreamStale.value = false

                if (!_isFrozen.value) {
                    _liveFrame.value = frame
                }
                _liveValues.value = latestPidValues(frame)
                _pidStatusMap.value = pidStatusesForFrame(frame, obdService.vehicleInfo.value.supportedMode01Pids)

                // Selected-PID reconciliation — log when expected PIDs are missing
                val selectedKeys = _selectedPids.value
                if (selectedKeys.isNotEmpty()) {
                    val pidDescMap = ALL_PIDS.associateBy { it.key }
                    val nowNull = selectedKeys.filter { key ->
                        val desc = pidDescMap[key]
                        desc != null && desc.extract(frame) == null
                    }.toSet()
                    val newlyMissing = nowNull - nullSelectedPids
                    val nowRecovered = nullSelectedPids - nowNull
                    if (newlyMissing.isNotEmpty()) {
                        Timber.tag("PidData").w(
                            "Selected PIDs now missing — expected data but got null: " +
                            newlyMissing.joinToString(", ")
                        )
                    }
                    if (nowRecovered.isNotEmpty()) {
                        Timber.tag("PidData").i(
                            "Selected PIDs recovered — data returned: " +
                            nowRecovered.joinToString(", ")
                        )
                    }
                    nullSelectedPids.clear()
                    nullSelectedPids.addAll(nowNull)
                    if (frameCount % 20 == 0 && nullSelectedPids.isNotEmpty()) {
                        Timber.tag("PidData").w(
                            "PID gap summary (frame $frameCount) — " +
                            "${nullSelectedPids.size}/${selectedKeys.size} selected PIDs still null: " +
                            nullSelectedPids.joinToString(", ")
                        )
                    }
                }

                // Update per-PID audit entries
                val supported01 = obdService.vehicleInfo.value.supportedMode01Pids
                val auditSnapshot = _pidAudit.value.toMutableMap()
                for (pid in ALL_PIDS) {
                    val hex = MODE_01_PID_BY_KEY[pid.key]
                    val prev = auditSnapshot[pid.key] ?: PidAuditEntry(pidKey = pid.key, pidHex = hex, category = pid.category)
                    val value = pid.extract(frame)
                    val pidInt = hex?.toIntOrNull(16)
                    val isUnsupported = pidInt != null && supported01.isNotEmpty() && pidInt !in supported01

                    val expectedSt = when {
                        supported01.isEmpty() -> PidExpectedStatus.Unknown
                        pidInt != null && pidInt in supported01 -> PidExpectedStatus.Expected
                        pidInt != null -> PidExpectedStatus.NotEquipped
                        else -> PidExpectedStatus.OemOnly
                    }
                    val newReq = prev.requestCount + 1
                    val newSuccess = if (value != null) prev.successCount + 1 else prev.successCount
                    val newFail = if (value == null && !isUnsupported) prev.failCount + 1 else prev.failCount
                    val newStatus = when {
                        isUnsupported -> PidAuditStatus.Unsupported
                        value != null -> PidAuditStatus.Responding
                        prev.successCount > 0 -> PidAuditStatus.NoData
                        else -> PidAuditStatus.Waiting
                    }
                    val notShown = when {
                        isUnsupported -> PidNotDisplayedReason.Unsupported
                        pid.key !in selectedKeys -> PidNotDisplayedReason.NotSelected
                        expectedSt == PidExpectedStatus.OemOnly && value == null -> PidNotDisplayedReason.OemOnly
                        value == null && prev.successCount > 0 -> PidNotDisplayedReason.Regressed
                        value == null && prev.successCount == 0 -> PidNotDisplayedReason.NoResponse
                        else -> PidNotDisplayedReason.None
                    }
                    auditSnapshot[pid.key] = prev.copy(
                        pidHex = hex,
                        category = pid.category,
                        requestCount = newReq,
                        successCount = newSuccess,
                        failCount = newFail,
                        lastValue = value ?: prev.lastValue,
                        lastSuccessTimestamp = if (value != null) frame.timestamp else prev.lastSuccessTimestamp,
                        status = newStatus,
                        notDisplayedReason = notShown,
                        expectedStatus = expectedSt,
                    )
                }
                _pidAudit.value = auditSnapshot

                // Append to full session buffer (never trim on store)
                val newBuffer = _frameHistory.value + frame
                _frameHistory.value = if (newBuffer.size > MAX_SESSION_FRAMES) {
                    newBuffer.takeLast(MAX_SESSION_FRAMES)
                } else {
                    newBuffer
                }

                // Derive display-filtered chart frames
                val displayFrames = filterFramesForDisplay(_frameHistory.value, _graphTimeRange.value)
                _chartFrames.value = displayFrames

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
                    _timelinePosition.value = (displayFrames.size - 1).coerceAtLeast(0)
                }

                if (_isRecording.value) {
                    _recordedFrames.value = (_recordedFrames.value + frame).takeLast(MAX_RECORDED_FRAMES)
                }

                // Use a fixed recent window for rule evaluation (independent of display range)
                val recentForRules = trimFramesToWindow(_frameHistory.value)
                val (alerts, _) = DiagnosticRuleEngine.evaluate(frame, recentForRules)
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

                // Periodic diagnostic summary
                if (frameCount % 20 == 0) {
                    val sid = workflowManager.state.value.sessionId
                    Timber.tag("LiveDataStream").i(
                        "stream gen=$gen sessionId=$sid bufferSize=${_frameHistory.value.size} " +
                                "displaySize=${displayFrames.size} range=${_graphTimeRange.value.label} " +
                                "btState=${obdService.state.value} frameTs=${frame.timestamp}"
                    )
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
