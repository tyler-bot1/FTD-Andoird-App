package com.fullthrottlediag.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.fullthrottlediag.app.ui.theme.FtdGray950

@Composable
fun FtdGridBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FtdGray950),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val spacingPx = 28f
            val dotRadius = 1.0f
            val dotColor  = Color(0xFF1A3A5C).copy(alpha = 0.35f)

            var x = 0f
            while (x <= size.width) {
                var y = 0f
                while (y <= size.height) {
                    drawCircle(
                        color  = dotColor,
                        radius = dotRadius,
                        center = Offset(x, y),
                    )
                    y += spacingPx
                }
                x += spacingPx
            }
        }
        content()
    }
}
