package com.fullthrottlediag.app.feature.dtc

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.bt.DtcReadResult
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
import com.fullthrottlediag.app.core.dtc.DtcDescriptions
import com.fullthrottlediag.app.core.model.DtcLookupResult
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.components.FtdMarkdown
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdErrorSurface
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSparkline
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdWarning

private data class DtcEntry(val code: String, val type: String, val typeColor: Color)

private fun classifyModule(code: String): String {
    val prefix = code.firstOrNull()?.uppercaseChar() ?: return "Other"
    return when (prefix) {
        'P' -> "Powertrain"
        'B' -> "Body"
        'C' -> "Chassis"
        'U' -> "Network"
        else -> "Other"
    }
}

private val MODULE_COLORS = mapOf(
    "Powertrain" to FtdAmber,
    "Body" to FtdInfo,
    "Chassis" to FtdOrange,
    "Network" to FtdWarning,
    "Other" to FtdGray400,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DtcScreen(
    onOpenLiveData: () -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: DtcViewModel = hiltViewModel(),
) {
    TrackScreen("dtc")
    val query by viewModel.query.collectAsState()
    val uiState by viewModel.result.collectAsState()
    val btState by viewModel.bluetoothState.collectAsState()
    val dtcFromVehicle by viewModel.dtcReadResult.collectAsState()
    val freezeFrameData by viewModel.freezeFrameData.collectAsState()
    val clearStatus by viewModel.clearStatus.collectAsState()
    val identifiedVehicle by viewModel.identifiedVehicle.collectAsState()
    val focusManager = LocalFocusManager.current
    val connected = btState == ObdBluetoothService.BtState.Connected ||
        btState == ObdBluetoothService.BtState.Handshaking

    var expandedCode by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(clearStatus) {
        when (val s = clearStatus) {
            is ClearDtcStatus.Success -> {
                snackbarHostState.showSnackbar("DTCs cleared. Permanent codes (Mode 0A) may remain.")
                viewModel.acknowledgeClearStatus()
            }
            is ClearDtcStatus.Error -> {
                snackbarHostState.showSnackbar("Clear failed: ${s.message}")
                viewModel.acknowledgeClearStatus()
            }
            else -> {}
        }
    }

    LaunchedEffect(Unit) { viewModel.refreshDtcs() }

    var selectedModule by remember { mutableStateOf<String?>(null) }
    // Module-filter sheet is OFF by default. The tech opens it explicitly via the
    // top-bar tune icon — popping it on every screen entry was confusing because
    // it implies you have to pick a module before scanning, which you don't.
    var showModuleSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()

    val groupedAll = remember(dtcFromVehicle) {
        // "ACTIVE" = Mode 03 (stored) — currently set in the ECU right now.
        // OBD-II calls these "stored" internally, but technicians read that as
        // "ancient history" when actually they are the live faults.
        val entries = mutableListOf<DtcEntry>()
        dtcFromVehicle.stored.forEach { entries.add(DtcEntry(it, "ACTIVE", FtdError)) }
        dtcFromVehicle.pending.forEach { entries.add(DtcEntry(it, "PENDING", FtdWarning)) }
        dtcFromVehicle.permanent.forEach { entries.add(DtcEntry(it, "PERMANENT", FtdError)) }
        entries.groupBy { classifyModule(it.code) }
            .toSortedMap(compareBy { listOf("Powertrain", "Body", "Chassis", "Network", "Other").indexOf(it) })
    }

    val historicalState by viewModel.historicalCodes.collectAsState()

    val allEntries = remember(groupedAll, selectedModule) {
        if (selectedModule == null) groupedAll
        else groupedAll.filterKeys { it == selectedModule }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            // Re-read on identifiedVehicle change so the title flips from
            // "FAULT CODE ANALYSIS" → "2018 Toyota Camry" the moment the
            // workflow manager publishes the VIN-decoded vehicle.
            val vehicleHeader = remember(identifiedVehicle) {
                viewModel.vehicleLabel.takeIf { it.isNotBlank() }
            }
            TopAppBar(
                title = {
                    Column {
                        Text("Codes", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text(
                            vehicleHeader ?: "FAULT CODE ANALYSIS",
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                        )
                    }
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = FtdGray100,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showModuleSheet = true }) {
                        Icon(
                            Icons.Filled.Tune,
                            contentDescription = "Choose modules",
                            tint = FtdOrange,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FtdGray950,
                    titleContentColor = FtdGray100,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp)
                .imePadding(),
        ) {
            // Connection status
            item {
                Spacer(Modifier.height(8.dp))
                ConnectionStatusRow(
                    connected = connected,
                    btState = btState,
                    onOpenLiveData = onOpenLiveData,
                )
            }

            // Module filter chip
            item {
                Spacer(Modifier.height(8.dp))
                ModuleFilterChip(
                    selectedModule = selectedModule,
                    onClick = { showModuleSheet = true },
                    onClear = { selectedModule = null },
                )
            }

            // DTC summary
            val totalCodes = dtcFromVehicle.all.size
            item {
                Spacer(Modifier.height(8.dp))
                DtcSummaryHeader(
                    stored = dtcFromVehicle.stored.size,
                    pending = dtcFromVehicle.pending.size,
                    permanent = dtcFromVehicle.permanent.size,
                    connected = connected,
                )
            }

            if (totalCodes > 0) {
                item(key = "tap_hint") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Tap any code for full details, freeze frame, and AI analysis.",
                        style = FtdHudTileLabel.copy(color = FtdGray400),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }

            allEntries.forEach { (module, entries) ->
                item(key = "module_header_$module") {
                    Spacer(Modifier.height(12.dp))
                    ModuleGroupHeader(
                        module = module,
                        count = entries.size,
                        color = MODULE_COLORS[module] ?: FtdGray400,
                    )
                }
                items(entries, key = { "${it.code}_${it.type}" }) { entry ->
                    DtcCodeCard(
                        code = entry.code,
                        category = entry.type,
                        categoryColor = entry.typeColor,
                        isExpanded = expandedCode == entry.code,
                        uiState = if (expandedCode == entry.code) uiState else null,
                        freezeFrameMap = if (expandedCode == entry.code) freezeFrameData else null,
                        onTap = {
                            expandedCode = if (expandedCode == entry.code) null else entry.code
                            viewModel.lookupCode(entry.code)
                            viewModel.loadFreezeFrame()
                        },
                    )
                }
            }

            // Previously Seen (historical) — codes that showed up in past sessions for
            // this VIN but are NOT in the current ECU read. Matters for intermittent
            // faults and for spotting "was this car ever flagged before?".
            val historical = historicalState.codes
            val selectedModuleSnapshot = selectedModule
            val historicalFiltered = if (selectedModuleSnapshot == null) {
                historical
            } else {
                historical.filter { classifyModule(it.code) == selectedModuleSnapshot }
            }

            if (historicalFiltered.isNotEmpty()) {
                item(key = "historical_header") {
                    Spacer(Modifier.height(20.dp))
                    HistoricalSectionHeader(count = historicalFiltered.size)
                }
                items(historicalFiltered, key = { "hist_${it.code}" }) { entry ->
                    HistoricalDtcCard(
                        entry = entry,
                        isExpanded = expandedCode == "hist_${entry.code}",
                        uiState = if (expandedCode == "hist_${entry.code}") uiState else null,
                        onTap = {
                            val key = "hist_${entry.code}"
                            expandedCode = if (expandedCode == key) null else key
                            viewModel.lookupCode(entry.code)
                        },
                    )
                }
            }

            // No codes message
            if (totalCodes == 0 && connected && btState == ObdBluetoothService.BtState.Connected) {
                item {
                    Spacer(Modifier.height(16.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                        border = BorderStroke(1.dp, FtdBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Canvas(Modifier.size(8.dp)) {
                                drawCircle(color = FtdSuccess, radius = size.minDimension / 2)
                            }
                            Text(
                                "No fault codes reported by the ECU.",
                                style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100),
                            )
                        }
                    }
                }
            }

            // Clear Codes (Mode 04) — only enabled when actually connected AND
            // there is something to clear (stored or pending DTCs). Permanent
            // codes (Mode 0A) cannot be cleared by Mode 04 anyway, so an empty
            // stored+pending list means there's nothing for this button to do.
            // We still RENDER the button on a clean scan so the action stays
            // discoverable, but it's visibly disabled (greyed out).
            if (connected) {
                item {
                    Spacer(Modifier.height(12.dp))
                    val isRunning = clearStatus is ClearDtcStatus.Running
                    val hasClearable = dtcFromVehicle.stored.isNotEmpty() ||
                        dtcFromVehicle.pending.isNotEmpty()
                    val canClick = hasClearable && !isRunning
                    val tint = if (canClick) FtdError else FtdGray400
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        enabled = canClick,
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, tint.copy(alpha = if (canClick) 0.6f else 0.3f)),
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = tint,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                isRunning -> "Clearing\u2026"
                                !hasClearable -> "No Codes to Clear"
                                else -> "Clear Codes"
                            },
                            color = tint,
                        )
                    }
                    Text(
                        "Sends OBD-II Mode 04. Permanent codes (Mode 0A) won't clear until the ECU re-runs its monitor.",
                        style = FtdHudTileLabel.copy(color = FtdGray400),
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                    )
                }
            }

            // Manual search section
            item {
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = FtdBorder)
                Spacer(Modifier.height(12.dp))

                Text(
                    "MANUAL LOOKUP",
                    style = FtdHudTileLabel.copy(
                        color = FtdAmber,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    ),
                )
                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::onQueryChange,
                    label = { Text("Enter DTC Code (e.g. P0301)", style = FtdHudTileLabel.copy(color = FtdGray400)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = FtdAmber,
                        fontFamily = FontFamily.Monospace,
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        viewModel.lookup()
                    }),
                    trailingIcon = {
                        IconButton(onClick = { focusManager.clearFocus(); viewModel.lookup() }) {
                            Icon(Icons.Filled.Search, contentDescription = "Look up", tint = FtdOrange)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FtdOrange,
                        unfocusedBorderColor = FtdBorder,
                        cursorColor = FtdOrange,
                        focusedLabelColor = FtdOrange,
                        unfocusedLabelColor = FtdGray400,
                    ),
                )

                Spacer(Modifier.height(12.dp))

                when (val state = uiState) {
                    is DtcUiState.Loading -> {
                        if (expandedCode == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(color = FtdOrange)
                            }
                        }
                    }
                    is DtcUiState.Found -> {
                        if (expandedCode == null) {
                            DtcDetailCard(state.result)
                        }
                    }
                    is DtcUiState.Error -> {
                        if (expandedCode == null) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                                Button(onClick = { viewModel.lookup() }) { Text("Retry") }
                            }
                        }
                    }
                    is DtcUiState.Idle -> {}
                }

                Spacer(Modifier.height(32.dp))
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear DTCs?") },
            text = {
                Column {
                    Text(
                        "This sends Mode 04 to the ECU and erases stored codes, " +
                            "freeze frame data, and readiness monitor history."
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Only do this AFTER the underlying fault has been repaired \u2014 " +
                            "otherwise the code will return as soon as the monitor re-runs.",
                        style = MaterialTheme.typography.bodySmall.copy(color = FtdAmber),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    viewModel.clearCodes()
                }) {
                    Text("Clear", color = FtdError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            },
            containerColor = FtdGray950,
            titleContentColor = FtdGray100,
            textContentColor = FtdGray400,
        )
    }

    if (showModuleSheet) {
        ModalBottomSheet(
            onDismissRequest = { showModuleSheet = false },
            sheetState = sheetState,
            containerColor = FtdGray950,
        ) {
            ModuleSelectionSheet(
                selectedModule = selectedModule,
                onSelect = { module ->
                    selectedModule = module
                    sheetScope.launch {
                        sheetState.hide()
                    }.invokeOnCompletion {
                        if (!sheetState.isVisible) showModuleSheet = false
                    }
                },
            )
        }
    }
}

