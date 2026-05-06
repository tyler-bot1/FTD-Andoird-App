package com.fullthrottlediag.app.feature.hub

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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.platform.LocalContext
import com.fullthrottlediag.app.core.bt.MockObdConfig
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.diagnostics.BaselineScanSnapshot
import com.fullthrottlediag.app.core.diagnostics.ConnectingPhase
import com.fullthrottlediag.app.core.diagnostics.WorkflowState
import com.fullthrottlediag.app.core.diagnostics.sessionId
import com.fullthrottlediag.app.feature.vinscan.VinScanScreen
import com.fullthrottlediag.app.ui.components.KeepScreenOn
import com.fullthrottlediag.app.ui.components.LeroyPulseBadge
import com.fullthrottlediag.app.ui.components.MockDataBanner
import timber.log.Timber
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdErrorSurface
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticHubScreen(
    onBack: () -> Unit = {},
    onNavigateToSession: (Int) -> Unit = {},
    onNavigateToAiAnalysis: (Int) -> Unit = {},
    onNavigateToLiveData: () -> Unit = {},
    onNavigateToCodes: () -> Unit = {},
    onNavigateToNetwork: () -> Unit = {},
    onNavigateToTools: () -> Unit = {},
    viewModel: DiagnosticHubViewModel = hiltViewModel(),
) {
    val state by viewModel.workflowState.collectAsState()
    val liveFrame by viewModel.liveFrame.collectAsState()
    val alerts by viewModel.activeAlerts.collectAsState()
    val dataQuality by viewModel.dataQuality.collectAsState()
    val baseline by viewModel.baselineScan.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val sampleCount by viewModel.recordingSampleCount.collectAsState()
    val btState by viewModel.btState.collectAsState()
    val hasLeroyAnalysis by viewModel.hasLeroyAnalysis.collectAsState()
    val lastConnectError by viewModel.lastConnectError.collectAsState()
    val identifiedVehicle by viewModel.identifiedVehicle.collectAsState()

    val context = LocalContext.current
    var permissionHint by remember { mutableStateOf<String?>(null) }

    val api31BtPermissions = remember {
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
    }

    fun allApi31BtGranted(): Boolean = api31BtPermissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.all { it }) {
            permissionHint = null
            viewModel.connectAdapter()
        } else {
            Timber.tag("ObdBt").w("User denied Bluetooth runtime permissions from Diagnostic Hub")
            permissionHint = "Allow both Bluetooth connect and scan (Nearby devices). Tap Connect again, " +
                "or enable them in App info \u2192 Permissions."
        }
    }

    fun startConnect() {
        if (MockObdConfig.enabled) {
            permissionHint = null
            viewModel.connectAdapter()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !allApi31BtGranted()) {
            btPermissionLauncher.launch(api31BtPermissions)
        } else {
            permissionHint = null
            viewModel.connectAdapter()
        }
    }

    // States that represent in-progress work the user might lose if they leave
    // accidentally. Hitting back here pops a confirmation dialog. For passive
    // states (Idle, error states with explicit Cancel actions, etc.) we let
    // back navigate immediately so the tech doesn't fight the UI.
    val isMidWorkflow = when (state) {
        is WorkflowState.SessionCreated,
        is WorkflowState.InitialScanRunning,
        is WorkflowState.LiveDataActive,
        is WorkflowState.AiAnalysisRunning,
        is WorkflowState.LeroyActive -> true
        else -> false
    }

    var showAbandonScanDialog by remember { mutableStateOf(false) }

    val handleBack: () -> Unit = {
        when (state) {
            is WorkflowState.Paused,
            is WorkflowState.Reconnecting -> { viewModel.returnToIdle(); onBack() }
            is WorkflowState.SessionCreated,
            is WorkflowState.InitialScanRunning,
            is WorkflowState.AiAnalysisRunning,
            is WorkflowState.LeroyActive -> { showAbandonScanDialog = true }
            else -> onBack()
        }
    }

    // Catch the system back button so a tech mid-scan doesn't accidentally
    // dump the workflow state by tapping outside the in-app back arrow.
    BackHandler(enabled = isMidWorkflow) {
        handleBack()
    }

    if (showAbandonScanDialog) {
        AlertDialog(
            onDismissRequest = { showAbandonScanDialog = false },
            title = { Text("Cancel scan?") },
            text = {
                Text(
                    "The current scan and any unsaved readings will be discarded. " +
                        "You can start a new scan at any time."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showAbandonScanDialog = false
                    viewModel.returnToIdle()
                    onBack()
                }) { Text("Cancel scan", color = FtdError) }
            },
            dismissButton = {
                TextButton(onClick = { showAbandonScanDialog = false }) {
                    Text("Keep scanning")
                }
            },
            containerColor = FtdGray950,
            titleContentColor = FtdGray100,
            textContentColor = FtdGray400,
        )
    }

    var showVinScan by remember { mutableStateOf(false) }

    val isSessionActive = state.sessionId != null
    if (isSessionActive) KeepScreenOn()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            val headerVehicleLabel = remember(identifiedVehicle, state) {
                viewModel.vehicleLabel.takeIf { it.isNotBlank() && it != "Vehicle" }
            }
            TopAppBar(
                title = {
                    Column {
                        Text("Scan", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text(
                            headerVehicleLabel ?: "VEHICLE DIAGNOSTICS",
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = FtdGray400)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FtdGray950,
                    titleContentColor = FtdGray100,
                ),
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                MockDataBanner()
                AnimatedContent(
                    targetState = state::class,
                    label = "hub_workflow",
                    modifier = Modifier.weight(1f),
                ) { _ ->
                    when (val s = state) {
                        is WorkflowState.Idle -> IdleHubContent(
                            onConnectBluetooth = { startConnect() },
                            onConnectUsb = { device -> viewModel.connectUsb(device) },
                            viewModel = viewModel,
                            errorMessage = permissionHint ?: lastConnectError,
                        )
                        is WorkflowState.AdapterDetected -> AdapterDetectedHubContent(s)
                        is WorkflowState.VehiclePowerDetected -> VehiclePowerHubContent(s)
                        is WorkflowState.VehicleIdentified -> VehicleIdentifiedHubContent(s)
                        is WorkflowState.ManualVehicleSelection -> {
                            if (showVinScan) {
                                VinScanScreen(
                                    onDismiss = { showVinScan = false },
                                    onApplyVin = { decoded ->
                                        showVinScan = false
                                        viewModel.confirmVehicle(
                                            decoded.make ?: "",
                                            decoded.model ?: "",
                                            decoded.modelYear?.toIntOrNull() ?: 0,
                                            decoded.vin,
                                        )
                                    },
                                )
                            } else {
                                ManualVehicleHubContent(
                                    onConfirm = { make, model, year, vin -> viewModel.confirmVehicle(make, model, year, vin) },
                                    onScanVin = { showVinScan = true },
                                )
                            }
                        }
                        is WorkflowState.SessionCreated -> SessionCreatedHubContent(s)
                        is WorkflowState.InitialScanRunning -> InitialScanHubContent(
                            state = s,
                            liveRpm = liveFrame?.rpm,
                            liveSpeed = liveFrame?.speed,
                            onCancel = { showAbandonScanDialog = true },
                        )
                        is WorkflowState.LiveDataActive -> {
                            val isConnected = btState == ObdBluetoothService.BtState.Connected
                            val canAnalyze = s.readingCount > 0 || isConnected
                        DiagnosticEntryHub(
                            state = s,
                            baseline = baseline,
                            dataQualityScore = dataQuality?.score,
                            alertCount = alerts.size,
                            isRecording = isRecording,
                            sampleCount = sampleCount,
                            vehicleLabel = viewModel.vehicleLabel,
                            canAnalyze = canAnalyze,
                            hasLeroyAnalysis = hasLeroyAnalysis,
                            onLiveData = onNavigateToLiveData,
                            onCodes = onNavigateToCodes,
                            onNetwork = onNavigateToNetwork,
                            onTools = onNavigateToTools,
                            onAnalyzeNow = { onNavigateToAiAnalysis(s.sid) },
                            onViewSession = { onNavigateToSession(s.sid) },
                            onEndSession = { viewModel.endSession() },
                        )
                        }
                        is WorkflowState.AiAnalysisRunning -> AiRunningHubContent(
                            state = s,
                            onViewAnalysis = { onNavigateToAiAnalysis(s.sid) },
                        )
                        is WorkflowState.LeroyActive -> AiRunningHubContent(
                            state = WorkflowState.AiAnalysisRunning(s.sid, s.readingCount),
                            onViewAnalysis = { onNavigateToAiAnalysis(s.sid) },
                        )
                        is WorkflowState.Paused -> PausedHubContent(s)
                        is WorkflowState.Reconnecting -> ReconnectingHubContent(s)
                        is WorkflowState.SessionReview -> SessionReviewHubContent(
                            state = s,
                            dtcCount = baseline?.dtcStored?.size ?: 0,
                            onClose = { viewModel.closeSession() },
                            onViewSession = { onNavigateToSession(s.sid) },
                            onAiAnalysis = { onNavigateToAiAnalysis(s.sid) },
                        )
                        is WorkflowState.SessionClosed -> SessionClosedHubContent(
                            state = s,
                            onNewSession = { viewModel.returnToIdle() },
                            onViewSession = { onNavigateToSession(s.sid) },
                        )
                        is WorkflowState.ConnectionError -> ConnectionErrorHubContent(
                            state = s,
                            onRetry = { viewModel.retryConnection(); startConnect() },
                            onCancel = { viewModel.returnToIdle() },
                        )
                    }
                }
            }
        }
    }
}

