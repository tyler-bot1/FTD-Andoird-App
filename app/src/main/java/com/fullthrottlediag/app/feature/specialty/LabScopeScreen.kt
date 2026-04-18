package com.fullthrottlediag.app.feature.specialty

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray800
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdOrange

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LabScopeScreen(
    onBack: () -> Unit = {},
    onNavigateToLeroy: (Int) -> Unit = {},
    viewModel: LabScopeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Lab Scope", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text(
                            "OSCILLOSCOPE",
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = FtdGray400)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FtdGray950,
                    titleContentColor = FtdGray100,
                ),
            )
        },
    ) { innerPadding ->
        if (!state.connected) {
            DisconnectedPlaceholder(Modifier.padding(innerPadding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
        ) {
            Spacer(Modifier.height(8.dp))

            // ── Channel selector ────────────────────────────────────
            Text(
                "CHANNELS",
                style = FtdHudTileLabel.copy(
                    color = FtdAmber,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                ),
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ScopeChannel.entries.forEach { ch ->
                    val selected = ch in state.enabledChannels
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.toggleChannel(ch) },
                        label = { Text(ch.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ch.color.copy(alpha = 0.18f),
                            selectedLabelColor = ch.color,
                            containerColor = FtdCardBg,
                            labelColor = FtdGray400,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            borderColor = if (selected) ch.color.copy(alpha = 0.5f) else FtdBorder,
                            selectedBorderColor = ch.color.copy(alpha = 0.5f),
                            enabled = true,
                            selected = selected,
                        ),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── Waveform canvas ─────────────────────────────────────
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = FtdGray800),
                border = BorderStroke(1.dp, FtdBorder),
            ) {
                WaveformCanvas(
                    samples = state.samples,
                    channels = state.enabledChannels,
                    timeWindowMs = state.timeWindowMs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .padding(8.dp),
                )
            }

            Spacer(Modifier.height(12.dp))

            // ── Controls row ────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Time window buttons
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2_000L to "2s", 5_000L to "5s", 10_000L to "10s", 30_000L to "30s").forEach { (ms, label) ->
                        val active = state.timeWindowMs == ms
                        Surface(
                            onClick = { viewModel.setTimeWindow(ms) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) FtdOrange.copy(alpha = 0.18f) else FtdCardBg,
                            border = BorderStroke(1.dp, if (active) FtdOrange else FtdBorder),
                        ) {
                            Text(
                                label,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (active) FtdOrange else FtdGray400,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    fontFamily = FontFamily.Monospace,
                                ),
                            )
                        }
                    }
                }

                // Freeze / Resume
                Button(
                    onClick = { viewModel.toggleFreeze() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.frozen) FtdOrange else FtdCardBg,
                    ),
                    border = if (!state.frozen) BorderStroke(1.dp, FtdBorder) else null,
                ) {
                    Icon(
                        if (state.frozen) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (state.frozen) "Resume" else "Freeze",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ── Live values readout ─────────────────────────────────
            if (state.enabledChannels.isNotEmpty() && state.samples.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                    border = BorderStroke(1.dp, FtdBorder),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        val latest = state.samples.last()
                        state.enabledChannels.forEach { ch ->
                            val value = latest.values[ch]
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    if (value != null) "%.1f".format(value) else "--",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = ch.color,
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                )
                                Text(
                                    "${ch.label} (${ch.unit})",
                                    style = FtdHudTileLabel.copy(color = FtdGray400),
                                )
                            }
                        }
                    }
                }
            }

            // ── Analyze with Leroy ───────────────────────────────
            if (state.samples.size >= 2) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val sessionId = viewModel.getOrCreateSessionId()
                        if (sessionId > 0) onNavigateToLeroy(sessionId)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Image(
                        painter = painterResource(id = com.fullthrottlediag.app.R.drawable.ic_leroy),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp).clip(CircleShape),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Analyze with Leroy",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = FtdGray100,
                        ),
                    )
                }
            }

            // ── Cursor measurement instructions ─────────────────────
            Spacer(Modifier.height(12.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = FtdCardBg),
                border = BorderStroke(1.dp, FtdBorder),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "TIPS",
                        style = FtdHudTileLabel.copy(
                            color = FtdAmber,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                        ),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("• Freeze the scope to examine a waveform snapshot", style = FtdHudTileLabel.copy(color = FtdGray400))
                    Text("• Adjust the time window to zoom in/out on signal patterns", style = FtdHudTileLabel.copy(color = FtdGray400))
                    Text("• Combine channels to see how signals correlate", style = FtdHudTileLabel.copy(color = FtdGray400))
                    Text("• Tap 'Analyze with Leroy' to get AI interpretation of waveforms", style = FtdHudTileLabel.copy(color = FtdGray400))
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun WaveformCanvas(
    samples: List<ScopeSample>,
    channels: Set<ScopeChannel>,
    timeWindowMs: Long,
    modifier: Modifier = Modifier,
) {
    val gridColor = FtdBorder.copy(alpha = 0.4f)
    val axisLabelStyle = MaterialTheme.typography.labelSmall
    val axisColor = FtdGray400

    Column(modifier = modifier) {
        Row(Modifier.fillMaxWidth().weight(1f)) {
            // Y-axis tick labels from the first active channel
            val refChannel = channels.firstOrNull()
            if (refChannel != null) {
                Column(
                    modifier = Modifier.width(36.dp).fillMaxHeight().padding(end = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    Text("%.0f".format(refChannel.rangeMax), style = axisLabelStyle, color = axisColor, maxLines = 1)
                    Text("%.0f".format((refChannel.rangeMin + refChannel.rangeMax) / 2), style = axisLabelStyle, color = axisColor, maxLines = 1)
                    Text("%.0f".format(refChannel.rangeMin), style = axisLabelStyle, color = axisColor, maxLines = 1)
                }
            }

            Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val w = size.width
                val h = size.height

                val gridCountH = 4
                val gridCountV = 6
                for (i in 0..gridCountH) {
                    val y = h * i / gridCountH
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 0.5f)
                }
                for (i in 0..gridCountV) {
                    val x = w * i / gridCountV
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 0.5f)
                }

                if (samples.size < 2) return@Canvas

                val now = samples.last().timestamp
                val windowStart = now - timeWindowMs

                for (ch in channels) {
                    val path = Path()
                    var started = false
                    for (sample in samples) {
                        val value = sample.values[ch] ?: continue
                        val tNorm = ((sample.timestamp - windowStart).toFloat() / timeWindowMs).coerceIn(0f, 1f)
                        val vNorm = ((value - ch.rangeMin) / (ch.rangeMax - ch.rangeMin)).toFloat().coerceIn(0f, 1f)
                        val x = tNorm * w
                        val y = h - vNorm * h
                        if (!started) {
                            path.moveTo(x, y)
                            started = true
                        } else {
                            path.lineTo(x, y)
                        }
                    }
                    drawPath(path, ch.color, style = Stroke(width = 2f))
                }
            }
        }
        // X-axis labels
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 36.dp, top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("-${timeWindowMs / 1000}s", style = axisLabelStyle, color = axisColor)
            Text("Time (s)", style = axisLabelStyle, color = axisColor.copy(alpha = 0.6f))
            Text("Now", style = axisLabelStyle, color = axisColor)
        }
        // Channel legend with units
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 36.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            channels.forEach { ch ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(8.dp)) {
                        drawCircle(color = ch.color, radius = size.minDimension / 2)
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${ch.label} (${ch.unit})",
                        style = axisLabelStyle.copy(fontWeight = FontWeight.Medium),
                        color = ch.color,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun DisconnectedPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.Bluetooth,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = FtdOrange,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Connect to Vehicle",
                style = MaterialTheme.typography.headlineMedium.copy(color = FtdGray100),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Lab Scope requires an active OBD-II connection.\nGo to the Scan tab and connect first.",
                style = FtdHudTileLabel.copy(color = FtdGray400),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
