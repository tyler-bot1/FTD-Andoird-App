package com.fullthrottlediag.app.feature.sessions

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.model.CommonRepairActions
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.core.model.SessionOutcomeRequest
import com.fullthrottlediag.app.ui.components.ChartSeries
import com.fullthrottlediag.app.ui.components.FtdLineChart
import com.fullthrottlediag.app.ui.components.FtdMarkdown
import com.fullthrottlediag.app.ui.components.ObdConnectionBar
import com.fullthrottlediag.app.ui.theme.FtdNumericStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(
    sessionId: Int,
    onBack: () -> Unit,
    onDeepDive: () -> Unit,
    onAiAnalyze: () -> Unit,
    onOpenLiveData: () -> Unit,
    onInvestigate: () -> Unit = {},
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    TrackScreen("session_detail")
    val context = LocalContext.current
    val session by viewModel.selectedSession.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val recordingState by viewModel.recordingState.collectAsState()
    val obdState by viewModel.obdBluetoothState.collectAsState()
    val obdErr by viewModel.obdConnectError.collectAsState()

    var obdPermissionHint by remember { mutableStateOf<String?>(null) }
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
            obdPermissionHint = null
            viewModel.connectObd("")
        } else {
            obdPermissionHint =
                "Allow Bluetooth connect and scan (Nearby devices), then tap Connect again."
        }
    }
    fun tryConnectObd() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (allApi31BtGranted()) {
                obdPermissionHint = null
                viewModel.connectObd("")
            } else {
                btConnectLauncher.launch(api31BtPermissions)
            }
        } else {
            obdPermissionHint = null
            viewModel.connectObd("")
        }
    }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showOutcomeSheet by remember { mutableStateOf(false) }
    var initialWait by remember(sessionId) { mutableStateOf(true) }

    val showLoadingSpinner = session == null && uiState !is SessionsUiState.Error &&
        (initialWait || uiState is SessionsUiState.Loading)
    val isRecording = recordingState is RecordingState.Recording &&
        (recordingState as RecordingState.Recording).sessionId == sessionId

    LaunchedEffect(sessionId) {
        viewModel.loadSession(sessionId)
    }

    LaunchedEffect(session, uiState, sessionId) {
        when {
            uiState is SessionsUiState.Error -> initialWait = false
            session?.id == sessionId -> initialWait = false
            else -> {}
        }
    }

    DisposableEffect(sessionId) {
        onDispose { viewModel.stopRecording() }
    }

    if (showDeleteConfirm && session != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete session?") },
            text = { Text("This removes \"${session!!.title}\" and its readings. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        val sid = session!!.id
                        viewModel.deleteSession(sid) { ok -> if (ok) onBack() }
                    },
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(session?.title ?: "Session") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (session != null && session!!.status != "complete") {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Filled.Delete, "Delete session", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    IconButton(onClick = onDeepDive) {
                        Icon(Icons.Filled.Analytics, "Deep Dive")
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                showLoadingSpinner -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState is SessionsUiState.Error -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            (uiState as SessionsUiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { viewModel.loadSession(sessionId) }) {
                            Text("Retry")
                        }
                    }
                }
                session != null -> {
                    val s = session!!
                    val canAiAnalyze = s.readings.isNotEmpty() ||
                        obdState == ObdBluetoothService.BtState.Connected
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (s.status != "complete") {
                            item {
                                RecordingCard(
                                    isRecording = isRecording,
                                    onToggleRecord = {
                                        if (isRecording) viewModel.stopRecording()
                                        else viewModel.startRecording(sessionId)
                                    },
                                )
                            }
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        "Vehicle",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = MaterialTheme.colorScheme.primary,
                                        ),
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${s.vehicleYear} ${s.vehicleMake} ${s.vehicleModel}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    if (!s.vehicleVin.isNullOrBlank()) {
                                        Text("VIN: ${s.vehicleVin}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    SessionTimingRow(
                                        createdAt = s.createdAt,
                                        completedAt = s.completedAt,
                                        status = s.status,
                                    )
                                    if (!s.customerConcern.isNullOrBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text("Concern:", style = MaterialTheme.typography.labelSmall)
                                        Text(s.customerConcern, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }

                        item {
                            ObdInlineCard(
                                obdState = obdState,
                                obdErr = obdErr,
                                permissionHint = obdPermissionHint,
                                onTryConnect = { tryConnectObd() },
                                onDisconnect = { viewModel.disconnectObd() },
                                onOpenLiveData = onOpenLiveData,
                            )
                        }

                        item {
                            Text(
                                "Readings (${s.readings.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }

                        if (s.readings.size >= 2) {
                            item { ReadingsChartSection(readings = s.readings) }
                        }

                        if (s.readings.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Text(
                                        "No readings yet. Connect your OBD adapter (use Live Data to pair), " +
                                            "then return here and tap Record to capture live data into this session.",
                                        modifier = Modifier.padding(16.dp),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }

                        items(s.readings, key = { it.id }) { reading ->
                            ReadingCard(reading = reading)
                        }

                        if (!s.maintenanceRecommendations.isNullOrBlank()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Maintenance recommendations",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Spacer(Modifier.height(4.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    FtdMarkdown(
                                        content = s.maintenanceRecommendations,
                                        modifier = Modifier.padding(12.dp),
                                        aiDiagnosticLayout = true,
                                    )
                                }
                            }
                        }

                        if (!s.aiSummary.isNullOrBlank()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Text("AI Analysis", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                Spacer(Modifier.height(4.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    FtdMarkdown(
                                        content = s.aiSummary,
                                        modifier = Modifier.padding(12.dp),
                                        aiDiagnosticLayout = true,
                                    )
                                }
                            }
                        }

                        if (s.repairActions.isNotEmpty() || s.repairNotes != null) {
                            item {
                                RepairOutcomeCard(
                                    repairActions = s.repairActions,
                                    resolved = s.repairResolved,
                                    notes = s.repairNotes,
                                )
                            }
                        }

                        item {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (s.status != "complete") {
                                    Button(
                                        onClick = onAiAnalyze,
                                        enabled = canAiAnalyze,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("AI Analyze")
                                    }
                                    OutlinedButton(
                                        onClick = { showOutcomeSheet = true },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Complete")
                                    }
                                } else {
                                    Button(
                                        onClick = onAiAnalyze,
                                        enabled = canAiAnalyze,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("AI Analyze")
                                    }
                                    OutlinedButton(
                                        onClick = onDeepDive,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Deep Dive")
                                    }
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = onInvestigate,
                                    enabled = canAiAnalyze,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("AI Investigate")
                                }
                            }
                        }
                        if (!canAiAnalyze) {
                            item {
                                Text(
                                    "Connect an OBD adapter above or record at least one reading to run AI analysis.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
                }
                else -> {
                    Text(
                        "Could not load this session.",
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
    }

    if (showOutcomeSheet && session != null) {
        SessionOutcomeSheet(
            onDismiss = { showOutcomeSheet = false },
            onSubmit = { request ->
                showOutcomeSheet = false
                viewModel.submitOutcome(session!!.id, request)
            },
        )
    }
}

@Composable
private fun ObdInlineCard(
    obdState: ObdBluetoothService.BtState,
    obdErr: String?,
    permissionHint: String?,
    onTryConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenLiveData: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "OBD adapter",
                style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.primary),
            )
            Spacer(Modifier.height(8.dp))
            permissionHint?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                )
                Spacer(Modifier.height(8.dp))
            }
            if (obdState == ObdBluetoothService.BtState.Error && !obdErr.isNullOrBlank()) {
                Text(
                    obdErr,
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                )
                Spacer(Modifier.height(8.dp))
            }
            ObdConnectionBar(
                state = obdState,
                onConnect = onTryConnect,
                onDisconnect = onDisconnect,
            )
            TextButton(onClick = onOpenLiveData) {
                Text("Full-screen Live Data & pairing")
            }
        }
    }
}

@Composable
private fun RecordingCard(
    isRecording: Boolean,
    onToggleRecord: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "rec")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isRecording) {
                    Icon(
                        Icons.Filled.FiberManualRecord,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .size(14.dp)
                            .alpha(pulseAlpha),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Column {
                    Text(
                        if (isRecording) "Recording live OBD data" else "Record live data",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        "Posts a snapshot about every 5 seconds while connected.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
            Button(onClick = onToggleRecord) {
                Text(if (isRecording) "Stop" else "Record")
            }
        }
    }
}

private val sessionChartColors = listOf(
    Color(0xFF4CAF50), Color(0xFFF44336), Color(0xFF2196F3), Color(0xFFFF9800),
)

@Composable
private fun ReadingsChartSection(readings: List<OdbReading>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "Sensor Trends",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.height(8.dp))
            FtdLineChart(
                series = listOf(
                    ChartSeries("STFT", "%", sessionChartColors[0], readings.map { it.fuelTrim }),
                    ChartSeries("RPM/100", "", sessionChartColors[2], readings.map { it.rpm?.div(100.0) }),
                    ChartSeries("Coolant", "°C", sessionChartColors[1], readings.map { it.coolantTemp }),
                ),
            )
        }
    }
}

