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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.ServiceProcedureFull

/**
 * Detail screen for a single procedure. Shows description, vehicle match,
 * a SAFETY sheet (always visible if any warnings), and a CHECKLIST of
 * prerequisites the technician must tick off before "Start" enables.
 *
 * Required-checklist gating is the most important UX rule on this screen:
 * the engine itself does not enforce shop safety (vehicle off, parking
 * brake, etc.) — that's on the human. We make them acknowledge each item.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcedureDetailScreen(
    onBack: () -> Unit,
    onRunProcedure: (idOrSlug: String) -> Unit,
) {
    val vm: ProcedureDetailViewModel = hiltViewModel()
    val state by vm.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = when (val s = state) {
                        is ProcedureDetailViewModel.State.Loaded -> s.detail.procedure.name
                        else -> "Procedure"
                    }
                    Text(title, maxLines = 1)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                ProcedureDetailViewModel.State.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is ProcedureDetailViewModel.State.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.message, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = vm::load) { Text("Retry") }
                    }
                }
                is ProcedureDetailViewModel.State.Loaded -> Loaded(s, vm, onRunProcedure)
            }
        }
    }
}

@Composable
private fun Loaded(
    s: ProcedureDetailViewModel.State.Loaded,
    vm: ProcedureDetailViewModel,
    onRunProcedure: (String) -> Unit,
) {
    val procedure = s.detail.procedure
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { HeaderCard(procedure) }
        if (procedure.safetyWarnings.isNotEmpty()) {
            item { SafetySheet(procedure.safetyWarnings) }
        }
        if (procedure.prerequisites.isNotEmpty()) {
            item {
                Text(
                    "Prerequisites",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            itemsIndexed(s.checklist) { idx, item ->
                PrereqRow(item, onToggle = { vm.togglePrereq(idx) })
            }
        }
        item {
            Text(
                "Step plan (${procedure.udsSequence.size} steps)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        items(procedure.udsSequence, key = { it.label ?: it.requestHex ?: "${it.kind}-${it.hashCode()}" }) { step ->
            StepPreviewRow(step.kind, step.label, step.requestHex)
        }
        if (s.detail.seedKeyRecipe != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "SecurityAccess required",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Algorithm: ${s.detail.seedKeyRecipe.algorithm}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        s.detail.seedKeyRecipe.notes?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item {
            val enabled = vm.allPrereqsChecked
            Button(
                onClick = { onRunProcedure(procedure.slug) },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                ),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(
                    if (enabled) "Start procedure" else "Acknowledge all prerequisites",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        item {
            Text(
                "Source: ${procedure.source.replace('_', ' ')}" +
                    (procedure.sourceUrl?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HeaderCard(p: ServiceProcedureFull) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            p.description?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("System", p.system.replace('_', ' '))
                Chip("UDS service", p.udsService)
            }
            p.vehicleMatch?.let { vm ->
                Spacer(Modifier.height(8.dp))
                val makes = vm.makes?.joinToString(", ") ?: "Any"
                val models = vm.models?.joinToString(", ") ?: "Any"
                val years = listOfNotNull(vm.yearMin, vm.yearMax).distinct().joinToString("–").ifBlank { "Any" }
                Text(
                    "Vehicle: $makes · $models · $years",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Chip(label: String, value: String) {
    Box(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            "$label: $value",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SafetySheet(warnings: List<String>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = Color(0xFF8A5A00))
                Spacer(Modifier.size(8.dp))
                Text(
                    "Safety",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF8A5A00),
                )
            }
            Spacer(Modifier.height(8.dp))
            warnings.forEachIndexed { idx, w ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = Color(0xFFFFD699),
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
                Text("• $w", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF5A3A00))
            }
        }
    }
}

@Composable
private fun PrereqRow(item: ProcedureDetailViewModel.PrereqItem, onToggle: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = item.checked, onCheckedChange = { onToggle() })
            Text(item.text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun StepPreviewRow(kind: String, label: String?, requestHex: String?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .background(
                    color = when (kind) {
                        "request" -> MaterialTheme.colorScheme.primary
                        "wait" -> MaterialTheme.colorScheme.tertiary
                        "securityAccess" -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(6.dp),
                )
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                kind,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Spacer(Modifier.size(8.dp))
        Column {
            Text(
                label ?: requestHex ?: "(unnamed step)",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (label != null && requestHex != null) {
                Text(
                    requestHex,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
