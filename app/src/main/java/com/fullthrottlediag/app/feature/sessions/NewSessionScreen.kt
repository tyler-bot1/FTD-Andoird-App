package com.fullthrottlediag.app.feature.sessions

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoCamera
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.model.CreateSessionRequest
import com.fullthrottlediag.app.feature.vinscan.VinScanScreen
import com.fullthrottlediag.app.ui.components.ObdConnectionBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewSessionScreen(
    onSessionCreated: (Int) -> Unit,
    onBack: () -> Unit,
    onOpenLiveData: () -> Unit,
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    TrackScreen("new_session")
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var vehicleMake by remember { mutableStateOf("") }
    var vehicleModel by remember { mutableStateOf("") }
    var vehicleYear by remember { mutableStateOf("") }
    var vehicleVin by remember { mutableStateOf("") }
    var concern by remember { mutableStateOf("") }
    var selectedSymptoms by remember { mutableStateOf(setOf<String>()) }
    var showVinScan by remember { mutableStateOf(false) }

    val uiState by viewModel.uiState.collectAsState()
    val isLoading = uiState is SessionsUiState.Loading
    val obdState by viewModel.obdBluetoothState.collectAsState()
    val obdErr by viewModel.obdConnectError.collectAsState()
    val obdVinState by viewModel.obdVinState.collectAsState()
    val isObdVinScanning = obdVinState is ObdVinState.Scanning

    // Auto-fill fields when OBD VIN decode succeeds
    LaunchedEffect(obdVinState) {
        val s = obdVinState
        if (s is ObdVinState.Decoded) {
            vehicleVin = s.result.vin
            s.result.make?.let { vehicleMake = it }
            s.result.model?.let { vehicleModel = it }
            s.result.modelYear?.let { y ->
                if (y.length == 4 && y.all { it.isDigit() }) vehicleYear = y
            }
            viewModel.clearError()
        }
    }

    var obdPermissionHint by remember { mutableStateOf<String?>(null) }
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
            obdPermissionHint = null
            viewModel.connectObd("")
        } else {
            obdPermissionHint =
                "Allow Bluetooth connect and scan (Nearby devices), then tap Connect again."
        }
    }
    fun tryConnectObd() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (allApi31BtGranted()) {
                obdPermissionHint = null
                viewModel.connectObd("")
            } else {
                btConnectLauncher.launch(api31BtPermissions)
            }
        } else {
            obdPermissionHint = null
            viewModel.connectObd("")
        }
    }

    val yearInt = vehicleYear.toIntOrNull()
    val yearInRange = yearInt != null && yearInt in 1900..2030
    val derivedTitle = remember(vehicleYear, vehicleMake, vehicleModel) {
        val y = vehicleYear.trim()
        val mk = vehicleMake.trim()
        val mo = vehicleModel.trim()
        if (y.length == 4 && mk.isNotBlank() && mo.isNotBlank()) "$y $mk $mo" else ""
    }
    val effectiveTitle = title.trim().ifBlank { derivedTitle }
    val canSubmit = vehicleMake.isNotBlank() &&
        vehicleModel.isNotBlank() &&
        vehicleYear.length == 4 &&
        yearInRange &&
        effectiveTitle.isNotBlank()

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New Session") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            Text(
                "Vehicle",
                style = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.primary),
            )
            OutlinedTextField(
                value = vehicleMake,
                onValueChange = {
                    vehicleMake = it
                    viewModel.clearError()
                },
                label = { Text("Make *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            OutlinedTextField(
                value = vehicleModel,
                onValueChange = {
                    vehicleModel = it
                    viewModel.clearError()
                },
                label = { Text("Model *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            OutlinedTextField(
                value = vehicleYear,
                onValueChange = {
                    if (it.length <= 4) vehicleYear = it
                    viewModel.clearError()
                },
                label = { Text("Year *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                isError = vehicleYear.length == 4 && !yearInRange,
                supportingText = {
                    if (vehicleYear.length == 4 && !yearInRange) {
                        Text("Enter a year between 1900 and 2030", color = MaterialTheme.colorScheme.error)
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(
                value = vehicleVin,
                onValueChange = {
                    vehicleVin = it.uppercase()
                    viewModel.clearError()
                    viewModel.clearObdVinState()
                },
                label = { Text("VIN (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // OBD Auto Scan button
                        IconButton(
                            onClick = { viewModel.readVinFromObd() },
                            enabled = !isObdVinScanning,
                        ) {
                            if (isObdVinScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    Icons.Filled.Memory,
                                    contentDescription = "Read VIN from OBD adapter",
                                    tint = if (obdState == ObdBluetoothService.BtState.Connected)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        // Camera scan button
                        IconButton(onClick = { showVinScan = true }) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = "Scan VIN with camera")
                        }
                    }
                },
                supportingText = {
                    when (val s = obdVinState) {
                        is ObdVinState.NotConnected -> Text(
                            "Connect OBD adapter first, then tap the chip icon.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        is ObdVinState.Error -> Text(
                            s.message,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.error,
                            ),
                        )
                        is ObdVinState.Decoded -> Text(
                            "VIN read from OBD \u2713",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        is ObdVinState.Scanning -> Text(
                            "Reading VIN from ECU…",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        else -> null
                    }
                },
            )

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    viewModel.clearError()
                },
                label = { Text("Session title (optional)") },
                supportingText = {
                    if (derivedTitle.isNotBlank()) {
                        Text(
                            "Defaults to: $derivedTitle",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            Text(
                "Symptom (optional)",
                style = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.primary),
            )
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val symptoms = listOf(
                    "No start", "Rough idle", "Misfire", "Stalling",
                    "Poor fuel economy", "Overheating", "Reduced power",
                    "Check engine light", "Electrical issue", "Noise/vibration",
                    "Transmission slip", "A/C not working", "Battery/charging",
                )
                symptoms.forEach { symptom ->
                    val selected = symptom in selectedSymptoms
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedSymptoms = if (selected) selectedSymptoms - symptom
                                else selectedSymptoms + symptom
                        },
                        label = { Text(symptom, style = MaterialTheme.typography.bodySmall) },
                    )
                }
            }

            OutlinedTextField(
                value = concern,
                onValueChange = {
                    concern = it
                    viewModel.clearError()
                },
                label = { Text("Customer concern (optional)") },
                modifier = Modifier.fillMaxWidth().height(120.dp),
                maxLines = 4,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "OBD adapter (optional)",
                        style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.primary),
                    )
                    Spacer(Modifier.height(8.dp))
                    obdPermissionHint?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (obdState == ObdBluetoothService.BtState.Error) {
                        val errMsg = obdErr
                        if (!errMsg.isNullOrBlank()) {
                            Text(
                                errMsg,
                                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    ObdConnectionBar(
                        state = obdState,
                        onConnect = { tryConnectObd() },
                        onDisconnect = { viewModel.disconnectObd() },
                    )
                    TextButton(onClick = onOpenLiveData) {
                        Text("Full-screen Live Data & pairing")
                    }
                }
            }

            if (uiState is SessionsUiState.Error) {
                Text(
                    (uiState as SessionsUiState.Error).message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Button(
                onClick = {
                    viewModel.createSession(
                        CreateSessionRequest(
                            title = effectiveTitle,
                            vehicleMake = vehicleMake.trim(),
                            vehicleModel = vehicleModel.trim(),
                            vehicleYear = yearInt ?: 0,
                            vehicleVin = vehicleVin.takeIf { it.isNotBlank() },
                            customerConcern = buildString {
                                if (selectedSymptoms.isNotEmpty()) {
                                    append("Symptoms: ${selectedSymptoms.joinToString(", ")}")
                                }
                                if (concern.isNotBlank()) {
                                    if (isNotEmpty()) append(". ")
                                    append(concern.trim())
                                }
                            }.takeIf { it.isNotBlank() },
                        ),
                        onCreated = onSessionCreated,
                    )
                },
                enabled = canSubmit && !isLoading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text("Create Session")
            }

            Spacer(Modifier.height(16.dp))
        }
    }

        if (showVinScan) {
            Box(Modifier.fillMaxSize()) {
                VinScanScreen(
                    onDismiss = { showVinScan = false },
                    onApplyVin = { decoded ->
                        vehicleVin = decoded.vin
                        decoded.make?.let { vehicleMake = it }
                        decoded.model?.let { vehicleModel = it }
                        decoded.modelYear?.let { y ->
                            if (y.length == 4 && y.all { it.isDigit() }) vehicleYear = y
                        }
                        viewModel.clearError()
                        showVinScan = false
                    },
                )
            }
        }
    }
}
