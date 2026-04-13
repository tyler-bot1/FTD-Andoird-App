package com.fullthrottlediag.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class ChartSeries(
    val label: String,
    val unit: String,
    val color: Color,
    val values: List<Double?>,
)

/**
 * Lightweight multi-series line chart using Compose Canvas.
 * Plots each [ChartSeries] across a shared X axis (index-based).
 * Each series is auto-scaled to its own min/max range.
 */
@Composable
fun FtdLineChart(
    series: List<ChartSeries>,
    modifier: Modifier = Modifier,
) {
    if (series.all { s -> s.values.all { it == null } }) return

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
        ) {
            series.forEach { s -> drawSeries(s) }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            series.forEach { s ->
                val last = s.values.lastOrNull { it != null }
                if (last != null) {
                    Canvas(Modifier.size(8.dp)) {
                        drawCircle(color = s.color, radius = size.minDimension / 2)
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${s.label}: ${formatValue(last)} ${s.unit}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    )
                    Spacer(Modifier.width(12.dp))
                }
            }
        }
    }
}

private fun DrawScope.drawSeries(series: ChartSeries) {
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