// ─── Components ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModuleFilterChip(
    selectedModule: String?,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    val label = selectedModule?.let { "Module: ${it.uppercase()}" } ?: "All Modules"
    val color = selectedModule?.let { MODULE_COLORS[it] ?: FtdOrange } ?: FtdOrange
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AssistChip(
            onClick = onClick,
            label = {
                Text(
                    label,
                    style = FtdHudTileLabel.copy(
                        color = color,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    ),
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Filled.FilterAlt,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp),
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = FtdCardBg,
            ),
            border = AssistChipDefaults.assistChipBorder(
                enabled = true,
                borderColor = color.copy(alpha = 0.5f),
            ),
        )
        if (selectedModule != null) {
            TextButton(onClick = onClear) {
                Text(
                    "Show All",
                    style = MaterialTheme.typography.labelSmall.copy(color = FtdOrange),
                )
            }
        }
    }
}

@Composable
private fun ModuleSelectionSheet(
    selectedModule: String?,
    onSelect: (String?) -> Unit,
) {
    val modules: List<Triple<String?, String, ImageVector>> = listOf(
        Triple(null, "Scan All Modules", Icons.Filled.BugReport),
        Triple("Powertrain", "Powertrain (P codes)", Icons.Filled.Settings),
        Triple("Body", "Body (B codes)", Icons.Filled.DirectionsCar),
        Triple("Chassis", "Chassis (C codes)", Icons.Filled.Build),
        Triple("Network", "Network (U codes)", Icons.Filled.Cable),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "SELECT MODULES TO SCAN",
            style = FtdHudTileLabel.copy(
                color = FtdAmber,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            ),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Choose which control modules to display fault codes from.",
            style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
        )
        Spacer(Modifier.height(12.dp))

        modules.forEach { (key, label, icon) ->
            val isSelected = selectedModule == key
            val tint = key?.let { MODULE_COLORS[it] ?: FtdOrange } ?: FtdOrange
            Card(
                onClick = { onSelect(key) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) FtdOrange.copy(alpha = 0.12f) else FtdCardBg,
                ),
                border = BorderStroke(
                    1.dp,
                    if (isSelected) FtdOrange else FtdBorder,
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = FtdGray100,
                        ),
                    )
                    Icon(
                        Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = FtdGray400,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "Note: Standard OBD-II returns all DTCs in one scan. Module selection filters which results are displayed.",
            style = FtdHudTileLabel.copy(color = FtdGray400),
        )
        Spacer(Modifier.height(16.dp))
    }
}

