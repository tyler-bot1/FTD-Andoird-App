package com.fullthrottlediag.app.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.feature.live.LiveDataViewModel
import com.fullthrottlediag.app.ui.components.SessionWebCardStyle
import com.fullthrottlediag.app.ui.components.WebSessionCard
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdChartGreen
import com.fullthrottlediag.app.ui.theme.FtdMutedText
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdOnDark

@Composable
fun DashboardScreen(
    onNavigateToSessions: () -> Unit,
    onNavigateToLive: () -> Unit,
    onNavigateToNewSession: () -> Unit,
    onNavigateToDtc: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToDeepDive: () -> Unit,
    onNavigateToEngineTuning: () -> Unit,
    onNavigateToChassisEars: () -> Unit,
    onNavigateToLiveSession: (Int) -> Unit,
    onSessionClick: (Int) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
    liveVm: LiveDataViewModel = hiltViewModel(),
) {
    val sessions by viewModel.sessions.collectAsState()
    val btState by liveVm.bluetoothState.collectAsState()
    val connected = btState == ObdBluetoothService.BtState.Connected

    val activeSessions = sessions.filter { it.status.equals("active", ignoreCase = true) }
    val recentSessions = sessions.take(6)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .widthIn(max = 1024.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column {
            Text(
                "Diagnostic Center",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                ),
            )
            Text(
                "SELECT AN ACTION TO BEGIN",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    color = FtdMutedText,
                    letterSpacing = 1.sp,
                ),
            )
        }

        // Primary tiles — web grid: New Session full width on 2-col; then pairs
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrimaryCtaNewSession(onClick = onNavigateToNewSession)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PrimaryTile(
                    title = "Live Data",
                    subtitle = if (connected) "STREAM ACTIVE" else "SCAN TOOL MONITOR",
                    icon = Icons.Filled.Radio,
                    connected = connected,
                    modifier = Modifier.weight(1f),
                    minHeight = 140.dp,
                    onClick = onNavigateToLive,
                )
                PrimaryTile(
                    title = "Session History",
                    subtitle = "${sessions.size} SAVED LOGS",
                    icon = Icons.Filled.History,
                    connected = false,
                    modifier = Modifier.weight(1f),
                    minHeight = 140.dp,
                    onClick = onNavigateToSessions,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PrimaryTile(
                    title = "DTC Lookup",
                    subtitle = "AI FAULT CODE ANALYSIS",
                    icon = Icons.Filled.Build,
                    connected = false,
                    modifier = Modifier.weight(1f),
                    minHeight = 130.dp,
                    onClick = { onNavigateToDtc() },
                )
                PrimaryTile(
                    title = "Settings",
                    subtitle = "ADAPTERS & SERVICES",
                    icon = Icons.Filled.Settings,
                    connected = false,
                    modifier = Modifier.weight(1f),
                    minHeight = 130.dp,
                    onClick = onNavigateToSettings,
                )
            }
        }

        AdvancedToolsSection(
            onChassis = onNavigateToChassisEars,
            onDeepDive = onNavigateToDeepDive,
            onTuning = onNavigateToEngineTuning,
        )

        StatusStrip(
            activeCount = activeSessions.size,
            totalCount = sessions.size,
        )

        if (activeSessions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(FtdAmber))
                    Text(
                        "ACTIVE SESSIONS",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            color = FtdAmber,
                            letterSpacing = 2.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                activeSessions.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        row.forEach { s ->
                            WebSessionCard(
                                session = s,
                                style = SessionWebCardStyle.ActivePulse,
                                onClick = { onNavigateToLiveSession(s.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "RECENT SESSIONS",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        color = FtdMutedText,
                        letterSpacing = 2.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                if (sessions.size > 6) {
                    Row(
                        Modifier.clickable(onClick = onNavigateToSessions),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "VIEW ALL",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = FtdAmber,
                            ),
                        )
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = FtdAmber, modifier = Modifier.size(14.dp))
                    }
                }
            }

            if (recentSessions.isEmpty()) {
                EmptyRecentCard(onClick = onNavigateToNewSession)
            } else {
                recentSessions.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        row.forEach { s ->
                            WebSessionCard(
                                session = s,
                                style = SessionWebCardStyle.RecentGrid,
                                onClick = { onSessionClick(s.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryCtaNewSession(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        colors = CardDefaults.cardColors(containerColor = FtdAmber.copy(alpha = 0.1f)),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(2.dp, FtdAmber),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column {
                Box(
                    Modifier
                        .size(48.dp)
                        .border(1.dp, FtdAmber.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Add, null, tint = FtdAmber, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "New Session",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    "CONNECT & START LOGGING OBD DATA",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = FtdMutedText,
                    ),
                )
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = FtdAmber.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun PrimaryTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    connected: Boolean,
    minHeight: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val border = if (connected) FtdChartGreen.copy(alpha = 0.4f) else FtdNavyBorder
    val bg = if (connected) FtdChartGreen.copy(alpha = 0.06f) else FtdNavyCard
    Card(
        onClick = onClick,
        modifier = modifier.height(minHeight),
        colors = CardDefaults.cardColors(containerColor = bg),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, border),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .border(
                            1.dp,
                            if (connected) FtdChartGreen.copy(alpha = 0.3f) else FtdNavyBorder,
                            RoundedCornerShape(8.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        icon,
                        null,
                        tint = if (connected) FtdChartGreen else FtdMutedText,
                        modifier = Modifier.size(24.dp),
                    )
                }
                if (connected) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(FtdChartGreen))
                        Text(
                            "LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = FtdChartGreen,
                            ),
                        )
                    }
                } else {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = FtdMutedText.copy(alpha = 0.4f))
                }
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = FtdMutedText,
                    ),
                )
            }
        }
    }
}

