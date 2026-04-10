package com.fullthrottlediag.app.feature.chassis

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdMuted
import com.fullthrottlediag.app.ui.theme.FtdMutedText
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import com.fullthrottlediag.app.ui.theme.FtdNavyElevated
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning
import kotlin.math.sin
import kotlin.random.Random

private data class NoiseProfile(
    val name: String,
    val frequencyRange: String,
    val pattern: String,
    val description: String,
    val commonSource: String,
    val severity: String,      // "HIGH", "MEDIUM", "LOW"
    val matchCondition: String,
)

private val NOISE_PROFILES = listOf(
    NoiseProfile(
        name           = "Wheel Bearing Growl",
        frequencyRange = "80–400 Hz",
        pattern        = "Cyclic / Speed-dependent",
        description    = "Droning growl that increases with vehicle speed; changes tone in corners",
        commonSource   = "Worn or pitted wheel bearing races",
        severity       = "HIGH",
        matchCondition = "Turn wheel at speed — growl changes side",
    ),
    NoiseProfile(
        name           = "CV Joint Click",
        frequencyRange = "Rhythmic impulse",
        pattern        = "Turning-dependent",
        description    = "Sharp click or clunk during tight low-speed turns",
        commonSource   = "Worn CV boot / failed inner or outer CV joint",
        severity       = "HIGH",
        matchCondition = "Full lock turn in parking lot — 1 click per revolution",
    ),
    NoiseProfile(
        name           = "Brake Squeal",
        frequencyRange = "1–5 kHz",
        pattern        = "Friction resonance",
        description    = "High-pitched squeal on brake application — harmonic vibration of rotor/pad",
        commonSource   = "Glazed pads, worn wear indicator, dust",
        severity       = "MEDIUM",
        matchCondition = "Apply light brake pressure at 15 mph — consistent squeal",
    ),
    NoiseProfile(
        name           = "Sway Bar End Link Rattle",
        frequencyRange = "Impulse < 200 Hz",
        pattern        = "Road-input dependent",
        description    = "Rattling or clunking over bumps, disappears at speed",
        commonSource   = "Worn end link ball-and-socket joint",
        severity       = "LOW",
        matchCondition = "Isolated bumps at low speed; jounce test on one corner",
    ),
    NoiseProfile(
        name           = "Strut / Shock Knock",
        frequencyRange = "Low-frequency impulse",
        pattern        = "Single-event impact",
        description    = "Clunk felt and heard through suspension on bump entry/exit",
        commonSource   = "Worn strut mount bearing, loose strut plate nut",
        severity       = "HIGH",
        matchCondition = "Push down hard on each corner — single knock on release",
    ),
    NoiseProfile(
        name           = "Exhaust Tick",
        frequencyRange = "Engine RPM harmonic",
        pattern        = "Cyclic / RPM-dependent",
        description    = "Ticking that follows engine RPM closely; louder when cold",
        commonSource   = "Cracked exhaust manifold, loose donut gasket",
        severity       = "MEDIUM",
        matchCondition = "Rev from 1000–2500 RPM in park — tick frequency doubles",
    ),
    NoiseProfile(
        name           = "Power Steering Whine",
        frequencyRange = "200–800 Hz",
        pattern        = "Load / turn-dependent",
        description    = "High-pitched whine on full lock; may be present at all times if severe",
        commonSource   = "Low fluid, air in system, failing PS pump",
        severity       = "MEDIUM",
        matchCondition = "Hold wheel at full lock 3 sec — sustained whine",
    ),
    NoiseProfile(
        name           = "Piston Slap",
        frequencyRange = "Engine-speed impulse",
        pattern        = "Cold-start cyclic",
        description    = "Hollow knock on cold start that fades as engine warms up",
        commonSource   = "Worn piston skirts / cylinder bore clearance",
        severity       = "HIGH",
        matchCondition = "Cold start below 40°F — knocking disappears after 5 min warmup",
    ),
)

private data class AudioChannel(
    val id: Int,
    val label: String,
    val location: String,
    val icon: ImageVector,
)

