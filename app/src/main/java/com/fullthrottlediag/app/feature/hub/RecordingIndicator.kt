package com.fullthrottlediag.app.feature.hub

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel

@Composable
fun RecordingIndicator(
    isRecording: Boolean,
    sampleCount: Int,
    readingCount: Int,
    modifier: Modifier = Modifier,
) {
    if (!isRecording && sampleCount == 0 && readingCount == 0) return

    val infiniteTransition = rememberInfiniteTransition(label = "rec_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(800),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "rec_dot",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(0.dp),
        color = if (isRecording) FtdError.copy(alpha = 0.15f) else FtdGray700.copy(alpha = 0.3f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isRecording) {
                    Canvas(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(pulseAlpha),
                    ) {
                        drawCircle(color = FtdError, radius = size.minDimension / 2)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "REC",
                        style = FtdHudTileLabel.copy(
                            color = FtdError,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                } else {
                    Text(
                        "STOPPED",
                        style = FtdHudTileLabel.copy(color = FtdGray400, fontWeight = FontWeight.Bold),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    "$readingCount readings",
                    style = FtdHudTileLabel.copy(
                        color = FtdGray100,
                        fontFamily = FontFamily.Monospace,
                    ),
                )
            }
            Text(
                "$sampleCount samples",
                style = FtdHudTileLabel.copy(
                    color = FtdGray400,
                    fontFamily = FontFamily.Monospace,
                ),
            )
        }
    }
}
