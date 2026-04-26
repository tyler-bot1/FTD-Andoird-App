package com.fullthrottlediag.app.feature.specialty

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.ui.components.LeroyIcon
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray800
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DynoTuningScreen(
    onBack: () -> Unit = {},
    onNavigateToLeroy: (Int) -> Unit = {},
    viewModel: DynoTuningViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Engine Dyno Tuning", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text(
                            "PERFORMANCE ANALYSIS",
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        when (state) {
                            is DynoUiState.CustomTune -> viewModel.exitCustomTune()
                            is DynoUiState.PullComplete -> viewModel.resetToReady()
                            else -> onBack()
                        }
                    }) {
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
        when (val s = state) {
            is DynoUiState.Ready -> ReadyContent(
                state = s,
                onStartCapture = { viewModel.startCapture() },
                onCustomTune = { viewModel.enterCustomTune() },
                modifier = Modifier.padding(innerPadding),
            )
            is DynoUiState.Capturing -> CapturingContent(
                state = s,
                onStop = { viewModel.stopCapture() },
                modifier = Modifier.padding(innerPadding),
            )
            is DynoUiState.PullComplete -> PullCompleteContent(
                state = s,
                onAnalyzeWithLeroy = { viewModel.analyzeWithLeroy(onNavigateToLeroy) },
                onNewPull = { viewModel.resetToReady() },
                modifier = Modifier.padding(innerPadding),
            )
            is DynoUiState.CustomTune -> CustomTuneContent(
                state = s,
                onUpdateParams = { viewModel.updateTuneParams(it) },
                onSave = { viewModel.saveTuneNotes() },
                onShareSummary = { viewModel.buildShareSummary() },
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

// ─── Ready State ─────────────────────────────────────────────────────────────

@Composable
private fun ReadyContent(
    state: DynoUiState.Ready,
    onStartCapture: () -> Unit,
    onCustomTune: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.connected) {
        Box(
            modifier = modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(64.dp), tint = FtdOrange)
                Spacer(Modifier.height(16.dp))
                Text("Connect to Vehicle", style = MaterialTheme.typography.headlineMedium.copy(color = FtdGray100))
                Spacer(Modifier.height(8.dp))
                Text(
                    "Dyno tuning requires an active OBD-II connection.\nGo to the Scan tab and connect first.",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        // Live ECU values
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = FtdCardBg),
            border = BorderStroke(1.dp, FtdBorder),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    "LIVE ECU VALUES",
                    style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    EcuValueItem("RPM", state.currentRpm?.let { "%.0f".format(it) } ?: "--")
                    EcuValueItem("LOAD", state.currentLoad?.let { "%.1f%%".format(it) } ?: "--%")
                    EcuValueItem("TIMING", state.currentTiming?.let { "%.1f°".format(it) } ?: "--°")
                    EcuValueItem("STFT", state.currentStft?.let { "%.1f%%".format(it) } ?: "--%")
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // AI Recommended Path
        Button(
            onClick = onStartCapture,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Start Dyno Pull", fontWeight = FontWeight.Bold)
        }
        Text(
            "Capture RPM sweep data for AI analysis",
            style = FtdHudTileLabel.copy(color = FtdGray400),
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )

        Spacer(Modifier.height(12.dp))

        // Custom Tune
        OutlinedButton(
            onClick = onCustomTune,
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, FtdBorder),
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(Icons.Filled.Tune, contentDescription = null, tint = FtdAmber, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Custom Tune", color = FtdGray100, fontWeight = FontWeight.Bold)
        }
        Text(
            "Manually set timing, fuel trim & boost targets",
            style = FtdHudTileLabel.copy(color = FtdGray400),
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )

        Spacer(Modifier.height(24.dp))
    }
}

// ─── Capturing State ─────────────────────────────────────────────────────────

@Composable
private fun CapturingContent(
    state: DynoUiState.Capturing,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        // Recording indicator
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Filled.FiberManualRecord, contentDescription = null, tint = FtdError, modifier = Modifier.size(14.dp))
            Text(
                "RECORDING — %.1f s".format(state.elapsedMs / 1000.0),
                style = MaterialTheme.typography.titleSmall.copy(color = FtdError, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
            )
        }

        Spacer(Modifier.height(12.dp))

        // Live capture chart
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = FtdGray800),
            border = BorderStroke(1.dp, FtdBorder),
        ) {
            DynoPullChart(
                samples = state.samples,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .padding(8.dp),
            )
        }

        Spacer(Modifier.height(12.dp))

        // Stats row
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
                EcuValueItem("PEAK RPM", "%.0f".format(state.peakRpm))
                EcuValueItem("SAMPLES", "${state.samples.size}")
                EcuValueItem("PEAK TQ", "%.1f".format(state.peakTorqueProxy))
            }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = onStop,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = FtdError),
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Stop Capture", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(24.dp))
    }
}

