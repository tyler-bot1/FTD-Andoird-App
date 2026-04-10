package com.fullthrottlediag.app.feature.dtc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdChartBlue
import com.fullthrottlediag.app.ui.theme.FtdChartGreen
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdNavyElevated
import com.fullthrottlediag.app.ui.theme.FtdWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DtcScreen(
    initialCode: String = "P0300",
    onOpenVehicleWorkshop: () -> Unit = {},
    viewModel: DtcViewModel = hiltViewModel(),
) {
    val query       by viewModel.query.collectAsState()
    val uiState     by viewModel.result.collectAsState()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(initialCode) {
        viewModel.setInitialFromRoute(initialCode)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            "DTC Lookup",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(bottom = 12.dp),
        )
            // Search area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                OutlinedTextField(
                    value         = query,
                    onValueChange = viewModel::onQueryChange,
                    label         = { Text("Enter DTC code (e.g. P0301, C0035)") },
                    singleLine    = true,
                    modifier      = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction      = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        viewModel.lookup()
                    }),
                    trailingIcon = {
                        IconButton(onClick = { focusManager.clearFocus(); viewModel.lookup() }) {
                            Icon(Icons.Filled.Search, "Search", tint = FtdAmber)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor      = FtdAmber,
                        unfocusedBorderColor    = FtdNavyBorder,
                        focusedContainerColor   = FtdNavyCard,
                        unfocusedContainerColor = FtdNavyCard,
                        focusedLabelColor       = FtdAmber,
                    ),
                    shape = RoundedCornerShape(10.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Powered by Claude AI — Powered diagnostic analysis",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }

            // Results
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                when (val state = uiState) {
                    is DtcUiState.Loading -> {
                        Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(color = FtdAmber)
                                Text("Looking up ${query.uppercase()}…", style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                            }
                        }
                    }
                    is DtcUiState.Found -> {
                        DtcFullResult(state.result)
                    }
                    is DtcUiState.Error -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors   = CardDefaults.cardColors(containerColor = FtdError.copy(alpha = 0.1f)),
                            border   = androidx.compose.foundation.BorderStroke(1.dp, FtdError.copy(alpha = 0.3f)),
                        ) {
                            Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Filled.Error, null, tint = FtdError, modifier = Modifier.size(20.dp))
                                Text(state.message, style = MaterialTheme.typography.bodyMedium.copy(color = FtdError))
                            }
                        }
                    }
                    is DtcUiState.Idle -> {
                        // Hint cards
                        Spacer(Modifier.height(24.dp))
                        HintSection()
                    }
                }
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = onOpenVehicleWorkshop) {
                    Text(
                        "Workshop: raw ELM command queue (beta)",
                        style = MaterialTheme.typography.labelMedium.copy(color = FtdChartBlue),
                    )
                }
                Spacer(Modifier.height(80.dp))
            }
    }
}

