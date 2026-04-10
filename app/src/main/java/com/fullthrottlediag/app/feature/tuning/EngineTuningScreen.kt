package com.fullthrottlediag.app.feature.tuning

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdMuted
import com.fullthrottlediag.app.ui.theme.FtdMutedText
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdNavyElevated
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning

// ── Fuel map: 8 RPM columns × 6 load rows ──────────────────────────────────
private val RPM_COLS  = listOf(800, 1500, 2000, 2500, 3000, 3500, 4000, 5000)
private val LOAD_ROWS = listOf(10, 25, 40, 55, 70, 85)

// AFR targets per cell (row=load%, col=rpm)
private val FUEL_MAP_BASE = arrayOf(
    floatArrayOf(14.7f, 14.7f, 14.7f, 14.6f, 14.4f, 14.2f, 13.8f, 13.2f),
    floatArrayOf(14.7f, 14.7f, 14.5f, 14.3f, 14.0f, 13.8f, 13.5f, 12.9f),
    floatArrayOf(14.6f, 14.5f, 14.2f, 13.9f, 13.6f, 13.3f, 13.0f, 12.5f),
    floatArrayOf(14.4f, 14.2f, 13.9f, 13.5f, 13.2f, 12.9f, 12.5f, 12.0f),
    floatArrayOf(14.0f, 13.8f, 13.4f, 13.0f, 12.6f, 12.3f, 11.9f, 11.5f),
    floatArrayOf(13.5f, 13.2f, 12.9f, 12.5f, 12.1f, 11.8f, 11.4f, 11.0f),
)

// Ignition timing advance map (° BTDC)
private val TIMING_MAP_BASE = arrayOf(
    floatArrayOf( 8f,  10f,  12f,  14f,  15f,  16f,  16f,  14f),
    floatArrayOf(10f,  12f,  14f,  16f,  18f,  19f,  19f,  17f),
    floatArrayOf(12f,  14f,  16f,  18f,  20f,  22f,  22f,  20f),
    floatArrayOf(14f,  16f,  18f,  20f,  22f,  24f,  24f,  22f),
    floatArrayOf(15f,  17f,  20f,  22f,  24f,  26f,  26f,  24f),
    floatArrayOf(14f,  16f,  19f,  21f,  23f,  25f,  25f,  22f),
)

private val TABS = listOf("Fuel Map", "Ignition", "Boost", "AFR Live", "Knock")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineTuningScreen(onBack: () -> Unit) {
    var selectedTab    by remember { mutableIntStateOf(0) }
    var activeCell     by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var fuelMap        by remember { mutableStateOf(FUEL_MAP_BASE.map { it.toMutableList() }.toMutableList()) }
    var timingMap      by remember { mutableStateOf(TIMING_MAP_BASE.map { it.toMutableList() }.toMutableList()) }
    var boostTarget    by remember { mutableFloatStateOf(8f) }
    var wastegateTarget by remember { mutableFloatStateOf(6f) }
    var liveAfr        by remember { mutableFloatStateOf(14.3f) }
    var liveKnock      by remember { mutableFloatStateOf(0f) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Engine Tuning", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Warning banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FtdWarning.copy(alpha = 0.12f))
                    .border(0.dp, Color.Transparent)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.Warning, null, tint = FtdWarning, modifier = Modifier.size(14.dp))
                Text(
                    "Reference mode only — maps shown are illustrative targets. Never flash ECU without dyno validation.",
                    style = MaterialTheme.typography.labelSmall.copy(color = FtdWarning, lineHeight = 13.sp),
                )
            }

            TabRow(
                selectedTabIndex    = selectedTab,
                containerColor      = MaterialTheme.colorScheme.background,
                contentColor        = FtdAmber,
                indicator           = { tabPositions ->
                    SecondaryIndicator(Modifier.tabIndicatorOffset(tabPositions[selectedTab]), color = FtdAmber)
                },
            ) {
                TABS.forEachIndexed { i, title ->
                    Tab(
                        selected = selectedTab == i,
                        onClick  = { selectedTab = i },
                        text     = { Text(title, fontSize = 11.sp, fontWeight = if (selectedTab == i) FontWeight.Bold else FontWeight.Normal) },
                        selectedContentColor   = FtdAmber,
                        unselectedContentColor = FtdMutedText,
                    )
                }
            }

            when (selectedTab) {
                0 -> FuelMapTab(fuelMap, activeCell) { r, c -> activeCell = r to c }
                1 -> TimingMapTab(timingMap, activeCell) { r, c -> activeCell = r to c }
                2 -> BoostTab(boostTarget, wastegateTarget, { boostTarget = it }, { wastegateTarget = it })
                3 -> AfrLiveTab(liveAfr)
                4 -> KnockTab(liveKnock)
            }
        }
    }
}