// ─── Pull Complete State ─────────────────────────────────────────────────────

@Composable
private fun PullCompleteContent(
    state: DynoUiState.PullComplete,
    onAnalyzeWithLeroy: () -> Unit,
    onNewPull: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = FtdSuccess, modifier = Modifier.size(20.dp))
            Text(
                "PULL COMPLETE",
                style = MaterialTheme.typography.titleSmall.copy(color = FtdSuccess, fontWeight = FontWeight.Bold),
            )
        }

        Spacer(Modifier.height(12.dp))

        // Run chart
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = FtdGray800),
            border = BorderStroke(1.dp, FtdBorder),
        ) {
            DynoPullChart(
                samples = state.samples,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .padding(8.dp),
            )
        }

        Spacer(Modifier.height(12.dp))

        // Stats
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
                EcuValueItem("PEAK RPM", "%.0f".format(state.peakRpm))
                EcuValueItem("DURATION", "%.1fs".format(state.durationMs / 1000.0))
                EcuValueItem("PEAK TQ", "%.1f".format(state.peakTorqueProxy))
                EcuValueItem("SAMPLES", "${state.samples.size}")
            }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = onAnalyzeWithLeroy,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
            shape = RoundedCornerShape(10.dp),
            enabled = !state.creatingSession,
        ) {
            if (state.creatingSession) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = FtdGray100, strokeWidth = 2.dp)
            } else {
                LeroyIcon(size = 20.dp, tint = FtdGray100)
            }
            Spacer(Modifier.width(8.dp))
            Text("Analyze with Leroy", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(8.dp))

        OutlinedButton(
            onClick = onNewPull,
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, FtdBorder),
            shape = RoundedCornerShape(10.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = FtdGray100, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("New Pull", color = FtdGray100)
        }

        Spacer(Modifier.height(24.dp))
    }
}

// ─── Custom Tune State ───────────────────────────────────────────────────────

@Composable
private fun CustomTuneContent(
    state: DynoUiState.CustomTune,
    onUpdateParams: (TuneParameters) -> Unit,
    onSave: () -> Unit,
    onShareSummary: () -> String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = FtdOrange,
        unfocusedBorderColor = FtdBorder,
        focusedLabelColor = FtdOrange,
        unfocusedLabelColor = FtdGray400,
        cursorColor = FtdOrange,
        focusedTextColor = FtdGray100,
        unfocusedTextColor = FtdGray100,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        Text(
            "CURRENT ECU VALUES",
            style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
        )
        Spacer(Modifier.height(8.dp))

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
                EcuValueItem("TIMING", state.currentTiming?.let { "%.1f°".format(it) } ?: "--°")
                EcuValueItem("STFT", state.currentStft?.let { "%.1f%%".format(it) } ?: "--%")
                EcuValueItem("LTFT", state.currentLtft?.let { "%.1f%%".format(it) } ?: "--%")
                EcuValueItem("MAF", state.currentMaf?.let { "%.1f".format(it) } ?: "--")
            }
        }

        Spacer(Modifier.height(16.dp))

        Text(
            "TUNE TARGETS",
            style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = state.params.timingTarget,
            onValueChange = { onUpdateParams(state.params.copy(timingTarget = it)) },
            label = { Text("Timing Target (°BTDC)") },
            modifier = Modifier.fillMaxWidth(),
            colors = tfColors,
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = state.params.fuelTrimTarget,
            onValueChange = { onUpdateParams(state.params.copy(fuelTrimTarget = it)) },
            label = { Text("Fuel Trim Target (%)") },
            modifier = Modifier.fillMaxWidth(),
            colors = tfColors,
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = state.params.boostTarget,
            onValueChange = { onUpdateParams(state.params.copy(boostTarget = it)) },
            label = { Text("Boost Target (psi)") },
            modifier = Modifier.fillMaxWidth(),
            colors = tfColors,
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = state.params.notes,
            onValueChange = { onUpdateParams(state.params.copy(notes = it)) },
            label = { Text("Notes") },
            modifier = Modifier.fillMaxWidth().height(100.dp),
            colors = tfColors,
            maxLines = 4,
        )

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onSave,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
                shape = RoundedCornerShape(10.dp),
            ) {
                Icon(
                    if (state.saved) Icons.Filled.CheckCircle else Icons.Filled.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (state.saved) "Saved" else "Save Tune Notes", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    val summary = onShareSummary()
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Tune Summary", summary))
                    Toast.makeText(context, "Summary copied to clipboard", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, FtdBorder),
                shape = RoundedCornerShape(10.dp),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = FtdGray100, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Share Summary", color = FtdGray100)
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

// ─── Shared Components ───────────────────────────────────────────────────────

@Composable
private fun EcuValueItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = FtdGray100,
                fontFamily = FontFamily.Monospace,
            ),
        )
        Text(label, style = FtdHudTileLabel.copy(color = FtdGray400))
    }
}

