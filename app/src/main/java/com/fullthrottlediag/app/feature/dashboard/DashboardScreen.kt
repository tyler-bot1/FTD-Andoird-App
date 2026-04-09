package com.fullthrottlediag.app.feature.dashboard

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.DiagnosticSession

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onNavigateToSessions: () -> Unit,
    onNavigateToLive: () -> Unit,
    onNavigateToAdmin: () -> Unit,
    onNavigateToNewSession: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val user     by viewModel.currentUser.collectAsState()
    val sessions by viewModel.sessions.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Full Throttle Diagnostics",
                            style = MaterialTheme.typography.titleLarge.copy(
                                color      = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        user?.let {
                            Text(
                                "Welcome back, ${it.displayName ?: it.username}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                },
                actions = {
                    if (user?.isAdmin == true) {
                        IconButton(onClick = onNavigateToAdmin) {
                            Icon(Icons.Filled.AdminPanelSettings, "Admin")
                        }
                    }
                    IconButton(onClick = onNavigateToLive) {
                        Icon(Icons.Filled.Analytics, "Live Data")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick              = onNavigateToNewSession,
                containerColor       = MaterialTheme.colorScheme.primary,
            ) {
                Icon(Icons.Filled.Add, "New session", tint = MaterialTheme.colorScheme.onPrimary)
            }
        },
    ) { padding ->
        LazyColumn(
            modifier      = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Recent Sessions",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color      = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Spacer(Modifier.height(4.dp))
            }

            if (sessions.isEmpty()) {
                item {
                    EmptySessionsCard(onNavigateToNewSession)
                }
            } else {
                items(sessions.take(10)) { session ->
                    SessionCard(session = session, onClick = onNavigateToSessions)
                }
            }
        }
    }
}

@Composable
private fun EmptySessionsCard(onNewSession: () -> Unit) {
    Card(
        onClick  = onNewSession,
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier            = Modifier.padding(24.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.DirectionsCar,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint     = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Text("No sessions yet", style = MaterialTheme.typography.titleMedium)
            Text(
                "Tap + to start a new diagnostic session",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun SessionCard(session: DiagnosticSession, onClick: () -> Unit) {
    Card(
        onClick  = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            modifier           = Modifier.padding(16.dp),
            verticalAlignment  = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Filled.DirectionsCar,
                contentDescription = null,
                tint     = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    session.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    "${session.vehicleYear} ${session.vehicleMake} ${session.vehicleModel}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
            StatusChip(session.status)
        }
    }
}

@Composable
private fun StatusChip(status: String) {
    val color = if (status == "complete") MaterialTheme.colorScheme.primary
                else                      MaterialTheme.colorScheme.tertiary
    Text(
        text  = status.replaceFirstChar { it.uppercase() },
        style = MaterialTheme.typography.labelSmall.copy(color = color),
    )
}
