package com.fullthrottlediag.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.ftdSectionHeaderTextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onNavigateToNewSession: () -> Unit,
    onNavigateToLive: () -> Unit,
    onNavigateToSessions: () -> Unit,
    onNavigateToDtc: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToAdmin: () -> Unit,
    onSessionClick: (Int) -> Unit,
    onDeepDiveTool: () -> Unit,
    onNavigateToWorkflow: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    TrackScreen("dashboard")
    val user by viewModel.currentUser.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val activeSessions = remember(sessions) { sessions.filter { it.status != "complete" } }
    var comingSoonTitle by remember { mutableStateOf<String?>(null) }

    comingSoonTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { comingSoonTitle = null },
            title = { Text(title) },
            text = { Text("Coming soon") },
            confirmButton = {
                TextButton(onClick = { comingSoonTitle = null }) { Text("OK") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostic Center", fontWeight = FontWeight.Bold) },
                actions = {
                    if (user?.isAdmin == true) {
                        IconButton(onClick = onNavigateToAdmin) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = "Admin")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth()) {
                    user?.let {
                        Text(
                            "Welcome back, ${it.displayName ?: it.username}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(
                        "SELECT AN ACTION TO BEGIN",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 1.2.sp,
                        ),
                    )
                }
            }

            item {
                StatusBarRow(
                    activeCount = activeSessions.size,
                    totalCount = sessions.size,
                )
            }

            if (activeSessions.isNotEmpty()) {
                item {
                    Card(
                        onClick = { onSessionClick(activeSessions.first().id) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Column {
                                    Text(
                                        "Return to Active Session",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    )
                                    Text(
                                        activeSessions.first().title,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    "ACTIONS",
                    style = ftdSectionHeaderTextStyle().copy(color = MaterialTheme.colorScheme.primary),
                )
                Spacer(Modifier.height(10.dp))
                ActionTileRow(
                    tiles = listOf(
                        ActionTileSpec(
                            label = "Diagnose",
                            icon = Icons.Filled.Cable,
                            highlight = true,
                            onClick = onNavigateToWorkflow,
                        ),
                        ActionTileSpec(
                            label = "New Session",
                            icon = Icons.Filled.AddCircle,
                            onClick = onNavigateToNewSession,
                        ),
                        ActionTileSpec(
                            label = "Live Data",
                            icon = Icons.Filled.Analytics,
                            onClick = onNavigateToLive,
                        ),
                    ),
                )
                Spacer(Modifier.height(8.dp))
                ActionTileRow(
                    tiles = listOf(
                        ActionTileSpec(
                            label = "Session History",
                            icon = Icons.Filled.History,
                            onClick = onNavigateToSessions,
                        ),
                        ActionTileSpec(
                            label = "DTC Scan",
                            icon = Icons.Filled.BugReport,
                            onClick = onNavigateToDtc,
                        ),
                    ),
                )
            }

            item {
                Text(
                    "ADVANCED TOOLS",
                    style = ftdSectionHeaderTextStyle().copy(color = MaterialTheme.colorScheme.primary),
                )
                Spacer(Modifier.height(10.dp))
                ActionTileRow(
                    tiles = listOf(
                        ActionTileSpec(
                            label = "Chassis Ears",
                            icon = Icons.Filled.GraphicEq,
                            onClick = { comingSoonTitle = "Chassis Ears" },
                        ),
                        ActionTileSpec(
                            label = "Deep Dive",
                            icon = Icons.Filled.Timeline,
                            onClick = onDeepDiveTool,
                        ),
                    ),
                )
                Spacer(Modifier.height(8.dp))
                ActionTileRow(
                    tiles = listOf(
                        ActionTileSpec(
                            label = "Engine Tuning",
                            icon = Icons.Filled.Tune,
                            onClick = { comingSoonTitle = "Engine Tuning" },
                        ),
                        ActionTileSpec(
                            label = "Oscilloscope",
                            icon = Icons.AutoMirrored.Filled.ShowChart,
                            onClick = { comingSoonTitle = "Oscilloscope" },
                        ),
                    ),
                )
            }

            item {
                Text(
                    "ACTIVE SESSIONS",
                    style = ftdSectionHeaderTextStyle().copy(color = MaterialTheme.colorScheme.primary),
                )
                Spacer(Modifier.height(10.dp))
            }

            if (activeSessions.isEmpty()) {
                item {
                    EmptyActiveSessionsCard(onNewSession = onNavigateToNewSession)
                }
            } else {
                val rows = activeSessions.chunked(2)
                items(rows.size) { index ->
                    val pair = rows[index]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { session ->
                            ActiveSessionCompactCard(
                                session = session,
                                onClick = { onSessionClick(session.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun StatusBarRow(activeCount: Int, totalCount: Int) {
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = border,
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "AI STATUS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "ONLINE",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = FtdSuccess,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = border,
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "ACTIVE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    activeCount.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = border,
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "TOTAL",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    totalCount.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

private data class ActionTileSpec(
    val label: String,
    val icon: ImageVector,
    val highlight: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun ActionTileRow(tiles: List<ActionTileSpec>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tiles.forEach { spec ->
            ActionTile(
                spec = spec,
                modifier = Modifier.weight(1f),
            )
        }
        if (tiles.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ActionTile(spec: ActionTileSpec, modifier: Modifier = Modifier) {
    val borderColor = if (spec.highlight) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outlineVariant
    Card(
        onClick = spec.onClick,
        modifier = modifier.height(88.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    spec.icon,
                    contentDescription = null,
                    tint = if (spec.highlight) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    spec.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EmptyActiveSessionsCard(onNewSession: () -> Unit) {
    Card(
        onClick = onNewSession,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.DirectionsCar,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Text("No active sessions", style = MaterialTheme.typography.titleSmall)
            Text(
                "Start a new session or open Session History",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun ActiveSessionCompactCard(
    session: DiagnosticSession,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.height(120.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                ) {
                    Text(
                        "LIVE",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
            Text(
                session.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${session.vehicleYear} ${session.vehicleMake}",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Open →",
                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.primary),
            )
        }
    }
}