// ─── Diagnostic Entry Hub (LiveDataActive state) ─────────────────────────────

@Composable
private fun DiagnosticEntryHub(
    state: WorkflowState.LiveDataActive,
    baseline: BaselineScanSnapshot?,
    dataQualityScore: Double?,
    alertCount: Int,
    isRecording: Boolean,
    sampleCount: Int,
    vehicleLabel: String,
    canAnalyze: Boolean,
    hasLeroyAnalysis: Boolean = false,
    onLiveData: () -> Unit,
    onCodes: () -> Unit,
    onNetwork: () -> Unit,
    onTools: () -> Unit,
    onAnalyzeNow: () -> Unit,
    onViewSession: () -> Unit,
    onEndSession: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        RecordingIndicator(
            isRecording = isRecording,
            sampleCount = sampleCount,
            readingCount = state.readingCount,
        )

        VehicleContextHeader(
            vehicleLabel = vehicleLabel,
            sessionId = state.sid,
            readingCount = state.readingCount,
            dataQualityScore = dataQualityScore,
            alertCount = alertCount,
        )

        Spacer(Modifier.height(16.dp))

        Text(
            "WHAT WOULD YOU LIKE TO DO?",
            style = FtdHudTileLabel.copy(
                color = FtdAmber,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            ),
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LargeActionCard(
                icon = Icons.Filled.Speed,
                label = "Live Data",
                subtitle = "Stream real-time PIDs",
                onClick = onLiveData,
                modifier = Modifier.weight(1f),
            )
            LargeActionCard(
                icon = Icons.Filled.BugReport,
                label = "Codes",
                subtitle = "Scan modules for DTCs",
                onClick = onCodes,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(8.dp))

        LargeActionCard(
            icon = Icons.Filled.Cable,
            label = "Vehicle Network",
            subtitle = "Scan all ECUs on the CAN bus for module-level DTCs",
            onClick = onNetwork,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))

        LargeActionCard(
            icon = Icons.Filled.Build,
            label = "Tools",
            subtitle = "Lab scope, dyno tuning, readiness monitors & more",
            onClick = onTools,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(16.dp))

        HealthSummaryCard(baseline = baseline)

        Spacer(Modifier.height(16.dp))

        if (hasLeroyAnalysis) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = FtdSuccess.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LeroyPulseBadge(
                        modifier = Modifier.size(20.dp),
                        size = 20.dp,
                        showWordmark = false,
                    )
                    Text(
                        "Analyzed by Leroy",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = FtdSuccess,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        LeroyAnalyzeButton(
            hasLeroyAnalysis = hasLeroyAnalysis,
            canAnalyze = canAnalyze,
            onClick = onAnalyzeNow,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onViewSession,
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, FtdOrange),
            ) {
                Text("View Session", color = FtdOrange)
            }
            Button(
                onClick = onEndSession,
                colors = ButtonDefaults.buttonColors(containerColor = FtdError),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("End Session")
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LargeActionCard(
    icon: ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.height(140.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdOrange.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = FtdOrange,
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = FtdGray100,
                ),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                style = FtdHudTileLabel.copy(color = FtdGray400),
            )
        }
    }
}

