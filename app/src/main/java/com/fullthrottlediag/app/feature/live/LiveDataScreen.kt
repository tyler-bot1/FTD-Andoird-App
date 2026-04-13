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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.MockObdConfig
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.diagnostics.AlertSeverity
import com.fullthrottlediag.app.core.diagnostics.DiagnosticAlert
import com.fullthrottlediag.app.ui.components.ChartSeries
import com.fullthrottlediag.app.ui.components.FtdLineChart
import com.fullthrottlediag.app.ui.components.MockDataBanner
import com.fullthrottlediag.app.ui.theme.FtdNumericStyle
import timber.log.Timber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveDataScreen(
    viewModel: LiveDataViewModel = hiltViewModel(),
) {
    TrackScreen("live_data")
    val context = LocalContext.current
    val btState      by viewModel.bluetoothState.collectAsState()
    val frame        by viewModel.liveFrame.collectAsState()
    val history      by viewModel.frameHistory.collectAsState()
    val alerts       by viewModel.activeAlerts.collectAsState()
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
        // In mock mode skip all BT permission checks — emulator has no BT hardware
        if (MockObdConfig.enabled) {
            permissionHint = null
            viewModel.connect("")
            return
        }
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
            MockDataBanner()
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
                            LiveDataFullContent(
                                frame = frame!!,
                                history = history,
                                alerts = alerts,
                                onDismissAlert = { viewModel.dismissAlert(it) },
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
private fun LiveDataFullContent(
    frame: ObdFrame,
    history: List<ObdFrame>,
    alerts: List<DiagnosticAlert>,
    onDismissAlert: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pids = pidRows(frame)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // Alert banners
        if (alerts.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier.padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    alerts.forEach { alert ->
                        AlertBanner(
                            alert = alert,
                            onDismiss = { onDismissAlert(alert.id) },
                        )
                    }
                }
            }
        }

        // DTC codes (if any)
        if (frame.dtcCodes.isNotEmpty()) {
            item {
                DtcSection(codes = frame.dtcCodes)
                Spacer(Modifier.height(16.dp))
            }
        }

        // ── LIVE CHARTS ──────────────────────────────────────────────────────
        item {
            SectionHeader("Live Charts")
        }

        if (history.size < 2) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        "Collecting data… charts appear after a few frames.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            item {
                ChartCard(title = "RPM") {
                    FtdLineChart(
                        series = listOf(
                            ChartSeries("RPM", "", chartColors[2], history.map { it.rpm }),
                        ),
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                ChartCard(title = "Speed") {
                    FtdLineChart(
                        series = listOf(
                            ChartSeries("Speed", "mph", chartColors[0], history.map { it.speed }),
                        ),
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                ChartCard(title = "Throttle & Engine Load") {
                    FtdLineChart(
                        series = listOf(
                            ChartSeries("Throttle", "%", chartColors[0], history.map { it.throttlePos }),
                            ChartSeries("Load", "%", chartColors[3], history.map { it.engineLoad }),
                        ),
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                ChartCard(title = "Fuel Trim (STFT)") {
                    FtdLineChart(
                        series = listOf(
                            ChartSeries("STFT", "%", chartColors[0], history.map { it.fuelTrim }),
                        ),
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                ChartCard(title = "O2 Sensor Voltage") {
                    FtdLineChart(
                        series = listOf(
                            ChartSeries("O2", "V", chartColors[3], history.map { it.o2Voltage }),
                        ),
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                ChartCard(title = "Temperatures") {
                    FtdLineChart(
                        series = listOf(
                            ChartSeries("Coolant", "°C", chartColors[1], history.map { it.coolantTemp }),
                            ChartSeries("Intake", "°C", chartColors[2], history.map { it.intakeTemp }),
                        ),
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                ChartCard(title = "MAF Rate") {
                    FtdLineChart(
                        series = listOf(
                            ChartSeries("MAF", "g/s", chartColors[2], history.map { it.mafRate }),
                        ),
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                ChartCard(title = "Fuel Pressure / MAP") {
                    FtdLineChart(
                        series = listOf(
                            ChartSeries("Pressure", "kPa", chartColors[1], history.map { it.fuelPressure }),
                        ),
                    )
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                ChartCard(title = "Module Voltage") {
                    FtdLineChart(
                        series = listOf(
                            ChartSeries("Voltage", "V", chartColors[3], history.map { it.voltage }),
                        ),
                    )
                }
            }
        }

        // ── LIVE GAUGES ───────────────────────────────────────────────────────
        item {
            Spacer(Modifier.height(20.dp))
            SectionHeader("Live Gauges")
            Spacer(Modifier.height(8.dp))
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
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
private fun SectionHeader(title: String) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(10.dp))
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = androidx.compose.ui.unit.TextUnit(1.5f, androidx.compose.ui.unit.TextUnitType.Sp),
            ),
        )
        Spacer(Modifier.height(8.dp))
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
    frame.coolantTemp?.let { add(PidRow("Coolant Temp", "$it", "°C")) }
    frame.intakeTemp?.let { add(PidRow("Intake Temp", "$it", "°C")) }
    frame.throttlePos?.let { add(PidRow("Throttle", "$it", "%")) }
    frame.mafRate?.let { add(PidRow("MAF Rate", "$it", "g/s")) }
    frame.o2Voltage?.let { add(PidRow("O2 Sensor", "$it", "V")) }
    frame.fuelTrim?.let { add(PidRow("Fuel Trim", "$it", "%")) }
    frame.engineLoad?.let { add(PidRow("Engine Load", "$it", "%")) }
    frame.fuelPressure?.let { add(PidRow("MAP / Pressure", "$it", "kPa")) }
    frame.voltage?.let { add(PidRow("Module Voltage", "$it", "V")) }
}

@Composable
private fun DtcSection(codes: List<String>) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "Stored / Scanned Codes",
            style = MaterialTheme.typography.labelLarge.copy(
                color = MaterialTheme.colorScheme.error,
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

@Composable
private fun AlertBanner(
    alert: DiagnosticAlert,
    onDismiss: () -> Unit,
) {
    val (containerColor, contentColor) = when (alert.severity) {
        AlertSeverity.CRITICAL -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        AlertSeverity.WARNING -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        AlertSeverity.INFO -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    alert.title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = contentColor,
                    ),
                )
                Text(
                    alert.message,
                    style = MaterialTheme.typography.bodySmall.copy(color = contentColor),
                )
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.padding(start = 8.dp),
            ) {
                Text("OK", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private val chartColors = listOf(
    Color(0xFF4CAF50),
    Color(0xFFF44336),
    Color(0xFF2196F3),
    Color(0xFFFF9800),
)

@Composable
private fun ChartCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
