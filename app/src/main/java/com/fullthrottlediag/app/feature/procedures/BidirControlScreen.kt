package com.fullthrottlediag.app.feature.procedures

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.BuildConfig
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdProtocol
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

// ─── ViewModel ───────────────────────────────────────────────────────────────

data class BidirTidState(
    val tid: ObdProtocol.Mode08Tid,
    val supported: Boolean,
    val lastResult: ObdProtocol.Mode08Result? = null,
    val running: Boolean = false,
)

sealed class BidirUiState {
    data object Loading : BidirUiState()
    data object NotConnected : BidirUiState()
    data object Disabled : BidirUiState()
    data class Loaded(val tids: List<BidirTidState>) : BidirUiState()
    data class Error(val message: String) : BidirUiState()
}

@HiltViewModel
class BidirControlViewModel @Inject constructor(
    private val obdService: ObdBluetoothService,
) : ViewModel() {
    private val _state = MutableStateFlow<BidirUiState>(BidirUiState.Loading)
    val state: StateFlow<BidirUiState> = _state.asStateFlow()

    fun load() {
        if (!BuildConfig.BIDIR_CONTROLS_ENABLED) {
            _state.value = BidirUiState.Disabled
            return
        }
        if (obdService.state.value != ObdBluetoothService.BtState.Connected) {
            _state.value = BidirUiState.NotConnected
            return
        }
        _state.value = BidirUiState.Loading
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { obdService.getSupportedMode08Tids() }
            }
            result.fold(
                onSuccess = { supportedTids ->
                    val tids = ObdProtocol.KNOWN_MODE08_TIDS.map { tid ->
                        BidirTidState(tid = tid, supported = tid.tid in supportedTids)
                    }
                    _state.value = BidirUiState.Loaded(tids)
                },
                onFailure = { e ->
                    _state.value = BidirUiState.Error(
                        e.message ?: "Failed to probe Mode 08 support."
                    )
                },
            )
        }
    }

    fun actuate(tid: Int) {
        val current = _state.value as? BidirUiState.Loaded ?: return
        _state.value = BidirUiState.Loaded(
            current.tids.map { if (it.tid.tid == tid) it.copy(running = true) else it }
        )
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                obdService.sendMode08Command(tid)
            }
            val updated = (_state.value as? BidirUiState.Loaded)?.tids?.map {
                if (it.tid.tid == tid) it.copy(running = false, lastResult = result) else it
            } ?: return@launch
            _state.value = BidirUiState.Loaded(updated)
        }
    }
}

// ─── Screen ──────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BidirControlScreen(
    onBack: () -> Unit,
    viewModel: BidirControlViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) { viewModel.load() }

    Scaffold(
        containerColor = FtdGray950,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "BI-DIRECTIONAL CONTROLS",
                            style = FtdHudTileLabel.copy(
                                color = FtdGray100,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp,
                                fontSize = 14.sp,
                            ),
                        )
                        Text(
                            "Mode 08 actuator commands",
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
                    val isLoading = state is BidirUiState.Loading
                    IconButton(onClick = { if (!isLoading) viewModel.load() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reload", tint = FtdGray400)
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
                is BidirUiState.Loading -> BidirLoading()
                is BidirUiState.NotConnected -> BidirCentered(
                    icon = Icons.Filled.Warning,
                    iconTint = FtdWarning,
                    title = "Not connected",
                    message = "Connect to the OBD-II adapter first.",
                )
                is BidirUiState.Disabled -> BidirCentered(
                    icon = Icons.Filled.Lock,
                    iconTint = FtdGray400,
                    title = "Bi-directional controls disabled",
                    message = "This build does not have BIDIR_CONTROLS_ENABLED set to true. " +
                        "Enable it in debug builds or after per-vehicle safety validation.",
                )
                is BidirUiState.Error -> BidirCentered(
                    icon = Icons.Filled.Error,
                    iconTint = FtdError,
                    title = "Probe failed",
                    message = s.message,
                    onRetry = { viewModel.load() },
                )
                is BidirUiState.Loaded -> BidirLoadedContent(
                    tids = s.tids,
                    onActuate = { viewModel.actuate(it) },
                )
            }
        }
    }
}