@Composable
private fun FuelMapTab(
    map: List<List<Float>>,
    activeCell: Pair<Int, Int>?,
    onCellClick: (Int, Int) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionHeader("Air-Fuel Ratio Targets (λ / AFR)", Icons.Filled.LocalGasStation)
        }
        item {
            MapLegend()
        }
        item {
            // RPM header row
            Column {
                Row(Modifier.fillMaxWidth()) {
                    Box(Modifier.width(36.dp)) // load label space
                    RPM_COLS.forEach { rpm ->
                        Text(
                            "${rpm / 1000}k",
                            style    = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontWeight = FontWeight.Bold, fontSize = 9.sp),
                            modifier = Modifier.weight(1f).padding(start = 2.dp),
                        )
                    }
                }
                map.forEachIndexed { rowIdx, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${LOAD_ROWS[rowIdx]}%",
                            style    = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontSize = 9.sp),
                            modifier = Modifier.width(36.dp),
                        )
                        row.forEachIndexed { colIdx, value ->
                            val isActive = activeCell == rowIdx to colIdx
                            val fraction = ((value - 11f) / (15f - 11f)).coerceIn(0f, 1f)
                            // lean = green, rich = deep red
                            val cellColor = lerp(Color(0xFF1A3A1A), Color(0xFF3A1A1A), 1f - fraction)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
                                    .padding(1.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (isActive) FtdAmber else cellColor)
                                    .border(
                                        1.dp,
                                        if (isActive) FtdAmber else FtdNavyBorder.copy(alpha = 0.3f),
                                        RoundedCornerShape(3.dp)
                                    )
                                    .clickable { onCellClick(rowIdx, colIdx) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "%.1f".format(value),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color      = if (isActive) Color.Black else Color.White,
                                        fontSize   = 8.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            InfoCard("Stoichiometric AFR for gasoline is 14.7:1. Rich mixtures (lower AFR) increase power under high load but increase fuel consumption and emissions. Values below 11.5 risk catalyst damage.")
        }
    }
}

@Composable
private fun TimingMapTab(
    map: List<List<Float>>,
    activeCell: Pair<Int, Int>?,
    onCellClick: (Int, Int) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionHeader("Ignition Timing Advance (° BTDC)", Icons.Filled.Bolt) }
        item {
            Column {
                Row(Modifier.fillMaxWidth()) {
                    Box(Modifier.width(36.dp))
                    RPM_COLS.forEach { rpm ->
                        Text(
                            "${rpm / 1000}k",
                            style    = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontWeight = FontWeight.Bold, fontSize = 9.sp),
                            modifier = Modifier.weight(1f).padding(start = 2.dp),
                        )
                    }
                }
                map.forEachIndexed { rowIdx, row ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${LOAD_ROWS[rowIdx]}%",
                            style    = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontSize = 9.sp),
                            modifier = Modifier.width(36.dp),
                        )
                        row.forEachIndexed { colIdx, value ->
                            val isActive  = activeCell == rowIdx to colIdx
                            val fraction  = ((value - 8f) / (26f - 8f)).coerceIn(0f, 1f)
                            val cellColor = lerp(Color(0xFF1A1A3A), Color(0xFF3A2A00), fraction)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
                                    .padding(1.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (isActive) FtdAmber else cellColor)
                                    .border(1.dp, if (isActive) FtdAmber else FtdNavyBorder.copy(alpha = 0.3f), RoundedCornerShape(3.dp))
                                    .clickable { onCellClick(rowIdx, colIdx) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "%.0f°".format(value),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color      = if (isActive) Color.Black else Color.White,
                                        fontSize   = 8.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            InfoCard("More advance = more power up to the knock threshold. MBT (Maximum Brake Torque) timing varies by octane — higher octane allows more advance. Knock-limited engines pull timing automatically via knock sensor feedback.")
        }
    }
}

