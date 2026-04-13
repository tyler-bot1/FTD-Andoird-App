package com.fullthrottlediag.app.feature.investigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.components.FtdMarkdown

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvestigationScreen(
    onBack: () -> Unit,
    viewModel: InvestigationViewModel = hiltViewModel(),
) {
    TrackScreen("investigation")
    val state by viewModel.state.collectAsState()
    val steps by viewModel.steps.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        if (state is InvestigationState.Idle) {
            viewModel.startInvestigation()
        }
    }

    // Auto-scroll to bottom when new steps arrive
    LaunchedEffect(steps.size, state) {
        if (steps.isNotEmpty()) {
            listState.animateScrollToItem(steps.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI Investigation") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            // Steps list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Starting indicator
                if (state is InvestigationState.Starting) {
                    item {
                        StartingCard()
                    }
                }

                items(steps, key = { it.id }) { step ->
                    StepCard(step = step)
                }

                // Running indicator at the bottom (when actively processing after steps exist)
                if (state is InvestigationState.Running && steps.isNotEmpty() && steps.last().status == StepStatus.COMPLETE) {
                    item {
                        ThinkingIndicator()
                    }
                }

                // Conclusion card
                val completeState = state as? InvestigationState.Complete
                if (completeState != null && completeState.conclusion.isNotBlank()) {
                    item {
                        ConclusionCard(conclusion = completeState.conclusion)
                    }
                }

                // Error card
                val errorState = state as? InvestigationState.Error
                if (errorState != null) {
                    item {
                        ErrorCard(message = errorState.message, onRetry = { viewModel.startInvestigation() })
                    }
                }
            }

            // Bottom input bar (only when awaiting reply)
            val awaitingState = state as? InvestigationState.AwaitingReply
            if (awaitingState != null) {
                ReplyBar(
                    question = awaitingState.question,
                    onSubmit = { answer -> viewModel.submitReply(answer) },
                )
            }

            // Submitting indicator
            if (state is InvestigationState.Submitting) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Sending your answer…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun StartingCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    "Starting investigation…",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    "The AI agent is reviewing your vehicle data and will gather evidence step by step.",
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                )
            }
        }
    }
}

@Composable
private fun StepCard(step: InvestigationStep) {
    var expanded by remember { mutableStateOf(step.status == StepStatus.QUESTION || step.status == StepStatus.NEEDS_DATA) }

    val (borderColor, iconTint) = when (step.status) {
        StepStatus.RUNNING -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primary
        StepStatus.COMPLETE -> MaterialTheme.colorScheme.outlineVariant to MaterialTheme.colorScheme.primary
        StepStatus.QUESTION -> MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.tertiary
        StepStatus.NEEDS_DATA -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.secondary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, borderColor),
        onClick = { if (step.content != null) expanded = !expanded },
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                when (step.status) {
                    StepStatus.RUNNING -> CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = iconTint,
                    )
                    StepStatus.COMPLETE -> Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = "Complete",
                        modifier = Modifier.size(20.dp),
                        tint = iconTint,
                    )
                    StepStatus.QUESTION -> Icon(
                        Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = "Question",
                        modifier = Modifier.size(20.dp),
                        tint = iconTint,
                    )
                    StepStatus.NEEDS_DATA -> Icon(
                        Icons.Filled.Info,
                        contentDescription = "More data needed",
                        modifier = Modifier.size(20.dp),
                        tint = iconTint,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    step.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
                if (step.content != null && step.status == StepStatus.COMPLETE) {
                    Text(
                        if (expanded) "▲" else "▼",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }

            AnimatedVisibility(visible = expanded && step.content != null) {
                Column(Modifier.padding(top = 8.dp)) {
                    if (step.status == StepStatus.QUESTION) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                step.content ?: "",
                                modifier = Modifier.padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                ),
                            )
                        }
                    } else {
                        Text(
                            step.content ?: "",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            maxLines = if (expanded) Int.MAX_VALUE else 3,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingIndicator() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            "Agent is thinking…",
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
}

@Composable
private fun ConclusionCard(conclusion: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "INVESTIGATION CONCLUSION",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(Modifier.height(8.dp))
            FtdMarkdown(
                content = conclusion,
                modifier = Modifier.fillMaxWidth(),
                aiDiagnosticLayout = true,
            )
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Error,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = onRetry) {
                Text("Retry Investigation")
            }
        }
    }
}

@Composable
private fun ReplyBar(
    question: String,
    onSubmit: (String) -> Unit,
) {
    var answer by remember { mutableStateOf("") }

    Surface(
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "The agent is asking:",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                question,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Type your answer…") },
                    singleLine = false,
                    maxLines = 3,
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (answer.isNotBlank()) {
                            onSubmit(answer.trim())
                            answer = ""
                        }
                    },
                    enabled = answer.isNotBlank(),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = if (answer.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
