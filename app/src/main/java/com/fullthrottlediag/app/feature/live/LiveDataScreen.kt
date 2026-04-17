package com.fullthrottlediag.app.feature.live

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.fullthrottlediag.app.feature.hub.PidDescriptor
import com.fullthrottlediag.app.feature.hub.SYMPTOM_PID_PRIORITY
import com.fullthrottlediag.app.feature.hub.SessionTimeline
import com.fullthrottlediag.app.ui.components.ChartSeries
import com.fullthrottlediag.app.ui.components.FtdLineChart
import com.fullthrottlediag.app.ui.components.MockDataBanner
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray800
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdOrangeLight
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import timber.log.Timber

private enum class LiveViewMode { LIST, GRAPH }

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

private val CHART_COLORS = listOf(
    FtdAmber,
    FtdOrangeLight,
    FtdInfo,
    FtdSuccess,
    FtdError,
    Color(0xFF8B5CF6),
    Color(0xFF06B6D4),
    Color(0xFFEC4899),
)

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
    val history by viewModel.frameHistory.collectAsState()
    val alerts by viewModel.activeAlerts.collectAsState()
    val connectError by viewModel.connectError.collectAsState()
    val loadingTimedOut by viewModel.loadingTimedOut.collectAsState()
    val selectedPids by viewModel.selectedPids.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val isFrozen by viewModel.isFrozen.collectAsState()
    val frozenFrame by viewModel.frozenFrame.collectAsState()
    val frozenHistory by viewModel.frozenHistory.collectAsState()
    val recordedFrames by viewModel.recordedFrames.collectAsState()
    val timelinePosition by viewModel.timelinePosition.collectAsState()
    val isTimelineLive by viewModel.isTimelineLive.collectAsState()

    var permissionHint by remember { mutableStateOf<String?>(null) }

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
                                append("PARAMETER STREAM")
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
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp),
        ) {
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
                            // While recording, graph the capture buffer so the chart matches what is being saved
                            // (rolling session history can drop older samples mid-clip).
                            val useRecordingGraph =
                                isRecording && recordedFrames.takeLast(100).size >= 2
                            val graphHistory =
                                if (useRecordingGraph) recordedFrames.takeLast(100) else displayHistory
                            val showGraphTimeline = !useRecordingGraph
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
                                priorityHints = viewModel.priorityHints,
                                isRecording = isRecording,
                                isFrozen = isFrozen,
                                recordedFrameCount = recordedFrames.size,
                                savedClipFrameCount = savedClipFrames,
                                clipDurationText = clipDurationText,
                                timelinePosition = timelinePosition,
                                isTimelineLive = isTimelineLive,
                                onDismissAlert = { viewModel.dismissAlert(it) },
                                onTogglePid = { viewModel.togglePidSelection(it) },
                                onToggleRecording = { viewModel.toggleRecording() },
                                onToggleFreeze = { viewModel.toggleFreeze() },
                                onClearRecordedClip = { viewModel.clearRecordedClip() },
                                onSeekTimeline = { viewModel.seekTimeline(it) },
                                onReturnToLive = { viewModel.returnToLive() },
                                onAnalyzeNow = onAnalyzeNow,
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
                        Text(
                            "Connect an OBD-II adapter (paired in system Bluetooth), then tap Connect.",
                            modifier = Modifier.align(Alignment.Center).padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            textAlign = TextAlign.Center,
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

// ─── Main live data workflow content ─────────────────────────────────────────

@Composable
private fun LiveDataWorkflow(
    frame: ObdFrame,
    history: List<ObdFrame>,
    graphHistory: List<ObdFrame>,
    showGraphTimeline: Boolean,
    alerts: List<DiagnosticAlert>,
    selectedPids: Set<String>,
    priorityHints: List<String> = emptyList(),
    isRecording: Boolean,
    isFrozen: Boolean,
    recordedFrameCount: Int,
    savedClipFrameCount: Int,
    clipDurationText: String,
    timelinePosition: Int,
    isTimelineLive: Boolean,
    onDismissAlert: (String) -> Unit,
    onTogglePid: (String) -> Unit,
    onToggleRecording: () -> Unit,
    onToggleFreeze: () -> Unit,
    onClearRecordedClip: () -> Unit,
    onSeekTimeline: (Int) -> Unit,
    onReturnToLive: () -> Unit,
    onAnalyzeNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var viewMode by remember { mutableStateOf(LiveViewMode.GRAPH) }

    Column(modifier = modifier) {
        ControlBar(
            viewMode = viewMode,
            onViewModeChange = { viewMode = it },
            isRecording = isRecording,
            isFrozen = isFrozen,
            recordedFrameCount = recordedFrameCount,
            savedClipFrameCount = savedClipFrameCount,
            clipDurationText = clipDurationText,
            onToggleRecording = onToggleRecording,
            onToggleFreeze = onToggleFreeze,
            onClearRecordedClip = onClearRecordedClip,
        )

        Spacer(Modifier.height(4.dp))

        Box(modifier = Modifier.weight(1f)) {
            when (viewMode) {
                LiveViewMode.LIST -> {
                    PidListView(
                        frame = frame,
                        history = history,
                        alerts = alerts,
                        selectedPids = selectedPids,
                        priorityHints = priorityHints,
                        onDismissAlert = onDismissAlert,
                        onTogglePid = onTogglePid,
                    )
                }
                LiveViewMode.GRAPH -> {
                    PidGraphView(
                        history = graphHistory,
                        showSessionTimeline = showGraphTimeline,
                        selectedPids = selectedPids,
                        onTogglePid = onTogglePid,
                        timelinePosition = timelinePosition,
                        isTimelineLive = isTimelineLive,
                        onSeekTimeline = onSeekTimeline,
                        onReturnToLive = onReturnToLive,
                    )
                }
            }
        }

        // Prominent Analyze with Leroy CTA
        Button(
            onClick = onAnalyzeNow,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "Analyze with Leroy",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
        }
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
                shape = RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp),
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
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
private fun PidListView(
    frame: ObdFrame,
    history: List<ObdFrame>,
    alerts: List<DiagnosticAlert>,
    selectedPids: Set<String>,
    priorityHints: List<String> = emptyList(),
    onDismissAlert: (String) -> Unit,
    onTogglePid: (String) -> Unit,
) {
    val sortedPids = remember(priorityHints) {
        if (priorityHints.isEmpty()) ALL_PIDS
        else {
            val boosted = mutableSetOf<String>()
            for (hint in priorityHints) {
                SYMPTOM_PID_PRIORITY[hint.lowercase()]?.let { boosted.addAll(it) }
            }
            if (boosted.isEmpty()) ALL_PIDS
            else ALL_PIDS.sortedByDescending { it.key in boosted }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        if (alerts.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier.padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    alerts.forEach { alert ->
                        AlertBanner(alert = alert, onDismiss = { onDismissAlert(alert.id) })
                    }
                }
            }
        }

        if (frame.dtcCodes.isNotEmpty()) {
            item {
                DtcBadgeRow(codes = frame.dtcCodes)
                Spacer(Modifier.height(6.dp))
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "PARAMETERS",
                    style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                )
                Text(
                    "${selectedPids.size} selected",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
            }
            HorizontalDivider(color = FtdBorder)
        }

        items(sortedPids) { pid ->
            val value = pid.extractor(frame)
            val isSelected = pid.key in selectedPids
            PidParameterRow(
                pid = pid,
                value = value,
                isSelected = isSelected,
                onToggle = { onTogglePid(pid.key) },
            )
            HorizontalDivider(color = FtdBorder.copy(alpha = 0.5f))
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text(
                "Updated ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.MEDIUM).format(frame.timestamp)}",
                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.outline),
            )
        }
    }
}

@Composable
private fun PidParameterRow(
    pid: PidDescriptor,
    value: Double?,
    isSelected: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
            contentDescription = null,
            tint = if (isSelected) FtdOrange else FtdGray400,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            pid.label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = FtdGray100,
                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            value?.let { formatPidValue(it) } ?: "--",
            style = MaterialTheme.typography.bodyMedium.copy(
                color = if (value != null) FtdAmber else FtdGray400,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            ),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            pid.unit,
            style = FtdHudTileLabel.copy(color = FtdGray400),
            modifier = Modifier.width(32.dp),
        )
    }
}

