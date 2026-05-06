package com.fullthrottlediag.app.feature.live

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.MockObdConfig
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.diagnostics.AlertSeverity
import com.fullthrottlediag.app.core.diagnostics.DiagnosticAlert
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.feature.hub.ALL_PIDS
import com.fullthrottlediag.app.feature.hub.PidCategory
import com.fullthrottlediag.app.feature.hub.PidDescriptor
import com.fullthrottlediag.app.feature.hub.PidGroup
import com.fullthrottlediag.app.feature.hub.PidGroups
import com.fullthrottlediag.app.feature.hub.SessionTimeline
import com.fullthrottlediag.app.feature.hub.pidsInCategory
import com.fullthrottlediag.app.ui.components.ChartSeries
import com.fullthrottlediag.app.ui.components.FtdLineChart
import com.fullthrottlediag.app.ui.components.MockDataBanner
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.components.LeroyIcon
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray800
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdTeal
import com.fullthrottlediag.app.ui.theme.FtdWarning
import timber.log.Timber

private enum class LiveViewMode { LIST, GRAPH, AUDIT }

/** Wall-clock span of a captured clip (first → last frame). */
private fun clipDurationLabel(frames: List<ObdFrame>): String {
    if (frames.size < 2) return ""
    val ms = frames.last().timestamp - frames.first().timestamp
    if (ms <= 0L) return ""
    val totalSec = ms / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return if (m > 0L) "${m}m ${s}s" else "${s}s"
}

/**
 * Fixed per-PID color so each parameter renders with the same color across the LIST grid,
 * the combined chart, and the per-parameter sparklines.
 */
private val PID_COLORS: Map<String, Color> = mapOf(
    "rpm"          to Color(0xFF31D8F0),
    "speed"        to Color(0xFF06B6D4),
    "coolant"      to Color(0xFF3B82F6),
    "load"         to FtdWarning,
    "throttle"     to Color(0xFFF97316),
    "voltage"      to FtdSuccess,
    "o2"           to Color(0xFF8B5CF6),
    "fuelTrim"     to Color(0xFFEC4899),
    "ltftBank1"    to Color(0xFFD946EF),
    "stftBank2"    to Color(0xFFF43F5E),
    "ltftBank2"    to Color(0xFFFB7185),
    "maf"          to FtdTeal,
    "intake"       to FtdError,
    "map"          to Color(0xFF84CC16),
    "timing"       to Color(0xFF6366F1),
    "oilTemp"      to Color(0xFFF59E0B),
    "fuelLevel"    to Color(0xFF22D3EE),
    "fuelRate"     to Color(0xFFA78BFA),
    "accelPedal"   to Color(0xFFFB923C),
    "commandedEgr" to Color(0xFF14B8A6),
    "ambientTemp"  to Color(0xFF60A5FA),
    "barometric"   to Color(0xFF34D399),
    "runTime"      to Color(0xFF9CA3AF),
)

private fun colorForPid(key: String): Color = PID_COLORS[key] ?: FtdGray400

/**
 * Map of `ObdFrame` field names (used in [DiagnosticAlert.relatedPids]) to their
 * corresponding [PidDescriptor.key] in [ALL_PIDS]. Used to highlight KPI tiles
 * whose sensor is implicated in an active rule engine alert.
 */
private val ALERT_PID_TO_KEY: Map<String, String> = mapOf(
    "rpm"           to "rpm",
    "speed"         to "speed",
    "coolantTemp"   to "coolant",
    "intakeTemp"    to "intake",
    "throttlePos"   to "throttle",
    "mafRate"       to "maf",
    "o2Voltage"     to "o2",
    "fuelTrim"      to "fuelTrim",
    "engineLoad"    to "load",
    "fuelPressure"  to "map",
    "voltage"       to "voltage",
    "ltftBank1"     to "ltftBank1",
    "stftBank2"     to "stftBank2",
    "ltftBank2"     to "ltftBank2",
    "timingAdvance" to "timing",
    "oilTemp"       to "oilTemp",
    "fuelLevel"     to "fuelLevel",
    "fuelRate"      to "fuelRate",
    "accelPedal"    to "accelPedal",
    "commandedEgr"  to "commandedEgr",
    "ambientTemp"   to "ambientTemp",
    "barometric"    to "barometric",
    "runTime"       to "runTime",
)

/**
 * Returns the worst [AlertSeverity] for any active alert that implicates the given
 * PID key, or null if no alert applies. CRITICAL > WARNING > INFO.
 */
private fun severityForPid(pidKey: String, alerts: List<DiagnosticAlert>): AlertSeverity? {
    var worst: AlertSeverity? = null
    for (alert in alerts) {
        val matches = alert.relatedPids.any { ALERT_PID_TO_KEY[it] == pidKey }
        if (!matches) continue
        when (alert.severity) {
            AlertSeverity.CRITICAL -> return AlertSeverity.CRITICAL
            AlertSeverity.WARNING -> if (worst != AlertSeverity.CRITICAL) worst = AlertSeverity.WARNING
            AlertSeverity.INFO -> if (worst == null) worst = AlertSeverity.INFO
        }
    }
    return worst
}

private fun colorForSeverity(severity: AlertSeverity): Color = when (severity) {
    AlertSeverity.CRITICAL -> FtdError
    AlertSeverity.WARNING -> FtdWarning
    AlertSeverity.INFO -> FtdInfo
}

private val tileTimeFormatter by lazy {
    java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
}

