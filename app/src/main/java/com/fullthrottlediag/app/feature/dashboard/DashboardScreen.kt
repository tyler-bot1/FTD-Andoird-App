package com.fullthrottlediag.app.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.components.LeroyPulseBadge
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdAmberBorder
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdOrange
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
    onAnalyzeWithLeroy: () -> Unit,
    onNavigateToWorkflow: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    TrackScreen("dashboard")
    val user by viewModel.currentUser.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val activeSessions = remember(sessions) { sessions.filter { it.status != "complete" } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Full Throttle Diag",
                            fontWeight = FontWeight.Bold,
                            color = FtdOrange,
                        )
                        user?.let {
                            Text(
                                "Welcome, ${it.displayName ?: it.username}",
                                style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = FtdGray400)
                    }
                    if (user?.isAdmin == true) {
                        IconButton(onClick = onNavigateToAdmin) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = "Admin", tint = FtdGray400)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FtdGray950,
                    titleContentColor = FtdOrange,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Quick connect card
            item {
                Card(
                    onClick = onNavigateToWorkflow,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                    border = BorderStroke(2.dp, FtdAmberBorder),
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
                            Icon(Icons.Filled.Cable, contentDescription = null, tint = FtdAmber, modifier = Modifier.size(28.dp))
                            Column {
                                Text(
                                    "Start Diagnostics",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = FtdAmber),
                                )
                                Text(
                                    "Connect to vehicle and begin scan",
                                    style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                                )
                            }
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = FtdAmber, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Status counters
            item {
                StatusBarRow(activeCount = activeSessions.size, totalCount = sessions.size)
            }

            // Active session shortcut
            if (activeSessions.isNotEmpty()) {
                item {
                    Card(
                        onClick = { onSessionClick(activeSessions.first().id) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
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

            // Recent sessions header
            item {
                Text(
                    "RECENT SESSIONS",
                    style = ftdSectionHeaderTextStyle().copy(color = FtdAmber),
                )
            }

            if (sessions.isEmpty()) {
                item {
                    EmptyActiveSessionsCard(onNewSession = onNavigateToNewSession)
                }
            } else {
                val recentSessions = sessions.take(5)
                items(recentSessions) { session ->
                    RecentSessionRow(
                        session = session,
                        onClick = { onSessionClick(session.id) },
                    )
                }
                if (sessions.size > 5) {
                    item {
                        TextButton(
                            onClick = onNavigateToSessions,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("View All Sessions", color = FtdOrange)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = FtdOrange, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBarRow(activeCount: Int, totalCount: Int) {
    val border = BorderStroke(1.dp, FtdBorder)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = FtdCardBg,
            border = border,
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "AI STATUS",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Canvas(Modifier.size(7.dp)) {
                        drawCircle(color = FtdSuccess, radius = size.minDimension / 2)
                    }
                    Text(
                        "ONLINE",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = FtdSuccess,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = FtdCardBg,
            border = border,
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "ACTIVE",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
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
            color = FtdCardBg,
            border = border,
            modifier = Modifier.weight(1f),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "TOTAL",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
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

@Composable
private fun RecentSessionRow(session: DiagnosticSession, onClick: () -> Unit) {
    val isActive = session.status != "complete"
    val (badgeText, badgeColor) = when {
        isActive -> "LIVE" to FtdOrange
        session.autoClosedAt != null -> "AUTO CLOSED" to FtdInfo
        else -> "DONE" to FtdAmber
    }
    val hasLeroy = !session.aiSummary.isNullOrBlank()

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, if (isActive) FtdAmberBorder else FtdBorder),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    if (isActive) Icons.Filled.PlayArrow else Icons.Filled.History,
                    contentDescription = null,
                    tint = if (isActive) FtdOrange else FtdGray400,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        session.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = FtdGray100,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val vehicleInfo = "${session.vehicleYear} ${session.vehicleMake} ${session.vehicleModel}".trim()
                    if (vehicleInfo.isNotBlank()) {
                        Text(
                            vehicleInfo,
                            style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = badgeColor.copy(alpha = 0.18f),
                ) {
                    Text(
                        badgeText,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = FtdHudTileLabel.copy(color = badgeColor, fontWeight = FontWeight.Bold),
                    )
                }
                if (hasLeroy) {
                    LeroyPulseBadge(
                        modifier = Modifier.size(22.dp),
                        size = 22.dp,
                        showWordmark = false,
                        contentDescription = "Analyzed by Leroy",
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyActiveSessionsCard(onNewSession: () -> Unit) {
    Card(
        onClick = onNewSession,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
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
                tint = FtdOrange,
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

