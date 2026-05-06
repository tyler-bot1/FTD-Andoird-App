package com.fullthrottlediag.app.feature.specialty

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdAmberBorder
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdCyanDark
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray600
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdGray800
import com.fullthrottlediag.app.ui.components.LeroyIcon
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpecialtyHubScreen(
    onBack: () -> Unit = {},
    onNavigateToLabScope: () -> Unit = {},
    onNavigateToDynoTuning: () -> Unit = {},
    onNavigateToLeroy: (Int) -> Unit = {},
    onNavigateToLeroyChat: () -> Unit = {},
    onNavigateToDtcLookup: () -> Unit = {},
    onNavigateToLiveData: () -> Unit = {},
    onNavigateToProcedures: () -> Unit = {},
    onNavigateToReadiness: () -> Unit = {},
    onNavigateToBidirControls: () -> Unit = {},
    viewModel: SpecialtyHubViewModel = hiltViewModel(),
) {
    val proceduresEnabled by viewModel.proceduresEnabled.collectAsState()
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = FtdGray100,
                        )
                    }
                },
                title = {
                    Column {
                        Text("Tools", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text(
                            "SPECIALTY DIAGNOSTICS",
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FtdGray950,
                    titleContentColor = FtdGray100,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(4.dp))

            // ── Lab Scope card ──────────────────────────────────────────
            ToolCard(
                icon = Icons.Filled.Timeline,
                label = "Lab Scope",
                subtitle = "Real-time signal waveforms",
                onClick = onNavigateToLabScope,
            )

            // ── Engine Dyno Tuning specialty box ────────────────────────
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                border = BorderStroke(2.dp, FtdAmberBorder),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        "ENGINE DYNO TUNING",
                        style = FtdHudTileLabel.copy(
                            color = FtdAmber,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                        ),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ToolCard(
                            icon = Icons.Filled.Tune,
                            label = "AI Recommended Path",
                            subtitle = "Leroy analyzes your pull & builds a tune path",
                            onClick = onNavigateToDynoTuning,
                            modifier = Modifier.weight(1f),
                            useLeroyLogo = true,
                        )
                        ToolCard(
                            icon = Icons.Filled.Tune,
                            label = "Custom Tune",
                            subtitle = "Set timing, fuel trim & boost targets",
                            onClick = onNavigateToDynoTuning,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // ── AI Diagnostics ──────────────────────────────────────────
            SectionHeader("AI DIAGNOSTICS")

            AskLeroyCard(onClick = onNavigateToLeroyChat)

            // ── Quick Access ────────────────────────────────────────────
            SectionHeader("QUICK ACCESS")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolCard(
                    icon = Icons.Filled.BugReport,
                    label = "DTC Lookup",
                    subtitle = "Search & decode fault codes",
                    accentColor = FtdWarning,
                    onClick = onNavigateToDtcLookup,
                    modifier = Modifier.weight(1f),
                )
                ToolCard(
                    icon = Icons.AutoMirrored.Filled.ShowChart,
                    label = "Live Data",
                    subtitle = "Real-time PID stream",
                    accentColor = FtdSuccess,
                    onClick = onNavigateToLiveData,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolCard(
                    icon = Icons.Filled.BatteryChargingFull,
                    label = "Readiness Monitors",
                    subtitle = "Mode 06 on-board test results (catalyst, EVAP, O2, misfire)",
                    accentColor = FtdCyan,
                    onClick = onNavigateToReadiness,
                    modifier = Modifier.weight(1f),
                )
            }

            // ── Bi-directional controls (Mode 08) ───────────────────────
            if (com.fullthrottlediag.app.BuildConfig.BIDIR_CONTROLS_ENABLED) {
                ToolCard(
                    icon = Icons.Filled.Speed,
                    label = "Bi-Directional Controls",
                    subtitle = "Mode 08 actuator commands (EVAP, fan, A/C)",
                    accentColor = FtdWarning,
                    onClick = onNavigateToBidirControls,
                )
            }

            // ── Service Procedures (OBDLink MX+) ────────────────────────
            // Hidden until the backend `procedures_enabled` flag flips on
            // (admin toggle in ftd-admin-service /settings.html). Defaults
            // to false — Phase-1 only ships when ops explicitly enables it.
            if (proceduresEnabled) {
                ToolCard(
                    icon = Icons.Filled.Build,
                    label = "Service Procedures",
                    subtitle = "Actuator tests & service resets via UDS",
                    accentColor = FtdAmber,
                    onClick = onNavigateToProcedures,
                )
            }

            // ── Coming Soon ─────────────────────────────────────────────
            SectionHeader("COMING SOON")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LockedToolCard(
                    icon = Icons.Filled.BatteryChargingFull,
                    label = "Battery & Charging",
                    subtitle = "Load test, alternator health",
                    modifier = Modifier.weight(1f),
                )
                LockedToolCard(
                    icon = Icons.Filled.Speed,
                    label = "Compression Analysis",
                    subtitle = "Relative compression per cylinder",
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

// ── Shared helpers ───────────────────────────────────────────────────────────

@Composable
private fun SectionHeader(label: String) {
    Text(
        label,
        style = FtdHudTileLabel.copy(
            color = FtdGray400,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
        ),
        modifier = Modifier.padding(start = 2.dp, top = 4.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AskLeroyCard(onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.45f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            FtdCyanDark.copy(alpha = 0.18f),
                            FtdGray700.copy(alpha = 0.95f),
                        ),
                    ),
                )
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            FtdCyan.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        tint = FtdCyan,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Ask Leroy",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = FtdGray100,
                        ),
                    )
                    Text(
                        "AI-powered diagnostic consultation — ask anything about your vehicle",
                        style = FtdHudTileLabel.copy(color = FtdGray400),
                    )
                }
                LeroyIcon(
                    size = 18.dp,
                    tint = FtdCyan.copy(alpha = 0.6f),
                )
            }
        }
    }
}

@Composable
private fun LockedToolCard(
    icon: ImageVector,
    label: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.alpha(0.55f),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder.copy(alpha = 0.4f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon, contentDescription = null,
                    tint = FtdGray400.copy(alpha = 0.6f),
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Filled.Lock, contentDescription = null,
                    tint = FtdGray400.copy(alpha = 0.5f),
                    modifier = Modifier.size(12.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = FtdGray400,
                ),
            )
            Text(
                subtitle,
                style = FtdHudTileLabel.copy(color = FtdGray400.copy(alpha = 0.6f)),
            )
        }
    }
}

@Composable
private fun ToolCard(
    icon: ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = FtdOrange,
    useLeroyLogo: Boolean = false,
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
            val iconTint = if (enabled) accentColor else FtdGray400.copy(alpha = 0.5f)
            if (useLeroyLogo) {
                LeroyIcon(size = 24.dp, tint = iconTint)
            } else {
                Icon(
                    icon, contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
            }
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
                    style = FtdHudTileLabel.copy(
                        color = if (enabled) FtdGray400 else FtdGray400.copy(alpha = 0.5f),
                    ),
                )
            }
        }
    }
}