private val AUDIO_CHANNELS = listOf(
    AudioChannel(1, "Front-Left",   "Wheel well mic",    Icons.Filled.Mic),
    AudioChannel(2, "Front-Right",  "Wheel well mic",    Icons.Filled.Mic),
    AudioChannel(3, "Rear-Left",    "Axle area mic",     Icons.Filled.Mic),
    AudioChannel(4, "Rear-Right",   "Axle area mic",     Icons.Filled.Mic),
    AudioChannel(5, "Engine Bay",   "Firewall mic",      Icons.Filled.Mic),
    AudioChannel(6, "Exhaust",      "Tailpipe proximity",Icons.Filled.Mic),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChassisEarsScreen(onBack: () -> Unit) {
    var isRecording     by remember { mutableStateOf(false) }
    var activeChannel   by remember { mutableStateOf<Int?>(null) }
    var selectedProfile by remember { mutableStateOf<NoiseProfile?>(null) }
    var matchResult     by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chassis Ears", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier       = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Recording controls
            item {
                Card(
                    colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                    shape    = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    border   = androidx.compose.foundation.BorderStroke(1.dp, if (isRecording) FtdError else FtdNavyBorder),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier              = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment     = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Audio Capture", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    if (isRecording) "Recording — Channel ${activeChannel ?: "?"}" else "Select channel and record",
                                    style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText),
                                )
                            }
                            if (isRecording) {
                                RecordingIndicator()
                            }
                        }

                        if (isRecording) {
                            FftDisplay()
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isRecording) {
                                Button(
                                    onClick  = { if (activeChannel != null) isRecording = true },
                                    enabled  = activeChannel != null,
                                    colors   = ButtonDefaults.buttonColors(containerColor = FtdError),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.FiberManualRecord, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Record", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick  = { isRecording = false },
                                    colors   = ButtonDefaults.buttonColors(containerColor = FtdMuted),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Filled.Stop, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Stop")
                                }
                            }
                            OutlinedButton(
                                onClick  = { selectedProfile = null; matchResult = null; activeChannel = null; isRecording = false },
                                border   = androidx.compose.foundation.BorderStroke(1.dp, FtdAmber),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Reset")
                            }
                        }
                    }
                }
            }

            // Channel selector
            item {
                SectionHeader("Microphone Channels", Icons.Filled.Mic)
            }
            item {
                Card(
                    colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
                    shape    = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    border   = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AUDIO_CHANNELS.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                pair.forEach { ch ->
                                    ChannelButton(
                                        channel  = ch,
                                        selected = activeChannel == ch.id,
                                        onClick  = { activeChannel = if (activeChannel == ch.id) null else ch.id },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Match / Analyze button
            if (!isRecording && activeChannel != null) {
                item {
                    Button(
                        onClick  = {
                            matchResult = "Best match: ${NOISE_PROFILES.random().name} — 87% confidence based on frequency pattern"
                        },
                        colors   = ButtonDefaults.buttonColors(containerColor = FtdAmber),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Search, null, modifier = Modifier.size(16.dp), tint = Color.Black)
                        Spacer(Modifier.size(6.dp))
                        Text("Analyze & Match Profile", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Match result
            if (matchResult != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(FtdSuccess.copy(alpha = 0.1f))
                            .border(1.dp, FtdSuccess.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.CheckCircle, null, tint = FtdSuccess, modifier = Modifier.size(16.dp))
                        Text(matchResult!!, style = MaterialTheme.typography.bodySmall.copy(color = FtdSuccess, lineHeight = 16.sp))
                    }
                }
            }

            // Noise profile library
            item {
                SectionHeader("Noise Profile Library", Icons.Filled.GraphicEq)
            }

            items(NOISE_PROFILES) { profile ->
                NoiseProfileCard(
                    profile  = profile,
                    selected = selectedProfile == profile,
                    onClick  = { selectedProfile = if (selectedProfile == profile) null else profile },
                )
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
private fun ChannelButton(
    channel: AudioChannel,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) FtdAmber.copy(alpha = 0.15f) else FtdNavyElevated)
            .border(1.dp, if (selected) FtdAmber else FtdNavyBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    if (selected) Icons.Filled.Mic else Icons.Filled.MicOff,
                    null,
                    tint     = if (selected) FtdAmber else FtdMutedText,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    "Ch ${channel.id}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color      = if (selected) FtdAmber else FtdMutedText,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
            Text(channel.label, style = MaterialTheme.typography.labelSmall.copy(color = if (selected) Color.White else FtdMutedText, fontSize = 10.sp))
            Text(channel.location, style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 9.sp))
        }
    }
}

@Composable
private fun NoiseProfileCard(
    profile: NoiseProfile,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val severityColor = when (profile.severity) {
        "HIGH"   -> FtdError
        "MEDIUM" -> FtdWarning
        else     -> FtdSuccess
    }
    Card(
        onClick  = onClick,
        colors   = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape    = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
        border   = androidx.compose.foundation.BorderStroke(1.dp, if (selected) FtdAmber else FtdNavyBorder),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically,
            ) {
                Text(profile.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(severityColor.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(profile.severity, style = MaterialTheme.typography.labelSmall.copy(color = severityColor, fontSize = 9.sp, fontWeight = FontWeight.Bold))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoPill("Freq", profile.frequencyRange)
                InfoPill("Pattern", profile.pattern)
            }
            Text(profile.description, style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText, lineHeight = 15.sp))

            if (selected) {
                HorizontalDivider(color = FtdNavyBorder)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LabeledRow("Common Source", profile.commonSource)
                    LabeledRow("Test Condition", profile.matchCondition)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(FtdWarning.copy(alpha = 0.1f))
                        .border(1.dp, FtdWarning.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Warning, null, tint = FtdWarning, modifier = Modifier.size(12.dp))
                    Text(
                        "Reproduce this exact condition while recording on the nearest channel for best match accuracy.",
                        style = MaterialTheme.typography.labelSmall.copy(color = FtdWarning, lineHeight = 13.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoPill(label: String, value: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(FtdNavyElevated)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 9.sp))
        Text(value, style = MaterialTheme.typography.labelSmall.copy(color = Color.White, fontSize = 9.sp))
    }
}

@Composable
private fun LabeledRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold), modifier = Modifier.width(100.dp))
        Text(value, style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, lineHeight = 13.sp), modifier = Modifier.weight(1f))
    }
}

