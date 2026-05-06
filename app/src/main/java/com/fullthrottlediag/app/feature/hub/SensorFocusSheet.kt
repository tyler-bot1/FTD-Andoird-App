package com.fullthrottlediag.app.feature.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.ui.components.ChartSeries
import com.fullthrottlediag.app.ui.components.FtdLineChart
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdHudTileUnit
import com.fullthrottlediag.app.ui.theme.FtdHudTileValue
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSparkline

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SensorFocusSheet(
    pidKey: String,
    frameHistory: List<ObdFrame>,
    aiSummary: AiSummaryState,
    onDismiss: () -> Unit,
) {
    val pid = ALL_PIDS.find { it.key == pidKey } ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val unitSystem = com.fullthrottlediag.app.core.units.LocalUnitSystem.current
    fun convert(v: Double?) = com.fullthrottlediag.app.core.units.UnitFormatter.convert(
        value = v,
        sourceUnit = pid.unit,
        system = unitSystem,
        pressureKind = pid.pressureKind,
    )
    val displayUnit = convert(0.0).unit

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FtdGray950,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                pid.label,
                style = FtdHudTileLabel.copy(
                    color = FtdAmber,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                ),
            )
            Spacer(Modifier.height(4.dp))

            val currentValue = frameHistory.lastOrNull()?.let { convert(pid.extract(it)).value }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    currentValue?.let { formatFocusValue(it, pidKey) } ?: "--",
                    style = FtdHudTileValue.copy(color = FtdAmber, fontSize = 36.sp, lineHeight = 40.sp),
                )
                Text(
                    displayUnit,
                    style = FtdHudTileUnit.copy(color = FtdGray400, fontSize = 14.sp),
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            Spacer(Modifier.height(16.dp))

            val chartValues = remember(frameHistory, pidKey, unitSystem) {
                frameHistory.map { convert(pid.extract(it)).value }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                border = BorderStroke(1.dp, FtdBorder),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "HISTORICAL DATA",
                        style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                    )
                    Spacer(Modifier.height(8.dp))
                    if (chartValues.size >= 2) {
                        FtdLineChart(
                            series = listOf(
                                ChartSeries(
                                    label = pid.label,
                                    unit = displayUnit,
                                    color = FtdSparkline,
                                    values = chartValues,
                                    yHint = pid.yHint,
                                ),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            chartHeight = 280.dp,
                            showLegend = true,
                            showAxes = true,
                            showStats = true,
                        )
                    } else {
                        Text(
                            "Collecting data…",
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                border = BorderStroke(1.dp, FtdBorder),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "AI COMMENTARY",
                        style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                    )
                    Spacer(Modifier.height(6.dp))
                    when (aiSummary) {
                        is AiSummaryState.Ready -> {
                            val commentary = extractSensorCommentary(aiSummary.diagnosis, pid.label)
                            Text(
                                commentary,
                                style = FtdHudTileLabel.copy(color = FtdGray100, fontSize = 11.sp),
                            )
                        }
                        is AiSummaryState.Loading -> {
                            Text(
                                "Analyzing…",
                                style = FtdHudTileLabel.copy(color = FtdGray400),
                            )
                        }
                        else -> {
                            Text(
                                "Run AI analysis to get commentary on this sensor",
                                style = FtdHudTileLabel.copy(color = FtdGray400),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            if (frameHistory.isNotEmpty()) {
                val nonNull = chartValues.filterNotNull()
                if (nonNull.isNotEmpty()) {
                    StatsRow(
                        min = nonNull.min(),
                        max = nonNull.max(),
                        avg = nonNull.average(),
                        current = nonNull.last(),
                        unit = displayUnit,
                    )
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun StatsRow(
    min: Double,
    max: Double,
    avg: Double,
    current: Double,
    unit: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StatItem("MIN", min, unit)
            StatItem("AVG", avg, unit)
            StatItem("MAX", max, unit)
            StatItem("NOW", current, unit)
        }
    }
}

@Composable
private fun StatItem(label: String, value: Double, unit: String) {
    Column {
        Text(
            label,
            style = FtdHudTileLabel.copy(color = FtdGray400, fontWeight = FontWeight.Bold),
        )
        Text(
            "%.1f".format(value),
            style = FtdHudTileValue.copy(color = FtdGray100, fontSize = 14.sp),
        )
        Text(unit, style = FtdHudTileUnit.copy(color = FtdGray400))
    }
}

private fun formatFocusValue(value: Double, key: String): String = when (key) {
    "rpm", "speed" -> value.toInt().toString()
    "o2" -> "%.3f".format(value)
    else -> "%.1f".format(value)
}

private fun extractSensorCommentary(
    diagnosis: com.fullthrottlediag.app.core.model.StructuredDiagnosis,
    sensorLabel: String,
): String {
    val markdown = diagnosis.rawMarkdown ?: diagnosis.summary
    val label = sensorLabel.lowercase()
    val lines = markdown.lines()
    val relevant = lines.filter { it.lowercase().contains(label) }
    return if (relevant.isNotEmpty()) {
        relevant.joinToString("\n") { it.trim() }
    } else {
        diagnosis.summary.ifBlank { "No specific commentary for $sensorLabel in the current analysis." }
    }
}