// ─── Existing components ─────────────────────────────────────────────────────

@Composable
private fun ConnectionStatusRow(
    connected: Boolean,
    btState: ObdBluetoothService.BtState,
    onOpenLiveData: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(Modifier.size(8.dp)) {
                drawCircle(
                    color = if (connected) FtdOrange else FtdGray400,
                    radius = size.minDimension / 2,
                )
            }
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (connected) FtdOrange.copy(alpha = 0.15f) else FtdGray400.copy(alpha = 0.1f),
            ) {
                Text(
                    if (connected) "CONNECTED" else "DISCONNECTED",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = FtdHudTileLabel.copy(
                        color = if (connected) FtdOrange else FtdGray400,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
        if (!connected && btState != ObdBluetoothService.BtState.Handshaking) {
            TextButton(onClick = onOpenLiveData) {
                Text("Connect OBD", color = FtdOrange, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun DtcSummaryHeader(
    stored: Int,
    pending: Int,
    permanent: Int,
    connected: Boolean,
) {
    val total = stored + pending + permanent

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (total > 0) FtdErrorSurface else FtdCardBg,
        ),
        border = BorderStroke(1.dp, if (total > 0) FtdError.copy(alpha = 0.3f) else FtdBorder),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (!connected) {
                Text(
                    "Connect OBD adapter to read vehicle codes.",
                    style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    DtcCountItem("ACTIVE", stored, if (stored > 0) FtdError else FtdSuccess)
                    DtcCountItem("PENDING", pending, if (pending > 0) FtdWarning else FtdSuccess)
                    DtcCountItem("PERMANENT", permanent, if (permanent > 0) FtdError else FtdSuccess)
                    DtcCountItem("TOTAL", total, if (total > 0) FtdError else FtdSuccess)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Currently set in the ECU right now.",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
            }
        }
    }
}

@Composable
private fun DtcCountItem(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "$count",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = color,
                fontFamily = FontFamily.Monospace,
            ),
        )
        Text(label, style = FtdHudTileLabel.copy(color = FtdGray400))
    }
}

@Composable
private fun DtcCategoryLabel(label: String, count: Int, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.size(6.dp)) {
            drawCircle(color = color, radius = size.minDimension / 2)
        }
        Text(
            "$label ($count)",
            style = FtdHudTileLabel.copy(
                color = color,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            ),
        )
    }
}