@Composable
private fun AdvancedToolsSection(
    onChassis: () -> Unit,
    onDeepDive: () -> Unit,
    onTuning: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "ADVANCED TOOLS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = FtdMutedText,
                    letterSpacing = 3.sp,
                ),
            )
            HorizontalDivider(Modifier.weight(1f), color = FtdNavyBorder)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AdvancedToolCard(
                    "Chassis Ears",
                    "ACOUSTIC NOISE LOCATOR",
                    Icons.Filled.Headphones,
                    FtdChartGreen,
                    Modifier.weight(1f),
                    onChassis,
                )
                AdvancedToolCard(
                    "Deep Dive",
                    "PRO DIAGNOSTIC SUITE",
                    Icons.Filled.Insights,
                    FtdAmber,
                    Modifier.weight(1f),
                    onDeepDive,
                )
            }
            AdvancedToolCard(
                "Engine Tuning",
                "DYNO TUNE CONTROL SUITE",
                Icons.Filled.LocalFireDepartment,
                androidx.compose.ui.graphics.Color(0xFFF87171),
                Modifier.fillMaxWidth(),
                onTuning,
            )
        }
    }
}

@Composable
private fun AdvancedToolCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = modifier.height(130.dp),
        colors = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = FtdMutedText, modifier = Modifier.size(22.dp))
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = FtdMutedText,
                    ),
                )
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = accent.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun StatusStrip(activeCount: Int, totalCount: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StatusCell("AI STATUS", "ONLINE", Icons.Filled.Bolt, Modifier.weight(1f))
        StatusCell("ACTIVE", activeCount.toString(), Icons.Filled.Speed, Modifier.weight(1f))
        StatusCell("TOTAL", totalCount.toString(), Icons.Filled.History, Modifier.weight(1f))
    }
}

@Composable
private fun StatusCell(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, null, tint = FtdAmber, modifier = Modifier.size(18.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    color = FtdMutedText,
                ),
            )
            Text(
                value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = FtdOnDark,
                ),
            )
        }
    }
}

@Composable
private fun EmptyRecentCard(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(2.dp, FtdNavyBorder),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Add, null, tint = FtdMutedText, modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text("No sessions yet", style = MaterialTheme.typography.titleMedium.copy(color = FtdMutedText))
            Text(
                "CLICK TO START YOUR FIRST DIAGNOSTIC",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    color = FtdMutedText.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}
