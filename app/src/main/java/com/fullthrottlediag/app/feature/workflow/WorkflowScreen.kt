package com.fullthrottlediag.app.feature.workflow

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.diagnostics.ConnectingPhase
import com.fullthrottlediag.app.core.diagnostics.WorkflowState
import com.fullthrottlediag.app.core.diagnostics.sessionId
import com.fullthrottlediag.app.ui.components.ChartSeries
import com.fullthrottlediag.app.ui.components.FtdLineChart
import com.fullthrottlediag.app.ui.components.MockDataBanner
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdHudTileUnit
import com.fullthrottlediag.app.ui.theme.FtdHudTileValue
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdOrangeLight
import com.fullthrottlediag.app.ui.theme.FtdSparkline

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowScreen(
    onBack: () -> Unit = {},
    onNavigateToSession: (Int) -> Unit = {},
    onNavigateToAiAnalysis: (Int) -> Unit = {},
    viewModel: WorkflowViewModel = hiltViewModel(),
) {
    val state        by viewModel.workflowState.collectAsState()
    val liveFrame    by viewModel.liveFrame.collectAsState()
    val frameHistory by viewModel.frameHistory.collectAsState()
    val alerts       by viewModel.activeAlerts.collectAsState()
    val operatingState by viewModel.operatingState.collectAsState()
    val dataQuality  by viewModel.dataQuality.collectAsState()
    val baseline     by viewModel.baselineScan.collectAsState()

    val handleBack: () -> Unit = {
        when (state) {
            is WorkflowState.Paused,
            is WorkflowState.Reconnecting -> { viewModel.returnToIdle(); onBack() }
            else -> onBack()
        }
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Diagnostics", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text("LIVE SESSION MONITOR", style = FtdHudTileLabel.copy(color = FtdGray400))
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
                    label = "workflow",
                    modifier = Modifier.weight(1f),
                ) { _ ->
                    when (val s = state) {
                        is WorkflowState.Idle                -> IdleContent(onConnect = { viewModel.connectAdapter() })
                        is WorkflowState.AdapterDetected     -> AdapterDetectedContent(s)
                        is WorkflowState.VehiclePowerDetected -> VehiclePowerContent(s)
                        is WorkflowState.VehicleIdentified   -> VehicleIdentifiedContent(s)
                        is WorkflowState.ManualVehicleSelection -> ManualVehicleContent(
                            onConfirm = { make, model, year, vin -> viewModel.confirmVehicle(make, model, year, vin) },
                        )
                        is WorkflowState.SessionCreated      -> SessionCreatedContent(s)
                        is WorkflowState.InitialScanRunning  -> InitialScanContent(
                            state    = s,
                            liveRpm  = liveFrame?.rpm,
                            liveSpeed = liveFrame?.speed,
                        )
                        is WorkflowState.LiveDataActive -> LiveDataActiveContent(
                            state          = s,
                            operatingState = operatingState,
                            dataQuality    = dataQuality?.score,
                            alertCount     = alerts.size,
                            liveFrame      = liveFrame,
                            frameHistory   = frameHistory,
                            onEndSession   = { viewModel.endSession() },
                            onViewSession  = { onNavigateToSession(s.sid) },
                        )
                        is WorkflowState.AiAnalysisRunning -> AiRunningContent(
                            state = s, onViewAnalysis = { onNavigateToAiAnalysis(s.sid) },
                        )
                        is WorkflowState.LeroyActive -> AiRunningContent(
                            state = WorkflowState.AiAnalysisRunning(s.sid, s.readingCount),
                            onViewAnalysis = { onNavigateToAiAnalysis(s.sid) },
                        )
                        is WorkflowState.Paused              -> PausedContent(s)
                        is WorkflowState.Reconnecting        -> ReconnectingContent(s)
                        is WorkflowState.SessionReview       -> SessionReviewContent(
                            state = s, dtcCount = baseline?.dtcStored?.size ?: 0,
                            onClose = { viewModel.closeSession() },
                            onViewSession = { onNavigateToSession(s.sid) },
                            onAiAnalysis  = { onNavigateToAiAnalysis(s.sid) },
                        )
                        is WorkflowState.SessionClosed       -> SessionClosedContent(
                            state = s,
                            onNewSession  = { viewModel.returnToIdle() },
                            onViewSession = { onNavigateToSession(s.sid) },
                        )
                        is WorkflowState.ConnectionError     -> ConnectionErrorContent(
                            state   = s,
                            onRetry = { viewModel.retryConnection(); viewModel.connectAdapter() },
                            onCancel = { viewModel.returnToIdle() },
                        )
                    }
                }
            }
        }
    }
}

