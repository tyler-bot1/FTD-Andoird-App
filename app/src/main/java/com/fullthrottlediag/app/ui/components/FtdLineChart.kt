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
import androidx.compose.runtime.remember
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
    /**
     * Optional engineering Y-axis hint (e.g. 0..100 for percentages, 0..8000 for RPM).
     * When the live min/max range is collapsed (idle vehicle, identical samples,
     * sensor returning a constant), the chart expands to at least this range so the
     * trace is centered with meaningful tick labels instead of pinned to the
     * bottom of the plot at 0.00.
     */
    val yHint: ClosedFloatingPointRange<Double>? = null,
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
    timestamps: List<Long>? = null,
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

    val singleSeries = series.size == 1

    val axisLabelStyle = MaterialTheme.typography.labelSmall
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f)
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    val primarySeries = series.firstOrNull { s -> s.values.any { it != null } } ?: series.first()
    val primaryNonNull = primarySeries.values.filterNotNull()

    val xLabels: List<String> = remember(timestamps, maxLen) {
        buildXAxisLabels(timestamps, maxLen)
    }
    val yAxisWidth = if (singleSeries) 56.dp else 4.dp

    // Single-series: shared scale with Y-axis labels.
    // Multi-series: each line uses its own 0–1 normalised scale so a
    // 12–14 V voltage line doesn't flatten against a 0–3000 RPM line.
    val yMin: Double
    val yMax: Double
    val yRange: Double
    val yTicks: List<Double>
    if (singleSeries) {
        val rawMin = allNonNull.min()
        val rawMax = allNonNull.max()
        val rawRange = rawMax - rawMin
        val hint = primarySeries.yHint
        // If the live trace is flat (e.g. idle throttle pinned at 0%), expand to
        // the descriptor's engineering hint so the line doesn't visually weld to
        // the bottom of the plot with all ticks reading 0.00.
        if (hint != null && rawRange < (hint.endInclusive - hint.start) * 0.05) {
            yMin = minOf(rawMin, hint.start)
            yMax = maxOf(rawMax, hint.endInclusive)
        } else {
            yMin = rawMin
            yMax = rawMax
        }
        yRange = (yMax - yMin).coerceAtLeast(0.01)
        yTicks = List(5) { i -> yMax - (yRange * i / 4.0) }
    } else {
        yMin = 0.0
        yMax = 1.0
        yRange = 1.0
        yTicks = emptyList()
    }

    val unitSuffix = if (singleSeries) " ${primarySeries.unit}" else ""
    val yAxisLabel = if (singleSeries) "${primarySeries.label} (${primarySeries.unit})"
                     else series.joinToString(" / ") { "${it.label} (${it.unit})" }.ifBlank { "Value" }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight),
            verticalAlignment = Alignment.Top,
        ) {
            if (singleSeries) {
                Column(
                    modifier = Modifier
                        .width(yAxisWidth)
                        .fillMaxHeight()
                        .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    yTicks.forEach { yVal ->
                        Text(
                            "${formatValue(yVal)}$unitSuffix",
                            style = axisLabelStyle,
                            color = axisColor,
                            maxLines = 1,
                        )
                    }
                }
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

                    if (singleSeries) {
                        yTicks.forEach { yVal ->
                            val y = padTop + usableH * (1.0 - (yVal - yMin) / yRange).toFloat()
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1f,
                            )
                        }
                    } else {
                        for (i in 0..4) {
                            val y = padTop + usableH * i / 4f
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1f,
                            )
                        }
                    }
                    val verticalSegments = (xLabels.size - 1).coerceAtLeast(1)
                    for (i in 0..verticalSegments) {
                        val x = w * i / verticalSegments
                        drawLine(
                            color = gridColor.copy(alpha = 0.6f),
                            start = Offset(x, padTop),
                            end = Offset(x, size.height - padBottom),
                            strokeWidth = 1f,
                        )
                    }

                    if (singleSeries) {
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
                    } else {
                        series.forEach { s -> drawSeriesIndependentScale(s) }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    xLabels.forEach { label ->
                        Text(
                            label,
                            style = axisLabelStyle,
                            color = axisColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                yAxisLabel,
                style = axisLabelStyle,
                color = axisColor.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = yAxisWidth),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (timestamps != null) "Time" else "Sample",
                style = axisLabelStyle,
                color = axisColor.copy(alpha = 0.7f),
                maxLines = 1,
            )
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
                    val nonNull = s.values.filterNotNull()
                    val last = nonNull.lastOrNull()
                    if (last != null) {
                        val minS = nonNull.min()
                        val maxS = nonNull.max()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Canvas(Modifier.size(8.dp)) {
                                drawCircle(color = s.color, radius = size.minDimension / 2)
                            }
                            Spacer(Modifier.width(4.dp))
                            val rangeHint = if (!singleSeries) " [${formatValue(minS)}–${formatValue(maxS)}]" else ""
                            Text(
                                "${s.label}: ${formatValue(last)} ${s.unit}$rangeHint",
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
    var prevNonNull: Double? = null
    points.forEachIndexed { i, value ->
        if (value == null) {
            val nextNonNull = if (i + 1 < points.size) points[i + 1] else null
            if (prevNonNull != null && nextNonNull != null && started) {
                val x = paddingStart + i * stepX
                val bridged = prevNonNull!!
                val y = paddingTop + usableHeight * (1.0 - (bridged - yMin) / range).toFloat()
                path.lineTo(x, y)
            } else {
                started = false
            }
            return@forEachIndexed
        }
        prevNonNull = value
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

    val rawMin = nonNull.min()
    val rawMax = nonNull.max()
    val rawRange = rawMax - rawMin
    val hint = series.yHint
    val minVal: Double
    val maxVal: Double
    if (hint != null && rawRange < (hint.endInclusive - hint.start) * 0.05) {
        minVal = minOf(rawMin, hint.start)
        maxVal = maxOf(rawMax, hint.endInclusive)
    } else {
        minVal = rawMin
        maxVal = rawMax
    }
    val range = (maxVal - minVal).coerceAtLeast(0.01)

    val paddingTop = 8f
    val paddingBottom = 8f
    val usableHeight = size.height - paddingTop - paddingBottom

    val stepX = size.width / (points.size - 1).coerceAtLeast(1)

    val path = Path()
    var started = false
    var prevNonNull: Double? = null

    points.forEachIndexed { i, value ->
        if (value == null) {
            val nextNonNull = if (i + 1 < points.size) points[i + 1] else null
            if (prevNonNull != null && nextNonNull != null && started) {
                val x = i * stepX
                val bridged = prevNonNull!!
                val y = paddingTop + usableHeight * (1.0 - (bridged - minVal) / range).toFloat()
                path.lineTo(x, y)
            } else {
                started = false
            }
            return@forEachIndexed
        }
        prevNonNull = value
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

/**
 * Build evenly-spaced X-axis tick labels.
 * - When [timestamps] is provided, returns 5 timestamp labels (HH:mm:ss) sampled across the series,
 *   or HH:mm:ss.S for very short ranges.
 * - When timestamps are absent, returns ["1", "n/4", "n/2", "3n/4", "n"] sample-index labels.
 */
private fun buildXAxisLabels(timestamps: List<Long>?, sampleCount: Int): List<String> {
    val ticks = 5
    if (timestamps == null || timestamps.size < 2) {
        if (sampleCount < 2) return emptyList()
        return List(ticks) { i ->
            val idx = ((sampleCount - 1).toLong() * i / (ticks - 1)).toInt() + 1
            idx.toString()
        }
    }
    val first = timestamps.first()
    val last = timestamps.last()
    val spanMs = (last - first).coerceAtLeast(1L)
    val pattern = if (spanMs < 10_000L) "HH:mm:ss.S" else "HH:mm:ss"
    val fmt = java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault())
    return List(ticks) { i ->
        val t = first + spanMs * i / (ticks - 1)
        fmt.format(java.util.Date(t))
    }
}