@Composable
private fun ReadingCard(reading: OdbReading) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            reading.timestamp?.let { ts ->
                Text(
                    ts,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Spacer(Modifier.height(6.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    reading.rpm?.let {
                        Text(
                            "RPM: ${it.toInt()}",
                            style = MaterialTheme.typography.bodySmall.merge(FtdNumericStyle),
                        )
                    }
                    reading.coolantTemp?.let {
                        Text("Coolant: $it°C", style = MaterialTheme.typography.bodySmall.merge(FtdNumericStyle))
                    }
                    reading.fuelTrim?.let {
                        Text("Fuel trim: $it%", style = MaterialTheme.typography.bodySmall.merge(FtdNumericStyle))
                    }
                }
                Column(Modifier.weight(1f)) {
                    reading.voltage?.let {
                        Text("Battery: ${it}V", style = MaterialTheme.typography.bodySmall.merge(FtdNumericStyle))
                    }
                    reading.engineLoad?.let {
                        Text("Load: $it%", style = MaterialTheme.typography.bodySmall.merge(FtdNumericStyle))
                    }
                    if (reading.dtcCodes.isNotEmpty()) {
                        Text(
                            "DTCs: ${reading.dtcCodes.joinToString()}",
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionTimingRow(
    createdAt: String?,
    completedAt: String?,
    status: String,
) {
    val fmt = DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a").withZone(ZoneId.systemDefault())

    fun parseIso(iso: String?): Instant? = iso?.runCatching { Instant.parse(this) }?.getOrNull()

    val createdInstant = parseIso(createdAt)
    val completedInstant = parseIso(completedAt)

    val durationText: String? = if (createdInstant != null && completedInstant != null) {
        val secs = completedInstant.epochSecond - createdInstant.epochSecond
        when {
            secs < 60 -> "${secs}s"
            secs < 3600 -> "${secs / 60}m ${secs % 60}s"
            else -> "${secs / 3600}h ${(secs % 3600) / 60}m"
        }
    } else null

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (createdInstant != null) {
            Text(
                "Started: ${fmt.format(createdInstant)}",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
        if (status == "complete" && completedInstant != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Completed: ${fmt.format(completedInstant)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                if (durationText != null) {
                    Text(
                        "· $durationText",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun RepairOutcomeCard(
    repairActions: List<String>,
    resolved: Boolean?,
    notes: String?,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Repair Outcome",
                    style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.primary),
                )
                if (resolved == true) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = "Resolved",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Resolved", style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.primary))
                }
            }
            if (repairActions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Actions taken:", style = MaterialTheme.typography.labelSmall)
                repairActions.forEach { action ->
                    Text("  \u2022 $action", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!notes.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("Notes:", style = MaterialTheme.typography.labelSmall)
                Text(notes, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SessionOutcomeSheet(
    onDismiss: () -> Unit,
    onSubmit: (SessionOutcomeRequest) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedActions = remember { mutableListOf<String>().toMutableStateList() }
    var resolved by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                "Complete Session",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Record what was done so future diagnoses on this vehicle are smarter.",
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
            Spacer(Modifier.height(16.dp))

            Text("Repair actions", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CommonRepairActions.all.forEach { action ->
                    val selected = action in selectedActions
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (selected) selectedActions.remove(action) else selectedActions.add(action)
                        },
                        label = { Text(action, style = MaterialTheme.typography.bodySmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Issue resolved?", modifier = Modifier.weight(1f))
                Switch(checked = resolved, onCheckedChange = { resolved = it })
            }

            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
            )

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    onSubmit(
                        SessionOutcomeRequest(
                            repairActions = selectedActions.toList(),
                            resolved = resolved,
                            notes = notes.ifBlank { null },
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Complete & Save Outcome")
            }
        }
    }
}