@Composable
private fun ModuleGroupHeader(module: String, count: Int, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val icon = when (module) {
                "Powertrain" -> Icons.Filled.Settings
                "Body" -> Icons.Filled.DirectionsCar
                "Chassis" -> Icons.Filled.Build
                "Network" -> Icons.Filled.Cable
                else -> Icons.Filled.BugReport
            }
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(
                module.uppercase(),
                style = FtdHudTileLabel.copy(
                    color = color,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                ),
            )
        }
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = color.copy(alpha = 0.15f),
        ) {
            Text(
                "$count code${if (count != 1) "s" else ""}",
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = FtdHudTileLabel.copy(color = color, fontWeight = FontWeight.Medium),
            )
        }
    }
}

@Composable
private fun HistoricalSectionHeader(count: Int) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.BugReport,
                    contentDescription = null,
                    tint = FtdGray400,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    "PREVIOUSLY SEEN",
                    style = FtdHudTileLabel.copy(
                        color = FtdGray400,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    ),
                )
            }
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = FtdGray400.copy(alpha = 0.12f),
            ) {
                Text(
                    "$count",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = FtdHudTileLabel.copy(color = FtdGray400, fontWeight = FontWeight.Medium),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Codes seen in prior scans of this VIN that are not currently set in the ECU.",
            style = FtdHudTileLabel.copy(color = FtdGray400),
        )
    }
}

