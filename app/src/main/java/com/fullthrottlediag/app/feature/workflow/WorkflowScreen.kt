package com.fullthrottlediag.app.feature.workflow

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.diagnostics.WorkflowState
import com.fullthrottlediag.app.core.diagnostics.sessionId
import com.fullthrottlediag.app.ui.components.MockDataBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowScreen(
    onBack: () -> Unit = {},
    onNavigateToSession: (Int) -> Unit = {},
    onNavigateToAiAnalysis: (Int) -> Unit = {},
    viewModel: WorkflowViewModel = hiltViewModel(),
) {
    val state by viewModel.workflowState.collectAsState()
    val liveFrame by viewModel.liveFrame.collectAsState()
    val frameHistory by viewModel.frameHistory.collectAsState()
    val alerts by viewModel.activeAlerts.collectAsState()
    val operatingState by viewModel.operatingState.collectAsState()
    val dataQuality by viewModel.dataQuality.collectAsState()
    val baseline by viewModel.baselineScan.collectAsState()

    val handleBack: () -> Unit = {
        when (state) {
            is WorkflowState.LiveDataActive,
            is WorkflowState.AiAnalysisRunning -> {
                viewModel.endSession()
                onBack()
            }
            is WorkflowState.Paused,
            is WorkflowState.Reconnecting -> {
                viewModel.returnToIdle()
                onBack()
            }
            else -> onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostics", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { innerPadding ->
    Surface(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        Column(modifier = Modifier.fillMaxSize()) {
            MockDataBanner()
            AnimatedContent(
                targetState = state::class,
                label = "workflow",
                modifier = Modifier.weight(1f),
            ) { _ ->
            when (val s = state) {
                is WorkflowState.Idle -> IdleContent(
                    onConnect = { viewModel.connectAdapter() },
                )
                is WorkflowState.AdapterDetected -> AdapterDetectedContent(s)
                is WorkflowState.VehiclePowerDetected -> VehiclePowerContent()
                is WorkflowState.VehicleIdentified -> VehicleIdentifiedContent(s)
                is WorkflowState.ManualVehicleSelection -> ManualVehicleContent(
                    onConfirm = { make, model, year, vin ->
                        viewModel.confirmVehicle(make, model, year, vin)
                    },
                )
                is WorkflowState.SessionCreated -> SessionCreatedContent(s)
                is WorkflowState.InitialScanRunning -> InitialScanContent(
                    state = s,
                    liveRpm = liveFrame?.rpm,
                    liveSpeed = liveFrame?.speed,
                )
                is WorkflowState.LiveDataActive -> LiveDataActiveContent(
                    state = s,
                    operatingState = operatingState,
                    dataQuality = dataQuality?.score,
                    alertCount = alerts.size,
                    liveRpm = liveFrame?.rpm,
                    liveSpeed = liveFrame?.speed,
                    liveCoolant = liveFrame?.coolantTemp,
                    liveVoltage = liveFrame?.voltage,
                    liveFuelTrim = liveFrame?.fuelTrim,
                    liveO2 = liveFrame?.o2Voltage,
                    onEndSession = { viewModel.endSession() },
                    onViewSession = { onNavigateToSession(s.sid) },
                )
                is WorkflowState.AiAnalysisRunning -> AiRunningContent(
                    state = s,
                    onViewAnalysis = { onNavigateToAiAnalysis(s.sid) },
                )
                is WorkflowState.Paused -> PausedContent(s)
                is WorkflowState.Reconnecting -> ReconnectingContent(s)
                is WorkflowState.SessionReview -> SessionReviewContent(
                    state = s,
                    dtcCount = baseline?.dtcStored?.size ?: 0,
                    onClose = { viewModel.closeSession() },
                    onViewSession = { onNavigateToSession(s.sid) },
                    onAiAnalysis = { onNavigateToAiAnalysis(s.sid) },
                )
                is WorkflowState.SessionClosed -> SessionClosedContent(
                    state = s,
                    onNewSession = { viewModel.returnToIdle() },
                    onViewSession = { onNavigateToSession(s.sid) },
                )
                is WorkflowState.ConnectionError -> ConnectionErrorContent(
                    state = s,
                    onRetry = { viewModel.retryConnection(); viewModel.connectAdapter() },
                    onCancel = { viewModel.returnToIdle() },
                )
            }
        }
        }
    }
    }
}

@Composable
private fun IdleContent(onConnect: () -> Unit) {
    CenteredColumn {
        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Ready to Diagnose", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Connect your OBD-II adapter to begin",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(32.dp))
        Button(onClick = onConnect, modifier = Modifier.fillMaxWidth(0.7f)) {
            Icon(Icons.Filled.Cable, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Connect to Vehicle")
        }
    }
}

@Composable
private fun AdapterDetectedContent(state: WorkflowState.AdapterDetected) {
    CenteredColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("Scanner Connected", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(state.adapterName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Text("Waiting for ignition / vehicle network...",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun VehiclePowerContent() {
    CenteredColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("Vehicle Detected", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Establishing communication...", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun VehicleIdentifiedContent(state: WorkflowState.VehicleIdentified) {
    CenteredColumn {
        Icon(Icons.Filled.DirectionsCar, contentDescription = null, modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Vehicle Identified", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text("${state.year} ${state.make} ${state.model}",
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (state.vin != null) {
            Spacer(Modifier.height(4.dp))
            Text("VIN: ${state.vin}", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Text("Creating session...", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun ManualVehicleContent(onConfirm: (String, String, Int, String?) -> Unit) {
    var make by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var year by remember { mutableIntStateOf(2024) }
    var vin by remember { mutableStateOf("") }

    CenteredColumn {
        Text("Enter Vehicle Info", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("VIN could not be read automatically",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(value = make, onValueChange = { make = it }, label = { Text("Make") },
            modifier = Modifier.fillMaxWidth(0.8f))
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model") },
            modifier = Modifier.fillMaxWidth(0.8f))
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = year.toString(),
            onValueChange = { year = it.toIntOrNull() ?: year },
            label = { Text("Year") },
            modifier = Modifier.fillMaxWidth(0.8f),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = vin, onValueChange = { vin = it }, label = { Text("VIN (optional)") },
            modifier = Modifier.fillMaxWidth(0.8f))
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { onConfirm(make, model, year, vin.ifBlank { null }) },
            enabled = make.isNotBlank() && model.isNotBlank(),
            modifier = Modifier.fillMaxWidth(0.7f),
        ) {
            Text("Continue")
        }
    }
}

@Composable
private fun SessionCreatedContent(state: WorkflowState.SessionCreated) {
    CenteredColumn {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Session Started", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid}", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun InitialScanContent(
    state: WorkflowState.InitialScanRunning,
    liveRpm: Double? = null,
    liveSpeed: Double? = null,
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
    val total = steps.size

    CenteredColumn {
        Text("Scanning Vehicle", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { done.toFloat() / total },
            modifier = Modifier.fillMaxWidth(0.7f),
        )
        Spacer(Modifier.height(16.dp))
        steps.forEach { (label, complete) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                if (complete) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.width(12.dp))
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (liveRpm != null || liveSpeed != null) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                liveRpm?.let { PidCard("RPM", it.toInt().toString(), Modifier.width(100.dp)) }
                liveSpeed?.let { PidCard("Speed", "${it.toInt()} mph", Modifier.width(100.dp)) }
            }
        }
    }
}

@Composable
private fun LiveDataActiveContent(
    state: WorkflowState.LiveDataActive,
    operatingState: String,
    dataQuality: Double?,
    alertCount: Int,
    liveRpm: Double?,
    liveSpeed: Double?,
    liveCoolant: Double?,
    liveVoltage: Double?,
    liveFuelTrim: Double?,
    liveO2: Double?,
    onEndSession: () -> Unit,
    onViewSession: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Live Diagnostics", style = MaterialTheme.typography.headlineSmall)
                Text("Session #${state.sid} | ${state.readingCount} readings",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Filled.BluetoothConnected, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(8.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip("State: ${operatingState.replace("_", " ")}", Modifier.weight(1f))
            StatusChip("Quality: ${((dataQuality ?: 0.0) * 100).toInt()}%", Modifier.weight(1f))
            if (alertCount > 0) {
                StatusChip("$alertCount alerts", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PidCard("RPM", liveRpm?.toInt()?.toString() ?: "--", Modifier.weight(1f))
            PidCard("Speed", "${liveSpeed?.toInt() ?: "--"} mph", Modifier.weight(1f))
            PidCard("Coolant", "${liveCoolant?.toInt() ?: "--"}\u00B0C", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PidCard("Voltage", "${String.format("%.1f", liveVoltage ?: 0.0)}V", Modifier.weight(1f))
            PidCard("STFT", "${String.format("%.1f", liveFuelTrim ?: 0.0)}%", Modifier.weight(1f))
            PidCard("O2", "${String.format("%.2f", liveO2 ?: 0.0)}V", Modifier.weight(1f))
        }

        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onViewSession, modifier = Modifier.weight(1f)) {
                Text("View Session")
            }
            Button(
                onClick = onEndSession,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("End Session")
            }
        }
    }
}

@Composable
private fun AiRunningContent(state: WorkflowState.AiAnalysisRunning, onViewAnalysis: () -> Unit) {
    CenteredColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("AI Analysis in Progress", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid} | ${state.readingCount} readings",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onViewAnalysis) { Text("View Analysis") }
    }
}

@Composable
private fun PausedContent(state: WorkflowState.Paused) {
    val elapsed = (System.currentTimeMillis() - state.pausedAtMs) / 1000
    CenteredColumn {
        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(16.dp))
        Text("Connection Lost", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid} paused",
            style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(4.dp))
        Text("Reason: ${state.reason.name.replace("_", " ").lowercase()}",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text("Attempting reconnect... (${elapsed}s)",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun ReconnectingContent(state: WorkflowState.Reconnecting) {
    CenteredColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("Reconnecting", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Attempt ${state.attemptCount} for session #${state.sid}",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SessionReviewContent(
    state: WorkflowState.SessionReview,
    dtcCount: Int,
    onClose: () -> Unit,
    onViewSession: () -> Unit,
    onAiAnalysis: () -> Unit,
) {
    CenteredColumn {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Session Complete", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid}", style = MaterialTheme.typography.bodyLarge)
        if (dtcCount > 0) {
            Spacer(Modifier.height(4.dp))
            Text("$dtcCount DTCs found", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAiAnalysis, modifier = Modifier.fillMaxWidth(0.7f)) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Run AI Analysis")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onViewSession, modifier = Modifier.fillMaxWidth(0.7f)) {
            Text("View Full Session")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth(0.7f)) {
            Text("Close & Archive")
        }
    }
}

@Composable
private fun SessionClosedContent(
    state: WorkflowState.SessionClosed,
    onNewSession: () -> Unit,
    onViewSession: () -> Unit,
) {
    CenteredColumn {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.tertiary)
        Spacer(Modifier.height(16.dp))
        Text("Session Saved", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid} archived",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onNewSession, modifier = Modifier.fillMaxWidth(0.7f)) {
            Text("New Diagnosis")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onViewSession, modifier = Modifier.fillMaxWidth(0.7f)) {
            Text("View Session")
        }
    }
}

@Composable
private fun ConnectionErrorContent(
    state: WorkflowState.ConnectionError,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    CenteredColumn {
        Icon(Icons.Filled.Error, contentDescription = null, modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(16.dp))
        Text("Connection Failed", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(state.message, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(24.dp))
        if (state.recoverable) {
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth(0.7f)) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Retry")
            }
            Spacer(Modifier.height(8.dp))
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth(0.7f)) {
            Text("Back")
        }
    }
}

@Composable
private fun CenteredColumn(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            content()
        }
    }
}

@Composable
private fun StatusChip(text: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Text(
            text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun PidCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