@Composable
private fun DtcFullResult(result: DtcLookupResult) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header card — code + severity + system
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
            shape    = RoundedCornerShape(12.dp),
            border   = androidx.compose.foundation.BorderStroke(1.dp, severityColor(result.severity).copy(alpha = 0.4f)),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        result.code,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            color      = FtdAmber,
                        ),
                    )
                    Column {
                        result.severity?.let { SeverityBadge(it) }
                        result.system?.let {
                            Text(
                                it.replaceFirstChar { c -> c.uppercase() },
                                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            )
                        }
                    }
                }
                if (!result.description.isNullOrBlank()) {
                    Text(result.description, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp))
                }
            }
        }

        // Possible causes
        if (result.possibleCauses.isNotEmpty()) {
            DtcSection(title = "Possible Causes", accentColor = FtdWarning) {
                result.possibleCauses.forEachIndexed { i, cause ->
                    Row(
                        modifier = Modifier.padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(50))
                                .background(FtdWarning.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${i + 1}", style = MaterialTheme.typography.labelSmall.copy(color = FtdWarning, fontWeight = FontWeight.Bold))
                        }
                        Text(cause, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp), modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Diagnostic steps
        if (result.diagnosticSteps.isNotEmpty()) {
            DtcSection(title = "Diagnostic Steps", accentColor = FtdChartBlue) {
                result.diagnosticSteps.forEachIndexed { i, step ->
                    // Parse "Step N: action — WHY: reason"
                    val parts = step.split(" — WHY: ", " — why: ", ignoreCase = true)
                    val action = parts.firstOrNull()?.removePrefix("Step ${i + 1}: ")?.trim() ?: step
                    val why    = parts.getOrNull(1)?.trim()

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(FtdChartBlue.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelSmall.copy(color = FtdChartBlue, fontWeight = FontWeight.Bold))
                            }
                            Text(action, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium, lineHeight = 18.sp), modifier = Modifier.weight(1f))
                        }
                        if (why != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(FtdChartBlue.copy(alpha = 0.06f))
                                    .border(1.dp, FtdChartBlue.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                    .padding(8.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Info, null, tint = FtdChartBlue, modifier = Modifier.size(14.dp))
                                    Text(why, style = MaterialTheme.typography.bodySmall.copy(color = FtdChartBlue, lineHeight = 17.sp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Condemnation criteria
        if (!result.condemningCriteria.isNullOrBlank()) {
            DtcSection(title = "Part Condemnation Threshold", accentColor = FtdAmber) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CheckCircle, null, tint = FtdAmber, modifier = Modifier.size(18.dp))
                    Text(result.condemningCriteria, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp))
                }
            }
        }

        // If left unrepaired
        if (!result.whatHappensIfIgnored.isNullOrBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors   = CardDefaults.cardColors(containerColor = FtdError.copy(alpha = 0.08f)),
                shape    = RoundedCornerShape(10.dp),
                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdError.copy(alpha = 0.3f)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, tint = FtdError, modifier = Modifier.size(18.dp))
                        Text("If Left Unrepaired", style = MaterialTheme.typography.labelMedium.copy(color = FtdError, fontWeight = FontWeight.SemiBold))
                    }
                    Text(result.whatHappensIfIgnored, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp))
                }
            }
        }

        // AI notice footer
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors   = CardDefaults.cardColors(containerColor = FtdNavyElevated),
            shape    = RoundedCornerShape(8.dp),
        ) {
            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Text(
                    "This analysis is AI-generated. Always verify with factory service data.",
                    style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp),
                )
            }
        }
    }
}

@Composable
private fun DtcSection(title: String, accentColor: Color, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape    = RoundedCornerShape(10.dp),
        border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = accentColor, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp,
                ),
            )
            content()
        }
    }
}

@Composable
private fun SeverityBadge(severity: String) {
    val (color, label) = when (severity.lowercase()) {
        "critical" -> FtdError   to "CRITICAL"
        "high"     -> FtdWarning to "HIGH"
        "medium"   -> FtdAmber   to "MEDIUM"
        else       -> FtdChartGreen to "LOW"
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = color, fontWeight = FontWeight.Bold))
    }
}

private fun severityColor(severity: String?): Color = when (severity?.lowercase()) {
    "critical" -> FtdError
    "high"     -> FtdWarning
    "medium"   -> FtdAmber
    else       -> FtdChartGreen
}

@Composable
private fun HintSection() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Common DTC prefixes",
            style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        )
        listOf(
            "P" to "Powertrain — Engine & transmission",
            "C" to "Chassis — Brakes, steering, suspension",
            "B" to "Body — Interior, airbags, comfort",
            "U" to "Network — CAN bus, module communication",
        ).forEach { (prefix, desc) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(FtdNavyCard)
                    .border(1.dp, FtdNavyBorder, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(32.dp).clip(RoundedCornerShape(6.dp)).background(FtdAmber.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(prefix, style = MaterialTheme.typography.titleMedium.copy(color = FtdAmber, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace))
                }
                Text(desc, style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
        }
    }
}