private fun formatPidValue(value: Double): String {
    return if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        "%.1f".format(value)
    }
}

// ─── PID Graph View ──────────────────────────────────────────────────────────

@Composable
private fun PidGraphView(
    history: List<ObdFrame>,
    showSessionTimeline: Boolean = true,
    selectedPids: Set<String>,
    onTogglePid: (String) -> Unit,
    timelinePosition: Int = 0,
    isTimelineLive: Boolean = true,
    onSeekTimeline: (Int) -> Unit = {},
    onReturnToLive: () -> Unit = {},
) {
    val selectedList = ALL_PIDS.filter { it.key in selectedPids }

    Column(modifier = Modifier.fillMaxSize()) {
        // PID selection chips — always visible at the top
        LazyRow(
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(ALL_PIDS) { _, pid ->
                val isSelected = pid.key in selectedPids
                Surface(
                    onClick = { onTogglePid(pid.key) },
                    shape = RoundedCornerShape(4.dp),
                    color = if (isSelected) FtdOrange.copy(alpha = 0.15f) else Color.Transparent,
                    border = BorderStroke(1.dp, if (isSelected) FtdOrange else FtdBorder),
                ) {
                    Text(
                        pid.label,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = FtdHudTileLabel.copy(
                            color = if (isSelected) FtdOrange else FtdGray400,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        HorizontalDivider(color = FtdBorder)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "SELECTED PARAMETERS",
                            style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                        )
                        Spacer(Modifier.height(8.dp))
                        FtdLineChart(
                            series = selectedList.mapIndexed { idx, pid ->
                                ChartSeries(
                                    label = pid.label,
                                    unit = pid.unit,
                                    color = CHART_COLORS[idx % CHART_COLORS.size],
                                    values = history.map { pid.extractor(it) },
                                )
                            },
                            showStats = true,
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
                val colorIdx = selectedList.indexOf(pid)
                val color = CHART_COLORS[colorIdx % CHART_COLORS.size]
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                    border = BorderStroke(1.dp, FtdBorder),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Canvas(Modifier.size(8.dp)) {
                                drawCircle(color = color, radius = size.minDimension / 2)
                            }
                            Text(
                                pid.label,
                                style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        FtdLineChart(
                            series = listOf(
                                ChartSeries(pid.label, pid.unit, color, history.map { pid.extractor(it) }),
                            ),
                            chartHeight = 120.dp,
                            showStats = true,
                        )
                    }
                }
            }
        }

        }
    } // end LazyColumn
    } // end Column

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
