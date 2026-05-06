package com.fullthrottlediag.app.feature.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.ui.components.ChartSeries
import com.fullthrottlediag.app.ui.components.FtdLineChart
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdOrangeLight
import com.fullthrottlediag.app.ui.theme.FtdSparkline
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning

private val PID_COLORS = mapOf(
    "rpm" to FtdAmber,
    "speed" to FtdOrangeLight,
    "coolant" to FtdError,
    "load" to FtdInfo,
    "throttle" to FtdSuccess,
    "voltage" to FtdWarning,
    "o2" to FtdSparkline,
    "fuelTrim" to FtdOrange,
    "maf" to Color(0xFF8B5CF6),
    "intake" to Color(0xFF06B6D4),
    "map" to Color(0xFFEC4899),
    "timing" to Color(0xFF84CC16),
)

@Composable
fun InteractiveChartPanel(
    frameHistory: List<ObdFrame>,
    selectedPids: Set<String>,
    onTogglePid: (String) -> Unit,
    modifier: Modifier = Modifier,
    activeGroup: PidGroup = PidGroups.QUICK_TRIAGE,
    suggestedGroup: PidGroup? = null,
    onSelectGroup: (String) -> Unit = {},
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "LIVE CHART",
                style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(6.dp))

            // Phase 2: DTC-driven suggestion banner — appears only when the suggested
            // group differs from the active one, so taps on the chip clear it implicitly.
            if (suggestedGroup != null && suggestedGroup.key != activeGroup.key) {
                SuggestionBanner(
                    suggestedGroup = suggestedGroup,
                    onApply = { onSelectGroup(suggestedGroup.key) },
                )
                Spacer(Modifier.height(8.dp))
            }

            // Phase 1: graph-group chip row — pre-grouped PID bundles techs use to chase
            // a specific symptom or DTC family. Greyed groups need OEM-enhanced PIDs
            // that ship in Phase 4; tapping them still applies whatever PIDs we have.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PidGroups.ALL.forEach { group ->
                    GroupChip(
                        group = group,
                        isActive = group.key == activeGroup.key,
                        onClick = { onSelectGroup(group.key) },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                activeGroup.description.ifBlank { "Select PIDs to graph." },
                style = FtdHudTileLabel.copy(color = FtdGray400),
            )

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ALL_PIDS.forEach { pid ->
                    val isSelected = pid.key in selectedPids
                    val chipColor = PID_COLORS[pid.key] ?: FtdAmber
                    FilterChip(
                        selected = isSelected,
                        onClick = { onTogglePid(pid.key) },
                        label = {
                            Text(
                                pid.label,
                                style = FtdHudTileLabel.copy(
                                    color = if (isSelected) chipColor else FtdGray400,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                ),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = FtdGray700.copy(alpha = 0.5f),
                            selectedContainerColor = chipColor.copy(alpha = 0.15f),
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            borderColor = FtdBorder,
                            selectedBorderColor = chipColor.copy(alpha = 0.5f),
                            enabled = true,
                            selected = isSelected,
                        ),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            val unitSystem = com.fullthrottlediag.app.core.units.LocalUnitSystem.current
            val chartSeries = remember(frameHistory, selectedPids, unitSystem) {
                selectedPids.mapNotNull { key ->
                    val pid = ALL_PIDS.find { it.key == key } ?: return@mapNotNull null
                    val convertedValues = frameHistory.map {
                        com.fullthrottlediag.app.core.units.UnitFormatter.convert(
                            value = pid.extract(it),
                            sourceUnit = pid.unit,
                            system = unitSystem,
                            pressureKind = pid.pressureKind,
                        ).value
                    }
                    val displayUnit = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
                        value = 0.0,
                        sourceUnit = pid.unit,
                        system = unitSystem,
                        pressureKind = pid.pressureKind,
                    ).unit
                    ChartSeries(
                        label = pid.label,
                        unit = displayUnit,
                        color = PID_COLORS[key] ?: FtdAmber,
                        values = convertedValues,
                        yHint = pid.yHint,
                    )
                }
            }

            if (chartSeries.isNotEmpty() && frameHistory.size >= 2) {
                FtdLineChart(
                    series = chartSeries,
                    modifier = Modifier.fillMaxWidth(),
                    chartHeight = 200.dp,
                    showLegend = true,
                    showAxes = chartSeries.size == 1,
                    showStats = chartSeries.size == 1,
                )
            } else {
                Text(
                    when {
                        selectedPids.isEmpty() && activeGroup.requiresOemData ->
                            "${activeGroup.label} needs OEM-enhanced PIDs (Phase 4) — tap another group."
                        selectedPids.isEmpty() ->
                            "Select a PID above to display chart"
                        else -> "Collecting data…"
                    },
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun GroupChip(
    group: PidGroup,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val baseColor = when (group.category) {
        GroupCategory.Fuel -> FtdOrange
        GroupCategory.Air -> FtdInfo
        GroupCategory.Combustion -> FtdAmber
        GroupCategory.Electrical -> FtdWarning
        GroupCategory.Mechanical -> FtdSparkline
        GroupCategory.Emissions -> FtdSuccess
        GroupCategory.Triage -> FtdOrangeLight
    }
    val tint = if (group.requiresOemData) baseColor.copy(alpha = 0.4f) else baseColor
    FilterChip(
        selected = isActive,
        onClick = onClick,
        label = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    group.label,
                    style = FtdHudTileLabel.copy(
                        color = if (isActive) tint else FtdGray400,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    ),
                )
                if (group.requiresOemData) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "OEM",
                        style = FtdHudTileLabel.copy(
                            color = FtdWarning.copy(alpha = 0.85f),
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = FtdGray700.copy(alpha = 0.5f),
            selectedContainerColor = tint.copy(alpha = 0.18f),
        ),
        border = FilterChipDefaults.filterChipBorder(
            borderColor = FtdBorder,
            selectedBorderColor = tint.copy(alpha = 0.6f),
            enabled = true,
            selected = isActive,
        ),
    )
}

@Composable
private fun SuggestionBanner(
    suggestedGroup: PidGroup,
    onApply: () -> Unit,
) {
    androidx.compose.material3.Surface(
        onClick = onApply,
        shape = RoundedCornerShape(6.dp),
        color = FtdAmber.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, FtdAmber.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "DTC suggests ${suggestedGroup.label}",
                style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f),
            )
            Text(
                "TAP TO LOAD",
                style = FtdHudTileLabel.copy(color = FtdGray100, fontWeight = FontWeight.Bold),
            )
        }
    }
}
