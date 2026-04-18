package com.fullthrottlediag.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class ChartSeries(
    val label: String,
    val unit: String,
    val color: Color,
    val values: List<Double?>,
)

/**
 * Multi-series line chart. Index-based X axis.
 *
 * When [showAxes] is true (default for full chart cards): Y-axis labels (min/mid/max), horizontal grid,
 * X labels (oldest / mid / now), optional [showStats] row for the primary series.
 * When [showAxes] is false: compact sparkline (no axes), each series keeps its own vertical scale.
 */
@Composable
fun FtdLineChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
    showLegend: Boolean = true,
    showAxes: Boolean = true,
    showStats: Boolean = false,
    chartHeight: Dp = 200.dp,
) {
    if (series.all { s -> s.values.all { it == null } }) return

    if (!showAxes) {
        SparklineChart(
            series = series,
            modifier = modifier,
            showLegend = showLegend,
            chartHeight = chartHeight,
        )
        return
    }

    val maxLen = series.maxOfOrNull { it.values.size } ?: 0
    if (maxLen < 2) return

    val allNonNull = series.flatMap { s -> s.values.mapNotNull { v -> v } }
    if (allNonNull.isEmpty()) return

    val yMin = allNonNull.min()
    val yMax = allNonNull.max()
    val yRange = (yMax - yMin).coerceAtLeast(0.01)
    val yMid = (yMin + yMax) / 2.0

    val axisLabelStyle = MaterialTheme.typography.labelSmall
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    val primarySeries = series.firstOrNull { s -> s.values.any { it != null } } ?: series.first()
    val primaryNonNull = primarySeries.values.filterNotNull()

    val yAxisLabel = if (series.size == 1) "${primarySeries.label} (${primarySeries.unit})"
                     else series.joinToString(" / ") { it.unit }.ifBlank { "Value" }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight()
                    .padding(end = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(formatValue(yMax), style = axisLabelStyle, color = axisColor, maxLines = 1)
                Text(formatValue(yMid), style = axisLabelStyle, color = axisColor, maxLines = 1)
                Text(formatValue(yMin), style = axisLabelStyle, color = axisColor, maxLines = 1)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    val padTop = 8f
                    val padBottom = 8f
                    val usableH = size.height - padTop - padBottom
                    val w = size.width

                    listOf(yMax, yMid, yMin).forEach { yVal ->
                        val y = padTop + usableH * (1.0 - (yVal - yMin) / yRange).toFloat()
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f,
                        )
                    }

                    series.forEach { s ->
                        drawSeriesSharedScale(
                            series = s,
                            yMin = yMin,
                            yMax = yMax,
                            paddingTop = padTop,
                            paddingBottom = padBottom,
                            paddingStart = 0f,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Oldest", style = axisLabelStyle, color = axisColor)
                    Text("Time →", style = axisLabelStyle, color = axisColor.copy(alpha = 0.6f))
                    Text("Now", style = axisLabelStyle, color = axisColor)
                }
            }
        }
        // Y-axis unit label
        Text(
            yAxisLabel,
            style = axisLabelStyle,
            color = axisColor.copy(alpha = 0.6f),
            modifier = Modifier.padding(start = 44.dp, top = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (showLegend) {
            Spacer(Modifier.height(8.dp))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                series.forEach { s ->
                    val last = s.values.lastOrNull { it != null }
                    if (last != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Canvas(Modifier.size(8.dp)) {
                                drawCircle(color = s.color, radius = size.minDimension / 2)
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "${s.label}: ${formatValue(last)} ${s.unit}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (showStats && primaryNonNull.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            val minV = primaryNonNull.min()
            val maxV = primaryNonNull.max()
            val avg = primaryNonNull.average()
            val now = primaryNonNull.last()
            val statStyle = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("MIN ${formatValue(minV)}", style = statStyle)
                Text("AVG ${formatValue(avg)}", style = statStyle)
                Text("MAX ${formatValue(maxV)}", style = statStyle)
                Text("NOW ${formatValue(now)}", style = statStyle)
            }
        }
    }
}

@Composable
private fun SparklineChart(
    series: List<ChartSeries>,
    modifier: Modifier,
    showLegend: Boolean,
    chartHeight: Dp,
) {
    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
        ) {
            series.forEach { s -> drawSeriesIndependentScale(s) }
        }
        if (showLegend) {
            Spacer(Modifier.height(8.dp))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                series.forEach { s ->
                    val last = s.values.lastOrNull { it != null }
                    if (last != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Canvas(Modifier.size(8.dp)) {
                                drawCircle(color = s.color, radius = size.minDimension / 2)
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "${s.label}: ${formatValue(last)} ${s.unit}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawSeriesSharedScale(
    series: ChartSeries,
    yMin: Double,
    yMax: Double,
    paddingTop: Float,
    paddingBottom: Float,
    paddingStart: Float,
) {
    val points = series.values
    if (points.size < 2) return
    val nonNull = points.filterNotNull()
    if (nonNull.isEmpty()) return

    val range = (yMax - yMin).coerceAtLeast(0.01)
    val usableHeight = size.height - paddingTop - paddingBottom
    val usableWidth = size.width - paddingStart
    val stepX = usableWidth / (points.size - 1).coerceAtLeast(1)

    val path = Path()
    var started = false
    points.forEachIndexed { i, value ->
        if (value == null) {
            started = false
            return@forEachIndexed
        }
        val x = paddingStart + i * stepX
        val y = paddingTop + usableHeight * (1.0 - (value - yMin) / range).toFloat()
        if (!started) {
            path.moveTo(x, y)
            started = true
        } else {
            path.lineTo(x, y)
        }
    }
    drawPath(
        path = path,
        color = series.color,
        style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawSeriesIndependentScale(series: ChartSeries) {
    val points = series.values
    if (points.size < 2) return

    val nonNull = points.filterNotNull()
    if (nonNull.isEmpty()) return

    val minVal = nonNull.min()
    val maxVal = nonNull.max()
    val range = (maxVal - minVal).coerceAtLeast(0.01)

    val paddingTop = 8f
    val paddingBottom = 8f
    val usableHeight = size.height - paddingTop - paddingBottom

    val stepX = size.width / (points.size - 1).coerceAtLeast(1)

    val path = Path()
    var started = false

    points.forEachIndexed { i, value ->
        if (value == null) {
            started = false
            return@forEachIndexed
        }
        val x = i * stepX
        val y = paddingTop + usableHeight * (1.0 - (value - minVal) / range).toFloat()
        if (!started) {
            path.moveTo(x, y)
            started = true
        } else {
            path.lineTo(x, y)
        }
    }

    drawPath(
        path = path,
        color = series.color,
        style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun formatValue(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(v)
