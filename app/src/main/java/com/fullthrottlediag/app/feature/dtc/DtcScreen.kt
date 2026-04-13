package com.fullthrottlediag.app.feature.dtc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.DtcReadResult
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.ui.components.FtdMarkdown

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DtcScreen(
    onOpenLiveData: () -> Unit,
    viewModel: DtcViewModel = hiltViewModel(),
) {
    TrackScreen("dtc")
    val query by viewModel.query.collectAsState()
    val uiState by viewModel.result.collectAsState()
    val btState by viewModel.bluetoothState.collectAsState()
    val dtcFromVehicle by viewModel.dtcReadResult.collectAsState()
    val vehicleCodes = dtcFromVehicle.all
    val focusManager = LocalFocusManager.current
    val connected = btState == ObdBluetoothService.BtState.Connected ||
        btState == ObdBluetoothService.BtState.Handshaking

    Scaffold(
        topBar = { TopAppBar(title = { Text("DTC Lookup") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
                .imePadding(),
        ) {
            Spacer(Modifier.height(8.dp))

            VehicleDtcSection(
                connected = connected,
                btState = btState,
                vehicleCodes = vehicleCodes,
                dtcFromVehicle = dtcFromVehicle,
                onCodeClick = { viewModel.lookupCode(it) },
                onOpenLiveData = onOpenLiveData,
            )

            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                label = { Text("Enter DTC Code (e.g. P0301)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    viewModel.lookup()
                }),
                trailingIcon = {
                    IconButton(onClick = { focusManager.clearFocus(); viewModel.lookup() }) {
                        Icon(Icons.Filled.Search, contentDescription = "Look up")
                    }
                },
            )

            Spacer(Modifier.height(8.dp))
            Text(
                "Enter a code, or tap a code pulled from your vehicle below. The server returns definitions " +
                    "and AI context for why the check engine light may be on for that code.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )

            Spacer(Modifier.height(16.dp))

            when (val state = uiState) {
                is DtcUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                is DtcUiState.Found -> {
                    DtcResultCard(state.result)
                }
                is DtcUiState.Error -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { viewModel.lookup() }) { Text("Retry") }
                    }
                }
                is DtcUiState.Idle -> {}
            }
        }
    }
}

@Composable
private fun VehicleDtcSection(
    connected: Boolean,
    btState: ObdBluetoothService.BtState,
    vehicleCodes: List<String>,
    dtcFromVehicle: DtcReadResult,
    onCodeClick: (String) -> Unit,
    onOpenLiveData: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "FROM VEHICLE",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            val statusText = when (btState) {
                ObdBluetoothService.BtState.Connected -> "Adapter connected — codes reflect your last ECU read."
                ObdBluetoothService.BtState.Handshaking -> "Adapter connecting… codes will appear after the scan."
                ObdBluetoothService.BtState.Connecting -> "Bluetooth connecting…"
                ObdBluetoothService.BtState.Disconnected ->
                    "Not connected. Open Live Data, pair your OBD adapter, and connect — codes load after the link is up."
                ObdBluetoothService.BtState.Error -> "Adapter error. Fix the connection in Live Data, then return here."
            }
            Text(statusText, style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))

            if (!connected && btState != ObdBluetoothService.BtState.Handshaking) {
                TextButton(onClick = onOpenLiveData) {
                    Text("Open Live Data to connect OBD")
                }
            }

            if (vehicleCodes.isNotEmpty()) {
                Text(
                    "Tap a code to look it up and see AI-assisted diagnosis for your vehicle data.",
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
                if (dtcFromVehicle.stored.isNotEmpty()) {
                    DtcChipRow("Stored", dtcFromVehicle.stored, onCodeClick)
                }
                if (dtcFromVehicle.pending.isNotEmpty()) {
                    DtcChipRow("Pending", dtcFromVehicle.pending, onCodeClick)
                }
                if (dtcFromVehicle.permanent.isNotEmpty()) {
                    DtcChipRow("Permanent", dtcFromVehicle.permanent, onCodeClick)
                }
            } else if (connected && btState == ObdBluetoothService.BtState.Connected) {
                Text(
                    "No diagnostic trouble codes reported by the ECU right now (or the list is still updating).",
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
            }
        }
    }
}

@Composable
private fun DtcChipRow(
    label: String,
    codes: List<String>,
    onCodeClick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            codes.forEach { code ->
                SuggestionChip(
                    onClick = { onCodeClick(code) },
                    label = { Text(code) },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                )
            }
        }
    }
}

@Composable
private fun DtcResultCard(result: DtcLookupResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    result.code,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                )
                result.severity?.let {
                    val severityColor = when (it.lowercase()) {
                        "high" -> MaterialTheme.colorScheme.error
                        "medium" -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        it.replaceFirstChar { c -> c.uppercase() },
                        style = MaterialTheme.typography.labelMedium.copy(color = severityColor),
                    )
                }
            }

            if (!result.description.isNullOrBlank()) {
                Text(result.description, style = MaterialTheme.typography.bodyMedium)
            }

            if (result.possibleCauses.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Possible Causes",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                result.possibleCauses.forEach { cause ->
                    Text("• $cause", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (!result.aiAnalysis.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "AI Analysis",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                FtdMarkdown(content = result.aiAnalysis)
            }
        }
    }
}
