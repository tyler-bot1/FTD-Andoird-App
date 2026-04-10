package com.fullthrottlediag.app.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fullthrottlediag.app.ui.theme.FtdNavy

private const val GRID_STEP_DP = 40f
private const val GRID_OPACITY = 0.025f

/** Subtle grid + scan lines — mirrors web Layout grid / .sc-scan-lines-overlay. */
@Composable
fun FtdBackgroundLayer(content: @Composable BoxScope.() -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(FtdNavy)) {
        Canvas(Modifier.fillMaxSize()) {
            val step = GRID_STEP_DP.dp.toPx()
            val line = Color.White.copy(alpha = GRID_OPACITY)
            var x = 0f
            while (x <= size.width) {
                drawLine(line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }
        // Scan lines (very subtle)
        Canvas(Modifier.fillMaxSize()) {
            val h = 4.dp.toPx()
            var yy = 0f
            while (yy < size.height) {
                drawRect(Color.Black.copy(alpha = 0.08f), topLeft = Offset(0f, yy), size = Size(size.width, 2.dp.toPx()))
                yy += h
            }
        }
        content()
    }
}
