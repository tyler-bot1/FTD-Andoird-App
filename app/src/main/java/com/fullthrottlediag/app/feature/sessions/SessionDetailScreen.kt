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
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SmartToy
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.MockObdConfig
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.model.CommonRepairActions
import com.fullthrottlediag.app.core.model.LeroyAnalysisState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.core.model.OutcomeStructured
import com.fullthrottlediag.app.core.model.SessionOutcomeRequest
import com.fullthrottlediag.app.ui.components.ChartSeries
import com.fullthrottlediag.app.ui.components.FtdLineChart
import com.fullthrottlediag.app.ui.components.FtdMarkdown
import com.fullthrottlediag.app.ui.components.LeroyPulseBadge
import com.fullthrottlediag.app.ui.components.ObdConnectionBar
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdNumericStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(
    sessionId: Int,
    onBack: () -> Unit,
    onAiAnalyze: () -> Unit,
    onOpenLiveData: () -> Unit,
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    TrackScreen("session_detail")
    val context = LocalContext.current
    val session by viewModel.selectedSession.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val recordingState by viewModel.recordingState.collectAsState()
    val obdState by viewModel.obdBluetoothState.collectAsState()
    val obdErr by viewModel.obdConnectError.collectAsState()
    val authorizations by viewModel.authorizations.collectAsState()
    val recordingSampleCount by viewModel.recordingSampleCount.collectAsState()
    val lastRecordingPostedAtMs by viewModel.lastRecordingPostedAtMs.collectAsState()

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
        if (MockObdConfig.enabled) {
            obdPermissionHint = null
            viewModel.connectObd("")
            return
        }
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

    val sessionForDelete = session
    if (showDeleteConfirm && sessionForDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete session?") },
            text = { Text("This removes \"${sessionForDelete.title}\" and its readings. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteSession(sessionForDelete.id) { ok -> if (ok) onBack() }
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
                    if (session != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Filled.Delete, "Delete session", tint = MaterialTheme.colorScheme.error)
                        }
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
                    val s = session ?: return@Box
                    val canAiAnalyze = s.readings.isNotEmpty()
                    val isActive = s.status != "complete"
                    var visibleReadingCount by remember { mutableIntStateOf(5) }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Vehicle info card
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
                                        autoClosedAt = s.autoClosedAt,
                                    )
                                    if (!s.customerConcern.isNullOrBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text("Concern:", style = MaterialTheme.typography.labelSmall)
                                        Text(s.customerConcern, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }

                        // Primary action bar — always visible near top
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isActive) {
                                    Button(
                                        onClick = onOpenLiveData,
                                        modifier = Modifier.fillMaxWidth().height(52.dp),
                                    ) {
                                        Icon(Icons.Filled.Cable, null, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Full-Screen Live Data & Pairing", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        ),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                if (s.autoClosedAt != null) "Session Auto-Closed" else "Session Completed",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            )
                                            Text(
                                                "Live streaming unavailable",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                ),
                                            )
                                        }
                                    }
                                }

                                val hasAiAnalysis = !s.aiSummary.isNullOrBlank()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = onAiAnalyze,
                                        enabled = canAiAnalyze,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        LeroyPulseBadge(
                                            modifier = Modifier.size(20.dp),
                                            size = 20.dp,
                                            showWordmark = false,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (hasAiAnalysis) "Continue with Leroy" else "Analyze with Leroy")
                                    }
                                    if (isActive) {
                                        OutlinedButton(
                                            onClick = { showOutcomeSheet = true },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Complete Session")
                                        }
                                    }
                                }

                                if (!canAiAnalyze && isActive) {
                                    Text(
                                        "Record live data to capture at least one reading, then Analyze with Leroy becomes available.",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }

                        // Recording card (active sessions only)
                        if (isActive) {
                            item {
                                RecordingCard(
                                    isRecording = isRecording,
                                    samplesPosted = recordingSampleCount,
                                    lastPostedAtMs = lastRecordingPostedAtMs,
                                    onToggleRecord = {
                                        if (isRecording) viewModel.stopRecording()
                                        else viewModel.startRecording(sessionId)
                                    },
                                )
                            }
                        }

                        // OBD adapter card (active sessions only)
                        if (isActive) {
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
                        }

                        // Readings header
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
                                        if (isActive)
                                            "No readings yet. Connect your OBD adapter (use Live Data to pair), " +
                                                "then return here and tap Record to capture live data into this session."
                                        else
                                            "No readings were captured during this session.",
                                        modifier = Modifier.padding(16.dp),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }

                        // Paginated readings — show visibleReadingCount at a time
                        val visibleReadings = s.readings.take(visibleReadingCount)
                        items(visibleReadings, key = { it.id }) { reading ->
                            ReadingCard(reading = reading)
                        }

                        if (s.readings.size > visibleReadingCount) {
                            val remaining = s.readings.size - visibleReadingCount
                            val nextBatch = minOf(10, remaining)
                            item {
                                TextButton(
                                    onClick = { visibleReadingCount += nextBatch },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Show $nextBatch more ($remaining remaining)")
                                }
                            }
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

                        val aiSummaryValue = s.aiSummary
                        if (!aiSummaryValue.isNullOrBlank()) {
                            item {
                                AiAnalysisSummaryCard(
                                    aiSummary = aiSummaryValue,
                                    onContinue = onAiAnalyze,
                                )
                            }
                        }

                        // Authorization status cards
                        if (authorizations.isNotEmpty()) {
                            items(authorizations, key = { "auth-${it.id}" }) { auth ->
                                com.fullthrottlediag.app.feature.authorize.AuthorizationStatusCard(
                                    authorization = auth,
                                )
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

    val sessionForOutcome = session
    if (showOutcomeSheet && sessionForOutcome != null) {
        // Extract likely-cause candidates from the latest AI summary. This is a
        // best-effort heuristic until structured Leroy conclusions are hoisted
        // into the session detail viewmodel — we grab the first handful of
        // bullet-like lines below a "likely causes" header. Empty list is OK:
        // the sheet still lets the tech type a free-form confirmed cause.
        val aiLikelyCauses = remember(sessionForOutcome.aiSummary) {
            extractLikelyCauseLabels(sessionForOutcome.aiSummary)
        }
        SessionOutcomeSheet(
            onDismiss = { showOutcomeSheet = false },
            aiLikelyCauses = aiLikelyCauses,
            onSubmit = { request ->
                showOutcomeSheet = false
                viewModel.submitOutcome(sessionForOutcome.id, request)
            },
        )
    }
}

/**
 * Heuristic extraction of candidate cause labels from the AI summary markdown.
 * Looks for lines under a "likely causes" / "probable causes" heading and
 * pulls the bullet text. Returns at most 5 entries, deduplicated.
 */
private fun extractLikelyCauseLabels(aiSummary: String?): List<String> {
    if (aiSummary.isNullOrBlank()) return emptyList()
    val lines = aiSummary.lines()
    val headerIdx = lines.indexOfFirst { line ->
        val lower = line.lowercase()
        ("likely cause" in lower || "probable cause" in lower) && line.trimEnd().endsWith(":") ||
            lower.startsWith("#") && ("likely cause" in lower || "probable cause" in lower)
    }
    val start = if (headerIdx >= 0) headerIdx + 1 else 0
    val candidates = mutableListOf<String>()
    for (i in start until lines.size) {
        val raw = lines[i].trim()
        if (raw.isEmpty()) {
            if (candidates.isNotEmpty()) break else continue
        }
        val bullet = when {
            raw.startsWith("- ") -> raw.removePrefix("- ")
            raw.startsWith("* ") -> raw.removePrefix("* ")
            raw.startsWith("• ") -> raw.removePrefix("• ")
            raw.firstOrNull()?.isDigit() == true && raw.contains(". ") -> raw.substringAfter(". ")
            else -> continue
        }
        val cleaned = bullet
            .substringBefore(" —")
            .substringBefore(" - ")
            .substringBefore(": ")
            .trim()
            .take(80)
        if (cleaned.isNotEmpty() && cleaned !in candidates) {
            candidates.add(cleaned)
            if (candidates.size >= 5) break
        }
    }
    return candidates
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
    samplesPosted: Int,
    lastPostedAtMs: Long?,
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
                    when {
                        isRecording && samplesPosted > 0 -> {
                            val timeStr = lastPostedAtMs?.let {
                                DateFormat.getTimeInstance(DateFormat.MEDIUM).format(it)
                            } ?: "—"
                            Text(
                                "$samplesPosted sample(s) posted · last at $timeStr",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                        isRecording -> {
                            Text(
                                "Waiting for OBD frames… Connect the adapter above (mock mode connects automatically when you tap Record).",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                        else -> {
                            Text(
                                "Posts a snapshot about every 5 seconds while the adapter is connected.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
            Button(onClick = onToggleRecord) {
                Text(if (isRecording) "Stop" else "Record")
            }
        }
    }
}

private val sessionChartColors = listOf(
    Color(0xFF31D8F0), Color(0xFF23C96B), Color(0xFF25E3D8), Color(0xFFD7A63A),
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
                showStats = true,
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
    autoClosedAt: Long? = null,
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
            val label = if (autoClosedAt != null) "Auto-closed" else "Completed"
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$label: ${fmt.format(completedInstant)}",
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

/**
 * Converts a raw [aiSummary] into safe human-readable Markdown.
 *
 * The backend stores the final Leroy [LeroyAnalysisState] JSON in the
 * diagnostic_sessions.ai_summary column. If the string starts with `{`
 * we parse it and rebuild a clean Markdown summary; otherwise we pass it
 * through unchanged (it's already proper Markdown from an older analysis).
 */
private val _aiSummaryJson by lazy { Json { ignoreUnknownKeys = true } }

/**
 * The backend stores ai_summary in a 5000-char column, so longer analyses
 * arrive truncated mid-document and the strict kotlinx parser rejects them.
 * We walk the string, balance braces/brackets, and drop the last partial
 * element so the leading (most important) fields can still be parsed.
 */
private fun repairTruncatedJsonForSession(raw: String): String {
    val sb = StringBuilder(raw.length + 16)
    var inString = false
    var escape = false
    val openStack = ArrayDeque<Char>()
    var lastSafeLength = 0
    var expectValue = false
    for (c in raw) {
        sb.append(c)
        if (escape) { escape = false; continue }
        if (inString) {
            if (c == '\\') { escape = true; continue }
            if (c == '"') {
                inString = false
                if (expectValue || (openStack.isNotEmpty() && openStack.last() == '[')) {
                    lastSafeLength = sb.length
                    expectValue = false
                }
            }
            continue
        }
        when (c) {
            '"' -> inString = true
            ':' -> expectValue = true
            '{' -> { openStack.addLast('{'); expectValue = false }
            '[' -> { openStack.addLast('['); expectValue = false }
            '}' -> {
                if (openStack.isNotEmpty() && openStack.last() == '{') openStack.removeLast()
                lastSafeLength = sb.length; expectValue = false
            }
            ']' -> {
                if (openStack.isNotEmpty() && openStack.last() == '[') openStack.removeLast()
                lastSafeLength = sb.length; expectValue = false
            }
            ',' -> { lastSafeLength = sb.length; expectValue = false }
        }
    }
    if (inString || sb.length > lastSafeLength) sb.setLength(lastSafeLength)
    while (sb.isNotEmpty() && (sb.last() == ',' || sb.last().isWhitespace())) {
        sb.setLength(sb.length - 1)
    }
    openStack.clear()
    var ins = false
    var esc = false
    for (c in sb) {
        if (esc) { esc = false; continue }
        if (ins) {
            if (c == '\\') esc = true
            else if (c == '"') ins = false
            continue
        }
        when (c) {
            '"' -> ins = true
            '{' -> openStack.addLast('{')
            '[' -> openStack.addLast('[')
            '}' -> if (openStack.isNotEmpty() && openStack.last() == '{') openStack.removeLast()
            ']' -> if (openStack.isNotEmpty() && openStack.last() == '[') openStack.removeLast()
        }
    }
    while (openStack.isNotEmpty()) {
        sb.append(if (openStack.removeLast() == '{') '}' else ']')
    }
    return sb.toString()
}

private fun parseAnalysisStateLenient(raw: String): LeroyAnalysisState? {
    return try {
        _aiSummaryJson.decodeFromString(LeroyAnalysisState.serializer(), raw)
    } catch (_: Exception) {
        try {
            _aiSummaryJson.decodeFromString(
                LeroyAnalysisState.serializer(),
                repairTruncatedJsonForSession(raw),
            )
        } catch (_: Exception) {
            null
        }
    }
}

private fun sanitizeAiSummaryForDisplay(raw: String): String {
    val t = raw.trimStart()
    if (!t.startsWith("{")) return raw
    val parsed = parseAnalysisStateLenient(raw)
    if (parsed != null) {
        return buildString {
            val summary = parsed.currentAssessment.summary
                .takeIf { it.isNotBlank() && !it.trimStart().startsWith("{") }
            if (summary != null) {
                appendLine("**Assessment:** $summary")
                appendLine()
            }
            parsed.faultDomain?.let { domain ->
                val label = domain.replace("_", " ")
                    .split(" ").joinToString(" ") { it.replaceFirstChar(Char::uppercaseChar) }
                appendLine("**Fault Domain:** $label")
                appendLine()
            }
            if (parsed.likelyCauses.isNotEmpty()) {
                appendLine("### Likely Causes")
                parsed.likelyCauses.forEach { cause ->
                    val pct = (cause.confidence * 100).toInt()
                    appendLine("- **${cause.label}** ($pct%)")
                    if (cause.explanation.isNotBlank()) appendLine("  ${cause.explanation}")
                }
                appendLine()
            }
            if (parsed.recommendedNextChecks.isNotEmpty()) {
                appendLine("### Recommended Next Steps")
                parsed.recommendedNextChecks.forEachIndexed { i, check ->
                    appendLine("${i + 1}. **${check.action}**")
                    if (check.rationale.isNotBlank()) appendLine("   ${check.rationale}")
                }
                appendLine()
            }
            parsed.customerSummary
                ?.takeIf { it.isNotBlank() && !it.trimStart().startsWith("{") }
                ?.let {
                    appendLine("### For the Customer")
                    appendLine(it)
                }
        }.trim().ifBlank { "Analysis complete. Open the Leroy tab for the full breakdown." }
    }
    // Not a LeroyAnalysisState (or unparseable even after repair) — try
    // pulling a summary out of common top-level keys.
    return try {
        val repaired = repairTruncatedJsonForSession(raw)
        val obj = _aiSummaryJson.parseToJsonElement(repaired).jsonObject
        val text = obj["leroy_conclusion"]?.jsonPrimitive?.contentOrNull
            ?: obj["summary"]?.jsonPrimitive?.contentOrNull
            ?: obj["final_summary"]?.jsonPrimitive?.contentOrNull
            ?: obj["current_assessment"]?.jsonObject?.get("summary")?.jsonPrimitive?.contentOrNull
        text?.takeIf { !it.trimStart().startsWith("{") }
            ?: "Analysis complete. Open the Leroy tab for the full breakdown."
    } catch (_: Exception) {
        "Analysis complete. Open the Leroy tab for the full breakdown."
    }
}

@Composable
private fun AiAnalysisSummaryCard(
    aiSummary: String,
    onContinue: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeroyPulseBadge(
                    modifier = Modifier.size(24.dp),
                    size = 24.dp,
                    showWordmark = false,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Leroy's Analysis",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    ),
                )
            }
            Spacer(Modifier.height(10.dp))
            FtdMarkdown(
                content = sanitizeAiSummaryForDisplay(aiSummary),
                modifier = Modifier.fillMaxWidth(),
                aiDiagnosticLayout = true,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            ) {
                LeroyPulseBadge(
                    modifier = Modifier.size(20.dp),
                    size = 20.dp,
                    showWordmark = false,
                )
                Spacer(Modifier.width(6.dp))
                Text("Continue Diagnosis with Leroy")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SessionOutcomeSheet(
    onDismiss: () -> Unit,
    aiLikelyCauses: List<String> = emptyList(),
    onSubmit: (SessionOutcomeRequest) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedActions = remember { mutableListOf<String>().toMutableStateList() }
    var resolved by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    // Cause-confirmation state. `selectedCauseIdx` is the tapped AI cause index
    // (or -1 = none / "Other"). `customCause` is used for the free-text fallback.
    var selectedCauseIdx by remember { mutableIntStateOf(if (aiLikelyCauses.isEmpty()) -1 else Int.MIN_VALUE) }
    var customCause by remember { mutableStateOf("") }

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

            // ── Cause confirmation ──────────────────────────────────────────
            // Shown only when the AI surfaced probable causes. The tech's tap
            // tells us which (if any) of the AI's hypotheses was correct —
            // this is the core signal that will train shop-level intelligence.
            if (aiLikelyCauses.isNotEmpty()) {
                Text("Which cause was confirmed?", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    aiLikelyCauses.forEachIndexed { idx, cause ->
                        FilterChip(
                            selected = selectedCauseIdx == idx,
                            onClick = { selectedCauseIdx = idx },
                            label = { Text(cause, style = MaterialTheme.typography.bodySmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                    FilterChip(
                        selected = selectedCauseIdx == -1,
                        onClick = { selectedCauseIdx = -1 },
                        label = { Text("Other / none of these", style = MaterialTheme.typography.bodySmall) },
                    )
                }
                if (selectedCauseIdx == -1) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customCause,
                        onValueChange = { customCause = it },
                        label = { Text("Actual cause (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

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
                    val (confirmedCause, aiCauseCorrect, aiCauseRank) = when {
                        selectedCauseIdx >= 0 && selectedCauseIdx < aiLikelyCauses.size ->
                            Triple(aiLikelyCauses[selectedCauseIdx], true, selectedCauseIdx + 1)
                        selectedCauseIdx == -1 && customCause.isNotBlank() ->
                            Triple(customCause.trim(), false, null)
                        selectedCauseIdx == -1 && aiLikelyCauses.isNotEmpty() ->
                            Triple<String?, Boolean?, Int?>(null, false, null)
                        else ->
                            Triple<String?, Boolean?, Int?>(null, null, null)
                    }
                    val structured = if (confirmedCause != null || aiCauseCorrect != null) {
                        OutcomeStructured(
                            aiCauseCorrect = aiCauseCorrect,
                            aiCauseRank = aiCauseRank,
                            partsReplaced = selectedActions.toList().ifEmpty { null },
                        )
                    } else null
                    onSubmit(
                        SessionOutcomeRequest(
                            repairActions = selectedActions.toList(),
                            resolved = resolved,
                            notes = notes.ifBlank { null },
                            confirmedCause = confirmedCause,
                            aiCauseCorrect = aiCauseCorrect,
                            outcomeStructured = structured,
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