@Composable
private fun DynoPullChart(
    samples: List<DynoPullSample>,
    modifier: Modifier = Modifier,
) {
    val rpmColor = Color(0xFF31D8F0)
    val torqueColor = Color(0xFF23C96B)
    val gridColor = FtdBorder.copy(alpha = 0.4f)
    val axisLabelStyle = MaterialTheme.typography.labelSmall
    val axisColor = FtdGray400

    val maxRpm = if (samples.size >= 2) samples.maxOf { it.rpm }.coerceAtLeast(1.0) else 8000.0
    val maxTq = if (samples.size >= 2) samples.maxOf { it.torqueProxy }.coerceAtLeast(1.0) else 100.0
    val durationSec = if (samples.size >= 2) {
        ((samples.last().timestamp - samples.first().timestamp) / 1000.0).coerceAtLeast(0.1)
    } else 0.0

    Column(modifier = modifier) {
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Column(
                modifier = Modifier.width(40.dp).fillMaxHeight().padding(end = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text("%.0f".format(maxRpm), style = axisLabelStyle, color = rpmColor, maxLines = 1)
                Text("%.0f".format(maxRpm / 2), style = axisLabelStyle, color = rpmColor, maxLines = 1)
                Text("0", style = axisLabelStyle, color = axisColor, maxLines = 1)
            }
            Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val w = size.width
                val h = size.height

                for (i in 0..4) {
                    val y = h * i / 4
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 0.5f)
                }
                for (i in 0..6) {
                    val x = w * i / 6
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 0.5f)
                }

                if (samples.size < 2) return@Canvas

                val startTime = samples.first().timestamp
                val endTime = samples.last().timestamp
                val duration = (endTime - startTime).coerceAtLeast(1)

                val rpmPath = Path()
                samples.forEachIndexed { i, s ->
                    val x = ((s.timestamp - startTime).toFloat() / duration) * w
                    val y = h - (s.rpm / maxRpm).toFloat() * h
                    if (i == 0) rpmPath.moveTo(x, y) else rpmPath.lineTo(x, y)
                }
                drawPath(rpmPath, rpmColor, style = Stroke(width = 2.5f))

                val tqPath = Path()
                samples.forEachIndexed { i, s ->
                    val x = ((s.timestamp - startTime).toFloat() / duration) * w
                    val y = h - (s.torqueProxy / maxTq).toFloat() * h
                    if (i == 0) tqPath.moveTo(x, y) else tqPath.lineTo(x, y)
                }
                drawPath(tqPath, torqueColor, style = Stroke(width = 2.5f))
            }
            Column(
                modifier = Modifier.width(40.dp).fillMaxHeight().padding(start = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start,
            ) {
                Text("%.0f".format(maxTq), style = axisLabelStyle, color = torqueColor, maxLines = 1)
                Text("%.0f".format(maxTq / 2), style = axisLabelStyle, color = torqueColor, maxLines = 1)
                Text("0", style = axisLabelStyle, color = axisColor, maxLines = 1)
            }
        }
        // X-axis
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("0s", style = axisLabelStyle, color = axisColor)
            Text("Time (s)", style = axisLabelStyle, color = axisColor.copy(alpha = 0.6f))
            Text("%.1fs".format(durationSec), style = axisLabelStyle, color = axisColor)
        }
        // Legend
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 40.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(8.dp)) { drawCircle(color = rpmColor, radius = size.minDimension / 2) }
                Spacer(Modifier.width(4.dp))
                Text("RPM", style = axisLabelStyle.copy(fontWeight = FontWeight.Medium), color = rpmColor)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(8.dp)) { drawCircle(color = torqueColor, radius = size.minDimension / 2) }
                Spacer(Modifier.width(4.dp))
                Text("Torque (%)", style = axisLabelStyle.copy(fontWeight = FontWeight.Medium), color = torqueColor)
            }
        }
    }
}
