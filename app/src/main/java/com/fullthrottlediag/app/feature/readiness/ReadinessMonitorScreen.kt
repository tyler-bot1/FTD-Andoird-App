package com.fullthrottlediag.app.feature.readiness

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.bt.ObdProtocol
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdInfo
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

/**
 * Mode 06 readiness monitor screen — displays the on-board test results that
 * back the OBD-II readiness flags. Each row is one TID (test ID) under a MID
 * (monitor ID): the catalyst efficiency value, the limits the ECU compares
 * against, and a pass/fail badge derived from `value ∈ [min, max]`.
 *
 * Why this matters: when a tech sees "Catalyst Monitor: incomplete" on the
 * readiness flags they want to know *which* test failed and *what* the actual
 * measurement was — Mode 06 is the only OBD-II window into that data. This
 * screen turns the raw `46 MID TID UASID value min max` byte stream into the
 * grouped, human-readable failure picture.
 */
sealed class ReadinessUiState {
    data object Loading : ReadinessUiState()
    data class Loaded(
        val results: List<ObdProtocol.Mode06TestResult>,
        val groupedByMid: Map<Int, List<ObdProtocol.Mode06TestResult>>,
        val passCount: Int,
        val failCount: Int,
        val mode05Results: List<ObdProtocol.Mode05TestResult> = emptyList(),
    ) : ReadinessUiState()
    data class Error(val message: String) : ReadinessUiState()
    data object NotConnected : ReadinessUiState()
}

@HiltViewModel
class ReadinessMonitorViewModel @Inject constructor(
    private val obdService: ObdBluetoothService,
) : ViewModel() {
    private val _state = MutableStateFlow<ReadinessUiState>(ReadinessUiState.Loading)
    val state: StateFlow<ReadinessUiState> = _state.asStateFlow()

    fun load() {
        if (obdService.state.value != ObdBluetoothService.BtState.Connected) {
            _state.value = ReadinessUiState.NotConnected
            return
        }
        _state.value = ReadinessUiState.Loading
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val mode06 = obdService.readMode06Monitors()
                    val mode05 = obdService.readMode05Results()
                    mode06 to mode05
                }
            }
            outcome.fold(
                onSuccess = { (mode06, mode05) ->
                    _state.value = ReadinessUiState.Loaded(
                        results = mode06,
                        groupedByMid = mode06.groupBy { it.mid },
                        passCount = mode06.count { it.pass },
                        failCount = mode06.count { !it.pass },
                        mode05Results = mode05,
                    )
                },
                onFailure = { e ->
                    _state.value = ReadinessUiState.Error(
                        e.message ?: "Mode 06 read failed (no response from ECU)."
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadinessMonitorScreen(
    onBack: () -> Unit,
    viewModel: ReadinessMonitorViewModel = hiltViewModel(),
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
                            "READINESS MONITORS",
                            style = FtdHudTileLabel.copy(
                                color = FtdGray100, fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp, fontSize = 14.sp,
                            ),
                        )
                        Text(
                            "Mode 05 + 06 on-board test results",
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
                    IconButton(onClick = { viewModel.load() }) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Refresh",
                            tint = FtdInfo,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FtdGray950,
                ),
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
                is ReadinessUiState.Loading -> ReadinessLoading()
                is ReadinessUiState.NotConnected -> ReadinessEmpty(
                    title = "Not connected",
                    message = "Connect to the OBD-II adapter on the Diagnostic Hub, then return here to read on-board monitors.",
                )
                is ReadinessUiState.Error -> ReadinessEmpty(
                    title = "Mode 06 read failed",
                    message = s.message,
                    onRetry = { viewModel.load() },
                )
                is ReadinessUiState.Loaded -> ReadinessLoaded(s)
            }
        }
    }
}

@Composable
private fun ReadinessLoading() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = FtdInfo)
        Spacer(Modifier.height(12.dp))
        Text(
            "Walking Mode 06 monitor IDs…",
            style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray400),
        )
        Text(
            "Real ECUs may take 4–8 seconds to enumerate every supported test.",
            style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
        )
    }
}

@Composable
private fun ReadinessEmpty(
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = FtdWarning,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(
                color = FtdGray100, fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray400),
        )
        if (onRetry != null) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = FtdInfo),
            ) { Text("Retry") }
        }
    }
}

