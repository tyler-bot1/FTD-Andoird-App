package com.fullthrottlediag.app.feature.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.ui.components.ChartSeries
import com.fullthrottlediag.app.ui.components.FtdLineChart
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdHudTileUnit
import com.fullthrottlediag.app.ui.theme.FtdHudTileValue
import com.fullthrottlediag.app.ui.theme.FtdSparkline

val SYMPTOM_PID_PRIORITY: Map<String, List<String>> = mapOf(
    "no start" to listOf("rpm", "voltage", "fuelTrim", "coolant"),
    "rough idle" to listOf("rpm", "fuelTrim", "maf", "map", "o2", "throttle"),
    "misfire" to listOf("rpm", "fuelTrim", "o2", "timing", "maf"),
    "stalling" to listOf("rpm", "throttle", "maf", "fuelTrim", "voltage"),
    "poor fuel economy" to listOf("fuelTrim", "o2", "maf", "load", "coolant"),
    "overheating" to listOf("coolant", "rpm", "load", "speed"),
    "reduced power" to listOf("load", "throttle", "maf", "map", "rpm", "timing"),
    "check engine light" to listOf("fuelTrim", "o2", "maf", "coolant", "rpm"),
    "electrical issue" to listOf("voltage", "rpm"),
    "battery/charging" to listOf("voltage", "rpm", "load"),
    "lean" to listOf("fuelTrim", "o2", "maf", "map", "rpm"),
    "rich" to listOf("fuelTrim", "o2", "maf", "coolant"),
    "p0171" to listOf("fuelTrim", "maf", "o2", "map", "rpm", "throttle"),
    "p0174" to listOf("fuelTrim", "maf", "o2", "map", "rpm"),
    "p0300" to listOf("rpm", "fuelTrim", "o2", "timing", "maf"),
    "p0420" to listOf("o2", "fuelTrim", "coolant", "rpm"),
    "p0128" to listOf("coolant", "rpm", "intake"),
    "p0442" to listOf("fuelTrim", "rpm"),
)

@Composable
fun LiveDiagnosticGrid(
    frame: ObdFrame?,
    frameHistory: List<ObdFrame>,
    onPidTap: (String) -> Unit,
    modifier: Modifier = Modifier,
    priorityHints: List<String> = emptyList(),
) {
    val unitSystem = com.fullthrottlediag.app.core.units.LocalUnitSystem.current
    val tiles = remember(frame, priorityHints, unitSystem) {
        val baseTiles = ALL_PIDS.mapNotNull { pid ->
            val raw = frame?.let { pid.extract(it) } ?: return@mapNotNull null
            val display = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
                value = raw,
                sourceUnit = pid.unit,
                system = unitSystem,
                pressureKind = pid.pressureKind,
            )
            PidTileData(
                key = pid.key,
                label = pid.label,
                unit = display.unit,
                value = formatPidValue(display.value ?: raw, pid.key),
                yHint = pid.yHint,
                extractor = { historicalFrame ->
                    pid.extract(historicalFrame)?.let { v ->
                        com.fullthrottlediag.app.core.units.UnitFormatter.convert(
                            value = v,
                            sourceUnit = pid.unit,
                            system = unitSystem,
                            pressureKind = pid.pressureKind,
                        ).value
                    }
                },
            )
        }

        if (priorityHints.isEmpty()) return@remember baseTiles

        val priorityPids = mutableSetOf<String>()
        for (hint in priorityHints) {
            val key = hint.lowercase().trim()
            SYMPTOM_PID_PRIORITY[key]?.let { priorityPids.addAll(it) }
        }
        if (priorityPids.isEmpty()) return@remember baseTiles

        baseTiles.sortedByDescending { it.key in priorityPids }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(tiles, key = { it.key }) { tile ->
            CompactPidCard(
                tile = tile,
                frameHistory = frameHistory,
                onClick = { onPidTap(tile.key) },
            )
        }
    }
}

@Composable
private fun CompactPidCard(
    tile: PidTileData,
    frameHistory: List<ObdFrame>,
    onClick: () -> Unit,
) {
    val sparkValues = remember(frameHistory, tile.key) {
        frameHistory.map { tile.extractor(it) }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                tile.label,
                style = FtdHudTileLabel.copy(color = FtdGray400),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                tile.value,
                style = FtdHudTileValue.copy(color = FtdAmber, fontSize = 18.sp, lineHeight = 22.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(tile.unit, style = FtdHudTileUnit.copy(color = FtdGray400))
            if (sparkValues.size >= 2) {
                Spacer(Modifier.height(2.dp))
                FtdLineChart(
                    series = listOf(
                        ChartSeries(
                            label = tile.label,
                            unit = tile.unit,
                            color = FtdSparkline,
                            values = sparkValues,
                            yHint = tile.yHint,
                        ),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    chartHeight = 28.dp,
                    showLegend = false,
                    showAxes = false,
                )
            }
        }
    }
}

private data class PidTileData(
    val key: String,
    val label: String,
    val unit: String,
    val value: String,
    val yHint: ClosedFloatingPointRange<Double>?,
    val extractor: (ObdFrame) -> Double?,
)

private fun formatPidValue(value: Double, key: String): String = when (key) {
    "rpm", "speed" -> value.toInt().toString()
    "o2" -> "%.2f".format(value)
    else -> "%.1f".format(value)
}
