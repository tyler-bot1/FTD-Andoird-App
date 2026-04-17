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
            Spacer(Modifier.height(8.dp))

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

            val chartSeries = remember(frameHistory, selectedPids) {
                selectedPids.mapNotNull { key ->
                    val pid = ALL_PIDS.find { it.key == key } ?: return@mapNotNull null
                    ChartSeries(
                        label = pid.label,
                        unit = pid.unit,
                        color = PID_COLORS[key] ?: FtdAmber,
                        values = frameHistory.map { pid.extractor(it) },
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
                    if (selectedPids.isEmpty()) "Select a PID above to display chart"
                    else "Collecting data…",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }
    }
}
