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
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.bt.ObdBluetoothService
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
    viewModel: DtcViewModel = hiltViewModel(),
) {
    TrackScreen("dtc")
    val query by viewModel.query.collectAsState()
    val uiState by viewModel.result.collectAsState()
    val btState by viewModel.bluetoothState.collectAsState()
    val dtcFromVehicle by viewModel.dtcReadResult.collectAsState()
    val focusManager = LocalFocusManager.current
    val connected = btState == ObdBluetoothService.BtState.Connected ||
        btState == ObdBluetoothService.BtState.Handshaking

    var expandedCode by remember { mutableStateOf<String?>(null) }

    var selectedModule by remember { mutableStateOf<String?>(null) }
    var showModuleSheet by remember { mutableStateOf(true) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()

    val groupedAll = remember(dtcFromVehicle) {
        val entries = mutableListOf<DtcEntry>()
        dtcFromVehicle.stored.forEach { entries.add(DtcEntry(it, "STORED", FtdError)) }
        dtcFromVehicle.pending.forEach { entries.add(DtcEntry(it, "PENDING", FtdWarning)) }
        dtcFromVehicle.permanent.forEach { entries.add(DtcEntry(it, "PERMANENT", FtdError)) }
        entries.groupBy { classifyModule(it.code) }
            .toSortedMap(compareBy { listOf("Powertrain", "Body", "Chassis", "Network", "Other").indexOf(it) })
    }

    val allEntries = remember(groupedAll, selectedModule) {
        if (selectedModule == null) groupedAll
        else groupedAll.filterKeys { it == selectedModule }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Codes", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text("FAULT CODE ANALYSIS", style = FtdHudTileLabel.copy(color = FtdGray400))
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
                        freezeFrame = if (expandedCode == entry.code) dtcFromVehicle.freezeFrame else null,
                        onTap = {
                            expandedCode = if (expandedCode == entry.code) null else entry.code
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

            // Clear Codes placeholder
            if (totalCodes > 0) {
                item {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { },
                        enabled = false,
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, FtdBorder),
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = FtdGray400, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Codes", color = FtdGray400)
                    }
                    Text(
                        "Clear codes requires adapter support (coming soon)",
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
                    DtcCountItem("STORED", stored, if (stored > 0) FtdError else FtdSuccess)
                    DtcCountItem("PENDING", pending, if (pending > 0) FtdWarning else FtdSuccess)
                    DtcCountItem("PERMANENT", permanent, if (permanent > 0) FtdError else FtdSuccess)
                    DtcCountItem("TOTAL", total, if (total > 0) FtdError else FtdSuccess)
                }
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
private fun DtcCodeCard(
    code: String,
    category: String,
    categoryColor: Color,
    isExpanded: Boolean,
    uiState: DtcUiState?,
    freezeFrame: ObdFrame? = null,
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
                    if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = FtdGray400,
                    modifier = Modifier.size(20.dp),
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
                            DtcDetailInline(uiState.result, freezeFrame)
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
private fun DtcDetailInline(result: DtcLookupResult, freezeFrame: ObdFrame? = null) {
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

        if (!result.description.isNullOrBlank()) {
            Text(result.description, style = MaterialTheme.typography.bodyMedium.copy(color = FtdGray100))
        }

        if (result.possibleCauses.isNotEmpty()) {
            Text(
                "POSSIBLE CAUSES",
                style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
            )
            result.possibleCauses.forEach { cause ->
                Text("\u2022 $cause", style = MaterialTheme.typography.bodySmall.copy(color = FtdGray100))
            }
        }

        if (freezeFrame != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                "FREEZE FRAME DATA",
                style = FtdHudTileLabel.copy(color = FtdInfo, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
            )
            FreezeFrameGrid(freezeFrame)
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

@Composable
private fun FreezeFrameGrid(frame: ObdFrame) {
    val items = buildList {
        frame.rpm?.let { add("RPM" to "%.0f".format(it)) }
        frame.speed?.let { add("Speed" to "%.0f km/h".format(it)) }
        frame.coolantTemp?.let { add("Coolant" to "%.0f\u00B0C".format(it)) }
        frame.intakeTemp?.let { add("Intake" to "%.0f\u00B0C".format(it)) }
        frame.throttlePos?.let { add("Throttle" to "%.1f%%".format(it)) }
        frame.engineLoad?.let { add("Load" to "%.1f%%".format(it)) }
        frame.mafRate?.let { add("MAF" to "%.2f g/s".format(it)) }
        frame.fuelTrim?.let { add("STFT B1" to "%.1f%%".format(it)) }
        frame.ltftBank1?.let { add("LTFT B1" to "%.1f%%".format(it)) }
        frame.voltage?.let { add("Voltage" to "%.1f V".format(it)) }
        frame.timingAdvance?.let { add("Timing" to "%.1f\u00B0".format(it)) }
    }
    if (items.isEmpty()) {
        Text(
            "No freeze frame data available",
            style = MaterialTheme.typography.bodySmall.copy(color = FtdGray400),
        )
        return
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
