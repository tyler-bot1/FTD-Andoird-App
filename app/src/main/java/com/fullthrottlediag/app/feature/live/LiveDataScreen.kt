package com.fullthrottlediag.app.feature.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.bt.discovery.DiscoveredObdDevice
import com.fullthrottlediag.app.core.bt.discovery.TransportKind
import com.fullthrottlediag.app.ui.local.LocalBluetoothPermissionActions
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdChartGreen
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdNavyElevated
import com.fullthrottlediag.app.ui.theme.FtdWarning
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveDataScreen(
    onOpenVehicleWorkshop: () -> Unit = {},
    viewModel: LiveDataViewModel = hiltViewModel(),
) {
    val btActions = LocalBluetoothPermissionActions.current
    val btState by viewModel.bluetoothState.collectAsState()
    val lastErr by viewModel.lastError.collectAsState()
    val devices by viewModel.discoveredDevices.collectAsState()
    val frame by viewModel.liveFrame.collectAsState()
    val collabUi by viewModel.collabUi.collectAsState()
    val broadcastSid by viewModel.collabBroadcastSessionId.collectAsState()

    var sessionIdInput by remember { mutableStateOf(broadcastSid?.toString() ?: "") }
    var showDeviceList by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!btActions.bluetoothReady) btActions.requestPermissions()
    }
    LaunchedEffect(btActions.bluetoothReady) {
        if (btActions.bluetoothReady) viewModel.onLiveScreenEntered(true)
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.onLiveScreenDisposed() }
    }

    val isConnected = btState == ObdBluetoothService.BtState.Connected
    val isConnecting = btState == ObdBluetoothService.BtState.Connecting ||
        btState == ObdBluetoothService.BtState.Reconnecting
    val isDisconnected = btState == ObdBluetoothService.BtState.Disconnected ||
        btState == ObdBluetoothService.BtState.Error

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    "Live Data Monitor",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    "OBD-II live stream — Android Bluetooth",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
            if (isConnected) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(FtdChartGreen.copy(alpha = 0.12f))
                        .border(1.dp, FtdChartGreen.copy(alpha = 0.4f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(FtdChartGreen))
                        Text(
                            "LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = FtdChartGreen,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            ),
                        )
                    }
                }
            }
        }
        LazyColumn(
            modifier       = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── Remote collaboration (OBD → WebSocket `reading`) ──────────────
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                    shape    = RoundedCornerShape(12.dp),
                    border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Broadcast to diagnostic session",
                            style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            "Enter the same session ID as an active Live Session / session detail so other techs see live OBD over the collaboration channel.",
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value         = sessionIdInput,
                                onValueChange = { sessionIdInput = it.filter { ch -> ch.isDigit() } },
                                label         = { Text("Session ID") },
                                modifier      = Modifier.weight(1f),
                                singleLine    = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            Button(
                                onClick = {
                                    val id = sessionIdInput.toIntOrNull()
                                    viewModel.setCollabBroadcastSession(id)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FtdAmber),
                            ) { Text("Apply") }
                            OutlinedButton(
                                onClick = {
                                    sessionIdInput = ""
                                    viewModel.setCollabBroadcastSession(null)
                                },
                            ) { Text("Clear") }
                        }
                        collabUi.lastRemoteReading?.let { jr ->
                            fun v(k: String) = jr[k]?.jsonPrimitive?.contentOrNull ?: "—"
                            Text(
                                "Remote peer snapshot: RPM=${v("rpm")}  Load=${v("engineLoad")}  Coolant=${v("coolantTemp")}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                    }
                }
            }

            item {
                TextButton(onClick = onOpenVehicleWorkshop) {
                    Text(
                        "Workshop: raw ELM / command queue (beta)",
                        style = MaterialTheme.typography.labelMedium.copy(color = FtdInfo),
                    )
                }
            }

            // ── Connection card ───────────────────────────────────────────────
            item {
                ConnectionCard(
                    state = btState,
                    lastError = lastErr,
                    bluetoothReady = btActions.bluetoothReady,
                    subtitle = when {
                        devices.isEmpty() -> "Scanning for OBD adapters…"
                        else -> "${devices.size} adapter(s) found — tap one to connect"
                    },
                    onRequestPermission = btActions.requestPermissions,
                    onConnectAuto = { viewModel.connectAutoOrLast() },
                    onDisconnect = { viewModel.disconnect() },
                    onToggleDeviceList = { showDeviceList = !showDeviceList },
                    showDeviceList = showDeviceList,
                )
            }

            if (!btActions.bluetoothReady) {
                item {
                    Text(
                        "Bluetooth permission is required to scan and connect to OBD adapters.",
                        style = MaterialTheme.typography.bodySmall.copy(color = FtdWarning),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            if (showDeviceList && isDisconnected) {
                item {
                    DevicePickerSection(
                        devices = devices,
                        onSelect = { d ->
                            showDeviceList = false
                            viewModel.connect(d)
                        },
                    )
                }
            }

            // ── Live sensor gauges ────────────────────────────────────────────
            if (frame != null) {
                item { SensorGrid(frame = frame!!) }
                val dtcs = frame!!.dtcCodes
                if (dtcs.isNotEmpty()) {
                    item { DtcAlert(dtcs) }
                }
            } else {
                item {
                    EmptyLiveState(state = btState)
                }
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun ConnectionCard(
    state: ObdBluetoothService.BtState,
    lastError: String?,
    bluetoothReady: Boolean,
    subtitle: String,
    onRequestPermission: () -> Unit,
    onConnectAuto: () -> Unit,
    onDisconnect: () -> Unit,
    onToggleDeviceList: () -> Unit,
    showDeviceList: Boolean,
) {
    val (statusColor, statusText, statusIcon) = when (state) {
        ObdBluetoothService.BtState.Connected -> Triple(FtdChartGreen, "Connected", Icons.Filled.BluetoothConnected)
        ObdBluetoothService.BtState.Connecting -> Triple(FtdAmber, "Connecting…", Icons.Filled.BluetoothSearching)
        ObdBluetoothService.BtState.Reconnecting -> Triple(FtdAmber, "Reconnecting…", Icons.Filled.BluetoothSearching)
        ObdBluetoothService.BtState.Error -> Triple(FtdError, "Error", Icons.Filled.BluetoothDisabled)
        ObdBluetoothService.BtState.Disconnected -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Disconnected",
            Icons.Filled.Bluetooth,
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(statusIcon, null, tint = statusColor, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        statusText,
                        style = MaterialTheme.typography.titleSmall.copy(color = statusColor, fontWeight = FontWeight.SemiBold),
                    )
                    Text(subtitle, style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    lastError?.takeIf { state == ObdBluetoothService.BtState.Error }?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall.copy(color = FtdError))
                    }
                }
                if (state == ObdBluetoothService.BtState.Connected) {
                    OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
                } else {
                    Button(
                        onClick = {
                            if (!bluetoothReady) onRequestPermission()
                            else onConnectAuto()
                        },
                        enabled = state != ObdBluetoothService.BtState.Connecting &&
                            state != ObdBluetoothService.BtState.Reconnecting,
                        colors = ButtonDefaults.buttonColors(containerColor = FtdAmber),
                    ) {
                        Text(if (!bluetoothReady) "Grant Bluetooth" else "Connect (saved)")
                    }
                }
            }

            if (state == ObdBluetoothService.BtState.Disconnected || state == ObdBluetoothService.BtState.Error) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(FtdNavyElevated)
                        .border(1.dp, FtdNavyBorder, RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleDeviceList)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Pick adapter from scan", style = MaterialTheme.typography.bodySmall)
                    Icon(
                        if (showDeviceList) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DevicePickerSection(
    devices: List<DiscoveredObdDevice>,
    onSelect: (DiscoveredObdDevice) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Nearby / paired OBD adapters",
                style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold),
            )
            if (devices.isEmpty()) {
                Text(
                    "No adapters yet — ensure the dongle is on and paired in Android Bluetooth settings.",
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
            } else {
                devices.forEach { d ->
                    val transportLabel = when (d.transportKind) {
                        TransportKind.CLASSIC -> "Classic"
                        TransportKind.BLE -> "BLE"
                        TransportKind.AUTO -> "Auto"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(FtdNavyElevated)
                            .border(1.dp, FtdNavyBorder, RoundedCornerShape(8.dp))
                            .clickable { onSelect(d) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Filled.Bluetooth,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                d.name ?: "Unknown",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            )
                            Text(
                                buildString {
                                    append(d.address)
                                    append(" · ")
                                    append(transportLabel)
                                    if (d.bonded) append(" · paired")
                                    d.rssi?.let { append(" · ${it} dBm") }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SensorGrid(frame: ObdFrame) {
    data class SensorDef(
        val label: String,
        val value: String,
        val unit: String,
        val warnLow: Double?,
        val warnHigh: Double?,
        val critHigh: Double?,
        val raw: Double?,
    )

    val sensors = buildList {
        frame.rpm?.let { add(SensorDef("RPM", "${it.toInt()}", "rpm", null, 6000.0, 7000.0, it)) }
        frame.speed?.let { add(SensorDef("Speed", "${it.toInt()}", "mph", null, null, null, it)) }
        frame.coolantTemp?.let { add(SensorDef("Coolant", "${it.toInt()}", "°C", null, 100.0, 115.0, it)) }
        frame.intakeTemp?.let { add(SensorDef("Intake Air", "${it.toInt()}", "°C", null, 50.0, 70.0, it)) }
        frame.throttlePos?.let { add(SensorDef("Throttle", "${it.toInt()}", "%", null, null, null, it)) }
        frame.engineLoad?.let { add(SensorDef("Eng. Load", "${it.toInt()}", "%", null, null, null, it)) }
        frame.mafRate?.let { add(SensorDef("MAF", String.format("%.1f", it), "g/s", null, null, null, it)) }
        frame.o2Voltage?.let { add(SensorDef("O2 Sensor", String.format("%.2f", it), "V", null, null, null, it)) }
        frame.fuelTrim?.let { add(SensorDef("Fuel Trim", "${it.toInt()}", "%", -10.0, 10.0, 25.0, it)) }
        frame.fuelPressure?.let { add(SensorDef("Fuel Press.", "${it.toInt()}", "kPa", null, null, null, it)) }
        frame.voltage?.let { add(SensorDef("Battery", String.format("%.1f", it), "V", 11.5, null, null, it)) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Live Sensor Data",
            style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
        )
        LazyVerticalGrid(
            columns                = GridCells.Fixed(2),
            verticalArrangement   = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier              = Modifier.height(((sensors.size + 1) / 2 * 88).dp),
            userScrollEnabled     = false,
        ) {
            items(sensors.size) { i ->
                val s = sensors[i]
                val statusColor = when {
                    s.raw != null && s.critHigh != null && s.raw >= s.critHigh -> FtdError
                    s.raw != null && s.warnHigh != null && s.raw >= s.warnHigh -> FtdWarning
                    s.raw != null && s.warnLow  != null && s.raw <= s.warnLow  -> FtdWarning
                    else -> FtdChartGreen
                }
                SensorTile(label = s.label, value = s.value, unit = s.unit, statusColor = statusColor)
            }
        }
    }
}

@Composable
private fun SensorTile(label: String, value: String, unit: String, statusColor: Color) {
    Card(
        modifier = Modifier.fillMaxWidth().height(80.dp),
        colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape    = RoundedCornerShape(10.dp),
        border   = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.3f)),
    ) {
        Column(
            modifier = Modifier.padding(10.dp).fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                Text(label, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    value,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = statusColor),
                )
                Text(unit, style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
        }
    }
}

@Composable
private fun DtcAlert(dtcs: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(containerColor = FtdError.copy(alpha = 0.1f)),
        shape    = RoundedCornerShape(10.dp),
        border   = androidx.compose.foundation.BorderStroke(1.dp, FtdError.copy(alpha = 0.4f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, null, tint = FtdError, modifier = Modifier.size(18.dp))
                Text("${dtcs.size} Active DTC${if (dtcs.size > 1) "s" else ""}", style = MaterialTheme.typography.labelMedium.copy(color = FtdError, fontWeight = FontWeight.SemiBold))
            }
            dtcs.forEach { code ->
                Text(code, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = FtdError, fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun EmptyLiveState(state: ObdBluetoothService.BtState) {
    Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                when (state) {
                    ObdBluetoothService.BtState.Connecting,
                    ObdBluetoothService.BtState.Reconnecting,
                    -> Icons.Filled.BluetoothSearching
                    ObdBluetoothService.BtState.Error -> Icons.Filled.BluetoothDisabled
                    else -> Icons.Filled.Bluetooth
                },
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
            )
            Text(
                when (state) {
                    ObdBluetoothService.BtState.Connecting -> "Connecting to OBD adapter…"
                    ObdBluetoothService.BtState.Reconnecting -> "Reconnecting to OBD adapter…"
                    ObdBluetoothService.BtState.Connected -> "Waiting for data…"
                    ObdBluetoothService.BtState.Error -> "Connection failed — tap Connect to retry"
                    ObdBluetoothService.BtState.Disconnected -> "Grant Bluetooth access or pick an adapter"
                },
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
    }
}
