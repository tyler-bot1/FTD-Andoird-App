package com.fullthrottlediag.app.feature.sessions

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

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

    LaunchedEffect(sessionId) { viewModel.loadSession(sessionId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(session?.title ?: "Session") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onDeepDive) {
                        Icon(Icons.Filled.Analytics, "Deep Dive")
                    }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (isLoading && session == null) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                session?.let { s ->
                    LazyColumn(
                        contentPadding      = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            // Vehicle info card
                            Card(
                                colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("Vehicle", style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.primary))
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${s.vehicleYear} ${s.vehicleMake} ${s.vehicleModel}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    if (!s.vehicleVin.isNullOrBlank()) {
                                        Text("VIN: ${s.vehicleVin}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (!s.customerConcern.isNullOrBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text("Concern:", style = MaterialTheme.typography.labelSmall)
                                        Text(s.customerConcern, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }

                        item {
                            // Readings summary
                            Text(
                                "Readings (${s.readings.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }

                        s.readings.take(5).forEach { reading ->
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column {
                                            if (reading.rpm != null) Text("RPM: ${reading.rpm.toInt()}", style = MaterialTheme.typography.bodySmall)
                                            if (reading.coolantTemp != null) Text("Coolant: ${reading.coolantTemp}°C", style = MaterialTheme.typography.bodySmall)
                                            if (reading.fuelTrim != null) Text("Fuel Trim: ${reading.fuelTrim}%", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Column {
                                            if (reading.voltage != null) Text("Battery: ${reading.voltage}V", style = MaterialTheme.typography.bodySmall)
                                            if (reading.engineLoad != null) Text("Load: ${reading.engineLoad}%", style = MaterialTheme.typography.bodySmall)
                                            if (reading.dtcCodes.isNotEmpty()) Text("DTCs: ${reading.dtcCodes.joinToString()}", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error))
                                        }
                                    }
                                }
                            }
                        }

                        if (!s.aiSummary.isNullOrBlank()) {
                            item {
                                Spacer(Modifier.height(4.dp))
                                Text("AI Analysis", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                Spacer(Modifier.height(4.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    Text(s.aiSummary, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        item {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier              = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (s.status != "complete") {
                                    Button(
                                        onClick  = { viewModel.analyzeSession(s.id) },
                                        enabled  = !isLoading && s.readings.isNotEmpty(),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Analyze")
                                    }
                                    OutlinedButton(
                                        onClick  = { viewModel.completeSession(s.id) },
                                        enabled  = !isLoading,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, null)
                                        Text(" Complete")
                                    }
                                } else {
                                    Button(
                                        onClick  = onDeepDive,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Deep Dive Analysis")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