private fun formatTileTime(ts: Long): String = tileTimeFormatter.format(java.util.Date(ts))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveDataScreen(
    onBack: () -> Unit = {},
    onAnalyzeNow: () -> Unit = {},
    viewModel: LiveDataViewModel = hiltViewModel(),
) {
    TrackScreen("live_data")
    val context = LocalContext.current
    val btState by viewModel.bluetoothState.collectAsState()
    val frame by viewModel.liveFrame.collectAsState()
    val liveValues by viewModel.liveValues.collectAsState()
    val pidStatusMap by viewModel.pidStatusMap.collectAsState()
    val history by viewModel.frameHistory.collectAsState()
    val alerts by viewModel.activeAlerts.collectAsState()
    val connectError by viewModel.connectError.collectAsState()
    val loadingTimedOut by viewModel.loadingTimedOut.collectAsState()
    val selectedPids by viewModel.selectedPids.collectAsState()
    val activeGroup by viewModel.activeGroup.collectAsState()
    val suggestedGroup by viewModel.suggestedGroup.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val isFrozen by viewModel.isFrozen.collectAsState()
    val frozenFrame by viewModel.frozenFrame.collectAsState()
    val frozenHistory by viewModel.frozenHistory.collectAsState()
    val recordedFrames by viewModel.recordedFrames.collectAsState()
    val timelinePosition by viewModel.timelinePosition.collectAsState()
    val isTimelineLive by viewModel.isTimelineLive.collectAsState()
    val pidVisibility by viewModel.pidVisibility.collectAsState()
    val supportedPidKeys by viewModel.supportedPidKeys.collectAsState()
    val identifiedVehicle by viewModel.identifiedVehicle.collectAsState()
    val showActivePidsOnly by viewModel.showActivePidsOnly.collectAsState()
    val showGraphPidPresets by viewModel.showGraphPidPresets.collectAsState()
    val chartFrames by viewModel.chartFrames.collectAsState()
    val graphTimeRange by viewModel.graphTimeRange.collectAsState()
    val liveStreamStale by viewModel.liveStreamStale.collectAsState()
    val pidAudit by viewModel.pidAudit.collectAsState()
    val activeOemKeys by viewModel.activeOemKeys.collectAsState()
    val allDescriptors by viewModel.allDescriptors.collectAsState()
    val currentVehicleLabel = remember(identifiedVehicle) {
        viewModel.vehicleLabel.takeIf { it.isNotBlank() }
    }

    var permissionHint by remember { mutableStateOf<String?>(null) }
    var isGraphFullscreen by remember { mutableStateOf(false) }

    val api31BtPermissions = remember {
        arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
        )
    }

    fun allApi31BtGranted(): Boolean =
        api31BtPermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    val btConnectLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.all { it }) {
            permissionHint = null
            viewModel.connect("")
        } else {
            Timber.tag("ObdBt").w("User denied one or more Bluetooth runtime permissions from Live Data")
            permissionHint =
                "Allow both Bluetooth connect and scan (Nearby devices). Tap Connect again, or enable them in App info \u2192 Permissions."
        }
    }

    fun tryConnect() {
        if (MockObdConfig.enabled) {
            permissionHint = null
            viewModel.connect("")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (allApi31BtGranted()) {
                permissionHint = null
                viewModel.connect("")
            } else {
                btConnectLauncher.launch(api31BtPermissions)
            }
        } else {
            permissionHint = null
            viewModel.connect("")
        }
    }

    Scaffold(
        topBar = {
            if (!isGraphFullscreen) {
                TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Canvas(Modifier.size(8.dp)) {
                                val dotColor = when (btState) {
                                    ObdBluetoothService.BtState.Connected -> FtdOrange
                                    ObdBluetoothService.BtState.Connecting,
                                    ObdBluetoothService.BtState.Handshaking -> FtdAmber
                                    else -> FtdGray400
                                }
                                drawCircle(color = dotColor, radius = size.minDimension / 2)
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Live Data",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = FtdGray100,
                                ),
                            )
                        }
                        Text(
                            buildString {
                                append(currentVehicleLabel ?: "PARAMETER STREAM")
                                if (history.isNotEmpty()) append("  \u00B7  ${history.size} SAMPLES")
                                if (isRecording) append("  \u00B7  REC ${recordedFrames.size}")
                                if (!isRecording && recordedFrames.isNotEmpty()) {
                                    append("  \u00B7  CLIP ${recordedFrames.size}")
                                    val span = if (recordedFrames.size >= 2) clipDurationLabel(recordedFrames) else ""
                                    if (span.isNotEmpty()) append(" ($span)")
                                }
                                if (isFrozen) append("  \u00B7  FROZEN")
                            },
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = FtdGray100)
                    }
                },
                actions = {},
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FtdGray950,
                    titleContentColor = FtdGray100,
                ),
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = if (isGraphFullscreen) 0.dp else 12.dp),
        ) {
            if (!isGraphFullscreen) {
                MockDataBanner()

                permissionHint?.let { hint ->
                    Text(
                        hint,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                    )
                }
                val err = connectError
                if (btState == ObdBluetoothService.BtState.Error && !err.isNullOrBlank()) {
                    Text(
                        err,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                    )
                }

                ConnectionBar(
                    state = btState,
                    onConnect = { tryConnect() },
                    onDisconnect = { viewModel.disconnect() },
                )

                Spacer(Modifier.height(4.dp))
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (btState) {
                    ObdBluetoothService.BtState.Handshaking -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "Initializing adapter and reading stored codes\u2026",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    ObdBluetoothService.BtState.Connected -> {
                        val displayFrame = if (isFrozen) frozenFrame else frame
                        if (displayFrame != null) {
                            val displayHistory = if (isFrozen && frozenHistory.isNotEmpty()) frozenHistory else history
                            val displayChartFrames = if (isFrozen && frozenHistory.isNotEmpty()) frozenHistory else chartFrames
                            val graphHistory = displayChartFrames
                            val showGraphTimeline = true
                            val savedClipFrames = if (!isRecording && recordedFrames.isNotEmpty()) {
                                recordedFrames.size
                            } else {
                                0
                            }
                            val clipDurationText =
                                if (!isRecording && recordedFrames.size >= 2) {
                                    clipDurationLabel(recordedFrames)
                                } else {
                                    ""
                                }
                            LiveDataWorkflow(
                                frame = displayFrame,
                                history = displayHistory,
                                graphHistory = graphHistory,
                                showGraphTimeline = showGraphTimeline,
                                alerts = alerts,
                                selectedPids = selectedPids,
                                liveValues = liveValues,
                                pidStatusMap = pidStatusMap,
                                activeGroup = activeGroup,
                                suggestedGroup = suggestedGroup,
                                showActivePidsOnly = showActivePidsOnly,
                                showGraphPidPresets = showGraphPidPresets,
                                supportedPidKeys = supportedPidKeys,
                                vehicleLabel = currentVehicleLabel ?: "2014 Ford F-150",
                                isRecording = isRecording,
                                isFrozen = isFrozen,
                                recordedFrameCount = recordedFrames.size,
                                savedClipFrameCount = savedClipFrames,
                                clipDurationText = clipDurationText,
                                timelinePosition = timelinePosition,
                                isTimelineLive = isTimelineLive,
                                graphTimeRange = graphTimeRange,
                                liveStreamStale = liveStreamStale,
                                visiblePidKeys = pidVisibility.visiblePidKeys,
                                onDismissAlert = { viewModel.dismissAlert(it) },
                                onTogglePid = { viewModel.togglePidSelection(it) },
                                onSelectGroup = { viewModel.selectPidsForGroup(it) },
                                onToggleRecording = { viewModel.toggleRecording() },
                                onToggleFreeze = { viewModel.toggleFreeze() },
                                onClearRecordedClip = { viewModel.clearRecordedClip() },
                                onSeekTimeline = { viewModel.seekTimeline(it) },
                                onReturnToLive = { viewModel.returnToLive() },
                                onAnalyzeNow = onAnalyzeNow,
                                onTogglePidVisibility = { viewModel.togglePidVisibility(it) },
                                onToggleCategoryVisibility = { viewModel.toggleCategoryVisibility(it) },
                                onResetPidVisibility = { viewModel.resetPidVisibility() },
                                onShowAllPids = { viewModel.showAllPids() },
                                onToggleActivePidsOnly = { viewModel.toggleActivePidsOnly() },
                                onSetShowGraphPidPresets = { viewModel.setShowGraphPidPresets(it) },
                                onSetGraphTimeRange = { viewModel.setGraphTimeRange(it) },
                                onSelectAllInCategory = { viewModel.selectAllInCategory(it) },
                                onClearCategorySelection = { viewModel.clearCategorySelection(it) },
                                pidAudit = pidAudit,
                                supportedPidCount = 0,
                                activeOemKeys = activeOemKeys,
                                allDescriptors = allDescriptors,
                                isFullscreen = isGraphFullscreen,
                                onFullscreenChange = { isGraphFullscreen = it },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (loadingTimedOut) {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    "No live sensor data yet",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "The link is connected but no samples arrived. Try Connect again.",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = {
                                    viewModel.clearLoadingTimeout()
                                    tryConnect()
                                }) { Text("Retry connection") }
                            }
                        } else {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "Starting live updates\u2026",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                                )
                            }
                        }
                    }
                    ObdBluetoothService.BtState.Connecting -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Opening Bluetooth link\u2026",
                                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            )
                        }
                    }
                    ObdBluetoothService.BtState.Disconnected -> {
                        DisconnectedPanel(
                            modifier = Modifier.align(Alignment.Center).padding(16.dp),
                            onConnectBluetooth = { tryConnect() },
                            onConnectUsb = { device -> viewModel.connectUsb(device) },
                            viewModel = viewModel,
                        )
                    }
                    ObdBluetoothService.BtState.Error -> {
                        Text(
                            "Connection error. Fix the message above if shown, then tap Connect to retry.",
                            modifier = Modifier.align(Alignment.Center).padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

// ─── Disconnected state panel ─────────────────────────────────────────────────

private const val ACTION_USB_PERMISSION = "com.fullthrottlediag.app.USB_PERMISSION"

/**
 * Shown when the adapter is disconnected. Offers both Bluetooth (existing) and
 * USB OTG (new) paths. The USB section only appears when at least one supported
 * USB serial adapter is plugged in.
 */
@Composable
private fun DisconnectedPanel(
    onConnectBluetooth: () -> Unit,
    onConnectUsb: (UsbDevice) -> Unit,
    viewModel: LiveDataViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager

    // Refresh device list on each composition (plug/unplug handled via recompose).
    val usbDevices = remember { viewModel.availableUsbDevices() }

    // BroadcastReceiver that listens for the USB permission result.
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != ACTION_USB_PERMISSION) return
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                if (granted && device != null) {
                    onConnectUsb(device)
                }
            }
        }
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Connect an OBD-II adapter to start streaming live data.",
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            textAlign = TextAlign.Center,
        )

        // Bluetooth connect (existing path — button in ConnectionBar triggers tryConnect,
        // this label just provides context).
        Text(
            "Tap \u2018Connect\u2019 in the bar above for a paired Bluetooth adapter.",
            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            textAlign = TextAlign.Center,
        )

        if (usbDevices.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                "USB OTG adapter detected:",
                style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.primary),
            )
            usbDevices.forEach { device ->
                val label = device.productName?.takeIf { it.isNotBlank() }
                    ?: "USB OBD Adapter (vid=${device.vendorId})"
                Button(
                    onClick = {
                        if (viewModel.hasUsbPermission(device)) {
                            onConnectUsb(device)
                        } else {
                            val pi = PendingIntent.getBroadcast(
                                context, 0,
                                Intent(ACTION_USB_PERMISSION).setPackage(context.packageName),
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            )
                            usbManager.requestPermission(device, pi)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Icon(Icons.Filled.Usb, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(label)
                }
            }
        }
    }
}

// ─── Main live data workflow content ─────────────────────────────────────────

