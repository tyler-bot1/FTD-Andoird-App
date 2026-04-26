package com.fullthrottlediag.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fullthrottlediag.app.core.bt.ObdBluetoothService

/** Compact OBD adapter status + Connect / Disconnect (same behavior as Live Data). */
@Composable
fun ObdConnectionBar(
    state: ObdBluetoothService.BtState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (label, color) = when (state) {
            ObdBluetoothService.BtState.Connected -> "Connected" to MaterialTheme.colorScheme.primary
            ObdBluetoothService.BtState.Handshaking -> "Setting up…" to MaterialTheme.colorScheme.tertiary
            ObdBluetoothService.BtState.Connecting -> "Connecting…" to MaterialTheme.colorScheme.tertiary
            ObdBluetoothService.BtState.Disconnected -> "Disconnected" to MaterialTheme.colorScheme.onSurfaceVariant
            ObdBluetoothService.BtState.Error -> "Error" to MaterialTheme.colorScheme.error
        }
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(color = color, fontWeight = FontWeight.SemiBold))
        val busy = state == ObdBluetoothService.BtState.Connecting ||
            state == ObdBluetoothService.BtState.Handshaking
        if (state == ObdBluetoothService.BtState.Connected || state == ObdBluetoothService.BtState.Handshaking) {
            Button(onClick = onDisconnect) { Text("Disconnect") }
        } else {
            Button(onClick = onConnect, enabled = !busy) { Text("Connect") }
        }
    }
}