@Composable
private fun BoostTab(
    boostTarget: Float, wastegateTarget: Float,
    onBoostChange: (Float) -> Unit, onWastegateChange: (Float) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SectionHeader("Boost / Wastegate Control", Icons.Filled.Speed) }

        item {
            TuningSliderCard(
                label    = "Boost Target",
                value    = boostTarget,
                unit     = "PSI",
                minVal   = 0f,
                maxVal   = 25f,
                warnVal  = 18f,
                onValueChange = onBoostChange,
            )
        }
        item {
            TuningSliderCard(
                label    = "Wastegate Duty Cycle",
                value    = wastegateTarget,
                unit     = "PSI (spring equiv.)",
                minVal   = 0f,
                maxVal   = 20f,
                warnVal  = 15f,
                onValueChange = onWastegateChange,
            )
        }

        item {
            Card(
                colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                shape    = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Boost Reference", style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold))
                    HorizontalDivider(color = FtdNavyBorder)
                    listOf(
                        "Stock turbo (small displacement)" to "8–12 PSI",
                        "Stage 1 tune (same turbo)" to "13–16 PSI",
                        "Upgraded FMIC + Stage 2" to "17–20 PSI",
                        "Built engine + large turbo" to "22–28 PSI",
                        "Typical wastegate spring" to "5–10 PSI",
                    ).forEach { (label, value) ->
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text(label, style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText))
                            Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                        }
                    }
                }
            }
        }

        item {
            InfoCard("All values are reference targets. Actual boost is controlled by the boost controller and monitored via MAP sensor PID 010B. Never exceed your turbocharger's mechanical limits or your engine's safe pressure threshold.")
        }
    }
}

