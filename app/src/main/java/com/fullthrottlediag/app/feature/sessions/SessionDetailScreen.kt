package com.fullthrottlediag.app.feature.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.collaboration.CollabConnectionStatus
import com.fullthrottlediag.app.core.collaboration.CollaborationController
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.model.OdbReading
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdChartGreen
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdNavyElevated
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning

private val TABS = listOf("Overview", "Readings", "Diagnostics", "Notes", "Maintenance")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailScreen(
    sessionId: Int,
    onBack: () -> Unit,
    onDeepDive: () -> Unit,
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    val session   by viewModel.selectedSession.collectAsState()
    val uiState   by viewModel.uiState.collectAsState()
    val isLoading = uiState is SessionsUiState.Loading

    var selectedTab by remember { mutableIntStateOf(0) }
    var notes       by remember { mutableStateOf("") }
    var maintenanceResult by remember { mutableStateOf<String?>(null) }
    var maintenanceLoading by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val collab = remember(context) { CollaborationController.fromContext(context) }
    val collabState by collab.state.collectAsState()

    LaunchedEffect(sessionId) { viewModel.loadSession(sessionId) }
    DisposableEffect(sessionId) {
        collab.activate(sessionId)
        onDispose { collab.deactivate() }
    }
    LaunchedEffect(session) {
        session?.let { /* notes would come from session if stored */ }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            session?.title ?: "Session",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                        session?.let {
                            Text(
                                "${it.vehicleYear} ${it.vehicleMake} ${it.vehicleModel}",
                                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onDeepDive) {
                        Icon(Icons.Filled.Analytics, "Deep Dive", tint = FtdAmber)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (isLoading && session == null) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = FtdAmber)
            } else {
                session?.let { s ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Status bar
                        SessionStatusBar(s)

                        CollaborationBar(
                            status = collabState.status,
                            techCount = collabState.techs.size,
                        )

                        // Tab row
                        PrimaryTabRow(
                            selectedTabIndex = selectedTab,
                            containerColor   = MaterialTheme.colorScheme.background,
                        ) {
                            TABS.forEachIndexed { i, title ->
                                Tab(
                                    selected = selectedTab == i,
                                    onClick  = { selectedTab = i },
                                    text = {
                                        Text(
                                            title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selectedTab == i) FtdAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                )
                            }
                        }

                        when (selectedTab) {
                            0 -> OverviewTab(
                                session   = s,
                                isLoading = isLoading,
                                onAnalyze = { viewModel.analyzeSession(s.id) },
                                onComplete = { viewModel.completeSession(s.id) },
                                onDeepDive = onDeepDive,
                            )
                            1 -> ReadingsTab(readings = s.readings)
                            2 -> DiagnosticsTab(session = s)
                            3 -> NotesTab(
                                notes      = notes,
                                onNotes    = { notes = it },
                                onSave     = {
                                    viewModel.saveNotes(s.id, notes)
                                    val t = notes.trim()
                                    if (t.isNotEmpty()) collab.sendNoteWs(t)
                                },
                                isLoading  = isLoading,
                            )
                            4 -> MaintenanceTab(
                                result    = maintenanceResult,
                                isLoading = maintenanceLoading,
                                onScan    = {
                                    maintenanceLoading = true
                                    viewModel.maintenanceScan(s.id) { result ->
                                        maintenanceResult = result
                                        maintenanceLoading = false
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollaborationBar(
    status: CollabConnectionStatus,
    techCount: Int,
) {
    val label = when (status) {
        CollabConnectionStatus.Connected -> "Live collaboration — $techCount online"
        CollabConnectionStatus.Connecting -> "Connecting collaboration…"
        CollabConnectionStatus.Reconnecting -> "Reconnecting…"
        CollabConnectionStatus.Disconnected -> "Collaboration idle"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(FtdNavyElevated.copy(alpha = 0.5f))
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
            ),
        )
    }
}

@Composable
private fun SessionStatusBar(session: DiagnosticSession) {
    val (color, label) = when (session.status.lowercase()) {
        "active"   -> FtdSuccess to "ACTIVE"
        "complete" -> FtdAmber   to "COMPLETE"
        else       -> FtdInfo    to session.status.uppercase()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.08f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(color),
        )
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = color, fontWeight = FontWeight.Bold))
        Spacer(Modifier.weight(1f))
        Text(
            "ID #${session.id}",
            style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        )
    }
}

@Composable
private fun OverviewTab(
    session: DiagnosticSession,
    isLoading: Boolean,
    onAnalyze: () -> Unit,
    onComplete: () -> Unit,
    onDeepDive: () -> Unit,
) {
    LazyColumn(
        contentPadding      = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Vehicle card
        item {
            SectionCard(title = "Vehicle") {
                InfoRow("Year / Make / Model", "${session.vehicleYear} ${session.vehicleMake} ${session.vehicleModel}")
                if (!session.vehicleVin.isNullOrBlank()) InfoRow("VIN", session.vehicleVin)
                if (!session.customerConcern.isNullOrBlank()) InfoRow("Customer Concern", session.customerConcern)
                session.createdAt?.let { InfoRow("Started", it.take(16).replace("T", " ")) }
                session.completedAt?.let { InfoRow("Completed", it.take(16).replace("T", " ")) }
                InfoRow("Readings collected", "${session.readings.size}")
            }
        }

        // AI Summary
        if (!session.aiSummary.isNullOrBlank()) {
            item {
                SectionCard(title = "AI Diagnostic Summary", accentColor = FtdAmber) {
                    Text(
                        session.aiSummary,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    )
                }
            }
        }

        // Maintenance recommendations
        if (!session.maintenanceRecommendations.isNullOrBlank()) {
            item {
                SectionCard(title = "Maintenance Recommendations", accentColor = FtdInfo) {
                    Text(
                        session.maintenanceRecommendations,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                    )
                }
            }
        }

        // DTC summary from latest reading
        val latestDtcs = session.readings.lastOrNull()?.dtcCodes ?: emptyList()
        if (latestDtcs.isNotEmpty()) {
            item {
                SectionCard(title = "Active Fault Codes", accentColor = FtdError) {
                    latestDtcs.forEach { code ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 2.dp),
                        ) {
                            Icon(Icons.Filled.Error, null, tint = FtdError, modifier = Modifier.size(16.dp))
                            Text(code, style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                color = FtdError,
                                fontWeight = FontWeight.Bold,
                            ))
                        }
                    }
                }
            }
        }

        // Action buttons
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (session.status != "complete") {
                    Button(
                        onClick  = onAnalyze,
                        enabled  = !isLoading && session.readings.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors   = ButtonDefaults.buttonColors(containerColor = FtdAmber),
                    ) {
                        Icon(Icons.Filled.Analytics, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Run AI Analysis")
                    }
                    OutlinedButton(
                        onClick  = onComplete,
                        enabled  = !isLoading,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Mark Complete")
                    }
                }
                OutlinedButton(
                    onClick  = onDeepDive,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Filled.Analytics, null, tint = FtdAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Deep Dive")
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun ReadingsTab(readings: List<OdbReading>) {
    if (readings.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No readings yet — connect an OBD adapter and start a live session.",
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.padding(32.dp))
        }
        return
    }
    LazyColumn(
        contentPadding      = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(readings.reversed()) { reading ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                shape    = RoundedCornerShape(8.dp),
                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    reading.timestamp?.let {
                        Text(it.take(19).replace("T", " "), style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    }
                    val items = buildList {
                        reading.rpm?.let { add("RPM" to "${it.toInt()}") }
                        reading.speed?.let { add("Speed" to "${it.toInt()} mph") }
                        reading.coolantTemp?.let { add("Coolant" to "${it}°C") }
                        reading.throttlePos?.let { add("Throttle" to "${it}%") }
                        reading.engineLoad?.let { add("Load" to "${it}%") }
                        reading.mafRate?.let { add("MAF" to "${it} g/s") }
                        reading.fuelTrim?.let { add("Fuel Trim" to "${it}%") }
                        reading.voltage?.let { add("Battery" to "${it}V") }
                        reading.o2Voltage?.let { add("O2" to "${it}V") }
                    }
                    items.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (label, value) ->
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                                    Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (reading.dtcCodes.isNotEmpty()) {
                        Text(
                            "DTCs: ${reading.dtcCodes.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall.copy(color = FtdError, fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun DiagnosticsTab(session: DiagnosticSession) {
    val allDtcs = session.readings.flatMap { it.dtcCodes }.distinct()

    LazyColumn(
        contentPadding      = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (allDtcs.isEmpty()) {
            item {
                SectionCard(title = "Fault Codes", accentColor = FtdChartGreen) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.CheckCircle, null, tint = FtdChartGreen, modifier = Modifier.size(20.dp))
                        Text("No DTCs found in this session", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else {
            item {
                SectionCard(title = "${allDtcs.size} Fault Code${if (allDtcs.size > 1) "s" else ""} Detected", accentColor = FtdError) {
                    allDtcs.forEach { code ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 4.dp),
                        ) {
                            Icon(Icons.Filled.Error, null, tint = FtdError, modifier = Modifier.size(18.dp))
                            Column {
                                Text(code, style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = FtdError,
                                    fontWeight = FontWeight.Bold,
                                ))
                                Text("Tap DTC tab to look up this code →", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                            }
                        }
                    }
                }
            }
        }

        if (!session.aiSummary.isNullOrBlank()) {
            item {
                SectionCard(title = "AI Diagnostic Analysis", accentColor = FtdAmber) {
                    Text(session.aiSummary, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp))
                }
            }
        }

        // Readings stats
        if (session.readings.isNotEmpty()) {
            item {
                SectionCard(title = "Session Data Summary") {
                    val rpms = session.readings.mapNotNull { it.rpm }
                    val coolants = session.readings.mapNotNull { it.coolantTemp }
                    val loads = session.readings.mapNotNull { it.engineLoad }
                    if (rpms.isNotEmpty()) InfoRow("Avg RPM", "${rpms.average().toInt()}")
                    if (rpms.isNotEmpty()) InfoRow("Max RPM", "${rpms.max().toInt()}")
                    if (coolants.isNotEmpty()) InfoRow("Avg Coolant Temp", "${coolants.average().toInt()}°C")
                    if (loads.isNotEmpty()) InfoRow("Avg Engine Load", "${loads.average().toInt()}%")
                    InfoRow("Readings captured", "${session.readings.size}")
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun NotesTab(
    notes: String,
    onNotes: (String) -> Unit,
    onSave: () -> Unit,
    isLoading: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Session Notes",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        )
        OutlinedTextField(
            value         = notes,
            onValueChange = onNotes,
            placeholder   = { Text("Add diagnostic notes, observations, repair steps…") },
            modifier      = Modifier.fillMaxWidth().weight(1f),
            colors        = OutlinedTextFieldDefaults.colors(
                focusedBorderColor   = FtdAmber,
                unfocusedBorderColor = FtdNavyBorder,
                focusedContainerColor   = FtdNavyCard,
                unfocusedContainerColor = FtdNavyCard,
            ),
            shape = RoundedCornerShape(10.dp),
        )
        Button(
            onClick  = onSave,
            enabled  = !isLoading && notes.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors   = ButtonDefaults.buttonColors(containerColor = FtdAmber),
        ) {
            Icon(Icons.AutoMirrored.Filled.Notes, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save Notes")
        }
    }
}

@Composable
private fun MaintenanceTab(
    result: String?,
    isLoading: Boolean,
    onScan: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Maintenance Scan",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        )
        Text(
            "AI-powered maintenance scan analyzes session data and recommends services based on vehicle readings and mileage patterns.",
            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        )
        Button(
            onClick  = onScan,
            enabled  = !isLoading,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors   = ButtonDefaults.buttonColors(containerColor = FtdAmber),
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Icon(Icons.Filled.Build, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Run Maintenance Scan")
            }
        }

        result?.let {
            SectionCard(title = "Maintenance Recommendations", accentColor = FtdInfo) {
                Text(it, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp))
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}

// ── Shared composables ────────────────────────────────────────────────────────

@Composable
private fun SectionCard(
    title: String,
    accentColor: Color = FtdAmber,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape    = RoundedCornerShape(10.dp),
        border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium.copy(
                    color      = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                ),
            )
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant), modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
    }
}