@Composable
private fun HistoricalDtcCard(
    entry: HistoricalDtc,
    isExpanded: Boolean,
    uiState: DtcUiState?,
    onTap: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, if (isExpanded) FtdOrange.copy(alpha = 0.5f) else FtdBorder),
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onTap)
                .padding(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        entry.code,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = FtdGray100,
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = FtdGray400.copy(alpha = 0.12f),
                    ) {
                        Text(
                            "HISTORICAL",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = FtdHudTileLabel.copy(color = FtdGray400, fontWeight = FontWeight.Bold),
                        )
                    }
                }
                Icon(
                    if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = FtdGray400,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (!isExpanded) {
                Spacer(Modifier.height(2.dp))
                Text(
                    DtcDescriptions.describe(entry.code),
                    style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100),
                    maxLines = 2,
                )
            }

            entry.lastSeenAt?.let { ts ->
                Spacer(Modifier.height(2.dp))
                Text(
                    "Last seen: ${formatShortTimestamp(ts)}",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    HorizontalDivider(color = FtdBorder)
                    Spacer(Modifier.height(8.dp))
                    when (uiState) {
                        is DtcUiState.Loading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp).align(Alignment.CenterHorizontally),
                                color = FtdOrange,
                                strokeWidth = 2.dp,
                            )
                        }
                        is DtcUiState.Found -> DtcDetailInline(uiState.result, freezeFrameMap = null)
                        is DtcUiState.Error -> Text(
                            uiState.message,
                            style = MaterialTheme.typography.bodySmall.copy(color = FtdError),
                        )
                        else -> {}
                    }
                }
            }
        }
    }
}