@Composable
private fun AfrLiveTab(liveAfr: Float) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SectionHeader("Live AFR Monitor", Icons.Filled.LocalGasStation) }
        item {
            Card(
                colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                shape    = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
            ) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val afrColor = when {
                        liveAfr < 12.5f -> FtdError
                        liveAfr < 13.5f -> FtdWarning
                        liveAfr in 14.4f..14.8f -> FtdSuccess
                        liveAfr > 15.5f -> FtdError
                        else -> FtdInfo
                    }
                    Text(
                        "%.2f : 1".format(liveAfr),
                        style = MaterialTheme.typography.headlineLarge.copy(color = afrColor, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        when {
                            liveAfr < 12.0f -> "DANGEROUSLY RICH — risk of fouling and catalyst damage"
                            liveAfr < 13.5f -> "Rich — building power, elevated emissions"
                            liveAfr in 14.4f..14.8f -> "Stoichiometric — optimal efficiency"
                            liveAfr > 15.5f -> "LEAN — risk of detonation and engine damage"
                            else -> "Slightly lean — acceptable at light load"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = afrColor),
                    )
                    Spacer(Modifier.height(4.dp))
                    val fraction = ((liveAfr - 10f) / (17f - 10f)).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress         = { fraction },
                        modifier         = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color            = afrColor,
                        trackColor       = FtdNavyElevated,
                    )
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Text("10:1 Rich", style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 9.sp))
                        Text("14.7 Stoich", style = MaterialTheme.typography.labelSmall.copy(color = FtdSuccess, fontSize = 9.sp))
                        Text("17:1 Lean", style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 9.sp))
                    }
                }
            }
        }
        item {
            Card(
                colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                shape    = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("AFR Reference", style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold))
                    HorizontalDivider(color = FtdNavyBorder)
                    listOf(
                        "10.5–11.5" to "Full power (forced induction, race)",
                        "12.0–13.0" to "WOT power (naturally aspirated)",
                        "13.0–14.0" to "Performance cruise",
                        "14.7"      to "Stoichiometric (OEM cruise/idle)",
                        "15.0–16.0" to "Lean cruise / economy mode",
                        "> 16.5"    to "Detonation risk — investigate immediately",
                    ).forEach { (range, meaning) ->
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text(range, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = FtdInfo), modifier = Modifier.width(80.dp))
                            Text(meaning, style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KnockTab(knockLevel: Float) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SectionHeader("Knock / Detonation Monitor", Icons.Filled.Thermostat) }
        item {
            Card(
                colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                shape    = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
            ) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val knockColor = when {
                        knockLevel > 7f -> FtdError
                        knockLevel > 3f -> FtdWarning
                        else -> FtdSuccess
                    }
                    Text(
                        "%.1f".format(knockLevel),
                        style = MaterialTheme.typography.headlineLarge.copy(color = knockColor, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                    )
                    Text("Knock Intensity Level", style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText))
                    LinearProgressIndicator(
                        progress   = { (knockLevel / 10f).coerceIn(0f, 1f) },
                        modifier   = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                        color      = knockColor,
                        trackColor = FtdNavyElevated,
                    )
                    Text(
                        when {
                            knockLevel > 7f -> "CRITICAL — Pull timing immediately, check octane and cooling"
                            knockLevel > 3f -> "Moderate knock — PCM is retarding timing to compensate"
                            else -> "No knock detected — timing is optimal"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = knockColor),
                    )
                }
            }
        }
        item {
            InfoCard("Knock is caused by uncontrolled autoignition of the air-fuel charge before the spark event. Prolonged knock causes piston damage, head gasket failure, and bearing wear. If persistent knock is detected, reduce boost, increase octane, or check coolant temperature.")
        }
        item {
            Card(
                colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                shape    = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Common Knock Causes", style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold))
                    HorizontalDivider(color = FtdNavyBorder)
                    listOf(
                        "Low octane fuel" to "Use 91+ or premium as specified",
                        "Over-advanced timing" to "Pull timing 2° increments until knock stops",
                        "High intake temps (IAT)" to "Improve intercooling or add heat soak protection",
                        "Lean AFR under load" to "Richen map cells above 60% load",
                        "Excessive boost" to "Reduce boost target by 2–3 PSI",
                        "Carbon deposits" to "Top-end cleaning, walnut blast",
                    ).forEach { (cause, fix) ->
                        Column {
                            Text("• $cause", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                            Text("  → $fix", style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TuningSliderCard(
    label: String,
    value: Float,
    unit: String,
    minVal: Float,
    maxVal: Float,
    warnVal: Float,
    onValueChange: (Float) -> Unit,
) {
    val color = if (value > warnVal) FtdWarning else FtdAmber
    Card(
        colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape    = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
        border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                Text("%.1f $unit".format(value), style = MaterialTheme.typography.bodySmall.copy(color = color, fontFamily = FontFamily.Monospace))
            }
            Slider(
                value         = value,
                onValueChange = onValueChange,
                valueRange    = minVal..maxVal,
                colors        = SliderDefaults.colors(
                    thumbColor       = color,
                    activeTrackColor = color,
                    inactiveTrackColor = FtdNavyElevated,
                ),
            )
            if (value > warnVal) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.Warning, null, tint = FtdWarning, modifier = Modifier.size(12.dp))
                    Text("Above typical safe threshold", style = MaterialTheme.typography.labelSmall.copy(color = FtdWarning))
                }
            }
        }
    }
}

@Composable
private fun MapLegend() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Legend:", style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText))
        listOf(
            "Rich" to Color(0xFF3A1A1A),
            "Stoich" to Color(0xFF2A2A1A),
            "Lean" to Color(0xFF1A3A1A),
        ).forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(color))
                Text(label, style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 9.sp))
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = FtdAmber, modifier = Modifier.size(16.dp))
        Text(title, style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp))
    }
}

@Composable
private fun InfoCard(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(FtdInfo.copy(alpha = 0.08f))
            .border(1.dp, FtdInfo.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.Bolt, null, tint = FtdInfo, modifier = Modifier.size(13.dp))
        Text(text, style = MaterialTheme.typography.labelSmall.copy(color = FtdInfo, lineHeight = 14.sp))
    }
}
