package com.fullthrottlediag.app.feature.network

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.EcuModule
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

// ─── ViewModel ───────────────────────────────────────────────────────────────

sealed class NetworkUiState {
    data object Idle : NetworkUiState()
    data object Scanning : NetworkUiState()
    data class Loaded(
        val modules: List<EcuModule>,
        val totalDtcCount: Int,
    ) : NetworkUiState()
    data class Error(val message: String) : NetworkUiState()
    data object NotConnected : NetworkUiState()
}

@HiltViewModel
class VehicleNetworkViewModel @Inject constructor(
    private val obdService: ObdBluetoothService,
) : ViewModel() {
    private val _state = MutableStateFlow<NetworkUiState>(NetworkUiState.Idle)
    val state: StateFlow<NetworkUiState> = _state.asStateFlow()

    fun scan() {
        if (obdService.state.value != ObdBluetoothService.BtState.Connected) {
            _state.value = NetworkUiState.NotConnected
            return
        }
        _state.value = NetworkUiState.Scanning
        viewModelScope.launch {
            val result = runCatching { obdService.scanNetworkModules() }
            result.fold(
                onSuccess = { modules ->
                    _state.value = NetworkUiState.Loaded(
                        modules = modules,
                        totalDtcCount = modules.sumOf { it.dtcCodes.size },
                    )
                },
                onFailure = { e ->
                    _state.value = NetworkUiState.Error(
                        e.message ?: "Network scan failed (no response from vehicle bus)."
                    )
                },
            )
        }
    }

    fun loadCached() {
        val cached = obdService.vehicleInfo.value.discoveredModules
        if (cached.isNotEmpty()) {
            _state.value = NetworkUiState.Loaded(
                modules = cached,
                totalDtcCount = cached.sumOf { it.dtcCodes.size },
            )
        }
    }
}

// ─── Screen ──────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleNetworkScreen(
    onBack: () -> Unit,
    viewModel: VehicleNetworkViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadCached()
    }

    Scaffold(
        containerColor = FtdGray950,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "VEHICLE NETWORK",
                            style = FtdHudTileLabel.copy(
                                color = FtdGray100,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp,
                                fontSize = 14.sp,
                            ),
                        )
                        Text(
                            "Multi-ECU module scan",
                            style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = FtdGray100,
                        )
                    }
                },
                actions = {
                    val isScanning = state is NetworkUiState.Scanning
                    IconButton(onClick = { if (!isScanning) viewModel.scan() }) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = FtdInfo,
                            )
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = "Rescan", tint = FtdInfo)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FtdGray950),
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(FtdGray950),
        ) {
            when (val s = state) {
                is NetworkUiState.Idle -> NetworkIdleContent(onScan = { viewModel.scan() })
                is NetworkUiState.Scanning -> NetworkScanningContent()
                is NetworkUiState.NotConnected -> NetworkEmptyContent(
                    title = "Not connected",
                    message = "Connect to the OBD-II adapter on the Diagnostic Hub, then return here to scan the vehicle network.",
                )
                is NetworkUiState.Error -> NetworkEmptyContent(
                    title = "Scan failed",
                    message = s.message,
                    onRetry = { viewModel.scan() },
                )
                is NetworkUiState.Loaded -> NetworkLoadedContent(
                    modules = s.modules,
                    totalDtcCount = s.totalDtcCount,
                    onRescan = { viewModel.scan() },
                )
            }
        }
    }
}

// ─── Content composables ─────────────────────────────────────────────────────

@Composable
private fun NetworkIdleContent(onScan: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.Memory,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = FtdOrange,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Scan Vehicle Network",
            style = MaterialTheme.typography.headlineSmall.copy(color = FtdGray100),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Walk 0x700–0x7FF to find all live ECUs and pull their DTCs.",
            style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
            modifier = Modifier.padding(horizontal = 32.dp),
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onScan,
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
        ) {
            Icon(Icons.Filled.Memory, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Start Network Scan")
        }
    }
}