private fun formatShortTimestamp(iso: String): String {
    // ISO-8601 input like "2025-04-18T16:03:22Z" — show just the date portion.
    // Best-effort: if parsing fails, fall back to the raw string.
    return try {
        iso.substringBefore('T').ifBlank { iso }
    } catch (_: Exception) {
        iso
    }
}

@Composable
private fun DtcCodeCard(
    code: String,
    category: String,
    categoryColor: Color,
    isExpanded: Boolean,
    uiState: DtcUiState?,
    freezeFrameMap: Map<String, Double>? = null,
    onTap: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, if (isExpanded) FtdOrange.copy(alpha = 0.5f) else FtdBorder),
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onTap)
                .padding(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        code,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = FtdAmber,
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = categoryColor.copy(alpha = 0.15f),
                    ) {
                        Text(
                            category,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = FtdHudTileLabel.copy(color = categoryColor, fontWeight = FontWeight.Bold),
                        )
                    }
                }
                Icon(
                    if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse details" else "Tap for details",
                    tint = FtdOrange,
                    modifier = Modifier.size(20.dp),
                )
            }

            // Always show a one-line description on the collapsed card so the
            // technician doesn't have to tap-and-wait to know what each code
            // means. We prefer the API's description (richer wording) when the
            // card has been expanded once and cached, otherwise we fall back
            // to the offline static lookup. Either way the user sees real text
            // immediately — never "Tap for description" or a loading spinner.
            if (!isExpanded) {
                val cachedDescription = (uiState as? DtcUiState.Found)
                    ?.result?.description?.takeUnless { it.isNullOrBlank() }
                val description = cachedDescription ?: DtcDescriptions.describe(code)
                Spacer(Modifier.height(2.dp))
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100),
                    maxLines = 2,
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    HorizontalDivider(color = FtdBorder)
                    Spacer(Modifier.height(8.dp))

                    when (uiState) {
                        is DtcUiState.Loading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp).align(Alignment.CenterHorizontally),
                                color = FtdOrange,
                                strokeWidth = 2.dp,
                            )
                        }
                        is DtcUiState.Found -> {
                            DtcDetailInline(uiState.result, freezeFrameMap)
                        }
                        is DtcUiState.Error -> {
                            Text(
                                uiState.message,
                                style = MaterialTheme.typography.bodySmall.copy(color = FtdError),
                            )
                        }
                        else -> {}
                    }
                }
            }
        }
    }
}

@Composable
private fun DtcDetailInline(result: DtcLookupResult, freezeFrameMap: Map<String, Double>? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        result.severity?.let { sev ->
            val (sevColor, sevBg) = when (sev.lowercase()) {
                "high" -> FtdError to FtdError.copy(alpha = 0.15f)
                "medium" -> FtdAmber to FtdAmber.copy(alpha = 0.12f)
                else -> FtdGray400 to FtdGray400.copy(alpha = 0.1f)
            }
            Surface(shape = RoundedCornerShape(4.dp), color = sevBg) {
                Text(
                    "SEVERITY: ${sev.uppercase()}",
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = FtdHudTileLabel.copy(color = sevColor, fontWeight = FontWeight.Bold),
                )
            }
        }

        val description = result.description?.takeIf { it.isNotBlank() }
            ?: DtcDescriptions.describe(result.code)
        Text(description, style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100))

        if (result.possibleCauses.isNotEmpty()) {
            Text(
                "POSSIBLE CAUSES",
                style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
            )
            result.possibleCauses.forEach { cause ->
                Text("\u2022 $cause", style = MaterialTheme.typography.bodySmall.copy(color = FtdGray100))
            }
        }

        if (!freezeFrameMap.isNullOrEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                "FREEZE FRAME DATA",
                style = FtdHudTileLabel.copy(color = FtdInfo, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
            )
            FreezeFrameMapGrid(freezeFrameMap)
        }

        if (!result.aiAnalysis.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Canvas(Modifier.size(6.dp)) {
                    drawCircle(color = FtdSparkline, radius = size.minDimension / 2)
                }
                Text(
                    "AI ANALYSIS",
                    style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                )
            }
            FtdMarkdown(content = result.aiAnalysis)
        }
    }
}