@Composable
private fun VehicleContextHeader(
    vehicleLabel: String,
    sessionId: Int,
    readingCount: Int,
    dataQualityScore: Double?,
    alertCount: Int,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.DirectionsCar,
                    contentDescription = null,
                    tint = FtdOrange,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        vehicleLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = FtdGray100,
                        ),
                    )
                    Text(
                        "Session #$sessionId  ·  $readingCount readings",
                        style = FtdHudTileLabel.copy(color = FtdGray400),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.BluetoothConnected,
                        contentDescription = null,
                        tint = FtdOrange,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${((dataQualityScore ?: 0.0) * 100).toInt()}%",
                        style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                    )
                }
                if (alertCount > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "$alertCount alert${if (alertCount != 1) "s" else ""}",
                        style = FtdHudTileLabel.copy(color = FtdWarning, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

@Composable
private fun HealthSummaryCard(baseline: BaselineScanSnapshot?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "HEALTH SUMMARY",
                style = FtdHudTileLabel.copy(
                    color = FtdAmber,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                ),
            )
            Spacer(Modifier.height(10.dp))

            if (baseline == null) {
                Text(
                    "Running initial scan...",
                    style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                )
            } else {
                val totalDtc = baseline.dtcStored.size + baseline.dtcPending.size + baseline.dtcPermanent.size
                val hasDtc = totalDtc > 0

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    HealthStatItem(
                        label = "STORED",
                        value = "${baseline.dtcStored.size}",
                        color = if (baseline.dtcStored.isNotEmpty()) FtdError else FtdSuccess,
                    )
                    HealthStatItem(
                        label = "PENDING",
                        value = "${baseline.dtcPending.size}",
                        color = if (baseline.dtcPending.isNotEmpty()) FtdWarning else FtdSuccess,
                    )
                    HealthStatItem(
                        label = "PERMANENT",
                        value = "${baseline.dtcPermanent.size}",
                        color = if (baseline.dtcPermanent.isNotEmpty()) FtdError else FtdSuccess,
                    )
                    baseline.baselineVoltage?.let { v ->
                        HealthStatItem(
                            label = "VOLTAGE",
                            value = "%.1f V".format(v),
                            color = if (v < 11.5 || v > 15.0) FtdWarning else FtdSuccess,
                        )
                    }
                }

                if (baseline.readinessMonitors.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    val ready = baseline.readinessMonitors.count { it.value }
                    val total = baseline.readinessMonitors.size
                    var monitorsExpanded by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { monitorsExpanded = !monitorsExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "READINESS MONITORS",
                            style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "$ready/$total READY",
                                style = FtdHudTileLabel.copy(
                                    color = if (ready == total) FtdSuccess else FtdWarning,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Icon(
                                if (monitorsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (monitorsExpanded) "Collapse" else "Expand",
                                tint = FtdGray400,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    AnimatedVisibility(visible = monitorsExpanded) {
                        Column {
                            Spacer(Modifier.height(6.dp))
                            val monitors = baseline.readinessMonitors.entries.sortedBy { it.key }
                            val rows = monitors.chunked(2)
                            rows.forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    row.forEach { (name, passed) ->
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                if (passed) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                                contentDescription = null,
                                                tint = if (passed) FtdSuccess else FtdWarning,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                name.replace("_", " ").replaceFirstChar { it.uppercase() },
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = FtdGray100,
                                                    fontWeight = if (!passed) FontWeight.Medium else FontWeight.Normal,
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    if (row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (hasDtc) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(6.dp),
                        color = FtdErrorSurface,
                        border = BorderStroke(1.dp, FtdError.copy(alpha = 0.3f)),
                    ) {
                        Text(
                            "$totalDtc fault code${if (totalDtc != 1) "s" else ""} detected — tap Codes to review",
                            modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = FtdError,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthStatItem(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = color,
                fontFamily = FontFamily.Monospace,
            ),
        )
        Text(
            label,
            style = FtdHudTileLabel.copy(color = FtdGray400),
        )
    }
}

@Composable
private fun DiagnosticQuickActions(
    onLiveData: () -> Unit,
    onCodes: () -> Unit,
    onAnalyzeNow: () -> Unit,
    canAnalyze: Boolean = true,
    hasLeroyAnalysis: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "DIAGNOSTIC ACTIONS",
            style = FtdHudTileLabel.copy(
                color = FtdAmber,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickActionCard(
                icon = Icons.Filled.Speed,
                label = "Live Data",
                subtitle = "Stream PIDs",
                onClick = onLiveData,
                modifier = Modifier.weight(1f),
            )
            QuickActionCard(
                icon = Icons.Filled.BugReport,
                label = "Codes",
                subtitle = "Read DTCs",
                onClick = onCodes,
                modifier = Modifier.weight(1f),
            )
        }
        if (hasLeroyAnalysis) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = FtdSuccess.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LeroyPulseBadge(
                        modifier = Modifier.size(20.dp),
                        size = 20.dp,
                        showWordmark = false,
                    )
                    Text(
                        "Analyzed by Leroy",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = FtdSuccess,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
        LeroyAnalyzeButton(
            hasLeroyAnalysis = hasLeroyAnalysis,
            canAnalyze = canAnalyze,
            onClick = onAnalyzeNow,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LeroyAnalyzeButton(
    hasLeroyAnalysis: Boolean,
    canAnalyze: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = canAnalyze,
        modifier = modifier.height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
        shape = RoundedCornerShape(10.dp),
    ) {
        LeroyPulseBadge(
            modifier = Modifier.size(28.dp),
            size = 28.dp,
            showWordmark = false,
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                if (hasLeroyAnalysis) "Continue with Leroy" else "Analyze with Leroy",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = FtdGray100,
                ),
            )
            Text(
                when {
                    hasLeroyAnalysis -> "Continue prior diagnosis"
                    canAnalyze -> "AI-powered diagnostics"
                    else -> "Connect or record first"
                },
                style = FtdHudTileLabel.copy(color = FtdGray100.copy(alpha = 0.7f)),
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    icon: ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Card(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = FtdCardBg,
            disabledContainerColor = FtdCardBg.copy(alpha = 0.5f),
        ),
        border = BorderStroke(1.dp, if (enabled) FtdBorder else FtdBorder.copy(alpha = 0.3f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon, contentDescription = null,
                tint = if (enabled) FtdOrange else FtdGray400.copy(alpha = 0.5f),
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (enabled) FtdGray100 else FtdGray400,
                    ),
                )
                Text(
                    subtitle,
                    style = FtdHudTileLabel.copy(color = if (enabled) FtdGray400 else FtdGray400.copy(alpha = 0.5f)),
                )
            }
        }
    }
}

// ─── Workflow state screens (matching WorkflowScreen patterns) ────────────────

private const val ACTION_HUB_USB_PERMISSION = "com.fullthrottlediag.app.HUB_USB_PERMISSION"

@Composable
private fun IdleHubContent(
    onConnectBluetooth: () -> Unit,
    onConnectUsb: (UsbDevice) -> Unit,
    viewModel: DiagnosticHubViewModel,
    errorMessage: String? = null,
) {
    val context = LocalContext.current
    val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    val usbTick by viewModel.usbAttachTick.collectAsState()
    val usbDevices = remember(usbTick) { viewModel.availableUsbDevices() }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != ACTION_HUB_USB_PERMISSION) return
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                if (granted && device != null) onConnectUsb(device)
            }
        }
        val filter = IntentFilter(ACTION_HUB_USB_PERMISSION)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    val hasUsb = usbDevices.isNotEmpty()

    CenteredHubColumn {
        Icon(
            if (hasUsb) Icons.Filled.Cable else Icons.Filled.Bluetooth,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = FtdOrange,
        )
        Spacer(Modifier.height(16.dp))
        Text("Ready to Diagnose", style = MaterialTheme.typography.headlineMedium.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Connect your OBD-II adapter to begin", style = FtdHudTileLabel.copy(color = FtdGray400))

        if (!errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(20.dp))
            Surface(
                color = FtdErrorSurface,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, FtdError),
                modifier = Modifier.fillMaxWidth(0.85f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Filled.Error, contentDescription = null, tint = FtdError, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(errorMessage, style = MaterialTheme.typography.bodySmall.copy(color = FtdGray100))
                }
            }
        }

        Spacer(Modifier.height(32.dp))

        if (hasUsb) {
            usbDevices.forEach { device ->
                val label = device.productName?.takeIf { it.isNotBlank() } ?: "USB OBD Adapter"
                Button(
                    onClick = {
                        if (viewModel.hasUsbPermission(device)) {
                            onConnectUsb(device)
                        } else {
                            val permIntent = PendingIntent.getBroadcast(
                                context,
                                device.deviceId,
                                Intent(ACTION_HUB_USB_PERMISSION),
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            )
                            usbManager.requestPermission(device, permIntent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(0.7f),
                    colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
                ) {
                    Icon(Icons.Filled.Cable, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (errorMessage.isNullOrBlank()) "Connect USB — $label" else "Try Again — $label")
                }
                Spacer(Modifier.height(4.dp))
            }

            Text(
                "USB recommended — more stable than Bluetooth",
                style = FtdHudTileLabel.copy(color = FtdGray400),
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            )

            OutlinedButton(
                onClick = onConnectBluetooth,
                modifier = Modifier.fillMaxWidth(0.7f),
                border = BorderStroke(1.dp, FtdOrange),
            ) {
                Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = FtdOrange)
                Spacer(Modifier.width(8.dp))
                Text("Connect via Bluetooth", color = FtdOrange)
            }
        } else {
            Button(
                onClick = onConnectBluetooth,
                modifier = Modifier.fillMaxWidth(0.7f),
                colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
            ) {
                Icon(Icons.Filled.Bluetooth, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (errorMessage.isNullOrBlank()) "Connect via Bluetooth" else "Try Again")
            }
        }

    }
}

@Composable
private fun AdapterDetectedHubContent(state: WorkflowState.AdapterDetected) {
    CenteredHubColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Scanner Connected", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text(state.adapterName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium, color = FtdAmber))
        Spacer(Modifier.height(8.dp))
        Text("Waiting for ignition / vehicle network…", style = FtdHudTileLabel.copy(color = FtdGray400))
    }
}

@Composable
private fun VehiclePowerHubContent(state: WorkflowState.VehiclePowerDetected) {
    val steps = listOf(
        ConnectingPhase.HANDSHAKING to "Establishing communication",
        ConnectingPhase.READING_VIN to "Reading VIN from vehicle",
        ConnectingPhase.DECODING_VIN to "Decoding VIN",
    )
    val currentIdx = steps.indexOfFirst { it.first == state.phase }.coerceAtLeast(0)

    CenteredHubColumn {
        Text("Vehicle Detected", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { (currentIdx + 1).toFloat() / steps.size },
            modifier = Modifier.fillMaxWidth(0.7f),
            color = FtdOrange,
        )
        Spacer(Modifier.height(16.dp))
        steps.forEachIndexed { idx, (_, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 4.dp),
            ) {
                when {
                    idx < currentIdx -> Icon(
                        Icons.Filled.CheckCircle, contentDescription = null,
                        tint = FtdOrange, modifier = Modifier.size(20.dp),
                    )
                    idx == currentIdx -> CircularProgressIndicator(
                        modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = FtdOrange,
                    )
                    else -> Icon(
                        Icons.Filled.CheckCircle, contentDescription = null,
                        tint = FtdGray400.copy(alpha = 0.3f), modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    label,
                    style = FtdHudTileLabel.copy(
                        color = if (idx <= currentIdx) FtdGray100 else FtdGray400,
                    ),
                )
            }
        }
    }
}

@Composable
private fun VehicleIdentifiedHubContent(state: WorkflowState.VehicleIdentified) {
    CenteredHubColumn {
        Icon(Icons.Filled.DirectionsCar, contentDescription = null, modifier = Modifier.size(64.dp), tint = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Vehicle Identified", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(12.dp))
        Text("${state.year} ${state.make} ${state.model}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = FtdAmber))
        if (state.vin != null) {
            Spacer(Modifier.height(4.dp))
            Text("VIN: ${state.vin}", style = FtdHudTileLabel.copy(color = FtdGray400, fontFamily = FontFamily.Monospace))
        }
        Spacer(Modifier.height(12.dp))
        Text("Creating session…", style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = FtdOrange)
    }
}

@Composable
private fun ManualVehicleHubContent(
    onConfirm: (String, String, Int, String?) -> Unit,
    onScanVin: () -> Unit = {},
) {
    var make by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var year by remember { mutableIntStateOf(2024) }
    var vin by remember { mutableStateOf("") }
    var showManualForm by remember { mutableStateOf(false) }

    CenteredHubColumn {
        Icon(
            Icons.Filled.DirectionsCar,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = FtdOrange,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Vehicle Not Identified",
            style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "The adapter couldn't read the VIN. Scan the barcode or enter the vehicle info manually.",
            style = FtdHudTileLabel.copy(color = FtdGray400),
            modifier = Modifier.fillMaxWidth(0.85f),
        )
        Spacer(Modifier.height(24.dp))

        Button(
            onClick = onScanVin,
            modifier = Modifier.fillMaxWidth(0.8f).height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
        ) {
            Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Scan VIN Barcode", fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(12.dp))

        if (!showManualForm) {
            OutlinedButton(
                onClick = { showManualForm = true },
                modifier = Modifier.fillMaxWidth(0.8f),
                border = BorderStroke(1.dp, FtdBorder),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, tint = FtdGray400, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Enter Manually", color = FtdGray400)
            }
        } else {
            HorizontalDivider(
                modifier = Modifier.fillMaxWidth(0.6f).padding(vertical = 4.dp),
                color = FtdBorder.copy(alpha = 0.4f),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = make, onValueChange = { make = it }, label = { Text("Make") }, modifier = Modifier.fillMaxWidth(0.8f))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth(0.8f))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = year.toString(), onValueChange = { year = it.toIntOrNull() ?: year }, label = { Text("Year") }, modifier = Modifier.fillMaxWidth(0.8f))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = vin, onValueChange = { vin = it }, label = { Text("VIN (optional)") }, modifier = Modifier.fillMaxWidth(0.8f))
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { onConfirm(make, model, year, vin.ifBlank { null }) },
                enabled = make.isNotBlank() && model.isNotBlank(),
                modifier = Modifier.fillMaxWidth(0.7f),
                colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
            ) { Text("Continue") }
        }
    }
}

@Composable
private fun SessionCreatedHubContent(state: WorkflowState.SessionCreated) {
    CenteredHubColumn {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(48.dp), tint = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Session Started", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid}", style = MaterialTheme.typography.bodyLarge.copy(color = FtdAmber, fontFamily = FontFamily.Monospace))
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = FtdOrange)
    }
}

@Composable
private fun InitialScanHubContent(
    state: WorkflowState.InitialScanRunning,
    liveRpm: Double?,
    liveSpeed: Double?,
    onCancel: () -> Unit = {},
) {
    val p = state.progress
    val steps = listOf(
        "Reading DTCs" to p.dtcsRead,
        "Readiness Monitors" to p.readinessRead,
        "Freeze Frame Data" to p.freezeFrameRead,
        "Baseline Voltage" to p.baselineVoltageRead,
        "PID Scan" to p.pidScanRead,
    )
    val done = steps.count { it.second }

    CenteredHubColumn {
        Text("Scanning Vehicle", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { done.toFloat() / steps.size },
            modifier = Modifier.fillMaxWidth(0.7f),
            color = FtdOrange,
        )
        Spacer(Modifier.height(16.dp))
        steps.forEach { (label, complete) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                if (complete) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = FtdOrange, modifier = Modifier.size(20.dp))
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = FtdGray400)
                }
                Spacer(Modifier.width(12.dp))
                Text(label, style = FtdHudTileLabel.copy(color = FtdGray100))
            }
        }
        Spacer(Modifier.height(24.dp))
        OutlinedButton(
            onClick = onCancel,
            border = BorderStroke(1.dp, FtdBorder),
            modifier = Modifier.fillMaxWidth(0.7f),
        ) {
            Text("Cancel scan", color = FtdGray400)
        }
    }
}