// ─── Composables ─────────────────────────────────────────────────────────────

@Composable
private fun BidirLoading() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = FtdOrange)
        Spacer(Modifier.height(12.dp))
        Text("Probing Mode 08 support…", style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray400))
    }
}

@Composable
private fun BidirCentered(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = iconTint)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge.copy(color = FtdGray100, fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray400))
        if (onRetry != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = FtdOrange)) {
                Text("Retry")
            }
        }
    }
}

@Composable
private fun BidirLoadedContent(
    tids: List<BidirTidState>,
    onActuate: (Int) -> Unit,
) {
    val supported = tids.filter { it.supported }
    val unsupported = tids.filter { !it.supported }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = FtdWarning.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, FtdWarning.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = FtdWarning, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Actuator commands drive real outputs (relays, solenoids, motors). " +
                            "Use only with the vehicle safely parked, engine running, and under " +
                            "technician supervision. The ECU auto-deactivates after its safety timer.",
                        style = MaterialTheme.typography.bodySmall.copy(color = FtdGray100),
                    )
                }
            }
        }

        if (supported.isEmpty()) {
            item {
                Spacer(Modifier.height(16.dp))
                Text(
                    "This ECU does not support any Mode 08 TIDs.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray400),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }

        if (supported.isNotEmpty()) {
            item {
                Text(
                    "AVAILABLE CONTROLS",
                    style = FtdHudTileLabel.copy(
                        color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
                    ),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(supported, key = { it.tid.tid }) { tidState ->
                BidirTidCard(tidState, onActuate = onActuate)
            }
        }

        if (unsupported.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    "NOT SUPPORTED BY THIS ECU",
                    style = FtdHudTileLabel.copy(
                        color = FtdGray400, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
                    ),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(unsupported, key = { it.tid.tid }) { tidState ->
                BidirTidCard(tidState, onActuate = onActuate, enabled = false)
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun BidirTidCard(
    tidState: BidirTidState,
    onActuate: (Int) -> Unit,
    enabled: Boolean = true,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) FtdCardBg else FtdCardBg.copy(alpha = 0.5f),
        ),
        border = BorderStroke(1.dp, if (enabled) FtdBorder else FtdBorder.copy(alpha = 0.3f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    tidState.tid.label,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (enabled) FtdGray100 else FtdGray400,
                    ),
                )
                Text(
                    "TID 0x${"%02X".format(tidState.tid.tid)}",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
                val result = tidState.lastResult
                if (result != null) {
                    Spacer(Modifier.height(4.dp))
                    BidirResultBadge(result)
                }
            }
            if (enabled) {
                Button(
                    onClick = { onActuate(tidState.tid.tid) },
                    enabled = !tidState.running,
                    colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
                ) {
                    if (tidState.running) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = FtdGray100,
                        )
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Actuate")
                    }
                }
            }
        }
    }
}

@Composable
private fun BidirResultBadge(result: ObdProtocol.Mode08Result) {
    val (text, color) = when (result) {
        is ObdProtocol.Mode08Result.Accepted -> "Accepted" to FtdSuccess
        is ObdProtocol.Mode08Result.Rejected -> "Rejected (NRC ${result.nrc ?: "?"})" to FtdError
        is ObdProtocol.Mode08Result.Unsupported -> "Not supported" to FtdGray400
        is ObdProtocol.Mode08Result.Error -> result.message to FtdError
    }
    val icon = when (result) {
        is ObdProtocol.Mode08Result.Accepted -> Icons.Filled.CheckCircle
        else -> Icons.Filled.Warning
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelSmall.copy(color = color, fontWeight = FontWeight.SemiBold))
    }
}
