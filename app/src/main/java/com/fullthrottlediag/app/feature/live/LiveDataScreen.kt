package com.fullthrottlediag.app.feature.live

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.ui.theme.FtdNumericStyle
import timber.log.Timber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveDataScreen(
    viewModel: LiveDataViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val btState      by viewModel.bluetoothState.collectAsState()
    val frame        by viewModel.liveFrame.collectAsState()
    val connectError by viewModel.connectError.collectAsState()

    var permissionHint by remember { mutableStateOf<String?>(null) }

    val api31BtPermissions = remember {
        arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
        )
    }

    fun allApi31BtGranted(): Boolean =
        api31BtPermissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    val btConnectLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.all { it }) {
            permissionHint = null
            viewModel.connect("")
        } else {
            Timber.tag("ObdBt").w("User denied one or more Bluetooth runtime permissions from Live Data")
            permissionHint =
                "Allow both Bluetooth connect and scan (Nearby devices). Tap Connect again, or enable them in App info → Permissions."
        }
    }

    fun tryConnect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (allApi31BtGranted()) {
                permissionHint = null
                viewModel.connect("")
            } else {
                btConnectLauncher.launch(api31BtPermissions)
            }
        } else {
            permissionHint = null
            viewModel.connect("")
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Live Data") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            permissionHint?.let { hint ->
                Text(
                    hint,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                )
            }
            val err = connectError
            if (btState == ObdBluetoothService.BtState.Error && !err.isNullOrBlank()) {
                Text(
                    err,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                )
            }

            ConnectionBar(
                state        = btState,
                onConnect    = { tryConnect() },
                onDisconnect = { viewModel.disconnect() },
            )

            Spacer(Modifier.height(8.dp))

            Box(modifier = Modifier.fillMaxSize()) {
                when (btState) {
                    ObdBluetoothService.BtState.Handshaking -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(top = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "Initializing adapter and reading stored codes…",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Turn the key to ON (engine can be off). The first link can take 20–40 seconds on some cars.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    ObdBluetoothService.BtState.Connected -> {
                        if (frame != null) {
                            LiveDataScrollContent(
                                frame = frame!!,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "Starting live updates…",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
                    ObdBluetoothService.BtState.Connecting -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Opening Bluetooth link…",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                    ObdBluetoothService.BtState.Disconnected -> {
                        Text(
                            "Connect an OBD-II adapter (paired in system Bluetooth), then tap Connect.",
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            textAlign = TextAlign.Center,
                        )
                    }
                    ObdBluetoothService.BtState.Error -> {
                        Text(
                            "Connection error. Fix the message above if shown, then tap Connect to retry.",
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            textAlign = TextAlign.Center,
                        )
                    }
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
        modifier              = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        val (label, color) = when (state) {
            ObdBluetoothService.BtState.Connected    -> "Connected" to MaterialTheme.colorScheme.primary
            ObdBluetoothService.BtState.Handshaking  -> "Setting up…" to MaterialTheme.colorScheme.tertiary
            ObdBluetoothService.BtState.Connecting   -> "Connecting…" to MaterialTheme.colorScheme.tertiary
            ObdBluetoothService.BtState.Disconnected -> "Disconnected" to MaterialTheme.colorScheme.onSurfaceVariant
            ObdBluetoothService.BtState.Error      -> "Error" to MaterialTheme.colorScheme.error
        }
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(color = color, fontWeight = FontWeight.SemiBold))

        val busy = state == ObdBluetoothService.BtState.Connecting ||
            state == ObdBluetoothService.BtState.Handshaking
        if (state == ObdBluetoothService.BtState.Connected || state == ObdBluetoothService.BtState.Handshaking) {
            Button(onClick = onDisconnect) { Text("Disconnect") }
        } else {
            Button(
                onClick  = onConnect,
                enabled  = !busy,
            ) { Text("Connect") }
        }
    }
}

private data class PidRow(val label: String, val value: String, val unit: String?)

private fun pidRows(frame: ObdFrame): List<PidRow> = buildList {
    frame.rpm?.let { add(PidRow("RPM", "${it.toInt()}", null)) }
    frame.speed?.let { add(PidRow("Speed", "${it.toInt()}", "mph")) }
    frame.coolantTemp?.let { add(PidRow("Coolant", "$it", "°C")) }
    frame.intakeTemp?.let { add(PidRow("Intake", "$it", "°C")) }
    frame.throttlePos?.let { add(PidRow("Throttle", "$it", "%")) }
    frame.mafRate?.let { add(PidRow("MAF", "$it", "g/s")) }
    frame.o2Voltage?.let { add(PidRow("O2 sensor", "$it", "V")) }
    frame.fuelTrim?.let { add(PidRow("Fuel trim", "$it", "%")) }
    frame.engineLoad?.let { add(PidRow("Eng. load", "$it", "%")) }
    frame.fuelPressure?.let { add(PidRow("MAP / press.", "$it", "kPa")) }
    frame.voltage?.let { add(PidRow("Module V", "$it", "V")) }
}

@Composable
private fun LiveDataScrollContent(
    frame: ObdFrame,
    modifier: Modifier = Modifier,
) {
    val pids = pidRows(frame)
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (frame.dtcCodes.isNotEmpty()) {
            item {
                DtcSection(codes = frame.dtcCodes)
            }
        }

        if (pids.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "ECU linked — no live values yet",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Many PIDs only update with the ignition on or the engine running. " +
                                "Wait a few seconds, or start the engine and values should appear.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        }

        items(pids.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiveDataTile(
                    row = pair[0],
                    modifier = Modifier.weight(1f),
                )
                if (pair.size > 1) {
                    LiveDataTile(
                        row = pair[1],
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        item {
            Text(
                "Updated ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.MEDIUM).format(frame.timestamp)}",
                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.outline),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun DtcSection(codes: List<String>) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "Stored / scanned codes",
            style = MaterialTheme.typography.labelLarge.copy(
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            codes.forEach { code ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        code,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveDataTile(
    row: PidRow,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                row.label,
                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            )
            Text(
                row.value,
                style = MaterialTheme.typography.titleMedium
                    .merge(FtdNumericStyle)
                    .copy(fontWeight = FontWeight.Bold),
            )
            row.unit?.let { u ->
                Text(
                    u,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