@Composable
private fun AiRunningHubContent(state: WorkflowState.AiAnalysisRunning, onViewAnalysis: () -> Unit) {
    CenteredHubColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Leroy is analyzing\u2026", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid} | ${state.readingCount} readings", style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(24.dp))
        Button(onClick = onViewAnalysis, colors = ButtonDefaults.buttonColors(containerColor = FtdOrange)) {
            Text("View Analysis")
        }
    }
}

@Composable
private fun PausedHubContent(state: WorkflowState.Paused) {
    CenteredHubColumn {
        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(48.dp), tint = FtdError)
        Spacer(Modifier.height(16.dp))
        Text("Connection Lost", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid} paused", style = MaterialTheme.typography.bodyLarge.copy(color = FtdAmber))
        Spacer(Modifier.height(4.dp))
        Text("Reason: ${state.reason.name.replace("_", " ").lowercase()}", style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.size(32.dp), color = FtdOrange)
    }
}

@Composable
private fun ReconnectingHubContent(state: WorkflowState.Reconnecting) {
    CenteredHubColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Reconnecting", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Attempt ${state.attemptCount} for session #${state.sid}", style = FtdHudTileLabel.copy(color = FtdGray400))
    }
}

@Composable
private fun SessionReviewHubContent(
    state: WorkflowState.SessionReview,
    dtcCount: Int,
    onClose: () -> Unit,
    onViewSession: () -> Unit,
    onAiAnalysis: () -> Unit,
) {
    CenteredHubColumn {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(64.dp), tint = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Session Complete", style = MaterialTheme.typography.headlineMedium.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid}", style = MaterialTheme.typography.bodyLarge.copy(color = FtdAmber, fontFamily = FontFamily.Monospace))
        if (dtcCount > 0) {
            Spacer(Modifier.height(4.dp))
            Text("$dtcCount DTCs found", style = FtdHudTileLabel.copy(color = FtdError, fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAiAnalysis, modifier = Modifier.fillMaxWidth(0.7f), colors = ButtonDefaults.buttonColors(containerColor = FtdOrange)) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Run AI Analysis")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onViewSession, modifier = Modifier.fillMaxWidth(0.7f), border = BorderStroke(1.dp, FtdBorder)) {
            Text("View Full Session", color = FtdGray100)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth(0.7f), border = BorderStroke(1.dp, FtdBorder)) {
            Text("Close & Archive", color = FtdGray400)
        }
    }
}

