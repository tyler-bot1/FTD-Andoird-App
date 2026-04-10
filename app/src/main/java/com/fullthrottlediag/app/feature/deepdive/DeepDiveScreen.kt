package com.fullthrottlediag.app.feature.deepdive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ElectricCar
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.feature.sessions.SessionsUiState
import com.fullthrottlediag.app.feature.sessions.SessionsViewModel
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdMuted
import com.fullthrottlediag.app.ui.theme.FtdMutedText
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdNavyElevated
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning

private data class PidEntry(
    val pid: String,
    val name: String,
    val unit: String,
    val system: String,
    val description: String,
    val warnLow: Float? = null,
    val warnHigh: Float? = null,
    val critHigh: Float? = null,
)

private val ALL_PIDS = listOf(
    PidEntry("010C", "Engine RPM",          "rpm",  "Engine",       "Crankshaft revolutions per minute",               warnHigh = 5500f, critHigh = 6500f),
    PidEntry("010D", "Vehicle Speed",        "km/h", "Engine",       "Current vehicle speed from VSS",                  warnHigh = 180f,  critHigh = 220f),
    PidEntry("0105", "Coolant Temp",         "°C",   "Engine",       "Engine coolant temperature sensor",               warnHigh = 100f,  critHigh = 115f),
    PidEntry("010F", "Intake Air Temp",      "°C",   "Fuel/Air",     "Air temperature entering intake manifold",        warnHigh = 60f,   critHigh = 80f),
    PidEntry("0110", "MAF Rate",             "g/s",  "Fuel/Air",     "Mass air flow sensor — air entering engine",      null, null, null),
    PidEntry("0111", "Throttle Position",    "%",    "Engine",       "Throttle plate opening percentage",               null, null, null),
    PidEntry("012F", "Fuel Level",           "%",    "Fuel/Air",     "Remaining fuel in tank",                          warnLow = 15f),
    PidEntry("0133", "Baro Pressure",        "kPa",  "Engine",       "Atmospheric pressure at current altitude",        null, null, null),
    PidEntry("0142", "Control Module V",     "V",    "Electrical",   "PCM supply voltage",                              warnLow = 11.5f, warnHigh = 15f),
    PidEntry("0143", "Abs Load Value",       "%",    "Engine",       "Normalized air mass per cylinder sweep",          null, null, null),
    PidEntry("0144", "Fuel/Air Cmd Equiv",  "λ",    "Fuel/Air",     "Commanded lambda — 1.0 = stoichiometric",        warnLow = 0.85f, warnHigh = 1.15f),
    PidEntry("0145", "Rel Throttle Pos",     "%",    "Engine",       "Relative throttle position",                      null, null, null),
    PidEntry("014C", "Commanded Throttle",   "%",    "Engine",       "Commanded throttle actuator control",             null, null, null),
    PidEntry("015C", "Engine Oil Temp",      "°C",   "Engine",       "Engine oil temperature",                          warnHigh = 130f,  critHigh = 150f),
    PidEntry("015E", "Fuel Rate",            "L/hr", "Fuel/Air",     "Instantaneous fuel consumption rate",             null, null, null),
    PidEntry("0167", "Coolant Temp 2",       "°C",   "Engine",       "Secondary coolant temperature (if equipped)",     null, null, null),
    PidEntry("0168", "Intake Pres 2",        "kPa",  "Fuel/Air",     "Manifold absolute pressure — secondary sensor",  null, null, null),
    PidEntry("4201", "ST Fuel Trim B1",      "%",    "Fuel/Air",     "Short-term O2-based fuel correction bank 1",      warnLow = -10f,  warnHigh = 10f, critHigh = 25f),
    PidEntry("4202", "LT Fuel Trim B1",      "%",    "Fuel/Air",     "Long-term learned fuel correction bank 1",        warnLow = -10f,  warnHigh = 10f, critHigh = 25f),
    PidEntry("4203", "Ignition Timing",      "° BTDC","Engine",      "Spark advance relative to TDC",                  null, null, null),
)

private data class MonitorStatus(
    val name: String,
    val status: String, // "COMPLETE", "INCOMPLETE", "N/A", "FAIL"
)

private val MONITORS = listOf(
    MonitorStatus("Misfire Monitor",         "COMPLETE"),
    MonitorStatus("Fuel System Monitor",     "COMPLETE"),
    MonitorStatus("Components Monitor",      "COMPLETE"),
    MonitorStatus("Catalyst Monitor",        "COMPLETE"),
    MonitorStatus("Heated Catalyst",         "N/A"),
    MonitorStatus("Evap System",             "INCOMPLETE"),
    MonitorStatus("Secondary Air System",    "N/A"),
    MonitorStatus("A/C Refrigerant",         "N/A"),
    MonitorStatus("Oxygen Sensor",           "COMPLETE"),
    MonitorStatus("O2 Sensor Heater",        "COMPLETE"),
    MonitorStatus("EGR System",              "COMPLETE"),
    MonitorStatus("EVAP Purge Flow",         "INCOMPLETE"),
    MonitorStatus("NOx / SCR Monitor",       "N/A"),
)

