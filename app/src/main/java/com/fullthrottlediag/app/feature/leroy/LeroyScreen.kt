package com.fullthrottlediag.app.feature.leroy

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.*

private enum class LeroyTab(val label: String) {
    ANALYSIS("Analysis"),
    CUSTOMER("Customer"),
    SIGNALS("Signals"),
    ACTIVITY("Activity"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeroyScreen(
    onBack: () -> Unit,
    viewModel: LeroyViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableStateOf(LeroyTab.ANALYSIS) }

    LaunchedEffect(Unit) {
        if (uiState is LeroyUiState.Idle) viewModel.startLeroy()
    }

    // When a question arrives, switch to Analysis tab automatically
    val pendingQuestion = (uiState as? LeroyUiState.Workspace)?.pendingQuestion
    LaunchedEffect(pendingQuestion) {
        if (pendingQuestion != null) selectedTab = LeroyTab.ANALYSIS
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Leroy") },
                navigationIcon = {
                    IconButton(onClick = { viewModel.cancelLeroy(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    when (val s = uiState) {
                        is LeroyUiState.Workspace -> StatusChip(s.analysis.status, s.isStreaming)
                        else -> {}
                    }
                },
            )
        },
        // Question card lives in the Scaffold bottomBar so it stays flush with the keyboard
        bottomBar = {
            val ws = uiState as? LeroyUiState.Workspace
            if (ws?.pendingQuestion != null) {
                QuestionBottomCard(
                    question = ws.pendingQuestion,
                    onSubmit = { viewModel.submitReply(it) },
                    onSkip = { viewModel.skipQuestion() },
                )
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val state = uiState) {
                is LeroyUiState.Idle, is LeroyUiState.Starting -> StartingContent()

                is LeroyUiState.Workspace -> {
                    TabRow(selectedTab, state) { selectedTab = it }

                    when (selectedTab) {
                        LeroyTab.ANALYSIS -> AnalysisTab(
                            analysis = state.analysis,
                            isStreaming = state.isStreaming,
                        )
                        LeroyTab.CUSTOMER -> CustomerTab(state.analysis)
                        LeroyTab.SIGNALS -> SignalsTab(state.analysis.observedSignals)
                        LeroyTab.ACTIVITY -> ActivityTab(
                            changeLog = state.analysis.changeLog,
                            conversationLog = state.conversationLog,
                        )
                    }
                }

                is LeroyUiState.Error -> ErrorContent(
                    message = state.message,
                    lastAnalysis = state.lastAnalysis,
                    onRetry = { viewModel.startLeroy() },
                )
            }
        }
    }
}

// ── Tab Row ─────────────────────────────────────────────────────────────

@Composable
private fun TabRow(
    selected: LeroyTab,
    state: LeroyUiState.Workspace,
    onSelect: (LeroyTab) -> Unit,
) {
    val tabs = LeroyTab.entries
    ScrollableTabRow(
        selectedTabIndex = tabs.indexOf(selected),
        edgePadding = 16.dp,
        divider = {},
    ) {
        tabs.forEach { tab ->
            val badgeCount = when (tab) {
                LeroyTab.SIGNALS -> state.analysis.observedSignals.size.takeIf { it > 0 }
                LeroyTab.ACTIVITY -> state.analysis.changeLog.size.takeIf { it > 0 }
                LeroyTab.CUSTOMER -> if (!state.analysis.customerSummary.isNullOrBlank()) 1 else null
                else -> null
            }
            Tab(
                selected = selected == tab,
                onClick = { onSelect(tab) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tab.label)
                        if (badgeCount != null) {
                            Spacer(Modifier.width(4.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                modifier = Modifier.size(20.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "$badgeCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}

// ── Status Chip ─────────────────────────────────────────────────────────

@Composable
private fun StatusChip(status: String, isStreaming: Boolean) {
    val (label, color) = when {
        status == "question-for-tech" -> "Needs Input" to MaterialTheme.colorScheme.secondary
        status == "complete" -> "Complete" to MaterialTheme.colorScheme.primary
        status == "error" -> "Error" to MaterialTheme.colorScheme.error
        isStreaming -> "Analyzing..." to MaterialTheme.colorScheme.tertiary
        else -> status.replaceFirstChar { it.uppercase() } to MaterialTheme.colorScheme.outline
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.15f),
        modifier = Modifier.padding(end = 8.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isStreaming && status != "complete") {
                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = color)
                Spacer(Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

// ── Starting ────────────────────────────────────────────────────────────

@Composable
private fun StartingContent() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("Leroy is starting up...", style = MaterialTheme.typography.titleMedium)
    }
}

// ═════════════════════════════════════════════════════════════════════════
//  TAB 1 — Analysis (Primary/Default)
// ═════════════════════════════════════════════════════════════════════════

@Composable
private fun AnalysisTab(
    analysis: LeroyAnalysisState,
    isStreaming: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
            // Urgency/driveability banner — always first when present
            val showUrgency = analysis.status == "complete" &&
                analysis.driveability != null && analysis.driveability != "no_restriction"
            if (showUrgency) {
                item(key = "urgency-banner") {
                    UrgencyBanner(
                        driveability = analysis.driveability!!,
                        urgency = analysis.urgency,
                        safetyRisk = analysis.safetyRisk,
                        safetyNotes = analysis.safetyNotes,
                    )
                }
            }

            // Current Assessment
            if (analysis.currentAssessment.summary.isNotBlank()) {
                item(key = "assessment") {
                    AssessmentCard(
                        assessment = analysis.currentAssessment,
                        status = analysis.status,
                        faultDomain = analysis.faultDomain,
                    )
                }
            } else if (isStreaming) {
                item(key = "assessment-loading") { AnalyzingPlaceholder() }
            }

            // Likely Causes
            if (analysis.likelyCauses.isNotEmpty()) {
                item(key = "causes-header") { SectionHeader(Icons.Filled.Warning, "Likely Causes") }
                items(analysis.likelyCauses, key = { "c-${it.id}" }) { CauseCard(it) }
            }

            // Contradictory Signals — data that doesn't fit the leading hypothesis
            if (analysis.contradictorySignals.isNotEmpty()) {
                item(key = "contra-header") {
                    SectionHeader(Icons.Filled.Report, "Contradictory Signals")
                }
                item(key = "contra-body") {
                    ContradictorySignalsCard(analysis.contradictorySignals)
                }
            }

            // Recommended Next Steps
            if (analysis.recommendedNextChecks.isNotEmpty()) {
                item(key = "steps-header") { SectionHeader(Icons.Filled.Checklist, "Recommended Next Steps") }
                items(analysis.recommendedNextChecks, key = { "s-${it.id}" }) { NextStepCard(it) }
            }

            // Missing Evidence — what would raise confidence
            if (analysis.missingEvidence.isNotEmpty() && analysis.status == "complete") {
                item(key = "missing-header") {
                    SectionHeader(Icons.AutoMirrored.Filled.HelpOutline, "Data Gaps")
                }
                item(key = "missing-body") {
                    MissingEvidenceCard(analysis.missingEvidence)
                }
            }

            // Supporting Signals (interpreted, not raw)
            val interpretedSignals = analysis.observedSignals.filter { it.interpretation.isNotBlank() }
            if (interpretedSignals.isNotEmpty()) {
                item(key = "supporting-header") { SectionHeader(Icons.Filled.Insights, "Supporting Signals") }
                items(interpretedSignals, key = { "ss-${it.id}" }) { SupportingSignalRow(it) }
            }

            // Streaming indicator
            if (isStreaming && analysis.status != "complete") {
                item(key = "streaming") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Leroy is working...", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
}

@Composable
private fun AnalyzingPlaceholder() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text("Leroy is analyzing your vehicle...", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ── Urgency Banner ───────────────────────────────────────────────────────

@Composable
private fun UrgencyBanner(
    driveability: String,
    urgency: String?,
    safetyRisk: Boolean,
    safetyNotes: String?,
) {
    val (icon, containerColor, label) = when (driveability) {
        "do_not_drive" -> Triple(
            Icons.Filled.Block,
            MaterialTheme.colorScheme.errorContainer,
            "DO NOT DRIVE — Immediate attention required",
        )
        "drive_to_shop_only" -> Triple(
            Icons.Filled.Warning,
            MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
            "Drive to shop only — Do not continue normal use",
        )
        "monitor_and_schedule" -> Triple(
            Icons.Filled.Schedule,
            MaterialTheme.colorScheme.tertiaryContainer,
            "Schedule service — Monitor closely until repaired",
        )
        else -> return
    }

    val textColor = when (driveability) {
        "do_not_drive" -> MaterialTheme.colorScheme.onErrorContainer
        "drive_to_shop_only" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = textColor)
                Spacer(Modifier.width(10.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!safetyNotes.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(safetyNotes, style = MaterialTheme.typography.bodySmall, color = textColor)
            }
            if (urgency != null && urgency != "routine") {
                Spacer(Modifier.height(4.dp))
                val urgencyLabel = when (urgency) {
                    "immediate" -> "Urgency: Immediate"
                    "within_48_hours" -> "Urgency: Within 48 hours"
                    "schedule_this_week" -> "Urgency: This week"
                    else -> null
                }
                if (urgencyLabel != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = textColor.copy(alpha = 0.15f),
                    ) {
                        Text(
                            urgencyLabel,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

// ── Assessment Card ─────────────────────────────────────────────────────

@Composable
private fun AssessmentCard(
    assessment: AssessmentSummary,
    status: String,
    faultDomain: String? = null,
) {
    val containerColor = when (status) {
        "complete" -> MaterialTheme.colorScheme.primaryContainer
        "error" -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Current Assessment", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                ConfidenceBadge(assessment.confidence)
            }
            if (!faultDomain.isNullOrBlank() && faultDomain != "unknown") {
                Spacer(Modifier.height(6.dp))
                val domainLabel = faultDomain
                    .replace("_", " ")
                    .split(" ")
                    .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                ) {
                    Text(
                        "Domain: $domainLabel",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(assessment.summary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ConfidenceBadge(confidence: String) {
    val (label, color) = when (confidence.lowercase()) {
        "high" -> "High Confidence" to MaterialTheme.colorScheme.primary
        "medium" -> "Medium Confidence" to MaterialTheme.colorScheme.tertiary
        else -> "Low Confidence" to MaterialTheme.colorScheme.outline
    }
    Surface(shape = RoundedCornerShape(8.dp), color = color.copy(alpha = 0.15f)) {
        Text(label, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall, color = color)
    }
}

// ── Cause Card ──────────────────────────────────────────────────────────

@Composable
private fun CauseCard(cause: DiagnosticCauseItem) {
    val hasHypothesisDetails = !cause.whatWouldProve.isNullOrBlank() ||
        !cause.whatWouldDisprove.isNullOrBlank() ||
        cause.contradictingSignals.isNotEmpty()
    var expanded by remember(cause.id) { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(cause.label, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text("${(cause.confidence * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary)
                if (hasHypothesisDetails) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "See reasoning",
                        modifier = Modifier.size(18.dp).clickable { expanded = !expanded },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (cause.confidence > 0) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { cause.confidence.toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
            if (cause.explanation.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(cause.explanation, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Expandable hypothesis reasoning
            if (expanded && hasHypothesisDetails) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(8.dp))

                if (!cause.whatWouldProve.isNullOrBlank()) {
                    HypothesisRow(
                        icon = Icons.Filled.CheckCircle,
                        label = "Confirms if:",
                        text = cause.whatWouldProve,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (!cause.whatWouldDisprove.isNullOrBlank()) {
                    HypothesisRow(
                        icon = Icons.Filled.Cancel,
                        label = "Rules out if:",
                        text = cause.whatWouldDisprove,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if (cause.contradictingSignals.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Report, contentDescription = null,
                            modifier = Modifier.size(14.dp).offset(y = 1.dp),
                            tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text("Doesn't fit:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold)
                            cause.contradictingSignals.forEach { sig ->
                                Text("• $sig",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HypothesisRow(icon: ImageVector, label: String, text: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null,
            modifier = Modifier.size(14.dp).offset(y = 1.dp), tint = color)
        Spacer(Modifier.width(6.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ── Next Step Card ──────────────────────────────────────────────────────

@Composable
private fun NextStepCard(check: NextCheck) {
    val priorityColor = when (check.priority.lowercase()) {
        "high" -> MaterialTheme.colorScheme.error
        "medium" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outline
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Box(modifier = Modifier.size(8.dp).offset(y = 6.dp).background(priorityColor, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(check.action, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                if (check.rationale.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(check.rationale, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ── Supporting Signal Row ───────────────────────────────────────────────

@Composable
private fun SupportingSignalRow(signal: ObservedSignal) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text("\u2022", modifier = Modifier.padding(end = 8.dp, top = 1.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Column {
            if (signal.value != null) {
                Text("${signal.label}: ${signal.value}",
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            } else {
                Text(signal.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            }
            Text(signal.interpretation, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ── Question Bottom Card (pinned) ───────────────────────────────────────

@Composable
private fun QuestionBottomCard(
    question: LeroyEvent.Question,
    onSubmit: (String) -> Unit,
    onSkip: () -> Unit,
) {
    var answer by remember(question.prompt) { mutableStateOf("") }
    var selectedOption by remember(question.prompt) { mutableStateOf<LeroyQuestionOption?>(null) }
    val focusManager = LocalFocusManager.current

    fun doSubmit() {
        val reply = selectedOption?.value ?: answer
        if (reply.isNotBlank()) {
            focusManager.clearFocus()
            onSubmit(reply)
            answer = ""
            selectedOption = null
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth().imePadding(),
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            // Header row with Skip button
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.QuestionMark, contentDescription = null, modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(6.dp))
                Text("Leroy needs your input", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { focusManager.clearFocus(); onSkip() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text("Skip", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                    Spacer(Modifier.width(2.dp))
                    Icon(Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(question.prompt, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer)

            // Multiple choice options
            if (question.options != null && question.responseType != LeroyResponseType.FREE_TEXT) {
                Spacer(Modifier.height(10.dp))
                question.options.forEach { option ->
                    val isSelected = selectedOption?.id == option.id
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable { selectedOption = option },
                        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                        else MaterialTheme.colorScheme.surface,
                    ) {
                        Text(option.label, modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Text input
            if (question.responseType != LeroyResponseType.MULTIPLE_CHOICE) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Type your answer...") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { doSubmit() }),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { doSubmit() },
                modifier = Modifier.fillMaxWidth(),
                enabled = selectedOption != null || answer.isNotBlank(),
            ) { Text("Submit") }
        }
    }
}

// ── Contradictory Signals Card ──────────────────────────────────────────

@Composable
private fun ContradictorySignalsCard(signals: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "These signals don't fit the leading hypothesis — Leroy accounted for them:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            signals.forEach { sig ->
                Row(modifier = Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                    Text("⚠", modifier = Modifier.padding(end = 6.dp, top = 1.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary)
                    Text(sig, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ── Missing Evidence Card ───────────────────────────────────────────────

@Composable
private fun MissingEvidenceCard(items: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "The following data would increase confidence in this diagnosis:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            items.forEach { item ->
                Row(modifier = Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                    Text("→", modifier = Modifier.padding(end = 6.dp, top = 1.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary)
                    Text(item, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════
//  TAB 2 — Customer (service advisor handoff)
// ═════════════════════════════════════════════════════════════════════════

@Composable
private fun CustomerTab(analysis: LeroyAnalysisState) {
    val hasSummary = !analysis.customerSummary.isNullOrBlank()
    val hasConsequence = !analysis.consequenceIfIgnored.isNullOrBlank()

    if (!hasSummary && !hasConsequence && analysis.driveability == null) {
        EmptyTabMessage("Customer summary will appear here once analysis is complete.")
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Driveability verdict — most important, top of the page
        val driveability = analysis.driveability
        if (driveability != null) {
            item(key = "drive-verdict") {
                DriveabilityVerdictCard(driveability, analysis.urgency, analysis.safetyRisk)
            }
        }

        // Plain-English explanation
        if (hasSummary) {
            item(key = "customer-summary-header") {
                SectionHeader(Icons.Filled.Person, "Plain-English Explanation")
            }
            item(key = "customer-summary") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Text(
                        analysis.customerSummary!!,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        // Consequence if ignored
        if (hasConsequence) {
            item(key = "consequence-header") {
                SectionHeader(Icons.Filled.Info, "If Not Repaired")
            }
            item(key = "consequence") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                    ),
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Warning, contentDescription = null,
                            modifier = Modifier.size(18.dp).offset(y = 1.dp),
                            tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            analysis.consequenceIfIgnored!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun DriveabilityVerdictCard(driveability: String, urgency: String?, safetyRisk: Boolean) {
    val (icon, bg, fg, headline) = when (driveability) {
        "do_not_drive" -> listOf(
            Icons.Filled.Block,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            "Do Not Drive This Vehicle",
        )
        "drive_to_shop_only" -> listOf(
            Icons.Filled.Warning,
            MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
            MaterialTheme.colorScheme.error,
            "Drive to Shop Only",
        )
        "monitor_and_schedule" -> listOf(
            Icons.Filled.Schedule,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            "Schedule Repair",
        )
        "no_restriction" -> listOf(
            Icons.Filled.CheckCircle,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            "Safe to Drive",
        )
        else -> return
    }
    @Suppress("UNCHECKED_CAST")
    val bgColor = bg as androidx.compose.ui.graphics.Color
    @Suppress("UNCHECKED_CAST")
    val fgColor = fg as androidx.compose.ui.graphics.Color
    @Suppress("UNCHECKED_CAST")
    val headlineText = headline as String
    @Suppress("UNCHECKED_CAST")
    val iconVec = icon as ImageVector

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(iconVec, contentDescription = null, modifier = Modifier.size(32.dp), tint = fgColor)
            Spacer(Modifier.height(8.dp))
            Text(headlineText, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = fgColor)
            if (urgency != null && urgency != "routine" && urgency != "no_restriction") {
                Spacer(Modifier.height(4.dp))
                val urgencyText = when (urgency) {
                    "immediate" -> "Requires immediate attention"
                    "within_48_hours" -> "Needs attention within 48 hours"
                    "schedule_this_week" -> "Schedule service this week"
                    else -> urgency
                }
                Text(urgencyText, style = MaterialTheme.typography.bodySmall, color = fgColor.copy(alpha = 0.8f))
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════
//  TAB 3 — Signals (raw sensor values)
// ═════════════════════════════════════════════════════════════════════════

@Composable
private fun SignalsTab(signals: List<ObservedSignal>) {
    if (signals.isEmpty()) {
        EmptyTabMessage("No signals observed yet.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(signals, key = { "sig-${it.id}" }) { signal ->
            RawSignalCard(signal)
        }
    }
}

@Composable
private fun RawSignalCard(signal: ObservedSignal) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(signal.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                if (signal.interpretation.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(signal.interpretation, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (signal.value != null) {
                Spacer(Modifier.width(12.dp))
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(signal.value, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════
//  TAB 3 — Activity (change log + conversation)
// ═════════════════════════════════════════════════════════════════════════

@Composable
private fun ActivityTab(
    changeLog: List<ChangeEntry>,
    conversationLog: List<ConversationEntry>,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Activity Log (de-duplicated)
        if (changeLog.isNotEmpty()) {
            item { SectionHeader(Icons.Filled.History, "Activity Log") }
            val deduplicated = changeLog.distinctBy { it.change }
            items(deduplicated, key = { "al-${it.id}" }) { entry ->
                ActivityRow(entry.change, entry.reason)
            }
        }

        // Conversation (all entries, for debug)
        if (conversationLog.isNotEmpty()) {
            item { Spacer(Modifier.height(8.dp)) }
            item { SectionHeader(Icons.Filled.Forum, "Full Conversation (${conversationLog.size})") }
            items(conversationLog) { entry ->
                ConversationRow(entry)
            }
        }
    }
}

@Composable
private fun ActivityRow(change: String, reason: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.Circle, contentDescription = null, modifier = Modifier.size(6.dp).offset(y = 7.dp),
            tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(change, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            if (reason.isNotBlank()) {
                Text(reason, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ConversationRow(entry: ConversationEntry) {
    val icon = when (entry.icon) {
        ConversationIcon.INFO -> Icons.Filled.Info
        ConversationIcon.PROGRESS -> Icons.Filled.Sync
        ConversationIcon.TOOL -> Icons.Filled.Build
        ConversationIcon.QUESTION -> Icons.Filled.QuestionMark
        ConversationIcon.ERROR -> Icons.Filled.Error
    }
    val alpha = if (entry.isInternal) 0.5f else 1f
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp).offset(y = 2.dp),
            tint = (if (entry.isError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = alpha))
        Spacer(Modifier.width(8.dp))
        Text(entry.text, style = MaterialTheme.typography.bodySmall,
            color = (if (entry.isError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = alpha))
    }
}

// ── Shared Components ───────────────────────────────────────────────────

@Composable
private fun SectionHeader(icon: ImageVector, title: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EmptyTabMessage(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ── Error ────────────────────────────────────────────────────────────────

@Composable
private fun ErrorContent(
    message: String,
    lastAnalysis: LeroyAnalysisState?,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        ) {
            Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Error, contentDescription = null,
                    tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(8.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onRetry) { Text("Retry") }
            }
        }

        if (lastAnalysis != null && lastAnalysis.currentAssessment.summary.isNotBlank()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { AssessmentCard(lastAnalysis.currentAssessment, "error") }
                if (lastAnalysis.likelyCauses.isNotEmpty()) {
                    item { SectionHeader(Icons.Filled.Warning, "Last Known Causes") }
                    items(lastAnalysis.likelyCauses) { CauseCard(it) }
                }
            }
        }
    }
}