@Composable
private fun SessionClosedHubContent(
    state: WorkflowState.SessionClosed,
    onNewSession: () -> Unit,
    onViewSession: () -> Unit,
) {
    CenteredHubColumn {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(64.dp), tint = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Session Saved", style = MaterialTheme.typography.headlineMedium.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid} archived", style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(24.dp))
        Button(onClick = onNewSession, modifier = Modifier.fillMaxWidth(0.7f), colors = ButtonDefaults.buttonColors(containerColor = FtdOrange)) {
            Text("New Diagnosis")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onViewSession, modifier = Modifier.fillMaxWidth(0.7f), border = BorderStroke(1.dp, FtdBorder)) {
            Text("View Session", color = FtdGray100)
        }
    }
}

@Composable
private fun ConnectionErrorHubContent(
    state: WorkflowState.ConnectionError,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    CenteredHubColumn {
        Icon(Icons.Filled.Error, contentDescription = null, modifier = Modifier.size(64.dp), tint = FtdError)
        Spacer(Modifier.height(16.dp))
        Text("Connection Failed", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text(state.message, style = FtdHudTileLabel.copy(color = FtdGray400), modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(24.dp))
        if (state.recoverable) {
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth(0.7f), colors = ButtonDefaults.buttonColors(containerColor = FtdOrange)) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Retry")
            }
            Spacer(Modifier.height(8.dp))
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth(0.7f), border = BorderStroke(1.dp, FtdBorder)) {
            Text("Back", color = FtdGray400)
        }
    }
}

@Composable
private fun CenteredHubColumn(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}