private data class ServiceReset(
    val name: String,
    val icon: ImageVector,
    val steps: List<String>,
    val warning: String? = null,
)

private val SERVICE_RESETS = listOf(
    ServiceReset(
        "Oil Life Reset", Icons.Filled.Settings,
        listOf("Turn ignition to ON (engine off)", "Press accelerator 3× within 5 sec", "Turn ignition OFF then back ON", "Confirm OIL LIFE 100% on cluster"),
        "Always perform after oil change — stale counter shortens next service interval"
    ),
    ServiceReset(
        "Throttle Body Relearn", Icons.Filled.Speed,
        listOf("Disconnect battery 10 min", "Reconnect, turn key ON 30 sec (engine off)", "Start engine, idle 3 min without A/C", "Drive 10 mph then back to idle once"),
        null
    ),
    ServiceReset(
        "EVAP Drive Cycle", Icons.Filled.LocalGasStation,
        listOf("Tank 15–85% full", "Cold start (coolant < 86°F)", "Idle 2 min", "Drive 55–60 mph for 5 min", "Decelerate without braking to 20 mph", "Idle 1 min again"),
        "Requires specific temp and fuel level — skipping conditions causes incomplete monitor"
    ),
    ServiceReset(
        "Catalyst Monitor Drive Cycle", Icons.Filled.AutoFixHigh,
        listOf("Cold soak 8+ hours", "Idle 2–3 min", "Moderate acceleration to 55 mph", "Cruise 55 mph for 3 min", "Decel to stop without clutch/brake", "Repeat 2×"),
        null
    ),
    ServiceReset(
        "O2 Sensor Drive Cycle", Icons.Filled.ElectricCar,
        listOf("Cold start", "Idle 2 min", "Drive at part throttle 40–60 mph for 5 min", "Decel to 20 mph 3×", "Include light acceleration runs"),
        null
    ),
    ServiceReset(
        "TPMS Relearn", Icons.Filled.Speed,
        listOf("Set all tires to spec PSI", "Enter TPMS learn mode via DIC menu", "Deflate LF tire 8 PSI then reinflate", "Repeat LR → RF → RR in sequence", "Wait for confirmation chime"),
        null
    ),
    ServiceReset(
        "Battery Registration", Icons.Filled.ElectricCar,
        listOf("Connect OBD scanner", "Navigate to Body / BCM / Battery", "Enter new battery Ah rating and type (AGM/Flooded)", "Write and confirm — resets charging algorithm"),
        "Required on BMWs, Mercedes, and some GM vehicles when replacing battery — skipping causes undercharge"
    ),
)

private val SYSTEMS = listOf("All", "Engine", "Fuel/Air", "Emissions", "Electrical", "Transmission")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepDiveScreen(
    sessionId: Int,
    onBack: () -> Unit,
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    val session   by viewModel.selectedSession.collectAsState()
    val uiState   by viewModel.uiState.collectAsState()
    val isLoading = uiState is SessionsUiState.Loading

    var selectedSystem by remember { mutableStateOf("All") }

    LaunchedEffect(sessionId) {
        if (session?.id != sessionId) viewModel.loadSession(sessionId)
    }

    val filteredPids = remember(selectedSystem) {
        if (selectedSystem == "All") ALL_PIDS else ALL_PIDS.filter { it.system == selectedSystem }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Deep Dive", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        when {
            isLoading && session == null -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = FtdAmber) }

            session == null -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) { Text("Session not found", color = FtdMutedText) }

            else -> {
                val s = session!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Vehicle header
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = FtdNavyCard),
                            shape  = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "${s.vehicleYear} ${s.vehicleMake} ${s.vehicleModel}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                if (!s.customerConcern.isNullOrBlank()) {
                                    Text("Concern: ${s.customerConcern}", style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StatusPill(s.status)
                                    if (!s.aiSummary.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(FtdInfo.copy(alpha = 0.15f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text("AI Analyzed", style = MaterialTheme.typography.labelSmall.copy(color = FtdInfo, fontSize = 9.sp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // AI Summary if available
                    if (!s.aiSummary.isNullOrBlank()) {
                        item {
                            SectionHeader("AI Diagnostic Summary", Icons.Filled.AutoFixHigh)
                        }
                        item {
                            Card(
                                colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                                shape    = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdAmber.copy(alpha = 0.3f)),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(s.aiSummary, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp))
                                    if (!s.maintenanceRecommendations.isNullOrBlank()) {
                                        HorizontalDivider(color = FtdNavyBorder)
                                        Text(
                                            "Maintenance Recommendations",
                                            style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold),
                                        )
                                        Text(s.maintenanceRecommendations, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp))
                                    }
                                }
                            }
                        }
                    }

                    // Run analysis CTA if no summary
                    if (s.aiSummary.isNullOrBlank()) {
                        item {
                            Card(
                                colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                                shape    = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.Search, null, tint = FtdAmber, modifier = Modifier.size(32.dp))
                                    Text("No AI analysis yet", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text(
                                        "Run a full analysis to get AI-powered fault diagnosis, root-cause ranking, and repair priority.",
                                        style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText, lineHeight = 16.sp),
                                    )
                                    Button(
                                        onClick  = { viewModel.analyzeSession(sessionId) },
                                        enabled  = !isLoading,
                                        colors   = ButtonDefaults.buttonColors(containerColor = FtdAmber),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        if (isLoading) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Black)
                                        else Text("Run Deep Analysis", color = Color.Black, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // PID Reference Table
                    item { SectionHeader("OBD-II PID Reference", Icons.Filled.Speed) }

                    // System filter chips
                    item {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SYSTEMS.forEach { sys ->
                                FilterChip(
                                    selected = selectedSystem == sys,
                                    onClick  = { selectedSystem = sys },
                                    label    = { Text(sys, fontSize = 11.sp) },
                                    colors   = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor     = FtdAmber,
                                        selectedLabelColor         = Color.Black,
                                        containerColor             = FtdNavyElevated,
                                        labelColor                 = FtdMutedText,
                                    ),
                                )
                            }
                        }
                    }

                    // PID table header
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(FtdMuted)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("PID",    style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontWeight = FontWeight.Bold), modifier = Modifier.width(44.dp))
                            Text("Name",   style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                            Text("Unit",   style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontWeight = FontWeight.Bold), modifier = Modifier.width(40.dp))
                            Text("System", style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontWeight = FontWeight.Bold), modifier = Modifier.width(64.dp))
                        }
                    }

                    items(filteredPids) { pid ->
                        PidRow(pid)
                    }

                    // OBD Monitor Readiness
                    item { Spacer(Modifier.height(4.dp)) }
                    item { SectionHeader("OBD Monitor Readiness", Icons.Filled.CheckCircle) }
                    item {
                        Card(
                            colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                            shape    = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                MONITORS.forEachIndexed { i, mon ->
                                    MonitorRow(mon)
                                    if (i < MONITORS.lastIndex) HorizontalDivider(color = FtdNavyBorder.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }

                    // Service Reset Guide
                    item { Spacer(Modifier.height(4.dp)) }
                    item { SectionHeader("Service Reset Procedures", Icons.Filled.Settings) }

                    items(SERVICE_RESETS) { reset ->
                        ServiceResetCard(reset)
                    }

                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = FtdAmber, modifier = Modifier.size(16.dp))
        Text(title, style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp))
    }
}