// ─── Live Data Active (main view the user sees) ───────────────────────────────

@Composable
private fun LiveDataActiveContent(
    state: WorkflowState.LiveDataActive,
    operatingState: String,
    dataQuality: Double?,
    alertCount: Int,
    liveFrame: ObdFrame?,
    frameHistory: List<ObdFrame>,
    onEndSession: () -> Unit,
    onViewSession: () -> Unit,
) {
    val liveRpm = liveFrame?.rpm
    val liveSpeed = liveFrame?.speed
    val liveCoolant = liveFrame?.coolantTemp
    val liveEngineLoad = liveFrame?.engineLoad
    val liveThrottle = liveFrame?.throttlePos
    val liveVoltage = liveFrame?.voltage
    val liveO2 = liveFrame?.o2Voltage
    val liveFuelTrim = liveFrame?.fuelTrim
    val liveMaf = liveFrame?.mafRate
    val liveIntake = liveFrame?.intakeTemp
    val liveMap = liveFrame?.fuelPressure
    val liveTiming = liveFrame?.timingAdvance
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // ── Header ─────────────────────────────────────────────────────────
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    "Live Diagnostics",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = FtdGray100,
                    ),
                )
                Text(
                    "Session #${state.sid}  ·  ${state.readingCount} readings",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
            }
            Icon(Icons.Filled.BluetoothConnected, contentDescription = null, tint = FtdOrange)
        }

        // ── Status chips ────────────────────────────────────────────────────
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip("State: ${operatingState.replace("_", " ")}", Modifier.weight(1f))
            StatusChip("Quality: ${((dataQuality ?: 0.0) * 100).toInt()}%", Modifier.weight(1f))
            if (alertCount > 0) StatusChip("$alertCount alerts", Modifier.weight(1f))
        }

        // ── Sensor grid: 12 tiles (4×3), weighted rows fill vertical space ───
        val tileModifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .heightIn(min = 90.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PidCard(
                    label = "ENGINE RPM",
                    value = liveRpm?.toInt()?.toString() ?: "--",
                    unit = "rpm",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.rpm } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
                PidCard(
                    label = "SPEED",
                    value = liveSpeed?.toInt()?.toString() ?: "--",
                    unit = "mph",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.speed } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
                PidCard(
                    label = "COOLANT",
                    value = liveCoolant?.toInt()?.toString() ?: "--",
                    unit = "°C",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.coolantTemp } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
                PidCard(
                    label = "ENGINE LOAD",
                    value = String.format("%.1f", liveEngineLoad ?: 0.0),
                    unit = "%",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.engineLoad } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PidCard(
                    label = "THROTTLE",
                    value = String.format("%.1f", liveThrottle ?: 0.0),
                    unit = "%",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.throttlePos } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
                PidCard(
                    label = "BATTERY",
                    value = String.format("%.1f", liveVoltage ?: 0.0),
                    unit = "V",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.voltage } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
                PidCard(
                    label = "O2 SENSOR",
                    value = String.format("%.2f", liveO2 ?: 0.0),
                    unit = "V",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.o2Voltage } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
                PidCard(
                    label = "FUEL TRIM",
                    value = String.format("%.1f", liveFuelTrim ?: 0.0),
                    unit = "%",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.fuelTrim } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PidCard(
                    label = "MAF",
                    value = String.format("%.2f", liveMaf ?: 0.0),
                    unit = "g/s",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.mafRate } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
                PidCard(
                    label = "INTAKE TEMP",
                    value = String.format("%.1f", liveIntake ?: 0.0),
                    unit = "°C",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.intakeTemp } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
                PidCard(
                    label = "MAP",
                    value = String.format("%.1f", liveMap ?: 0.0),
                    unit = "kPa",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.fuelPressure } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
                PidCard(
                    label = "TIMING ADV",
                    value = String.format("%.1f", liveTiming ?: 0.0),
                    unit = "°",
                    sparkValues = remember(frameHistory) { frameHistory.map { it.timingAdvance } },
                    modifier = tileModifier,
                    expandVertically = true,
                )
            }
        }

        // ── Action buttons ──────────────────────────────────────────────────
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
    }
}

// ─── HUD sensor tile with sparkline ──────────────────────────────────────────