@Composable
private fun ReadinessLoaded(state: ReadinessUiState.Loaded) {
    if (state.results.isEmpty() && state.mode05Results.isEmpty()) {
        ReadinessEmpty(
            title = "No monitor data",
            message = "This ECU returned no Mode 05 or Mode 06 test results. Common on pre-2005 vehicles, or when no monitors have completed a drive cycle since the last clear.",
        )
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValuesAll(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.results.isNotEmpty()) {
            item {
                ReadinessSummaryCard(
                    total = state.results.size,
                    passCount = state.passCount,
                    failCount = state.failCount,
                    midCount = state.groupedByMid.size,
                )
            }
            items(state.groupedByMid.entries.toList()) { (_, tests) ->
                MidGroupCard(tests)
            }
        }

        if (state.mode05Results.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Mode05SectionHeader(resultCount = state.mode05Results.size)
            }
            val groupedByTid = state.mode05Results.groupBy { it.tid }
            items(groupedByTid.entries.toList()) { (_, tests) ->
                Mode05TidGroupCard(tests)
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

private fun PaddingValuesAll(value: androidx.compose.ui.unit.Dp) =
    androidx.compose.foundation.layout.PaddingValues(value)

@Composable
private fun ReadinessSummaryCard(
    total: Int,
    passCount: Int,
    failCount: Int,
    midCount: Int,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "ON-BOARD MONITOR SUMMARY",
                style = FtdHudTileLabel.copy(
                    color = FtdInfo, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp,
                ),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryStat("MIDs", midCount.toString(), FtdGray100, modifier = Modifier.weight(1f))
                SummaryStat("Tests", total.toString(), FtdGray100, modifier = Modifier.weight(1f))
                SummaryStat("Pass", passCount.toString(), FtdSuccess, modifier = Modifier.weight(1f))
                SummaryStat(
                    "Fail",
                    failCount.toString(),
                    if (failCount == 0) FtdGray400 else FtdError,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SummaryStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            label,
            style = FtdHudTileLabel.copy(color = FtdGray400, letterSpacing = 1.2.sp),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall.copy(
                color = color, fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
private fun MidGroupCard(tests: List<ObdProtocol.Mode06TestResult>) {
    val first = tests.firstOrNull() ?: return
    val anyFail = tests.any { !it.pass }
    val cardAccent = if (anyFail) FtdError else FtdSuccess
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = FtdGray700),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(cardAccent, RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.size(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        first.midLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = FtdGray100, fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        "MID 0x${"%02X".format(first.mid)} · ${tests.size} test${if (tests.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
                    )
                }
                if (anyFail) {
                    StatusBadge(text = "FAIL", bg = FtdError, fg = FtdGray100)
                } else {
                    StatusBadge(text = "PASS", bg = FtdSuccess, fg = FtdGray950)
                }
            }
            Spacer(Modifier.height(10.dp))
            tests.forEach { TestResultRow(it) }
        }
    }
}

@Composable
private fun TestResultRow(test: ObdProtocol.Mode06TestResult) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (test.pass) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (test.pass) FtdSuccess else FtdError,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.size(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                test.tidLabel,
                style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100),
            )
            Text(
                "min ${formatNum(test.minLimit)} · max ${formatNum(test.maxLimit)} ${test.unitLabel}",
                style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
            )
        }
        Text(
            "${formatNum(test.value)} ${test.unitLabel}",
            style = MaterialTheme.typography.bodyMedium.copy(
                color = if (test.pass) FtdGray100 else FtdError,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun StatusBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text,
            style = FtdHudTileLabel.copy(
                color = fg, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
            ),
        )
    }
}

// ─── Mode 05 composables ─────────────────────────────────────────────────────

@Composable
private fun Mode05SectionHeader(resultCount: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "O2 SENSOR TESTS (MODE 05)",
                style = FtdHudTileLabel.copy(
                    color = FtdInfo, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp,
                ),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "$resultCount result${if (resultCount != 1) "s" else ""} — legacy O2 monitoring",
                style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
            )
        }
    }
}

@Composable
private fun Mode05TidGroupCard(tests: List<ObdProtocol.Mode05TestResult>) {
    val first = tests.firstOrNull() ?: return
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = FtdGray700),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(FtdInfo, RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.size(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        first.tidLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = FtdGray100, fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        "TID 0x${"%02X".format(first.tid)} · ${tests.size} sensor${if (tests.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall.copy(color = FtdGray400),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            tests.forEach { result ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = FtdInfo,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        result.sensorLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${formatNum(result.value)} ${result.unit}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = FtdGray100, fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}

private fun formatNum(value: Double): String {
    val abs = kotlin.math.abs(value)
    return when {
        abs >= 1000.0 -> "%.0f".format(value)
        abs >= 10.0 -> "%.1f".format(value)
        abs >= 0.1 -> "%.2f".format(value)
        value == 0.0 -> "0"
        else -> "%.4f".format(value)
    }
}

@Suppress("unused")
private val _BorderColor = FtdBorder
