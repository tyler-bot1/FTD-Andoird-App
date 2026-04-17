package com.fullthrottlediag.app.feature.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdWarning
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography

@Composable
fun AiActionPanel(
    state: AiSummaryState,
    onAnalyzeNow: () -> Unit,
    onDeepAnalysis: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        when (state) {
            is AiSummaryState.Idle -> {
                ActionButtonRow(
                    isLoading = false,
                    onAnalyzeNow = onAnalyzeNow,
                    onDeepAnalysis = onDeepAnalysis,
                )
            }
            is AiSummaryState.Loading -> {
                StreamingCard(partialText = null, onCancel = onCancel)
            }
            is AiSummaryState.Streaming -> {
                StreamingCard(partialText = state.partialText, onCancel = onCancel)
            }
            is AiSummaryState.Error -> {
                ActionButtonRow(
                    isLoading = false,
                    onAnalyzeNow = onAnalyzeNow,
                    onDeepAnalysis = onDeepAnalysis,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        state.message,
                        style = FtdHudTileLabel.copy(color = FtdError),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onAnalyzeNow) {
                        Text("Retry", style = FtdHudTileLabel.copy(color = FtdOrange, fontWeight = FontWeight.Bold))
                    }
                }
            }
            is AiSummaryState.Ready -> {
                ResultCard(
                    diagnosis = state.diagnosis,
                    onRunAgain = onAnalyzeNow,
                    onDeepAnalysis = onDeepAnalysis,
                )
            }
        }
    }
}

@Composable
private fun StreamingCard(partialText: String?, onCancel: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdOrange.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        color = FtdOrange,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (partialText.isNullOrBlank()) "Sending to Claude…" else "Claude is responding…",
                        style = FtdHudTileLabel.copy(color = FtdOrange, fontWeight = FontWeight.Bold),
                    )
                }
                TextButton(onClick = onCancel, modifier = Modifier.height(28.dp)) {
                    Text("Cancel", style = FtdHudTileLabel.copy(color = FtdGray400))
                }
            }
            if (!partialText.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Markdown(
                        content = partialText,
                        colors = ftdMarkdownColors(),
                        typography = ftdMarkdownTypography(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = FtdOrange)
            }
        }
    }
}

@Composable
private fun ActionButtonRow(
    isLoading: Boolean,
    onAnalyzeNow: () -> Unit,
    onDeepAnalysis: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(
            onClick = onAnalyzeNow,
            enabled = !isLoading,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColors(containerColor = FtdOrange),
            shape = RoundedCornerShape(8.dp),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = FtdGray100,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(6.dp))
                Text("Analyzing…", style = FtdHudTileLabel.copy(color = FtdGray100, fontWeight = FontWeight.Bold))
            } else {
                Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Analyze Now", style = FtdHudTileLabel.copy(color = FtdGray100, fontWeight = FontWeight.Bold, fontSize = 11.sp))
            }
        }
        OutlinedButton(
            onClick = onDeepAnalysis,
            modifier = Modifier.weight(1f),
            border = BorderStroke(1.dp, FtdInfo),
            shape = RoundedCornerShape(8.dp),
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = FtdInfo, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Column {
                Text("Deep Analysis", style = FtdHudTileLabel.copy(color = FtdInfo, fontWeight = FontWeight.Bold, fontSize = 11.sp))
                Text("Guided agent · Q&A", style = FtdHudTileLabel.copy(color = FtdGray400, fontSize = 8.sp))
            }
        }
    }
}

@Composable
private fun ResultCard(
    diagnosis: com.fullthrottlediag.app.core.model.StructuredDiagnosis,
    onRunAgain: () -> Unit,
    onDeepAnalysis: () -> Unit,
) {
    val fullContent = diagnosis.rawMarkdown?.takeIf { it.isNotBlank() }
        ?: diagnosis.summary.ifBlank { "Analysis complete" }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = null, tint = FtdOrange, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Claude's Diagnosis",
                    style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRunAgain, modifier = Modifier.height(28.dp)) {
                    Text("Run Again", style = FtdHudTileLabel.copy(color = FtdOrange, fontWeight = FontWeight.Bold))
                }
            }

            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Markdown(
                    content = fullContent,
                    colors = ftdMarkdownColors(),
                    typography = ftdMarkdownTypography(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onDeepAnalysis,
                modifier = Modifier.fillMaxWidth().height(32.dp),
                border = BorderStroke(1.dp, FtdInfo),
                shape = RoundedCornerShape(6.dp),
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = FtdInfo, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Deep Analysis", style = FtdHudTileLabel.copy(color = FtdInfo, fontWeight = FontWeight.Bold, fontSize = 10.sp))
            }
        }
    }
}

// ── Shared markdown theme helpers ─────────────────────────────────────────────

@Composable
internal fun ftdMarkdownColors() = markdownColor(
    text             = FtdGray100,
    codeText         = FtdAmber,
    inlineCodeText   = FtdAmber,
    linkText         = FtdInfo,
    codeBackground   = Color(0xFF0D0D1A),
    inlineCodeBackground = Color(0xFF0D0D1A),
    dividerColor     = FtdBorder,
)

@Composable
internal fun ftdMarkdownTypography() = markdownTypography(
    h1 = FtdHudTileLabel.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = FtdGray100),
    h2 = FtdHudTileLabel.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = FtdGray100),
    h3 = FtdHudTileLabel.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FtdAmber),
    h4 = FtdHudTileLabel.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FtdAmber),
    h5 = FtdHudTileLabel.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FtdGray100),
    h6 = FtdHudTileLabel.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FtdGray100),
    paragraph = FtdHudTileLabel.copy(fontSize = 10.sp, color = FtdGray100),
    bullet = FtdHudTileLabel.copy(fontSize = 10.sp, color = FtdGray100),
    list = FtdHudTileLabel.copy(fontSize = 10.sp, color = FtdGray100),
    ordered = FtdHudTileLabel.copy(fontSize = 10.sp, color = FtdGray100),
    code = FtdHudTileLabel.copy(fontSize = 9.sp, color = FtdAmber),
    quote = FtdHudTileLabel.copy(fontSize = 10.sp, color = FtdGray400),
    text = FtdHudTileLabel.copy(fontSize = 10.sp, color = FtdGray100),
)