@Composable
private fun PidCard(
    label: String,
    value: String,
    unit: String = "",
    sparkValues: List<Double?> = emptyList(),
    modifier: Modifier = Modifier,
    expandVertically: Boolean = false,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Text(
                label,
                style = FtdHudTileLabel.copy(color = FtdGray400),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                style = FtdHudTileValue.copy(color = FtdAmber, fontSize = 20.sp, lineHeight = 24.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (unit.isNotEmpty()) {
                Text(unit, style = FtdHudTileUnit.copy(color = FtdGray400))
            }
            if (expandVertically) {
                Spacer(Modifier.weight(1f))
            }
            if (sparkValues.size >= 2) {
                FtdLineChart(
                    series = listOf(
                        ChartSeries(
                            label  = label,
                            unit   = unit,
                            color  = FtdSparkline,
                            values = sparkValues,
                        ),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    chartHeight = 48.dp,
                    showLegend = false,
                    showAxes = false,
                )
            }
        }
    }
}

// ─── Status chip ─────────────────────────────────────────────────────────────

@Composable
private fun StatusChip(text: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Canvas(Modifier.size(5.dp)) {
                drawCircle(color = FtdOrange, radius = size.minDimension / 2)
            }
            Text(
                text,
                style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ─── All other state screens ──────────────────────────────────────────────────

@Composable
private fun IdleContent(onConnect: () -> Unit) {
    CenteredColumn {
        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(64.dp),
            tint = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Ready to Diagnose", style = MaterialTheme.typography.headlineMedium.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Connect your OBD-II adapter to begin",
            style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onConnect,
            modifier = Modifier.fillMaxWidth(0.7f),
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
        ) {
            Icon(Icons.Filled.Cable, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Connect to Vehicle")
        }
    }
}

@Composable
private fun AdapterDetectedContent(state: WorkflowState.AdapterDetected) {
    CenteredColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Scanner Connected", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text(state.adapterName, style = MaterialTheme.typography.bodyLarge.copy(
            fontWeight = FontWeight.Medium, color = FtdAmber))
        Spacer(Modifier.height(8.dp))
        Text("Waiting for ignition / vehicle network…", style = FtdHudTileLabel.copy(color = FtdGray400))
    }
}

@Composable
private fun VehiclePowerContent(state: WorkflowState.VehiclePowerDetected) {
    val steps = listOf(
        ConnectingPhase.HANDSHAKING to "Establishing communication",
        ConnectingPhase.READING_VIN to "Reading VIN from vehicle",
        ConnectingPhase.DECODING_VIN to "Decoding VIN",
    )
    val currentIdx = steps.indexOfFirst { it.first == state.phase }.coerceAtLeast(0)

    CenteredColumn {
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
private fun VehicleIdentifiedContent(state: WorkflowState.VehicleIdentified) {
    CenteredColumn {
        Icon(Icons.Filled.DirectionsCar, contentDescription = null, modifier = Modifier.size(64.dp),
            tint = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Vehicle Identified", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(12.dp))
        Text("${state.year} ${state.make} ${state.model}",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = FtdAmber))
        if (state.vin != null) {
            Spacer(Modifier.height(4.dp))
            Text("VIN: ${state.vin}", style = FtdHudTileLabel.copy(color = FtdGray400,
                fontFamily = FontFamily.Monospace))
        }
        Spacer(Modifier.height(12.dp))
        Text("Creating session…", style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = FtdOrange)
    }
}

@Composable
private fun ManualVehicleContent(onConfirm: (String, String, Int, String?) -> Unit) {
    var make  by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var year  by remember { mutableIntStateOf(2024) }
    var vin   by remember { mutableStateOf("") }

    CenteredColumn {
        Text("Enter Vehicle Info", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("VIN could not be read automatically", style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(value = make,  onValueChange = { make = it },  label = { Text("Make") },  modifier = Modifier.fillMaxWidth(0.8f))
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth(0.8f))
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = year.toString(), onValueChange = { year = it.toIntOrNull() ?: year },
            label = { Text("Year") }, modifier = Modifier.fillMaxWidth(0.8f))
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = vin, onValueChange = { vin = it }, label = { Text("VIN (optional)") },
            modifier = Modifier.fillMaxWidth(0.8f))
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { onConfirm(make, model, year, vin.ifBlank { null }) },
            enabled = make.isNotBlank() && model.isNotBlank(),
            modifier = Modifier.fillMaxWidth(0.7f),
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
        ) { Text("Continue") }
    }
}