@Composable
private fun LiveDataWorkflow(
    frame: ObdFrame,
    history: List<ObdFrame>,
    graphHistory: List<ObdFrame>,
    showGraphTimeline: Boolean,
    alerts: List<DiagnosticAlert>,
    selectedPids: Set<String>,
    liveValues: Map<String, Double?>,
    pidStatusMap: Map<String, PidStatus>,
    activeGroup: com.fullthrottlediag.app.feature.hub.PidGroup,
    suggestedGroup: com.fullthrottlediag.app.feature.hub.PidGroup?,
    showActivePidsOnly: Boolean,
    showGraphPidPresets: Boolean,
    supportedPidKeys: Set<String>,
    vehicleLabel: String,
    isRecording: Boolean,
    isFrozen: Boolean,
    recordedFrameCount: Int,
    savedClipFrameCount: Int,
    clipDurationText: String,
    timelinePosition: Int,
    isTimelineLive: Boolean,
    graphTimeRange: GraphTimeRange = GraphTimeRange.FIVE_MIN,
    liveStreamStale: Boolean = false,
    visiblePidKeys: Set<String>,
    onDismissAlert: (String) -> Unit,
    onTogglePid: (String) -> Unit,
    onSelectGroup: (String) -> Unit,
    onToggleRecording: () -> Unit,
    onToggleFreeze: () -> Unit,
    onClearRecordedClip: () -> Unit,
    onSeekTimeline: (Int) -> Unit,
    onReturnToLive: () -> Unit,
    onAnalyzeNow: () -> Unit,
    onTogglePidVisibility: (String) -> Unit,
    onToggleCategoryVisibility: (PidCategory) -> Unit,
    onResetPidVisibility: () -> Unit,
    onShowAllPids: () -> Unit,
    onToggleActivePidsOnly: () -> Unit,
    onSetShowGraphPidPresets: (Boolean) -> Unit,
    onSetGraphTimeRange: (GraphTimeRange) -> Unit = {},
    onSelectAllInCategory: (PidCategory) -> Unit = {},
    onClearCategorySelection: (PidCategory) -> Unit = {},
    pidAudit: Map<String, PidAuditEntry> = emptyMap(),
    supportedPidCount: Int = 0,
    activeOemKeys: Set<String> = emptySet(),
    allDescriptors: List<PidDescriptor> = ALL_PIDS,
    isFullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var viewMode by remember { mutableStateOf(LiveViewMode.LIST) }
    var showManageSheet by remember { mutableStateOf(false) }
    var showCoverageSheet by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        if (!isFullscreen) {
            ControlBar(
                viewMode = viewMode,
                onViewModeChange = { viewMode = it; onFullscreenChange(false) },
                isRecording = isRecording,
                isFrozen = isFrozen,
                recordedFrameCount = recordedFrameCount,
                savedClipFrameCount = savedClipFrameCount,
                clipDurationText = clipDurationText,
                onToggleRecording = onToggleRecording,
                onToggleFreeze = onToggleFreeze,
                onClearRecordedClip = onClearRecordedClip,
                graphFullscreen = isFullscreen,
                onToggleFullscreen = { onFullscreenChange(!isFullscreen) },
            )

            Spacer(Modifier.height(4.dp))
        }

        Box(modifier = Modifier.weight(1f)) {
            when (viewMode) {
                LiveViewMode.LIST -> {
                    PidGridView(
                        frame = frame,
                        alerts = alerts,
                        visiblePidKeys = visiblePidKeys,
                        selectedPids = selectedPids,
                        liveValues = liveValues,
                        pidStatusMap = pidStatusMap,
                        showActivePidsOnly = showActivePidsOnly,
                        activeOemKeys = activeOemKeys,
                        allDescriptors = allDescriptors,
                        onDismissAlert = onDismissAlert,
                        onRequestManagePids = { showManageSheet = true },
                        onRequestCoverage = { showCoverageSheet = true },
                        onToggleCategory = onToggleCategoryVisibility,
                        onToggleGraphPid = onTogglePid,
                        onToggleActivePidsOnly = onToggleActivePidsOnly,
                        onSelectAllInCategory = onSelectAllInCategory,
                        onClearCategorySelection = onClearCategorySelection,
                    )
                }
                LiveViewMode.GRAPH -> {
                    PidGraphView(
                        history = graphHistory,
                        showSessionTimeline = showGraphTimeline,
                        selectedPids = selectedPids,
                        visiblePidKeys = visiblePidKeys,
                        liveValues = liveValues,
                        activeGroup = activeGroup,
                        suggestedGroup = suggestedGroup,
                        showGraphPidPresets = showGraphPidPresets,
                        alerts = alerts,
                        graphTimeRange = graphTimeRange,
                        liveStreamStale = liveStreamStale,
                        allDescriptors = allDescriptors,
                        onTogglePid = onTogglePid,
                        onSelectGroup = onSelectGroup,
                        onSetShowGraphPidPresets = onSetShowGraphPidPresets,
                        onSetGraphTimeRange = onSetGraphTimeRange,
                        timelinePosition = timelinePosition,
                        isTimelineLive = isTimelineLive,
                        onSeekTimeline = onSeekTimeline,
                        onReturnToLive = onReturnToLive,
                        isFullscreen = isFullscreen,
                        onToggleFullscreen = { onFullscreenChange(!isFullscreen) },
                    )
                }
                LiveViewMode.AUDIT -> {
                    PidAuditPanel(pidAudit = pidAudit, selectedPids = selectedPids)
                }
            }

            if (!isFullscreen) {
                Button(
                    onClick = onAnalyzeNow,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    LeroyIcon(size = 20.dp, tint = FtdGray100)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Analyze with Leroy",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }

    if (showManageSheet) {
        ManagePidsSheet(
            visiblePidKeys = visiblePidKeys,
            onDismiss = { showManageSheet = false },
            onTogglePid = onTogglePidVisibility,
            onToggleCategory = onToggleCategoryVisibility,
            onReset = onResetPidVisibility,
            onShowAll = onShowAllPids,
            showGraphPidPresets = showGraphPidPresets,
            onSetShowGraphPidPresets = onSetShowGraphPidPresets,
        )
    }

    if (showCoverageSheet) {
        PidCoverageSheet(
            vehicleLabel = vehicleLabel,
            supportedPidKeys = supportedPidKeys,
            onDismiss = { showCoverageSheet = false },
        )
    }
}

// ─── Control bar ─────────────────────────────────────────────────────────────

@Composable
private fun ControlBar(
    viewMode: LiveViewMode,
    onViewModeChange: (LiveViewMode) -> Unit,
    isRecording: Boolean,
    isFrozen: Boolean,
    recordedFrameCount: Int,
    savedClipFrameCount: Int,
    clipDurationText: String,
    onToggleRecording: () -> Unit,
    onToggleFreeze: () -> Unit,
    onClearRecordedClip: () -> Unit,
    graphFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Surface(
                onClick = { onViewModeChange(LiveViewMode.LIST) },
                shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp),
                color = if (viewMode == LiveViewMode.LIST) FtdOrange else FtdCardBg,
                border = BorderStroke(1.dp, if (viewMode == LiveViewMode.LIST) FtdOrange else FtdBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (viewMode == LiveViewMode.LIST) FtdGray950 else FtdGray400,
                    )
                    Text(
                        "LIST",
                        style = FtdHudTileLabel.copy(
                            color = if (viewMode == LiveViewMode.LIST) FtdGray950 else FtdGray400,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
            Surface(
                onClick = { onViewModeChange(LiveViewMode.GRAPH) },
                shape = RoundedCornerShape(0.dp),
                color = if (viewMode == LiveViewMode.GRAPH) FtdOrange else FtdCardBg,
                border = BorderStroke(1.dp, if (viewMode == LiveViewMode.GRAPH) FtdOrange else FtdBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (viewMode == LiveViewMode.GRAPH) FtdGray950 else FtdGray400,
                    )
                    Text(
                        "GRAPH",
                        style = FtdHudTileLabel.copy(
                            color = if (viewMode == LiveViewMode.GRAPH) FtdGray950 else FtdGray400,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
            Surface(
                onClick = { onViewModeChange(LiveViewMode.AUDIT) },
                shape = RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp),
                color = if (viewMode == LiveViewMode.AUDIT) FtdOrange else FtdCardBg,
                border = BorderStroke(1.dp, if (viewMode == LiveViewMode.AUDIT) FtdOrange else FtdBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Filled.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (viewMode == LiveViewMode.AUDIT) FtdGray950 else FtdGray400,
                    )
                    Text(
                        "AUDIT",
                        style = FtdHudTileLabel.copy(
                            color = if (viewMode == LiveViewMode.AUDIT) FtdGray950 else FtdGray400,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    if (graphFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = if (graphFullscreen) "Exit fullscreen" else "Fullscreen",
                    tint = if (graphFullscreen) FtdOrange else FtdGray400,
                    modifier = Modifier.size(22.dp),
                )
            }
            Surface(
                onClick = onToggleRecording,
                shape = RoundedCornerShape(16.dp),
                color = if (isRecording) FtdError.copy(alpha = 0.2f) else FtdGray800,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        if (isRecording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                        contentDescription = null,
                        tint = if (isRecording) FtdError else FtdGray400,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        if (isRecording) "Stop" else "Record",
                        style = FtdHudTileLabel.copy(
                            color = if (isRecording) FtdError else FtdGray400,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }

            Surface(
                onClick = onToggleFreeze,
                shape = RoundedCornerShape(16.dp),
                color = if (isFrozen) FtdInfo.copy(alpha = 0.2f) else FtdGray800,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Filled.AcUnit,
                        contentDescription = null,
                        tint = if (isFrozen) FtdInfo else FtdGray400,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        if (isFrozen) "Unfreeze" else "Freeze",
                        style = FtdHudTileLabel.copy(
                            color = if (isFrozen) FtdInfo else FtdGray400,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }
    }

    if (isRecording) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(4.dp),
            color = FtdError.copy(alpha = 0.1f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Canvas(Modifier.size(6.dp)) {
                    drawCircle(color = FtdError, radius = size.minDimension / 2)
                }
                Text(
                    "RECORDING  \u00B7  $recordedFrameCount frames",
                    style = FtdHudTileLabel.copy(color = FtdError, fontWeight = FontWeight.Bold),
                )
            }
        }
    }

    if (isFrozen) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(4.dp),
            color = FtdInfo.copy(alpha = 0.1f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.AcUnit, contentDescription = null, tint = FtdInfo, modifier = Modifier.size(12.dp))
                Text(
                    "DISPLAY FROZEN \u2014 data continues in background",
                    style = FtdHudTileLabel.copy(color = FtdInfo, fontWeight = FontWeight.Bold),
                )
            }
        }
    }

    if (!isRecording && savedClipFrameCount > 0) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(4.dp),
            color = FtdOrange.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, FtdOrange.copy(alpha = 0.35f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "CLIP SAVED \u00B7  $savedClipFrameCount frames",
                        style = FtdHudTileLabel.copy(color = FtdOrange, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        buildString {
                            append("In-memory capture on this screen")
                            if (clipDurationText.isNotEmpty()) {
                                append(" \u00B7  span ")
                                append(clipDurationText)
                            }
                            append(". Start Record again to replace it.")
                        },
                        style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
                    )
                }
                TextButton(onClick = onClearRecordedClip) {
                    Text("Clear", style = MaterialTheme.typography.labelMedium.copy(color = FtdGray100))
                }
            }
        }
    }
}

// ─── PID List View ───────────────────────────────────────────────────────────

@Composable
private fun PidGridView(
    frame: ObdFrame,
    alerts: List<DiagnosticAlert>,
    visiblePidKeys: Set<String>,
    selectedPids: Set<String>,
    liveValues: Map<String, Double?>,
    pidStatusMap: Map<String, PidStatus>,
    showActivePidsOnly: Boolean,
    activeOemKeys: Set<String> = emptySet(),
    allDescriptors: List<PidDescriptor> = ALL_PIDS,
    onDismissAlert: (String) -> Unit,
    onRequestManagePids: () -> Unit,
    onRequestCoverage: () -> Unit,
    onToggleCategory: (PidCategory) -> Unit,
    onToggleGraphPid: (String) -> Unit,
    onToggleActivePidsOnly: () -> Unit,
    onSelectAllInCategory: (PidCategory) -> Unit = {},
    onClearCategorySelection: (PidCategory) -> Unit = {},
) {
    val pidSections = remember(visiblePidKeys, liveValues, pidStatusMap, showActivePidsOnly, activeOemKeys, allDescriptors) {
        categorizedLivePidSections(
            visiblePidKeys = visiblePidKeys,
            descriptors = allDescriptors,
            liveValues = liveValues,
            pidStatusMap = pidStatusMap,
            activeOnly = showActivePidsOnly,
            activeOemKeys = activeOemKeys,
        )
    }
    val visibleGridCount = pidSections.sumOf { it.pids.size }
    val hiddenCount = allDescriptors.size - visiblePidKeys.size

    Column(modifier = Modifier.fillMaxSize()) {
        if (alerts.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                alerts.forEach { alert ->
                    AlertBanner(alert = alert, onDismiss = { onDismissAlert(alert.id) })
                }
            }
        }

        if (frame.dtcCodes.isNotEmpty()) {
            DtcBadgeRow(codes = frame.dtcCodes)
            Spacer(Modifier.height(6.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "PARAMETERS",
                    style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                )
                Text(
                    buildString {
                        append("Updated ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.MEDIUM).format(frame.timestamp)}")
                        if (showActivePidsOnly) append(" · active only")
                    },
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PidHeaderChip(
                    label = "ACTIVE ONLY",
                    active = showActivePidsOnly,
                    onClick = onToggleActivePidsOnly,
                )
                PidHeaderChip(
                    label = "COVERAGE",
                    active = false,
                    onClick = onRequestCoverage,
                )
                PidHeaderChip(
                    label = "MANAGE · ${visiblePidKeys.size}/${allDescriptors.size}",
                    active = false,
                    onClick = onRequestManagePids,
                )
            }
        }
        HorizontalDivider(color = FtdBorder)
        Spacer(Modifier.height(6.dp))

        if (pidSections.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = FtdGray400)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (showActivePidsOnly) "No active parameters yet" else "No parameters are visible",
                    style = MaterialTheme.typography.titleSmall.copy(color = FtdGray100, fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (showActivePidsOnly) {
                        "Turn off Active Only to see waiting and no-data PIDs."
                    } else {
                        "Tap Manage PIDs to pick what to show."
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = if (showActivePidsOnly) onToggleActivePidsOnly else onRequestManagePids,
                    colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
                ) { Text(if (showActivePidsOnly) "Show all visible PIDs" else "Manage PIDs") }
            }
            return
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            pidSections.forEach { section ->
                item(
                    key = "category-${section.category.name}",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    val catPidKeys = allDescriptors.filter { it.category == section.category }.map { it.key }.toSet()
                    val catSelectedCount = catPidKeys.count { it in selectedPids }
                    PidGridCategoryHeader(
                        category = section.category,
                        visibleCount = section.pids.size,
                        selectedCount = catSelectedCount,
                        totalCount = catPidKeys.size,
                        onSelectAll = { onSelectAllInCategory(section.category) },
                        onClear = { onClearCategorySelection(section.category) },
                    )
                }
                gridItems(section.pids, key = { "tile-${it.key}" }) { pid ->
                    val value = liveValues[pid.key]
                    val status = pidStatusMap[pid.key] ?: PidStatus.Waiting
                    val severity = severityForPid(pid.key, alerts)
                    PidGridTile(
                        pid = pid,
                        value = value,
                        status = status,
                        selectedForGraph = pid.key in selectedPids,
                        alertSeverity = severity,
                        onToggleGraph = { onToggleGraphPid(pid.key) },
                    )
                }
            }
            if (hiddenCount > 0 && !showActivePidsOnly) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        onClick = onRequestManagePids,
                        shape = RoundedCornerShape(6.dp),
                        color = FtdCardBg,
                        border = BorderStroke(1.dp, FtdBorder),
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = null, tint = FtdGray400, modifier = Modifier.size(16.dp))
                            Text(
                                "$hiddenCount more parameter${if (hiddenCount == 1) "" else "s"} hidden",
                                style = FtdHudTileLabel.copy(color = FtdGray400, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "$visibleGridCount shown",
                                style = FtdHudTileLabel.copy(color = FtdGray400),
                            )
                            Text("Show", style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PidGridCategoryHeader(
    category: PidCategory,
    visibleCount: Int,
    selectedCount: Int = 0,
    totalCount: Int = 0,
    onSelectAll: () -> Unit = {},
    onClear: () -> Unit = {},
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        color = FtdGray950,
        border = BorderStroke(1.dp, FtdBorder.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(Modifier.size(7.dp)) {
                drawCircle(color = colorForPidCategory(category), radius = size.minDimension / 2)
            }
            Text(
                category.label.uppercase(),
                style = FtdHudTileLabel.copy(
                    color = colorForPidCategory(category),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                ),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "$selectedCount/$totalCount",
                style = FtdHudTileLabel.copy(color = FtdGray400, fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
            )
            Surface(
                onClick = onSelectAll,
                shape = RoundedCornerShape(4.dp),
                color = if (selectedCount < totalCount) FtdCyan.copy(alpha = 0.15f) else FtdGray800,
                border = BorderStroke(1.dp, if (selectedCount < totalCount) FtdCyan else FtdBorder),
            ) {
                Text(
                    "All",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = FtdHudTileLabel.copy(
                        color = if (selectedCount < totalCount) FtdCyan else FtdGray400,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                    ),
                )
            }
            if (selectedCount > 0) {
                Surface(
                    onClick = onClear,
                    shape = RoundedCornerShape(4.dp),
                    color = FtdError.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, FtdError.copy(alpha = 0.5f)),
                ) {
                    Text(
                        "Clear",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = FtdHudTileLabel.copy(
                            color = FtdError,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun PidHeaderChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) FtdOrange else FtdCardBg,
        border = BorderStroke(1.dp, if (active) FtdOrange else FtdBorder),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            style = FtdHudTileLabel.copy(
                color = if (active) FtdGray950 else FtdAmber,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun PidGridTile(
    pid: PidDescriptor,
    value: Double?,
    status: PidStatus,
    selectedForGraph: Boolean,
    alertSeverity: AlertSeverity?,
    onToggleGraph: () -> Unit,
) {
    val unitSystem = com.fullthrottlediag.app.core.units.LocalUnitSystem.current
    val display = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
        value = value,
        sourceUnit = pid.unit,
        system = unitSystem,
        pressureKind = pid.pressureKind,
    )
    val color = colorForPid(pid.key)
    val severityColor = alertSeverity?.let { colorForSeverity(it) }
    val canToggleGraph = status != PidStatus.Unsupported || selectedForGraph
    val statusText = display.value?.let { "${formatPidValue(it)} ${display.unit}" } ?: when (status) {
        PidStatus.Unsupported -> "Unsupported"
        PidStatus.NoData -> "No data"
        PidStatus.Waiting -> "Waiting"
        PidStatus.Responding -> "No data"
    }
    val statusColor = when {
        display.value != null -> color
        status == PidStatus.NoData -> FtdAmber
        else -> FtdGray400
    }

    Surface(
        onClick = { if (canToggleGraph) onToggleGraph() },
        modifier = Modifier.fillMaxWidth().height(112.dp),
        shape = RoundedCornerShape(10.dp),
        color = when {
            selectedForGraph -> color.copy(alpha = 0.14f)
            alertSeverity != null -> colorForSeverity(alertSeverity).copy(alpha = 0.08f)
            else -> FtdCardBg
        },
        border = BorderStroke(
            if (selectedForGraph || alertSeverity != null) 2.dp else 1.dp,
            when {
                selectedForGraph -> color
                alertSeverity != null -> severityColor ?: FtdBorder
                else -> FtdBorder
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Canvas(Modifier.size(8.dp)) {
                    drawCircle(color = color, radius = size.minDimension / 2)
                }
                Text(
                    pid.label,
                    style = FtdHudTileLabel.copy(color = color, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selectedForGraph) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "Selected for graph", tint = color, modifier = Modifier.size(16.dp))
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    display.value?.let { formatPidValue(it) } ?: "--",
                    style = MaterialTheme.typography.displaySmall.copy(
                        color = if (display.value != null) FtdGray100 else FtdGray400,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 34.sp,
                        lineHeight = 36.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    display.unit.ifBlank { "unitless" },
                    style = FtdHudTileLabel.copy(color = FtdGray400, fontFamily = FontFamily.Monospace),
                    maxLines = 1,
                )
                Text(
                    statusText,
                    style = FtdHudTileLabel.copy(color = statusColor, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PidListView(
    frame: ObdFrame,
    alerts: List<DiagnosticAlert>,
    visiblePidKeys: Set<String>,
    selectedPids: Set<String>,
    liveValues: Map<String, Double?>,
    pidStatusMap: Map<String, PidStatus>,
    onDismissAlert: (String) -> Unit,
    onRequestManagePids: () -> Unit,
    onToggleCategory: (PidCategory) -> Unit,
    onToggleGraphPid: (String) -> Unit,
) {
    // Build ordered, visible-only buckets once per visibility change (cheap: ALL_PIDS is ~90 entries).
    val visibleByCategory: List<Pair<PidCategory, List<PidDescriptor>>> = remember(visiblePidKeys) {
        PidCategory.values()
            .sortedBy { it.order }
            .map { cat -> cat to pidsInCategory(cat).filter { it.key in visiblePidKeys } }
            .filter { (_, pids) -> pids.isNotEmpty() }
    }
    val hiddenCount = ALL_PIDS.size - visiblePidKeys.size

    Column(modifier = Modifier.fillMaxSize()) {
        if (alerts.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                alerts.forEach { alert ->
                    AlertBanner(alert = alert, onDismiss = { onDismissAlert(alert.id) })
                }
            }
        }

        if (frame.dtcCodes.isNotEmpty()) {
            DtcBadgeRow(codes = frame.dtcCodes)
            Spacer(Modifier.height(6.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "PARAMETERS",
                    style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                )
                Text(
                    "Updated ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.MEDIUM).format(frame.timestamp)}",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
            }
            Surface(
                onClick = onRequestManagePids,
                shape = RoundedCornerShape(6.dp),
                color = FtdCardBg,
                border = BorderStroke(1.dp, FtdBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Filled.Tune,
                        contentDescription = null,
                        tint = FtdAmber,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        buildString {
                            append("MANAGE PIDS")
                            append(" · ${visiblePidKeys.size}/${ALL_PIDS.size}")
                        },
                        style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                    )
                }
            }
        }
        HorizontalDivider(color = FtdBorder)
        Spacer(Modifier.height(6.dp))

        if (visibleByCategory.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = FtdGray400)
                Spacer(Modifier.height(8.dp))
                Text(
                    "No parameters are visible",
                    style = MaterialTheme.typography.titleSmall.copy(color = FtdGray100, fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tap Manage PIDs to pick what to show.",
                    style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onRequestManagePids,
                    colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
                ) { Text("Manage PIDs") }
            }
            return
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            visibleByCategory.forEach { (category, pids) ->
                val totalInCategory = pidsInCategory(category).size
                item(
                    key = "hdr-${category.name}",
                ) {
                    CategoryHeaderRow(
                        category = category,
                        visibleInCategory = pids.size,
                        totalInCategory = totalInCategory,
                        onToggleCategory = onToggleCategory,
                    )
                }
                items(pids, key = { "row-${it.key}" }) { pid ->
                    val value = liveValues[pid.key]
                    val status = pidStatusMap[pid.key] ?: PidStatus.Waiting
                    val severity = severityForPid(pid.key, alerts)
                    PidListRow(
                        pid = pid,
                        value = value,
                        status = status,
                        selectedForGraph = pid.key in selectedPids,
                        alertSeverity = severity,
                        onToggleGraph = { onToggleGraphPid(pid.key) },
                    )
                }
            }
            if (hiddenCount > 0) {
                item(
                    key = "hdr-hidden-footer",
                ) {
                    Surface(
                        onClick = onRequestManagePids,
                        shape = RoundedCornerShape(6.dp),
                        color = FtdCardBg,
                        border = BorderStroke(1.dp, FtdBorder),
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Filled.Visibility,
                                contentDescription = null,
                                tint = FtdGray400,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                "$hiddenCount more parameter${if (hiddenCount == 1) "" else "s"} hidden",
                                style = FtdHudTileLabel.copy(color = FtdGray400, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "Show",
                                style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PidListRow(
    pid: PidDescriptor,
    value: Double?,
    status: PidStatus,
    selectedForGraph: Boolean,
    alertSeverity: AlertSeverity?,
    onToggleGraph: () -> Unit,
) {
    val unitSystem = com.fullthrottlediag.app.core.units.LocalUnitSystem.current
    val display = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
        value = value,
        sourceUnit = pid.unit,
        system = unitSystem,
        pressureKind = pid.pressureKind,
    )
    val displayUnit = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
        value = 0.0,
        sourceUnit = pid.unit,
        system = unitSystem,
        pressureKind = pid.pressureKind,
    ).unit
    val color = colorForPid(pid.key)
    val severityColor = alertSeverity?.let { colorForSeverity(it) }
    val canToggleGraph = status != PidStatus.Unsupported || selectedForGraph
    val valueText = display.value?.let { "${formatPidValue(it)} ${display.unit}" }
    val statusText = valueText ?: when (status) {
        PidStatus.Unsupported -> "Unsupported"
        PidStatus.NoData -> "No data"
        PidStatus.Waiting -> "Waiting"
        PidStatus.Responding -> "No data"
    }
    val statusColor = when {
        display.value != null -> FtdGray100
        status == PidStatus.Unsupported -> FtdGray400
        status == PidStatus.NoData -> FtdAmber
        else -> FtdGray400
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = if (alertSeverity != null) {
            colorForSeverity(alertSeverity).copy(alpha = 0.08f)
        } else {
            FtdCardBg
        },
        border = BorderStroke(if (alertSeverity != null) 2.dp else 1.dp, severityColor ?: FtdBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Canvas(Modifier.size(8.dp)) {
                drawCircle(color = color, radius = size.minDimension / 2)
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        pid.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = color,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (alertSeverity != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when (alertSeverity) {
                                AlertSeverity.CRITICAL -> "CRITICAL"
                                AlertSeverity.WARNING -> "WARN"
                                AlertSeverity.INFO -> "INFO"
                            },
                            style = FtdHudTileLabel.copy(
                                color = severityColor ?: FtdGray400,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    displayUnit.ifBlank { "unitless" },
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = FtdGray400,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
            }
            Text(
                statusText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = statusColor,
                    fontWeight = if (display.value != null) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(92.dp),
            )
            Surface(
                onClick = { if (canToggleGraph) onToggleGraph() },
                shape = RoundedCornerShape(6.dp),
                color = when {
                    selectedForGraph -> color.copy(alpha = 0.18f)
                    canToggleGraph -> Color.Transparent
                    else -> FtdGray800.copy(alpha = 0.45f)
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        selectedForGraph -> color
                        canToggleGraph -> FtdAmber.copy(alpha = 0.65f)
                        else -> FtdBorder
                    },
                ),
            ) {
                Text(
                    if (selectedForGraph) "-Graph" else "+Graph",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    style = FtdHudTileLabel.copy(
                        color = when {
                            selectedForGraph -> color
                            canToggleGraph -> FtdAmber
                            else -> FtdGray400
                        },
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CategoryHeaderRow(
    category: PidCategory,
    visibleInCategory: Int,
    totalInCategory: Int,
    onToggleCategory: (PidCategory) -> Unit,
) {
    Surface(
        onClick = { onToggleCategory(category) },
        shape = RoundedCornerShape(4.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Canvas(Modifier.size(6.dp)) {
                drawCircle(color = FtdAmber, radius = size.minDimension / 2)
            }
            Text(
                category.label.uppercase(),
                style = FtdHudTileLabel.copy(
                    color = FtdAmber,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                ),
            )
            Text(
                "$visibleInCategory/$totalInCategory",
                style = FtdHudTileLabel.copy(color = FtdGray400, fontFamily = FontFamily.Monospace),
            )
            Spacer(Modifier.weight(1f))
            Icon(
                if (visibleInCategory >= totalInCategory) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                contentDescription = "Toggle category",
                tint = FtdGray400,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Compact sparkline with inline Y/X axis labels tailored for KPI grid tiles.
 * - Left gutter (32.dp) shows max, mid, min Y labels aligned with a faint 3-line grid.
 * - Bottom row shows oldest, middle, and newest timestamp labels.
 * - No legend, no stats — values are surfaced by the surrounding [KpiTile].
 */
@Composable
private fun KpiSparklineWithAxes(
    values: List<Double?>,
    color: Color,
    firstTimestamp: Long?,
    lastTimestamp: Long?,
    chartHeight: androidx.compose.ui.unit.Dp = 60.dp,
) {
    val nonNull = values.filterNotNull()
    if (values.size < 2 || nonNull.isEmpty()) {
        Spacer(Modifier.height(chartHeight))
        return
    }

    val yMin = nonNull.min()
    val yMax = nonNull.max()
    val yRange = (yMax - yMin).coerceAtLeast(0.001)
    val yMid = yMin + yRange / 2.0

    val axisStyle = FtdHudTileLabel.copy(
        color = FtdGray400,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
    )
    val gridColor = FtdGray400.copy(alpha = 0.25f)

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier
                    .width(32.dp)
                    .fillMaxHeight()
                    .padding(end = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(formatPidValue(yMax), style = axisStyle, maxLines = 1)
                Text(formatPidValue(yMid), style = axisStyle, maxLines = 1)
                Text(formatPidValue(yMin), style = axisStyle, maxLines = 1)
            }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                val padTop = 4f
                val padBottom = 4f
                val usableH = size.height - padTop - padBottom
                val w = size.width

                val ys = listOf(yMax, yMid, yMin)
                ys.forEach { yVal ->
                    val y = padTop + usableH * (1.0 - (yVal - yMin) / yRange).toFloat()
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f,
                    )
                }

                val stepX = w / (values.size - 1).coerceAtLeast(1)
                val path = Path()
                var started = false
                values.forEachIndexed { i, v ->
                    if (v == null) {
                        started = false
                        return@forEachIndexed
                    }
                    val x = i * stepX
                    val y = padTop + usableH * (1.0 - (v - yMin) / yRange).toFloat()
                    if (!started) {
                        path.moveTo(x, y)
                        started = true
                    } else {
                        path.lineTo(x, y)
                    }
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }

        if (firstTimestamp != null && lastTimestamp != null && lastTimestamp > firstTimestamp) {
            val midTimestamp = firstTimestamp + (lastTimestamp - firstTimestamp) / 2
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 32.dp, top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatTileTime(firstTimestamp), style = axisStyle, maxLines = 1)
                Text(formatTileTime(midTimestamp), style = axisStyle, maxLines = 1)
                Text(formatTileTime(lastTimestamp), style = axisStyle, maxLines = 1)
            }
        }
    }
}

@Composable
private fun KpiTile(
    pid: PidDescriptor,
    value: Double?,
    color: Color,
    seriesValues: List<Double?>,
    alertSeverity: AlertSeverity?,
    firstTimestamp: Long?,
    lastTimestamp: Long,
) {
    val unitSystem = com.fullthrottlediag.app.core.units.LocalUnitSystem.current
    val display = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
        value = value,
        sourceUnit = pid.unit,
        system = unitSystem,
        pressureKind = pid.pressureKind,
    )
    val borderColor = alertSeverity?.let { colorForSeverity(it) } ?: FtdBorder
    val borderWidth = if (alertSeverity != null) 2.dp else 1.dp
    val containerColor = if (alertSeverity != null) {
        colorForSeverity(alertSeverity).copy(alpha = 0.08f)
    } else {
        FtdCardBg
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    pid.label,
                    style = FtdHudTileLabel.copy(
                        color = color,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (alertSeverity != null) {
                    val sevColor = colorForSeverity(alertSeverity)
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = sevColor.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, sevColor),
                    ) {
                        Text(
                            when (alertSeverity) {
                                AlertSeverity.CRITICAL -> "CRITICAL"
                                AlertSeverity.WARNING -> "WARN"
                                AlertSeverity.INFO -> "INFO"
                            },
                            style = FtdHudTileLabel.copy(
                                color = sevColor,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                fontSize = 9.sp,
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    display.value?.let { formatPidValue(it) } ?: "--",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = if (display.value != null) color else FtdGray400,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    display.unit,
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            // Convert sparkline series values to the active unit system as well
            // so the trace and the headline value stay aligned.
            val convertedSeries = remember(seriesValues, unitSystem, pid.unit, pid.pressureKind) {
                seriesValues.map {
                    com.fullthrottlediag.app.core.units.UnitFormatter.convert(
                        value = it,
                        sourceUnit = pid.unit,
                        system = unitSystem,
                        pressureKind = pid.pressureKind,
                    ).value
                }
            }
            KpiSparklineWithAxes(
                values = convertedSeries,
                color = color,
                firstTimestamp = firstTimestamp,
                lastTimestamp = lastTimestamp,
            )
        }
    }
}

private fun formatPidValue(value: Double): String {
    return if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        "%.1f".format(value)
    }
}

/** Build a [ChartSeries] for [pid] over [history] under the active unit
 *  system. Centralises the unit conversion so chart traces and tile values
 *  never disagree on what's plotted. */
private fun pidChartSeries(
    pid: PidDescriptor,
    history: List<ObdFrame>,
    unitSystem: com.fullthrottlediag.app.core.units.UnitSystem,
    color: Color,
): ChartSeries {
    val converted = history.map {
        com.fullthrottlediag.app.core.units.UnitFormatter.convert(
            value = pid.extract(it),
            sourceUnit = pid.unit,
            system = unitSystem,
            pressureKind = pid.pressureKind,
        ).value
    }
    val displayUnit = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
        value = 0.0,
        sourceUnit = pid.unit,
        system = unitSystem,
        pressureKind = pid.pressureKind,
    ).unit
    return ChartSeries(
        label = pid.label,
        unit = displayUnit,
        color = color,
        values = converted,
        yHint = pid.yHint,
    )
}

// ─── PID Graph View ──────────────────────────────────────────────────────────

@Composable
private fun PidGraphView(
    history: List<ObdFrame>,
    showSessionTimeline: Boolean = true,
    selectedPids: Set<String>,
    visiblePidKeys: Set<String>,
    liveValues: Map<String, Double?>,
    activeGroup: com.fullthrottlediag.app.feature.hub.PidGroup =
        com.fullthrottlediag.app.feature.hub.PidGroups.QUICK_TRIAGE,
    suggestedGroup: com.fullthrottlediag.app.feature.hub.PidGroup? = null,
    showGraphPidPresets: Boolean = true,
    alerts: List<DiagnosticAlert> = emptyList(),
    graphTimeRange: GraphTimeRange = GraphTimeRange.FIVE_MIN,
    liveStreamStale: Boolean = false,
    allDescriptors: List<PidDescriptor> = ALL_PIDS,
    onTogglePid: (String) -> Unit,
    onSelectGroup: (String) -> Unit = {},
    onSetShowGraphPidPresets: (Boolean) -> Unit = {},
    onSetGraphTimeRange: (GraphTimeRange) -> Unit = {},
    timelinePosition: Int = 0,
    isTimelineLive: Boolean = true,
    onSeekTimeline: (Int) -> Unit = {},
    onReturnToLive: () -> Unit = {},
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
) {
    val selectedList = allDescriptors.filter { it.key in selectedPids }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (suggestedGroup != null && suggestedGroup.key != activeGroup.key) {
            DtcSuggestionBanner(
                suggestedGroup = suggestedGroup,
                onApply = { onSelectGroup(suggestedGroup.key) },
            )
        }
        // Time-range selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "TIME",
                style = FtdHudTileLabel.copy(
                    color = FtdGray400,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                ),
            )
            GraphTimeRange.values().forEach { range ->
                val selected = range == graphTimeRange
                Surface(
                    onClick = { onSetGraphTimeRange(range) },
                    shape = RoundedCornerShape(4.dp),
                    color = if (selected) FtdCyan.copy(alpha = 0.18f) else Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (selected) FtdCyan else FtdBorder,
                    ),
                ) {
                    Text(
                        range.label,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = FtdHudTileLabel.copy(
                            color = if (selected) FtdCyan else FtdGray400,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (isFullscreen) 4.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showGraphPidPresets) {
                    Text(
                        "ADD PIDS — TAP TO ADD/REMOVE",
                        style = FtdHudTileLabel.copy(
                            color = FtdGray400,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { onSetShowGraphPidPresets(false) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) {
                        Text("Done", style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold))
                    }
                } else {
                    Text(
                        "GRAPHING ${selectedList.size} PIDs",
                        modifier = Modifier.weight(1f).padding(horizontal = 2.dp, vertical = 1.dp),
                        style = FtdHudTileLabel.copy(color = FtdGray400, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp),
                    )
                    TextButton(
                        onClick = { onSetShowGraphPidPresets(true) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) {
                        Text("+ Add PIDs", style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold))
                    }
                }
                // Fullscreen toggle — collapses the surrounding control bar and
                // Analyze CTA so the chart can use the full screen height.
                IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen graph",
                        tint = FtdOrange,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (showGraphPidPresets) {
                GraphPidFilterRow(
                    visiblePidKeys = visiblePidKeys,
                    selectedPids = selectedPids,
                    onTogglePid = onTogglePid,
                )
            }
        }
        // Selected-PID summary chips. Hidden by default — shows only when the user
        // is in "Add PIDs" mode so the per-PID chart cards (each with its own × button)
        // are the primary remove affordance during normal viewing.
        if (showGraphPidPresets && selectedList.isNotEmpty()) {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                selectedList.forEach { pid ->
                    val pidColor = colorForPid(pid.key)
                    Surface(
                        onClick = { onTogglePid(pid.key) },
                        shape = RoundedCornerShape(4.dp),
                        color = pidColor.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, pidColor),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Canvas(Modifier.size(8.dp)) {
                                drawCircle(color = pidColor, radius = size.minDimension / 2)
                            }
                            Text(
                                pid.label,
                                style = FtdHudTileLabel.copy(color = pidColor, fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                            Text(
                                "tap to remove",
                                style = FtdHudTileLabel.copy(color = FtdGray400),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = FtdBorder)

        val cardExpanded = remember { mutableStateMapOf<String, Boolean>() }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
        if (selectedList.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                    border = BorderStroke(1.dp, FtdBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "No parameters selected",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, color = FtdGray100),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Switch to LIST view and check the parameters you want to graph.",
                            style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else if (history.size < 2) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                    border = BorderStroke(1.dp, FtdBorder),
                ) {
                    Text(
                        "Collecting data\u2026 graphs appear after a few frames.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                    border = BorderStroke(1.dp, FtdBorder),
                ) {
                    Column(Modifier.padding(8.dp)) {
                        Text(
                            "SELECTED PARAMETERS",
                            style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                        )
                        Spacer(Modifier.height(4.dp))
                        val unitSystem = com.fullthrottlediag.app.core.units.LocalUnitSystem.current
                        SelectedGraphLegend(
                            selectedPids = selectedList,
                            liveValues = liveValues,
                            unitSystem = unitSystem,
                        )
                        Spacer(Modifier.height(6.dp))
                        FtdLineChart(
                            series = selectedList.map { pid ->
                                pidChartSeries(pid, history, unitSystem, colorForPid(pid.key))
                            },
                            showStats = true,
                            timestamps = history.map { it.timestamp },
                        )
                    }
                }
            }

            if (showSessionTimeline) {
                item {
                    SessionTimeline(
                        frameCount = history.size,
                        currentPosition = timelinePosition.coerceIn(0, (history.size - 1).coerceAtLeast(0)),
                        isLive = isTimelineLive,
                        onSeek = onSeekTimeline,
                        onReturnToLive = onReturnToLive,
                        timestamps = history.map { it.timestamp },
                    )
                }
            }

            items(selectedList) { pid ->
                val color = colorForPid(pid.key)
                val severity = severityForPid(pid.key, alerts)
                val chartBorderColor = severity?.let { colorForSeverity(it) } ?: FtdBorder
                val chartBorderWidth = if (severity != null) 2.dp else 1.dp
                val chartContainer = if (severity != null) {
                    colorForSeverity(severity).copy(alpha = 0.08f)
                } else {
                    FtdCardBg
                }
                val expanded = cardExpanded.getOrPut(pid.key) { true }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = chartContainer),
                    border = BorderStroke(chartBorderWidth, chartBorderColor),
                ) {
                    Column(Modifier.padding(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Canvas(Modifier.size(8.dp)) {
                                drawCircle(color = color, radius = size.minDimension / 2)
                            }
                            Text(
                                pid.label,
                                style = FtdHudTileLabel.copy(color = color, fontWeight = FontWeight.Bold),
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            PidCurrentValueText(
                                pid = pid,
                                value = liveValues[pid.key],
                                color = color,
                            )
                            if (severity != null) {
                                val sevColor = colorForSeverity(severity)
                                Spacer(Modifier.width(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(3.dp),
                                    color = sevColor.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, sevColor),
                                ) {
                                    Text(
                                        when (severity) {
                                            AlertSeverity.CRITICAL -> "CRITICAL"
                                            AlertSeverity.WARNING -> "WARN"
                                            AlertSeverity.INFO -> "INFO"
                                        },
                                        style = FtdHudTileLabel.copy(
                                            color = sevColor,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp,
                                            fontSize = 9.sp,
                                        ),
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                        maxLines = 1,
                                    )
                                }
                            }
                            // Collapse / expand chevron
                            IconButton(
                                onClick = { cardExpanded[pid.key] = !expanded },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (expanded) "Collapse" else "Expand",
                                    tint = FtdGray400,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            // Remove button
                            IconButton(
                                onClick = { onTogglePid(pid.key) },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Remove ${pid.label} from graph",
                                    tint = FtdGray400,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        AnimatedVisibility(visible = expanded) {
                            Column {
                                Spacer(Modifier.height(6.dp))
                                val unitSystem = com.fullthrottlediag.app.core.units.LocalUnitSystem.current
                                FtdLineChart(
                                    series = listOf(pidChartSeries(pid, history, unitSystem, color)),
                                    chartHeight = 140.dp,
                                    showStats = true,
                                    timestamps = history.map { it.timestamp },
                                )
                            }
                        }
                    }
                }
            }
        }

        }
    } // end Column
    // Floating stale-stream pill — does not shift layout
    if (liveStreamStale) {
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
            shape = RoundedCornerShape(16.dp),
            color = FtdAmber.copy(alpha = 0.9f),
        ) {
            Text(
                "\u23F8 Paused",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = FtdHudTileLabel.copy(color = FtdGray950, fontWeight = FontWeight.Bold),
            )
        }
    }
    } // end Box
} // end PidGraphView

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedGraphLegend(
    selectedPids: List<PidDescriptor>,
    liveValues: Map<String, Double?>,
    unitSystem: com.fullthrottlediag.app.core.units.UnitSystem,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        selectedPids.forEach { pid ->
            val color = colorForPid(pid.key)
            val display = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
                value = liveValues[pid.key],
                sourceUnit = pid.unit,
                system = unitSystem,
                pressureKind = pid.pressureKind,
            )
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = color.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Canvas(Modifier.size(7.dp)) {
                        drawCircle(color = color, radius = size.minDimension / 2)
                    }
                    Text(
                        "${pid.label}: ${display.value?.let { formatPidValue(it) } ?: "No data"} ${display.unit}".trim(),
                        style = FtdHudTileLabel.copy(color = FtdGray100, fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun PidCurrentValueText(
    pid: PidDescriptor,
    value: Double?,
    color: Color,
) {
    val unitSystem = com.fullthrottlediag.app.core.units.LocalUnitSystem.current
    val display = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
        value = value,
        sourceUnit = pid.unit,
        system = unitSystem,
        pressureKind = pid.pressureKind,
    )
    Text(
        "${display.value?.let { formatPidValue(it) } ?: "No data"} ${display.unit}".trim(),
        style = FtdHudTileLabel.copy(
            color = if (display.value != null) color else FtdGray400,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
        ),
        maxLines = 1,
    )
}

// ─── DTC suggestion banner (Phase 2) ─────────────────────────────────────────

@Composable
private fun DtcSuggestionBanner(
    suggestedGroup: PidGroup,
    onApply: () -> Unit,
) {
    Surface(
        onClick = onApply,
        shape = RoundedCornerShape(6.dp),
        color = FtdAmber.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, FtdAmber.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Active DTC \u2014 tap to load ${suggestedGroup.label} sensors",
                style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f),
            )
            Text(
                "TAP TO LOAD",
                style = FtdHudTileLabel.copy(color = FtdGray100, fontWeight = FontWeight.Bold),
            )
        }
    }
}

// ─── Graph group chip row (Phase 1 grouping UI) ──────────────────────────────

@Composable
private fun GraphPidFilterRow(
    visiblePidKeys: Set<String>,
    selectedPids: Set<String>,
    onTogglePid: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 2.dp, vertical = 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PidCategory.values().sortedBy { it.order }.forEach { category ->
            val pids = pidsInCategory(category).filter { it.key in visiblePidKeys }
            if (pids.isEmpty()) return@forEach
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    "${category.label.uppercase()}:",
                    style = FtdHudTileLabel.copy(
                        color = colorForPidCategory(category).copy(alpha = 0.85f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        letterSpacing = 0.8.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                pids.forEach { pid ->
                    val isActive = pid.key in selectedPids
                    val tint = colorForPid(pid.key)
                    Surface(
                        onClick = { onTogglePid(pid.key) },
                        shape = RoundedCornerShape(3.dp),
                        color = if (isActive) tint.copy(alpha = 0.22f) else Color.Transparent,
                        border = BorderStroke(1.dp, if (isActive) tint else tint.copy(alpha = 0.4f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                pid.label,
                                style = FtdHudTileLabel.copy(
                                    color = if (isActive) tint else tint.copy(alpha = 0.85f),
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
    HorizontalDivider(color = FtdBorder.copy(alpha = 0.5f))
}

private fun colorForPidCategory(category: PidCategory): Color = when (category) {
    PidCategory.Engine -> Color(0xFF31D8F0)
    PidCategory.Fuel, PidCategory.FuelTrims -> Color(0xFFF59E0B)
    PidCategory.Oxygen -> Color(0xFF8B5CF6)
    PidCategory.Air, PidCategory.Turbo -> Color(0xFF06B6D4)
    PidCategory.Pedal -> Color(0xFFFB923C)
    PidCategory.Emissions, PidCategory.Catalyst -> Color(0xFF22C55E)
    PidCategory.Torque -> Color(0xFF8B5CF6)
    PidCategory.Electrical -> Color(0xFFEAB308)
    PidCategory.Runtime -> FtdGray400
    PidCategory.Hybrid -> Color(0xFF14B8A6)
    PidCategory.OemEnhanced -> FtdAmber
}

// ─── Shared components ───────────────────────────────────────────────────────

@Composable
private fun ConnectionBar(
    state: ObdBluetoothService.BtState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (label, color) = when (state) {
            ObdBluetoothService.BtState.Connected -> "Connected" to MaterialTheme.colorScheme.primary
            ObdBluetoothService.BtState.Handshaking -> "Setting up\u2026" to MaterialTheme.colorScheme.tertiary
            ObdBluetoothService.BtState.Connecting -> "Connecting\u2026" to MaterialTheme.colorScheme.tertiary
            ObdBluetoothService.BtState.Disconnected -> "Disconnected" to MaterialTheme.colorScheme.onSurfaceVariant
            ObdBluetoothService.BtState.Error -> "Error" to MaterialTheme.colorScheme.error
        }
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(color = color, fontWeight = FontWeight.SemiBold))

        val busy = state == ObdBluetoothService.BtState.Connecting ||
            state == ObdBluetoothService.BtState.Handshaking
        if (state == ObdBluetoothService.BtState.Connected || state == ObdBluetoothService.BtState.Handshaking) {
            androidx.compose.material3.TextButton(onClick = onDisconnect) {
                Text("Disconnect", style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
        } else {
            Button(
                onClick = onConnect,
                enabled = !busy,
            ) { Text("Connect") }
        }
    }
}

@Composable
private fun DtcBadgeRow(codes: List<String>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(6.dp),
        color = FtdError.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, FtdError.copy(alpha = 0.3f)),
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "DTCs:",
                style = FtdHudTileLabel.copy(color = FtdError, fontWeight = FontWeight.Bold),
            )
            codes.forEach { code ->
                Text(
                    code,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = FtdError,
                        fontFamily = FontFamily.Monospace,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PidCoverageSheet(
    vehicleLabel: String,
    supportedPidKeys: Set<String>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val summary = remember(supportedPidKeys) { buildPidCoverageSummary(supportedPidKeys) }
    val labelsByKey = remember { ALL_PIDS.associateBy { it.key } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FtdGray950,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "PID Coverage",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = FtdGray100,
                        ),
                    )
                    Text(
                        "$vehicleLabel · ${summary.observedKeys.size} active / ${summary.expectedKeys.size} expected baseline",
                        style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = FtdGray100)
                }
            }

            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = FtdInfo.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, FtdInfo.copy(alpha = 0.35f)),
            ) {
                Text(
                    "Expected is a conservative standard OBD-II baseline for a 2014 gas F-150. " +
                        "Ford enhanced Mode 22 PIDs only appear when this build has a matching OEM provider.",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall.copy(color = FtdGray100),
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CoverageStat("ACTIVE", summary.observedKeys.size.toString(), FtdSuccess, Modifier.weight(1f))
                CoverageStat("MISSING", summary.missingExpectedKeys.size.toString(), FtdAmber, Modifier.weight(1f))
                CoverageStat("EXTRA", summary.extraObservedKeys.size.toString(), FtdInfo, Modifier.weight(1f))
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = FtdBorder)
            Spacer(Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CoverageKeySection(
                    title = "Missing from expected baseline",
                    keys = summary.missingExpectedKeys,
                    labelsByKey = labelsByKey,
                    emptyText = "No expected baseline PIDs are missing.",
                )
                CoverageKeySection(
                    title = "Active PIDs outside baseline",
                    keys = summary.extraObservedKeys,
                    labelsByKey = labelsByKey,
                    emptyText = "No extra active PIDs yet.",
                )
            }
        }
    }
}

@Composable
private fun CoverageStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(color = FtdGray100, fontWeight = FontWeight.Bold))
            Text(label, style = FtdHudTileLabel.copy(color = color, fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun CoverageKeySection(
    title: String,
    keys: Set<String>,
    labelsByKey: Map<String, PidDescriptor>,
    emptyText: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title.uppercase(),
            style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
        )
        if (keys.isEmpty()) {
            Text(emptyText, style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400))
        } else {
            keys.sorted().forEach { key ->
                val pid = labelsByKey[key]
                Text(
                    pid?.let { "${it.label}  ·  ${it.unit}" } ?: key,
                    style = MaterialTheme.typography.bodySmall.copy(color = FtdGray100, fontFamily = FontFamily.Monospace),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManagePidsSheet(
    visiblePidKeys: Set<String>,
    onDismiss: () -> Unit,
    onTogglePid: (String) -> Unit,
    onToggleCategory: (PidCategory) -> Unit,
    onReset: () -> Unit,
    onShowAll: () -> Unit,
    showGraphPidPresets: Boolean,
    onSetShowGraphPidPresets: (Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    val normalizedSearch = searchQuery.trim().lowercase()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FtdGray950,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Manage PIDs",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = FtdGray100,
                        ),
                    )
                    Text(
                        "${visiblePidKeys.size} of ${ALL_PIDS.size} visible on screen",
                        style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = FtdGray100)
                }
            }

            Spacer(Modifier.height(4.dp))

            // Crucial expectation-setting for the tech: hiding a PID just removes
            // its tile from the grid — the adapter still polls every supported
            // PID on every sweep, so Leroy and the recorder always see the full
            // dataset. Without this line the field test asked "if I hide the PID,
            // does Leroy still get it?" — yes.
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = FtdInfo.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, FtdInfo.copy(alpha = 0.35f)),
            ) {
                Text(
                    "Display only \u2014 Leroy and the recorder always read every supported PID, " +
                        "regardless of what's visible here.",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall.copy(color = FtdGray100),
                )
            }

            Spacer(Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = FtdCardBg,
                border = BorderStroke(1.dp, FtdBorder),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Grouped PID presets in graph",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = FtdGray100,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        Text(
                            "Hide the category preset rows when you want the graph tighter.",
                            style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
                        )
                    }
                    Switch(
                        checked = showGraphPidPresets,
                        onCheckedChange = onSetShowGraphPidPresets,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = FtdGray950,
                            checkedTrackColor = FtdOrange,
                            uncheckedThumbColor = FtdGray400,
                            uncheckedTrackColor = FtdGray800,
                            uncheckedBorderColor = FtdBorder,
                        ),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search PIDs") },
                placeholder = { Text("RPM, boost, fuel trim, 0C...") },
                colors = TextFieldDefaults.colors(
                    focusedTextColor = FtdGray100,
                    unfocusedTextColor = FtdGray100,
                    focusedContainerColor = FtdCardBg,
                    unfocusedContainerColor = FtdCardBg,
                    focusedIndicatorColor = FtdOrange,
                    unfocusedIndicatorColor = FtdBorder,
                    focusedLabelColor = FtdOrange,
                    unfocusedLabelColor = FtdGray400,
                    cursorColor = FtdOrange,
                ),
            )

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onReset,
                    shape = RoundedCornerShape(6.dp),
                    color = FtdCardBg,
                    border = BorderStroke(1.dp, FtdBorder),
                ) {
                    Text(
                        "Critical only (default)",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium.copy(color = FtdGray100, fontWeight = FontWeight.SemiBold),
                    )
                }
                Surface(
                    onClick = onShowAll,
                    shape = RoundedCornerShape(6.dp),
                    color = FtdCardBg,
                    border = BorderStroke(1.dp, FtdBorder),
                ) {
                    Text(
                        "Show all",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium.copy(color = FtdGray100, fontWeight = FontWeight.SemiBold),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = FtdBorder)

            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(top = 4.dp),
            ) {
                PidCategory.values().sortedBy { it.order }.forEach { category ->
                    val pidsInCat = pidsInCategory(category).filter { pid ->
                        normalizedSearch.isBlank() ||
                            pid.label.lowercase().contains(normalizedSearch) ||
                            pid.key.lowercase().contains(normalizedSearch) ||
                            pid.unit.lowercase().contains(normalizedSearch)
                    }
                    if (pidsInCat.isEmpty()) return@forEach
                    val visibleCount = pidsInCat.count { it.key in visiblePidKeys }
                    val allVisible = visibleCount == pidsInCat.size
                    val noneVisible = visibleCount == 0

                    var expanded by remember(category, normalizedSearch) { mutableStateOf(normalizedSearch.isNotBlank() || !noneVisible) }

                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { expanded = !expanded },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (expanded) "Collapse" else "Expand",
                                    tint = FtdGray400,
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    category.label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = FtdGray100,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                Text(
                                    "$visibleCount of ${pidsInCat.size} on",
                                    style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
                                )
                            }
                            Switch(
                                checked = allVisible,
                                onCheckedChange = { onToggleCategory(category) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FtdGray950,
                                    checkedTrackColor = FtdOrange,
                                    uncheckedThumbColor = FtdGray400,
                                    uncheckedTrackColor = FtdGray800,
                                    uncheckedBorderColor = FtdBorder,
                                ),
                            )
                        }
                        if (expanded) {
                            pidsInCat.forEach { pid ->
                                val on = pid.key in visiblePidKeys
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 36.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Canvas(Modifier.size(6.dp)) {
                                        drawCircle(color = colorForPid(pid.key), radius = size.minDimension / 2)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            pid.label,
                                            style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            val displayUnit = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
                                                value = 0.0,
                                                sourceUnit = pid.unit,
                                                system = com.fullthrottlediag.app.core.units.LocalUnitSystem.current,
                                                pressureKind = pid.pressureKind,
                                            ).unit
                                            Text(
                                                displayUnit.ifBlank { "\u2014" },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = FtdGray400,
                                                    fontFamily = FontFamily.Monospace,
                                                ),
                                            )
                                            if (pid.isCritical) {
                                                Surface(
                                                    shape = RoundedCornerShape(3.dp),
                                                    color = FtdOrange.copy(alpha = 0.15f),
                                                    border = BorderStroke(1.dp, FtdOrange.copy(alpha = 0.5f)),
                                                ) {
                                                    Text(
                                                        "CRITICAL",
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                        style = FtdHudTileLabel.copy(
                                                            color = FtdOrange,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 9.sp,
                                                            letterSpacing = 0.6.sp,
                                                        ),
                                                    )
                                                }
                                            }
                                            if (pid.oemKey != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(3.dp),
                                                    color = FtdAmber.copy(alpha = 0.12f),
                                                    border = BorderStroke(1.dp, FtdAmber.copy(alpha = 0.5f)),
                                                ) {
                                                    Text(
                                                        "OEM",
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                        style = FtdHudTileLabel.copy(
                                                            color = FtdAmber,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 9.sp,
                                                            letterSpacing = 0.6.sp,
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Switch(
                                        checked = on,
                                        onCheckedChange = { onTogglePid(pid.key) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = FtdGray950,
                                            checkedTrackColor = FtdOrange,
                                            uncheckedThumbColor = FtdGray400,
                                            uncheckedTrackColor = FtdGray800,
                                            uncheckedBorderColor = FtdBorder,
                                        ),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = FtdBorder.copy(alpha = 0.4f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertBanner(
    alert: DiagnosticAlert,
    onDismiss: () -> Unit,
) {
    val (containerColor, contentColor) = when (alert.severity) {
        AlertSeverity.CRITICAL -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        AlertSeverity.WARNING -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        AlertSeverity.INFO -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    alert.title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = contentColor),
                )
                Text(
                    alert.message,
                    style = MaterialTheme.typography.bodySmall.copy(color = contentColor),
                )
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.padding(start = 8.dp),
            ) { Text("OK", style = MaterialTheme.typography.labelSmall) }
        }
    }
}

// ─── PID Audit Panel ─────────────────────────────────────────────────────────

@Composable
private fun PidAuditPanel(
    pidAudit: Map<String, PidAuditEntry>,
    selectedPids: Set<String>,
    modifier: Modifier = Modifier,
) {
    val sortedEntries = remember(pidAudit) {
        pidAudit.values
            .sortedWith(
                compareByDescending<PidAuditEntry> { it.failCount.toFloat() / (it.requestCount.coerceAtLeast(1)) }
                    .thenByDescending { it.requestCount }
            )
    }

    if (sortedEntries.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "No PID data yet — waiting for frames…",
                style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray400),
            )
        }
        return
    }

    val ecuSupportedCount = sortedEntries.count { it.expectedStatus == PidExpectedStatus.Expected }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item {
            Column {
                Text(
                    "PID AUDIT — ${sortedEntries.size} PIDs tracked",
                    style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(vertical = 2.dp),
                )
                Text(
                    "$ecuSupportedCount of ${sortedEntries.size} PIDs declared by ECU",
                    style = FtdHudTileLabel.copy(color = FtdGray400, fontSize = 10.sp),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
        items(sortedEntries, key = { it.pidKey }) { entry ->
            PidAuditRow(entry = entry, isSelected = entry.pidKey in selectedPids)
        }
    }
}

@Composable
private fun PidAuditRow(
    entry: PidAuditEntry,
    isSelected: Boolean,
) {
    val statusColor = when (entry.status) {
        PidAuditStatus.Responding -> FtdSuccess
        PidAuditStatus.NoData -> FtdWarning
        PidAuditStatus.Unsupported -> FtdGray400
        PidAuditStatus.Waiting -> FtdAmber
    }
    val failRate = if (entry.requestCount > 0) {
        "%.0f%%".format(entry.failCount * 100f / entry.requestCount)
    } else "—"

    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, if (isSelected) FtdCyan else FtdBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Canvas(modifier = Modifier.size(8.dp)) {
                        drawCircle(color = statusColor)
                    }
                    Text(
                        entry.pidKey,
                        style = FtdHudTileLabel.copy(
                            fontWeight = FontWeight.Bold,
                            color = FtdGray100,
                        ),
                    )
                    if (entry.pidHex != null) {
                        Text(
                            "0x${entry.pidHex}",
                            style = FtdHudTileLabel.copy(
                                fontFamily = FontFamily.Monospace,
                                color = FtdGray400,
                            ),
                        )
                    }
                }
                Text(
                    entry.status.name,
                    style = FtdHudTileLabel.copy(
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                    ),
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Req: ${entry.requestCount}  OK: ${entry.successCount}  Fail: ${entry.failCount}  ($failRate)",
                    style = FtdHudTileLabel.copy(
                        fontFamily = FontFamily.Monospace,
                        color = FtdGray400,
                        fontSize = 10.sp,
                    ),
                )
                Text(
                    entry.lastValue?.let { "%.2f".format(it) } ?: "—",
                    style = FtdHudTileLabel.copy(
                        fontFamily = FontFamily.Monospace,
                        color = if (entry.lastValue != null) FtdGray100 else FtdGray400,
                        fontSize = 10.sp,
                    ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (entry.category != null) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = colorForPidCategory(entry.category).copy(alpha = 0.2f),
                    ) {
                        Text(
                            entry.category.label,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            style = FtdHudTileLabel.copy(
                                color = colorForPidCategory(entry.category),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
                val (expLabel, expColor) = when (entry.expectedStatus) {
                    PidExpectedStatus.Expected -> "ECU-supported" to FtdSuccess
                    PidExpectedStatus.NotEquipped -> "Not equipped" to FtdGray400
                    PidExpectedStatus.OemOnly -> "OEM/enhanced" to FtdAmber
                    PidExpectedStatus.Unknown -> "Unknown" to FtdGray400
                }
                Text(
                    expLabel,
                    style = FtdHudTileLabel.copy(color = expColor, fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                )
            }

            if (entry.notDisplayedReason != PidNotDisplayedReason.None) {
                val reasonText = when (entry.notDisplayedReason) {
                    PidNotDisplayedReason.NotSelected -> "Not selected"
                    PidNotDisplayedReason.Unsupported -> "Unsupported by ECU"
                    PidNotDisplayedReason.NoResponse -> "No response from ECU"
                    PidNotDisplayedReason.Regressed -> "Was responding, now null"
                    PidNotDisplayedReason.OemOnly -> "OEM/enhanced — no generic response expected"
                    PidNotDisplayedReason.None -> ""
                }
                Text(
                    "Not shown: $reasonText",
                    style = FtdHudTileLabel.copy(
                        color = FtdAmber,
                        fontSize = 10.sp,
                    ),
                )
            }
        }
    }
}