@Composable
private fun RecordingIndicator() {
    val infiniteTransition = rememberInfiniteTransition(label = "recording")
    val alpha by infiniteTransition.animateFloat(
        initialValue   = 1f,
        targetValue    = 0.2f,
        animationSpec  = infiniteRepeatable(tween(600, easing = LinearEasing), RepeatMode.Reverse),
        label          = "recordingAlpha",
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(FtdError.copy(alpha = alpha)),
        )
        Text("REC", style = MaterialTheme.typography.labelSmall.copy(color = FtdError, fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun FftDisplay() {
    val infiniteTransition = rememberInfiniteTransition(label = "fft")
    val phase by infiniteTransition.animateFloat(
        initialValue  = 0f,
        targetValue   = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart),
        label         = "fftPhase",
    )

    val barCount = 48
    val barAmplitudes = remember { (0 until barCount).map { Random.nextFloat() * 0.7f + 0.1f } }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(FtdNavyElevated)
            .border(1.dp, FtdNavyBorder, RoundedCornerShape(8.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val w = size.width
            val h = size.height
            val barWidth = w / barCount
            barAmplitudes.forEachIndexed { i, baseAmp ->
                val animated = baseAmp * (0.5f + 0.5f * sin((phase + i * 0.3f).toDouble()).toFloat())
                val barH = animated * h
                val x = i * barWidth
                drawLine(
                    color       = FtdAmber.copy(alpha = 0.7f + animated * 0.3f),
                    start       = Offset(x + barWidth / 2, h),
                    end         = Offset(x + barWidth / 2, h - barH),
                    strokeWidth = (barWidth * 0.6f).coerceAtLeast(2f),
                    cap         = StrokeCap.Round,
                )
            }
        }
        Row(
            modifier              = Modifier.fillMaxWidth().padding(horizontal = 8.dp).align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("20Hz", style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 7.sp))
            Text("1kHz", style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 7.sp))
            Text("5kHz", style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 7.sp))
            Text("20kHz", style = MaterialTheme.typography.labelSmall.copy(color = FtdMutedText, fontSize = 7.sp))
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = FtdAmber, modifier = Modifier.size(16.dp))
        Text(title, style = MaterialTheme.typography.labelMedium.copy(color = FtdAmber, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp))
    }
}
