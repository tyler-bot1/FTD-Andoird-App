package com.fullthrottlediag.app.feature.deepdive

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.feature.sessions.SessionsUiState
import com.fullthrottlediag.app.feature.sessions.SessionsViewModel
import com.fullthrottlediag.app.ui.components.FtdMarkdown

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepDiveScreen(
    sessionId: Int,
    onBack: () -> Unit,
    onAiAnalyze: () -> Unit,
    onInvestigate: () -> Unit = {},
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    TrackScreen("deep_dive")
    val session by viewModel.selectedSession.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val isLoading = uiState is SessionsUiState.Loading

    LaunchedEffect(sessionId) {
        if (session?.id != sessionId) viewModel.loadSession(sessionId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Deep Dive Analysis") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                isLoading && session == null -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState is SessionsUiState.Error -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            (uiState as SessionsUiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { viewModel.loadSession(sessionId) }) {
                            Text("Retry")
                        }
                    }
                }
                session == null -> {
                    Text("Session not found", modifier = Modifier.align(Alignment.Center))
                }
                else -> {
                    val s = session!!
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            "${s.vehicleYear} ${s.vehicleMake} ${s.vehicleModel}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onAiAnalyze,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("AI Analyze")
                            }
                            Button(
                                onClick = onInvestigate,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("AI Investigate")
                            }
                        }
                        Spacer(Modifier.height(16.dp))

                        if (!s.aiSummary.isNullOrBlank()) {
                            Text(
                                "AI DIAGNOSTIC SUMMARY",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            Spacer(Modifier.height(8.dp))
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                FtdMarkdown(
                                    content = s.aiSummary,
                                    modifier = Modifier.padding(12.dp),
                                    aiDiagnosticLayout = true,
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                        }

                        if (!s.maintenanceRecommendations.isNullOrBlank()) {
                            Text(
                                "MAINTENANCE RECOMMENDATIONS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                            Spacer(Modifier.height(8.dp))
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                FtdMarkdown(
                                    content = s.maintenanceRecommendations,
                                    modifier = Modifier.padding(12.dp),
                                    aiDiagnosticLayout = true,
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                        }

                        if (s.aiSummary.isNullOrBlank()) {
                            Text(
                                "No AI analysis yet. Use AI Analyze for a streamed report, or add readings from the session screen.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
