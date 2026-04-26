package com.fullthrottlediag.app.feature.procedures

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.ProcedureStepLogEntry

/**
 * Live procedure run screen. Renders the engine [ProcedureRunViewModel.State]
 * machine: progress bar + step-by-step log of UDS request/response/NRC, ending
 * with a green / red terminal card.
 *
 * The user can [cancel] mid-run; that flips the state straight to a Done card
 * with `finalNrc = CANCELLED` and PATCHes the backend.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcedureRunScreen(
    onBack: () -> Unit,
) {
    val vm: ProcedureRunViewModel = hiltViewModel()
    val state by vm.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Run procedure") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state is ProcedureRunViewModel.State.Running) {
                        IconButton(onClick = vm::cancel) {
                            Icon(Icons.Filled.Cancel, contentDescription = "Cancel run")
                        }
                    } else if (state is ProcedureRunViewModel.State.Error || state is ProcedureRunViewModel.State.Done) {
                        IconButton(onClick = vm::start) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Re-run")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
        ) {
            when (val s = state) {
                ProcedureRunViewModel.State.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is ProcedureRunViewModel.State.Disabled -> DisabledCard(s.reason)
                is ProcedureRunViewModel.State.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.message, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = vm::start) { Text("Retry") }
                    }
                }
                is ProcedureRunViewModel.State.Running -> RunningView(s, onCancel = vm::cancel)
                is ProcedureRunViewModel.State.Done -> DoneView(s, onClose = onBack, onRerun = vm::start)
            }
        }
    }
}

@Composable
private fun RunningView(s: ProcedureRunViewModel.State.Running, onCancel: () -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        s.procedure.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(4.dp))
                    val done = (s.currentIndex + 1).coerceAtLeast(0)
                    Text(
                        "Step $done of ${s.totalSteps}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = {
                            if (s.totalSteps == 0) 0f
                            else done.toFloat() / s.totalSteps.toFloat()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    s.runId?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Run #$it",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onCancel) {
                        Icon(Icons.Filled.Cancel, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Cancel run")
                    }
                }
            }
        }
        items(s.log) { entry -> StepRow(entry) }
        if (s.log.size <= s.currentIndex) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text(
                        "Step ${(s.currentIndex + 1).coerceAtLeast(1)} in progress…",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun DoneView(
    s: ProcedureRunViewModel.State.Done,
    onClose: () -> Unit,
    onRerun: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            val (containerColor, iconTint, title) = if (s.success) {
                Triple(Color(0xFFE6F4EA), Color(0xFF137333), "Success")
            } else if (s.finalNrc == "CANCELLED") {
                Triple(Color(0xFFEDEDED), Color(0xFF555555), "Cancelled")
            } else {
                Triple(Color(0xFFFCE8E6), Color(0xFFB3261E), "Failed")
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = containerColor),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (s.success) Icons.Filled.CheckCircle else Icons.Filled.Error,
                            contentDescription = null,
                            tint = iconTint,
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "$title — ${s.procedure.name}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    s.finalNrc?.let {
                        Spacer(Modifier.height(6.dp))
                        Text("Final NRC: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onClose,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) { Text("Done") }
                        OutlinedButton(onClick = onRerun) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(Modifier.size(6.dp))
                            Text("Run again")
                        }
                    }
                }
            }
        }
        items(s.log) { entry -> StepRow(entry) }
    }
}

@Composable
private fun StepRow(entry: ProcedureStepLogEntry) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when (entry.status) {
                "ok" -> MaterialTheme.colorScheme.surface
                "nrc" -> Color(0xFFFCE8E6)
                "timeout" -> Color(0xFFFFF4E5)
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
        ),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusIcon(entry.status)
                Spacer(Modifier.size(6.dp))
                Text(
                    "${entry.index + 1}. ${entry.label ?: entry.kind}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    "${entry.durationMs} ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            entry.requestHex?.let {
                MonoLine("→ $it")
            }
            entry.responseHex?.let {
                MonoLine("← $it")
            }
            entry.message?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            entry.nrc?.let {
                Text(
                    "NRC: $it",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun MonoLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun StatusIcon(status: String) {
    when (status) {
        "ok" -> Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF137333))
        "nrc" -> Icon(Icons.Filled.Error, contentDescription = null, tint = Color(0xFFB3261E))
        "timeout" -> Icon(Icons.Filled.HourglassTop, contentDescription = null, tint = Color(0xFF8A5A00))
        else -> Icon(Icons.Filled.Refresh, contentDescription = null, tint = Color(0xFF555555))
    }
}

@Composable
private fun DisabledCard(reason: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5)),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Error, contentDescription = null, tint = Color(0xFF8A5A00))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "Real execution disabled",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF5A3A00),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(reason, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5A3A00))
            }
        }
    }
}