@Composable
private fun StatusPill(status: String) {
    val (bg, fg) = when (status.uppercase()) {
        "ACTIVE", "LIVE" -> FtdSuccess.copy(alpha = 0.15f) to FtdSuccess
        "COMPLETED", "DONE" -> FtdInfo.copy(alpha = 0.15f) to FtdInfo
        else -> FtdMuted to FtdMutedText
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(status.uppercase(), style = MaterialTheme.typography.labelSmall.copy(color = fg, fontSize = 9.sp))
    }
}

@Composable
private fun PidRow(pid: PidEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(FtdNavyCard)
            .border(
                width = 1.dp,
                color = FtdNavyBorder.copy(alpha = 0.4f),
                shape = RoundedCornerShape(0.dp),
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            pid.pid,
            style    = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, color = FtdInfo),
            modifier = Modifier.width(44.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(pid.name, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium))
            Text(pid.description, style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 9.sp, lineHeight = 12.sp))
        }
        Text(pid.unit,   style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText), modifier = Modifier.width(40.dp))
        Text(pid.system, style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontSize = 9.sp), modifier = Modifier.width(64.dp))
    }
}

@Composable
private fun MonitorRow(monitor: MonitorStatus) {
    val (icon, color) = when (monitor.status) {
        "COMPLETE"   -> Icons.Filled.CheckCircle to FtdSuccess
        "INCOMPLETE" -> Icons.Filled.Warning     to FtdWarning
        "FAIL"       -> Icons.Filled.Error       to FtdError
        else         -> Icons.Filled.Settings    to FtdMutedText
    }
    Row(
        modifier              = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        Text(monitor.name, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
            Text(monitor.status, style = MaterialTheme.typography.labelSmall.copy(color = color, fontWeight = FontWeight.Medium))
        }
    }
}

@Composable
private fun ServiceResetCard(reset: ServiceReset) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        onClick   = { expanded = !expanded },
        colors    = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape     = RoundedCornerShape(12.dp),
        modifier  = Modifier.fillMaxWidth(),
        border    = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(reset.icon, null, tint = FtdAmber, modifier = Modifier.size(16.dp))
                    Text(reset.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                }
                Text(
                    if (expanded) "▲ Collapse" else "▼ Steps",
                    style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    reset.steps.forEachIndexed { i, step ->
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(FtdAmber),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelSmall.copy(color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 9.sp))
                            }
                            Text(step, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp), modifier = Modifier.weight(1f))
                        }
                    }
                    if (reset.warning != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(FtdWarning.copy(alpha = 0.12f))
                                .border(1.dp, FtdWarning.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Warning, null, tint = FtdWarning, modifier = Modifier.size(14.dp))
                            Text(reset.warning, style = MaterialTheme.typography.labelSmall.copy(color = FtdWarning, lineHeight = 14.sp))
                        }
                    }
                }
            }
        }
    }
}
