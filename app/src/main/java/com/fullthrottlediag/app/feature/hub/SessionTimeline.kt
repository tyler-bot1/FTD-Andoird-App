package com.fullthrottlediag.app.feature.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import java.text.DateFormat

@Composable
fun SessionTimeline(
    frameCount: Int,
    currentPosition: Int,
    isLive: Boolean,
    onSeek: (Int) -> Unit,
    onReturnToLive: () -> Unit,
    timestamps: List<Long>,
    modifier: Modifier = Modifier,
) {
    if (frameCount < 2) return

    val maxIdx = (frameCount - 1).toFloat()
    var sliderValue by remember { mutableFloatStateOf(maxIdx) }
    LaunchedEffect(isLive) {
        sliderValue = if (isLive) maxIdx else currentPosition.toFloat().coerceIn(0f, maxIdx)
    }
    if (isLive) sliderValue = maxIdx

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "SESSION TIMELINE",
                    style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isLive) {
                        IconButton(onClick = onReturnToLive) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "Return to live",
                                tint = FtdSuccess,
                            )
                        }
                    }
                    Text(
                        if (isLive) "LIVE" else "PLAYBACK",
                        style = FtdHudTileLabel.copy(
                            color = if (isLive) FtdSuccess else FtdOrange,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }

            Slider(
                value = sliderValue,
                onValueChange = { newVal ->
                    sliderValue = newVal
                    onSeek(newVal.toInt())
                },
                valueRange = 0f..maxIdx,
                steps = 0,
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = FtdOrange,
                    activeTrackColor = FtdOrange,
                    inactiveTrackColor = FtdGray700,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val startTime = timestamps.firstOrNull()
                val currentTime = if (isLive) {
                    timestamps.lastOrNull()
                } else {
                    timestamps.getOrNull(sliderValue.toInt())
                }
                Text(
                    formatTimestamp(startTime),
                    style = FtdHudTileLabel.copy(color = FtdGray400, fontFamily = FontFamily.Monospace),
                )
                Text(
                    "${sliderValue.toInt() + 1} / $frameCount",
                    style = FtdHudTileLabel.copy(color = FtdGray100, fontFamily = FontFamily.Monospace),
                )
                Text(
                    formatTimestamp(currentTime),
                    style = FtdHudTileLabel.copy(color = FtdGray400, fontFamily = FontFamily.Monospace),
                )
            }
        }
    }
}

private fun formatTimestamp(ms: Long?): String {
    if (ms == null) return "--:--"
    return DateFormat.getTimeInstance(DateFormat.MEDIUM).format(ms)
}
