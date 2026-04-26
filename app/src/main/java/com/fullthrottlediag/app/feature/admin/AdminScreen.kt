package com.fullthrottlediag.app.feature.admin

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.bt.MockVehicleScenario
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdGray400

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    onBack: () -> Unit,
    viewModel: AdminViewModel = hiltViewModel(),
) {
    TrackScreen("admin")
    val status         by viewModel.status.collectAsState()
    val isLoading      by viewModel.isLoading.collectAsState()
    val isMockEnabled  by viewModel.isMockEnabled.collectAsState()
    val activeScenario by viewModel.activeScenario.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Admin") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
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
            // ── Mock Data Toggle (debug builds only) ────────────────────────
            if (BuildConfig.DEBUG) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isMockEnabled)
                                MaterialTheme.colorScheme.errorContainer
                            else
                                MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Mock Data Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    if (isMockEnabled)
                                        "ON — Simulated OBD data, no real adapter needed."
                                    else
                                        "OFF — Real OBD adapter required.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                            Switch(
                                checked = isMockEnabled,
                                onCheckedChange = { viewModel.setMockEnabled(it) },
                            )
                        }
                    }
                }

                // ── Vehicle Scenario Picker ────────────────────────────────
                item {
                    Text(
                        "Mock Vehicle Scenario",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isMockEnabled) MaterialTheme.colorScheme.onSurface
                                else FtdGray400,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Select the fault profile to simulate. Active when Mock Data is ON.",
                        style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                    )
                }

                items(viewModel.allScenarios) { scenario ->
                    ScenarioCard(
                        scenario = scenario,
                        isSelected = scenario == activeScenario,
                        isEnabled = isMockEnabled,
                        onClick = { viewModel.setScenario(scenario) },
                    )
                }
            }

            // ── System Health ─────────────────────────────────────────────
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "System Health",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                        } else {
                            status?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium)
                            } ?: Text(
                                "Tap Check to ping the API",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { viewModel.checkHealth() },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Check API Health")
                }
            }
        }
    }
}

@Composable
private fun ScenarioCard(
    scenario: MockVehicleScenario,
    isSelected: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = when {
        isSelected && isEnabled -> FtdCyan
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = when {
        isSelected && isEnabled -> FtdCyan.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        onClick = { if (isEnabled) onClick() },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (isSelected && isEnabled) Icons.Filled.CheckCircle
                              else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected && isEnabled) FtdCyan else FtdGray400,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    scenario.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isSelected && isEnabled) FontWeight.Bold else FontWeight.Normal,
                        color = if (isEnabled) MaterialTheme.colorScheme.onSurface else FtdGray400,
                    ),
                )
                Text(
                    scenario.description,
                    style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                )
                if (scenario.dtcCodes.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "DTCs: ${scenario.dtcCodes.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            }
        }
    }
}