private val FREEZE_FRAME_LABELS = mapOf(
    "rpm" to "RPM", "speed" to "Speed", "coolant_temp" to "Coolant",
    "intake_temp" to "Intake", "throttle" to "Throttle", "engine_load" to "Load",
    "maf" to "MAF", "stft_bank1" to "STFT B1", "ltft_bank1" to "LTFT B1",
    "stft_bank2" to "STFT B2", "ltft_bank2" to "LTFT B2",
    "voltage" to "Voltage", "timing" to "Timing", "fuel_rail_abs" to "Fuel Rail",
    "boost_actual" to "Boost", "abs_load" to "Abs Load", "o2_b1s1" to "O2 B1S1",
    "fuel_pressure_gauge" to "Fuel Prs", "map" to "MAP", "barometric" to "Baro",
)

private fun formatFreezeValue(key: String, value: Double): String = when {
    key == "rpm" -> "%.0f".format(value)
    key.contains("temp") -> "%.0f\u00B0C".format(value)
    key.contains("trim") || key == "throttle" || key.contains("load") -> "%.1f%%".format(value)
    key == "speed" -> "%.0f km/h".format(value)
    key == "maf" -> "%.2f g/s".format(value)
    key.contains("voltage") || key.contains("o2_") -> "%.2f V".format(value)
    key == "timing" -> "%.1f\u00B0".format(value)
    key.contains("pressure") || key == "map" || key == "barometric" ||
        key.contains("fuel_rail") || key.contains("boost") -> "%.0f kPa".format(value)
    else -> "%.1f".format(value)
}

@Composable
private fun FreezeFrameMapGrid(data: Map<String, Double>) {
    if (data.isEmpty()) {
        Text(
            "No freeze frame data available",
            style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
        )
        return
    }
    val items = data.map { (key, value) ->
        val label = FREEZE_FRAME_LABELS[key] ?: key.replace("_", " ").replaceFirstChar { it.uppercase() }
        label to formatFreezeValue(key, value)
    }
    val rows = items.chunked(3)
    rows.forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            row.forEach { (label, value) ->
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        label.uppercase(),
                        style = FtdHudTileLabel.copy(color = FtdGray400),
                    )
                    Text(
                        value,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = FtdGray100,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun DtcDetailCard(result: DtcLookupResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    result.code,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = FtdAmber,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                    ),
                )
                result.severity?.let { sev ->
                    val (sevColor, sevBg) = when (sev.lowercase()) {
                        "high" -> FtdError to FtdError.copy(alpha = 0.15f)
                        "medium" -> FtdAmber to FtdAmber.copy(alpha = 0.12f)
                        else -> FtdGray400 to FtdGray400.copy(alpha = 0.1f)
                    }
                    Surface(shape = RoundedCornerShape(4.dp), color = sevBg) {
                        Text(
                            sev.uppercase(),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = FtdHudTileLabel.copy(color = sevColor, fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }

            if (!result.description.isNullOrBlank()) {
                Text(result.description, style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100))
            }

            if (result.possibleCauses.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Canvas(Modifier.size(6.dp)) { drawCircle(color = FtdOrange, radius = size.minDimension / 2) }
                    Text(
                        "POSSIBLE CAUSES",
                        style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                    )
                }
                result.possibleCauses.forEach { cause ->
                    Text("\u2022 $cause", style = MaterialTheme.typography.bodySmall.copy(color = FtdGray100))
                }
            }

            if (!result.aiAnalysis.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Canvas(Modifier.size(6.dp)) { drawCircle(color = FtdSparkline, radius = size.minDimension / 2) }
                    Text(
                        "AI ANALYSIS",
                        style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                    )
                }
                FtdMarkdown(content = result.aiAnalysis)
            }
        }
    }
}