@Composable
private fun NetworkScanningContent() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = FtdOrange)
        Spacer(Modifier.height(12.dp))
        Text(
            "Scanning CAN bus…",
            style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Probing 0x700–0x7FF (step 8). This takes 5–10 seconds.",
            style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
        )
    }
}

@Composable
private fun NetworkEmptyContent(
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge.copy(color = FtdGray100))
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray400),
        )
        if (onRetry != null) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
            ) { Text("Retry") }
        }
    }
}

@Composable
private fun NetworkLoadedContent(
    modules: List<EcuModule>,
    totalDtcCount: Int,
    onRescan: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            NetworkSummaryCard(
                moduleCount = modules.size,
                totalDtcCount = totalDtcCount,
            )
            Spacer(Modifier.height(8.dp))
        }

        val modulesWithDtcs = modules.filter { it.dtcCodes.isNotEmpty() }
        val modulesClean = modules.filter { it.dtcCodes.isEmpty() }

        if (modulesWithDtcs.isNotEmpty()) {
            item {
                Text(
                    "MODULES WITH FAULTS",
                    style = FtdHudTileLabel.copy(
                        color = FtdError,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    ),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            items(modulesWithDtcs, key = { it.address }) { module ->
                EcuModuleCard(module)
            }
        }

        if (modulesClean.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    "HEALTHY MODULES",
                    style = FtdHudTileLabel.copy(
                        color = FtdSuccess,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    ),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            items(modulesClean, key = { it.address }) { module ->
                EcuModuleCard(module)
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onRescan,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = FtdOrange.copy(alpha = 0.15f)),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = FtdOrange)
                Spacer(Modifier.width(8.dp))
                Text("Rescan Network", color = FtdOrange)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun NetworkSummaryCard(moduleCount: Int, totalDtcCount: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$moduleCount",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = FtdOrange,
                        fontFamily = FontFamily.Monospace,
                    ),
                )
                Text("Modules Found", style = FtdHudTileLabel.copy(color = FtdGray400))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$totalDtcCount",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (totalDtcCount > 0) FtdError else FtdSuccess,
                        fontFamily = FontFamily.Monospace,
                    ),
                )
                Text(
                    if (totalDtcCount == 0) "No faults" else "Total DTCs",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
            }
        }
    }
}

@Composable
private fun EcuModuleCard(module: EcuModule) {
    var expanded by remember { mutableStateOf(module.dtcCodes.isNotEmpty()) }
    val hasDtcs = module.dtcCodes.isNotEmpty()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(
            1.dp,
            if (hasDtcs) FtdError.copy(alpha = 0.4f) else FtdBorder,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (hasDtcs) Icons.Filled.Error else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = if (hasDtcs) FtdError else FtdSuccess,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            module.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = FtdGray100,
                            ),
                        )
                        Text(
                            module.addressHex,
                            style = FtdHudTileLabel.copy(
                                color = FtdGray400,
                                fontFamily = FontFamily.Monospace,
                            ),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasDtcs) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = FtdError.copy(alpha = 0.15f),
                        ) {
                            Text(
                                "${module.dtcCodes.size} DTC${if (module.dtcCodes.size != 1) "s" else ""}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = FtdError,
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = FtdGray400,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    // Module detail rows — always visible when expanded
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.width(30.dp))
                        Text(
                            "Address: ${module.addressHex}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = FtdGray400,
                                fontFamily = FontFamily.Monospace,
                            ),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.width(30.dp))
                        val statusColor = if (module.responded) FtdSuccess else FtdGray400
                        val statusText = if (module.responded) "Responding" else "No response"
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = statusColor.copy(alpha = 0.12f),
                        ) {
                            Text(
                                statusText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (hasDtcs) {
                        Spacer(Modifier.height(4.dp))
                        module.dtcCodes.forEach { code ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Spacer(Modifier.width(30.dp))
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = FtdWarning.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, FtdWarning.copy(alpha = 0.3f)),
                                ) {
                                    Text(
                                        code,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = FtdAmber,
                                            fontFamily = FontFamily.Monospace,
                                        ),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(Modifier.width(30.dp))
                            Text(
                                "No faults detected",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = FtdSuccess,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
