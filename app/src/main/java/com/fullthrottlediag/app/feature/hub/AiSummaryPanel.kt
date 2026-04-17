package com.fullthrottlediag.app.feature.hub

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fullthrottlediag.app.core.model.StructuredDiagnosis
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdWarning
import com.mikepenz.markdown.m3.Markdown

@Composable
fun AiSummaryPanel(
    state: AiSummaryState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = FtdOrange,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "AI DIAGNOSTIC SUMMARY",
                        style = FtdHudTileLabel.copy(color = FtdAmber, fontWeight = FontWeight.Bold),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state is AiSummaryState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = FtdOrange,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(28.dp),
                        enabled = state !is AiSummaryState.Loading,
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Refresh AI",
                            tint = if (state is AiSummaryState.Loading) FtdGray400 else FtdOrange,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            AnimatedContent(targetState = state, label = "ai_summary") { current ->
                when (current) {
                    is AiSummaryState.Idle -> {
                        Text(
                            "Tap refresh to run AI analysis on live data",
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                        )
                    }
                    is AiSummaryState.Loading -> {
                        Column {
                            Text(
                                "Sending to Claude…",
                                style = FtdHudTileLabel.copy(color = FtdGray100),
                            )
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = FtdOrange,
                            )
                        }
                    }
                    is AiSummaryState.Streaming -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 100.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Markdown(
                                content = current.partialText,
                                colors = ftdMarkdownColors(),
                                typography = ftdMarkdownTypography(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    is AiSummaryState.Error -> {
                        Text(
                            current.message,
                            style = FtdHudTileLabel.copy(color = FtdError),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    is AiSummaryState.Ready -> {
                        DiagnosisSummaryContent(
                            diagnosis = current.diagnosis,
                            expanded = expanded,
                            onToggleExpand = { expanded = !expanded },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosisSummaryContent(
    diagnosis: StructuredDiagnosis,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
) {
    val fullContent = diagnosis.rawMarkdown?.takeIf { it.isNotBlank() }
        ?: diagnosis.summary.ifBlank { "Analysis complete" }

    Column {
        if (!expanded) {
            // Collapsed: brief summary text or first 2 lines of markdown preview
            Text(
                diagnosis.summary.ifBlank { fullContent.lines().firstOrNull { it.isNotBlank() }?.trimStart('#').orEmpty().trim() },
                style = FtdHudTileLabel.copy(color = FtdGray100),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (diagnosis.likelyCauses.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    diagnosis.likelyCauses.take(2).forEach { cause ->
                        val conf = (cause.confidence * 100).toInt()
                        val urgencyColor = when {
                            conf >= 70 -> FtdError
                            conf >= 40 -> FtdWarning
                            else -> FtdAmber
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = urgencyColor.copy(alpha = 0.15f),
                        ) {
                            Text(
                                "${cause.description.take(30)} · $conf%",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = FtdHudTileLabel.copy(color = urgencyColor, fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else {
            // Expanded: render full markdown response
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Markdown(
                    content = fullContent,
                    colors = ftdMarkdownColors(),
                    typography = ftdMarkdownTypography(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = FtdGray400,
                modifier = Modifier.size(16.dp),
            )
            Text(
                if (expanded) "Less" else "More",
                style = FtdHudTileLabel.copy(color = FtdGray400),
            )
        }
    }
}
