package com.fullthrottlediag.app.feature.live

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveDataScreen(
    viewModel: LiveDataViewModel = hiltViewModel(),
) {
    val btState  by viewModel.bluetoothState.collectAsState()
    val frame    by viewModel.liveFrame.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Live Data") }) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
        ) {
            // Connection status + controls
            ConnectionBar(
                state      = btState,
                onConnect  = { viewModel.connect("") },  // TODO: device picker
                onDisconnect = { viewModel.disconnect() },
            )

            if (frame != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    LiveDataGrid(frame = frame!!)
                    Spacer(modifier = Modifier.height(16.dp))
                    FaultCodesPanel(frame = frame!!)
                }
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when (btState) {
                            ObdBluetoothService.BtState.Disconnected -> "Connect an OBD-II adapter to see live data"
                            ObdBluetoothService.BtState.Connecting   -> "Connecting…"
                            ObdBluetoothService.BtState.Connected    -> "Waiting for data…"
                            ObdBluetoothService.BtState.Error        -> "Connection error. Tap Connect to retry."
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionBar(
    state: ObdBluetoothService.BtState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Row(
        modifier              = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        val (label, color) = when (state) {
            ObdBluetoothService.BtState.Connected    -> "Connected" to MaterialTheme.colorScheme.primary
            ObdBluetoothService.BtState.Connecting   -> "Connecting…" to MaterialTheme.colorScheme.tertiary
            ObdBluetoothService.BtState.Disconnected -> "Disconnected" to MaterialTheme.colorScheme.onSurfaceVariant
            ObdBluetoothService.BtState.Error        -> "Error" to MaterialTheme.colorScheme.error
        }
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(color = color, fontWeight = FontWeight.SemiBold))

        if (state == ObdBluetoothService.BtState.Connected) {
            Button(onClick = onDisconnect) { Text("Disconnect") }
        } else {
            Button(
                onClick  = onConnect,
                enabled  = state != ObdBluetoothService.BtState.Connecting,
            ) { Text("Connect") }
        }
    }
}

@Composable
private fun FaultCodesPanel(frame: ObdFrame) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "Fault codes (generic OBD-II)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                "Stored = Mode 03 · Pending = 07 · Permanent = 0A. ABS/SRS may not appear here.",
                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
            Spacer(modifier = Modifier.height(8.dp))
            DtcSubsection("Stored (03)", frame.dtcCodes)
            Spacer(modifier = Modifier.height(6.dp))
            DtcSubsection("Pending (07)", frame.pendingDtcCodes)
            Spacer(modifier = Modifier.height(6.dp))
            DtcSubsection("Permanent (0A)", frame.permanentDtcCodes)
        }
    }
}

@Composable
private fun DtcSubsection(title: String, codes: List<String>) {
    Column {
        Text(title, style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.primary))
        if (codes.isEmpty()) {
            Text(
                "No codes returned",
                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
        } else {
            codes.forEach { code ->
                Text(
                    code,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                    ),
                )
            }
        }
    }
}

@Composable
private fun LiveDataGrid(frame: ObdFrame) {
    val items = buildList {
        frame.rpm?.let         { add("RPM"       to "${it.toInt()}") }
        frame.speed?.let       { add("Speed"     to "${it.toInt()} mph") }
        frame.coolantTemp?.let { add("Coolant"   to "${it}°C") }
        frame.intakeTemp?.let  { add("Intake"    to "${it}°C") }
        frame.throttlePos?.let { add("Throttle"  to "${it}%") }
        frame.mafRate?.let     { add("MAF"       to "${it} g/s") }
        frame.o2Voltage?.let   { add("O2 Sensor" to "${it} V") }
        frame.fuelTrim?.let    { add("Fuel Trim" to "${it}%") }
        frame.engineLoad?.let  { add("Eng. Load" to "${it}%") }
        frame.voltage?.let     { add("Battery"   to "${it} V") }
    }

    LazyVerticalGrid(
        columns        = GridCells.Fixed(2),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement   = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items.size) { index ->
            val (label, value) = items[index]
            LiveDataTile(label = label, value = value)
        }
    }
}

@Composable
private fun LiveDataTile(label: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
    }
}
