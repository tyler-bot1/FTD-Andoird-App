package com.fullthrottlediag.app.feature.vehicleworkshop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleWorkshopScreen(
    onBack: () -> Unit,
    viewModel: VehicleWorkshopViewModel = hiltViewModel(),
) {
    val btState by viewModel.bluetoothState.collectAsState()
    val queueDepth by viewModel.queueDepth.collectAsState()
    val lastResult by viewModel.lastCommandResult.collectAsState()
    val statusLine by viewModel.statusLine.collectAsState()

    val connected = btState == ObdBluetoothService.BtState.Connected

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workshop transport (infrastructure)") },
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
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = FtdNavyCard),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, FtdWarning.copy(alpha = 0.5f)),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Authorized use only",
                        style = MaterialTheme.typography.titleSmall.copy(color = FtdWarning, fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        "This screen is a plumbing test for queued raw ELM lines over the existing Bluetooth link. " +
                            "It does not implement OEM body control, security access, or remote lock/start. " +
                            "Future UDS/ISO-TP sequences must come from audited, licensed sources.",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                    )
                }
            }

            Text(
                "OBD link: ${if (connected) "connected" else "not connected — connect from Live Data first"}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Queue depth: $queueDepth", style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace))
            statusLine?.let {
                Text("Last action: $it", style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber))
            }
            lastResult?.let { r ->
                Text(
                    "Last command result: success=${r.success} in ${r.durationMs} ms",
                    style = MaterialTheme.typography.labelSmall,
                )
                r.error?.let { e -> Text(e, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.error)) }
                r.responses.forEachIndexed { i, line ->
                    Text(
                        "[$i] ${line.take(500)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            }

            Button(
                onClick = { viewModel.sendElmIdentityDemo() },
                enabled = connected,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Send demo: ATI (ELM identity)")
            }
        }
    }
}