@Composable
private fun SessionCreatedContent(state: WorkflowState.SessionCreated) {
    CenteredColumn {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(48.dp),
            tint = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Session Started", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid}", style = MaterialTheme.typography.bodyLarge.copy(color = FtdAmber,
            fontFamily = FontFamily.Monospace))
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = FtdOrange)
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
        "Reading DTCs"       to p.dtcsRead,
        "Readiness Monitors" to p.readinessRead,
        "Freeze Frame Data"  to p.freezeFrameRead,
        "Baseline Voltage"   to p.baselineVoltageRead,
        "PID Scan"           to p.pidScanRead,
    )
    val done  = steps.count { it.second }
    val total = steps.size

    CenteredColumn {
        Text("Scanning Vehicle", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { done.toFloat() / total },
            modifier = Modifier.fillMaxWidth(0.7f),
            color = FtdOrange,
        )
        Spacer(Modifier.height(16.dp))
        steps.forEach { (label, complete) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                if (complete) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null,
                        tint = FtdOrange, modifier = Modifier.size(20.dp))
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = FtdGray400)
                }
                Spacer(Modifier.width(12.dp))
                Text(label, style = FtdHudTileLabel.copy(color = FtdGray100))
            }
        }

        if (liveRpm != null || liveSpeed != null) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                liveRpm?.let   { PidCard("ENGINE RPM", it.toInt().toString(), "rpm", modifier = Modifier.width(100.dp)) }
                liveSpeed?.let { PidCard("SPEED", "${it.toInt()} mph", modifier = Modifier.width(100.dp)) }
            }
        }
    }
}

@Composable
private fun AiRunningContent(state: WorkflowState.AiAnalysisRunning, onViewAnalysis: () -> Unit) {
    CenteredColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("AI Analysis in Progress", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid} | ${state.readingCount} readings",
            style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(24.dp))
        Button(onClick = onViewAnalysis, colors = ButtonDefaults.buttonColors(containerColor = FtdOrange)) {
            Text("View Analysis")
        }
    }
}

@Composable
private fun PausedContent(state: WorkflowState.Paused) {
    CenteredColumn {
        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(48.dp),
            tint = FtdError)
        Spacer(Modifier.height(16.dp))
        Text("Connection Lost", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid} paused", style = MaterialTheme.typography.bodyLarge.copy(color = FtdAmber))
        Spacer(Modifier.height(4.dp))
        Text("Reason: ${state.reason.name.replace("_", " ").lowercase()}",
            style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(8.dp))
        CircularProgressIndicator(modifier = Modifier.size(32.dp), color = FtdOrange)
    }
}

@Composable
private fun ReconnectingContent(state: WorkflowState.Reconnecting) {
    CenteredColumn {
        CircularProgressIndicator(modifier = Modifier.size(48.dp), color = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Reconnecting", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Attempt ${state.attemptCount} for session #${state.sid}",
            style = FtdHudTileLabel.copy(color = FtdGray400))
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
            tint = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Session Complete", style = MaterialTheme.typography.headlineMedium.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid}", style = MaterialTheme.typography.bodyLarge.copy(color = FtdAmber,
            fontFamily = FontFamily.Monospace))
        if (dtcCount > 0) {
            Spacer(Modifier.height(4.dp))
            Text("$dtcCount DTCs found", style = FtdHudTileLabel.copy(color = FtdError, fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAiAnalysis, modifier = Modifier.fillMaxWidth(0.7f),
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange)) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Run AI Analysis")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onViewSession, modifier = Modifier.fillMaxWidth(0.7f),
            border = BorderStroke(1.dp, FtdBorder)) {
            Text("View Full Session", color = FtdGray100)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth(0.7f),
            border = BorderStroke(1.dp, FtdBorder)) {
            Text("Close & Archive", color = FtdGray400)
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
            tint = FtdOrange)
        Spacer(Modifier.height(16.dp))
        Text("Session Saved", style = MaterialTheme.typography.headlineMedium.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text("Session #${state.sid} archived", style = FtdHudTileLabel.copy(color = FtdGray400))
        Spacer(Modifier.height(24.dp))
        Button(onClick = onNewSession, modifier = Modifier.fillMaxWidth(0.7f),
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange)) {
            Text("New Diagnosis")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onViewSession, modifier = Modifier.fillMaxWidth(0.7f),
            border = BorderStroke(1.dp, FtdBorder)) {
            Text("View Session", color = FtdGray100)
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
            tint = FtdError)
        Spacer(Modifier.height(16.dp))
        Text("Connection Failed", style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text(state.message, style = FtdHudTileLabel.copy(color = FtdGray400),
            modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(24.dp))
        if (state.recoverable) {
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth(0.7f),
                colors = ButtonDefaults.buttonColors(containerColor = FtdOrange)) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Retry")
            }
            Spacer(Modifier.height(8.dp))
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth(0.7f),
            border = BorderStroke(1.dp, FtdBorder)) {
            Text("Back", color = FtdGray400)
        }
    }
}

@Composable
private fun CenteredColumn(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}
