package com.fullthrottlediag.app.feature.leroy

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.fullthrottlediag.app.feature.leroy.voice.DeepgramSession
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.fullthrottlediag.app.core.model.LeroyFeedbackRequest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.*
import com.fullthrottlediag.app.ui.components.KeepScreenOn
import com.fullthrottlediag.app.ui.components.LeroyPulseBadge
import com.fullthrottlediag.app.ui.theme.FtdAmber
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import java.util.Locale

@Composable
private fun OpenGraphGroupBanner(
    label: String,
    reason: String,
    onOpen: () -> Unit,
) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(8.dp),
        color = FtdAmber.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, FtdAmber.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                Icons.Filled.ShowChart,
                contentDescription = null,
                tint = FtdAmber,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Open $label graph",
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = FtdAmber,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                if (reason.isNotBlank()) {
                    Text(
                        reason,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                "OPEN",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = FtdAmber,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

private enum class LeroyTab(val label: String) {
    ANALYSIS("Analysis"),
    TEST_PLAN("Test Plan"),
    CUSTOMER("Customer"),
    SIGNALS("Signals"),
    ACTIVITY("Activity"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeroyScreen(
    onBack: () -> Unit,
    onNavigateToEstimate: ((Int) -> Unit)? = null,
    onNavigateToInvoice: ((Int) -> Unit)? = null,
    onNavigateToInspection: ((Int) -> Unit)? = null,
    /** Phase 5 — open the live-data hub on the supplied graph group key. The
     *  caller in [FtdNavGraph] sets [PendingGraphGroupBus] before nav so the
     *  destination ViewModel picks it up on init. */
    onOpenGraphGroup: ((String) -> Unit)? = null,
    viewModel: LeroyViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val feedbackSubmitted by viewModel.feedbackSubmitted.collectAsState()
    val reportLoading by viewModel.reportLoading.collectAsState()
    val reportJson by viewModel.reportJson.collectAsState()
    val progressMessages by viewModel.progressMessages.collectAsState()
    val thinkingStream by viewModel.thinkingStream.collectAsState()
    val priorSessions by viewModel.priorSessions.collectAsState()
    val historyLoaded by viewModel.historyLoaded.collectAsState()
    val authorizeState by viewModel.authorizeState.collectAsState()
    val repairOrderId by viewModel.repairOrderId.collectAsState()
    val roDetail by viewModel.roDetail.collectAsState()
    val roCreateState by viewModel.roCreateState.collectAsState()
    val sessionNotes by viewModel.sessionNotes.collectAsState()
    val sessionNotesLoading by viewModel.sessionNotesLoading.collectAsState()
    val sessionNotesError by viewModel.sessionNotesError.collectAsState()
    val sessionNoteSaving by viewModel.sessionNoteSaving.collectAsState()
    var selectedTab by remember { mutableStateOf(LeroyTab.ANALYSIS) }
    var showFeedbackSheet by remember { mutableStateOf(false) }
    var showNotesSheet by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var showConcernDialog by remember { mutableStateOf(false) }
    var concernInput by remember { mutableStateOf(viewModel.sessionConcern.orEmpty()) }
    val context = LocalContext.current

    fun startLeroyWithOptionalConcern(concern: String?) {
        viewModel.setPendingConcern(concern)
        showConcernDialog = false
        viewModel.startLeroy()
    }

    KeepScreenOn()

    LaunchedEffect(historyLoaded) {
        if (historyLoaded && uiState is LeroyUiState.Idle) {
            if (viewModel.isHistoricalReview) return@LaunchedEffect
            // If we arrived via the persistent banner while a run was in progress,
            // rejoin the existing SSE stream instead of kicking off a fresh analysis.
            val reconnected = viewModel.tryReconnectToActiveRun()
            if (!reconnected) {
                concernInput = viewModel.sessionConcern.orEmpty()
                showConcernDialog = true
            }
        }
    }

    // Voice recognition state
    var isListening by remember { mutableStateOf(false) }
    var voiceText by remember { mutableStateOf("") }
    val hasAudioPermission = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission.value = granted
    }

    // Streaming STT — Deepgram over WebSocket. We instantiate the session
    // lazily when the tech first taps the mic, so screens with voice off
    // pay no WS/auth cost. Falls back to SpeechRecognizer if token mint
    // fails (backend not configured, offline, etc.).
    val voiceScope = rememberCoroutineScope()
    val deepgramSessionState = remember {
        mutableStateOf<DeepgramSession?>(null)
    }
    DisposableEffect(Unit) {
        onDispose {
            deepgramSessionState.value?.dispose()
            deepgramSessionState.value = null
        }
    }

    // Photo evidence capture — hoisted controller hands us compressed JPEG
    // bytes, we forward straight to the Leroy VM which POSTs to the backend.
    var photoErrorMessage by remember { mutableStateOf<String?>(null) }
    val photoCapture = rememberLeroyPhotoCapture(
        onPhotoReady = { base64, mime ->
            viewModel.submitPhoto(imageBase64 = base64, mimeType = mime)
        },
        onError = { msg -> photoErrorMessage = msg },
    )
    LaunchedEffect(photoErrorMessage) {
        val msg = photoErrorMessage ?: return@LaunchedEffect
        timber.log.Timber.tag("LeroyPhoto").w(msg)
        photoErrorMessage = null
    }

    // Generate + share PDF when report JSON arrives
    LaunchedEffect(reportJson) {
        val json = reportJson ?: return@LaunchedEffect
        try {
            val pdfFile = generateReportPdf(context, json)
            val uri = FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", pdfFile,
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Diagnostic Report"))
        } catch (e: Exception) {
            timber.log.Timber.tag("Report").e(e, "PDF generation failed")
        }
    }

    // When a question arrives, switch to Analysis tab automatically
    val pendingQuestion = (uiState as? LeroyUiState.Workspace)?.pendingQuestion
    LaunchedEffect(pendingQuestion) {
        if (pendingQuestion != null) selectedTab = LeroyTab.ANALYSIS
    }

    if (showFeedbackSheet) {
        val ws = uiState as? LeroyUiState.Workspace
        LeroyFeedbackSheet(
            causes = ws?.analysis?.likelyCauses ?: emptyList(),
            onSubmit = { feedback ->
                viewModel.submitFeedback(feedback)
                showFeedbackSheet = false
            },
            onDismiss = { showFeedbackSheet = false },
        )
    }

    if (showNotesSheet) {
        LeroyNotesSheet(
            notes = sessionNotes,
            isLoading = sessionNotesLoading,
            isSaving = sessionNoteSaving,
            errorMessage = sessionNotesError,
            onRefresh = { viewModel.loadSessionNotes() },
            onAddNote = { viewModel.addSessionNote(it) },
            onDismiss = { showNotesSheet = false },
        )
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancel this analysis?") },
            text = { Text("This will stop the current analysis. You can start a new one immediately.") },
            confirmButton = {
                TextButton(onClick = {
                    showCancelDialog = false
                    viewModel.cancelLeroy()
                }) {
                    Text("Cancel Analysis", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Keep Going")
                }
            },
        )
    }

    if (showConcernDialog) {
        CustomerConcernDialog(
            initialValue = concernInput,
            onStart = { concern ->
                concernInput = concern
                startLeroyWithOptionalConcern(concern.takeIf { it.isNotBlank() })
            },
            onDismissWithoutConcern = {
                concernInput = ""
                startLeroyWithOptionalConcern(null)
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LeroyPulseBadge(
                            modifier = Modifier.size(32.dp),
                            size = 32.dp,
                            showWordmark = false,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Leroy")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    when (val s = uiState) {
                        is LeroyUiState.Workspace -> {
                            TextButton(onClick = {
                                showNotesSheet = true
                                viewModel.loadSessionNotes()
                            }) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Notes")
                            }
                            if (s.analysis.status == "complete") {
                                if (reportLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp).padding(end = 4.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    IconButton(onClick = { viewModel.fetchReport() }) {
                                        Icon(Icons.Filled.Share, contentDescription = "Share Report", modifier = Modifier.size(20.dp))
                                    }
                                }
                                if (!feedbackSubmitted) {
                                    TextButton(onClick = { showFeedbackSheet = true }) {
                                        Icon(Icons.Filled.RateReview, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Rate Fix")
                                    }
                                }
                            } else {
                                IconButton(onClick = { showCancelDialog = true }) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Cancel Analysis",
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                    )
                                }
                            }
                            StatusChip(s.analysis.status, s.isStreaming)
                        }
                        is LeroyUiState.Starting -> {
                            TextButton(onClick = {
                                showNotesSheet = true
                                viewModel.loadSessionNotes()
                            }) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Notes")
                            }
                            IconButton(onClick = { showCancelDialog = true }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Cancel Analysis",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                )
                            }
                        }
                        else -> {}
                    }
                },
            )
        },
        bottomBar = {
            val ws = uiState as? LeroyUiState.Workspace

            fun startPlatformRecognizer() {
                if (!SpeechRecognizer.isRecognitionAvailable(context)) return
                isListening = true
                val sr = SpeechRecognizer.createSpeechRecognizer(context)
                sr.setRecognitionListener(object : RecognitionListener {
                    override fun onResults(results: android.os.Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        voiceText = matches?.firstOrNull() ?: ""
                        isListening = false
                        sr.destroy()
                    }
                    override fun onError(error: Int) { isListening = false; sr.destroy() }
                    override fun onReadyForSpeech(p: android.os.Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(p: Float) {}
                    override fun onBufferReceived(p: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(p: android.os.Bundle?) {
                        val partial = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        voiceText = partial?.firstOrNull() ?: voiceText
                    }
                    override fun onEvent(p: Int, q: android.os.Bundle?) {}
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }
                sr.startListening(intent)
            }

            fun startVoice() {
                if (!hasAudioPermission.value) {
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    return
                }

                // Toggle off when already streaming — second tap = stop.
                val existing = deepgramSessionState.value
                if (existing != null && isListening) {
                    existing.stop()
                    return
                }

                voiceScope.launch {
                    val token = viewModel.fetchDeepgramToken()
                    if (token.isNullOrBlank()) {
                        // Backend not configured or transient failure → fall back
                        // to the platform recognizer so voice still works.
                        startPlatformRecognizer()
                        return@launch
                    }
                    isListening = true
                    voiceText = ""
                    val session = DeepgramSession(
                        onPartial = { text -> voiceText = text },
                        onFinal = { text ->
                            voiceText = text
                            isListening = false
                        },
                        onError = { msg ->
                            timber.log.Timber.tag("LeroyVoice").w(msg)
                            isListening = false
                            // On explicit Deepgram error, fall through to platform STT
                            // so the tech isn't stranded with a dead mic button.
                            deepgramSessionState.value = null
                            startPlatformRecognizer()
                        },
                        onClosed = {
                            isListening = false
                            deepgramSessionState.value = null
                        },
                    )
                    deepgramSessionState.value = session
                    session.start(accessToken = token)
                }
            }

            // When the SSE stream closes without a terminal event AND without a pending
            // question, the backend is still working internally (graph mid-step or
            // recovering). We do NOT fabricate a question — prompting the user to type
            // anything would be a bad UX since Leroy isn't actually waiting on them.
            // Instead the ViewModel auto-polls the snapshot endpoint to detect when
            // the run resumes or completes; we show a passive "still working" chat bar.
            val effectiveQuestion = ws?.pendingQuestion

            if (effectiveQuestion != null) {
                QuestionBottomCard(
                    question = effectiveQuestion,
                    onSubmit = { viewModel.submitReply(it) },
                    onSkip = { viewModel.skipQuestion() },
                    isListening = isListening,
                    voiceText = voiceText,
                    onVoiceStart = { startVoice() },
                    onVoiceClear = { voiceText = "" },
                )
            } else if (ws != null || uiState is LeroyUiState.Error) {
                // Treat "paused without question" as streaming=true from the chat bar's
                // perspective so the user sees a working indicator instead of an
                // enabled send button that looks like Leroy is waiting on them.
                val isPausedWithoutQuestion = ws != null
                    && !ws.isStreaming
                    && ws.pendingQuestion == null
                    && ws.analysis.status != "complete"
                TechnicianChatBar(
                    isStreaming = (ws?.isStreaming == true) || isPausedWithoutQuestion,
                    onSend = { viewModel.sendMessage(it) },
                    isListening = isListening,
                    voiceText = voiceText,
                    onVoiceStart = { startVoice() },
                    onVoiceClear = { voiceText = "" },
                    onPhotoCapture = { photoCapture.launch() },
                )
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val state = uiState) {
                is LeroyUiState.Idle, is LeroyUiState.Starting -> StartingContent(progressMessages)

                is LeroyUiState.Workspace -> {
                    TabRow(selectedTab, state) { selectedTab = it }

                    // Phase 5 — graph group CTA. Sticky between tabs; null on
                    // legacy server / when no rule matched. Tap loads the group
                    // on the live data screen via PendingGraphGroupBus.
                    state.suggestedGraphGroup?.let { group ->
                        OpenGraphGroupBanner(
                            label = group.label,
                            reason = group.reason,
                            onOpen = { onOpenGraphGroup?.invoke(group.groupKey) },
                        )
                    }

                    when (selectedTab) {
                        LeroyTab.ANALYSIS -> AnalysisTab(
                            analysis = state.analysis,
                            isStreaming = state.isStreaming,
                            progressMessages = progressMessages,
                            thinkingStream = thinkingStream,
                            pendingQuestionPrompt = state.pendingQuestion?.prompt,
                        )
                        LeroyTab.TEST_PLAN -> TestPlanTab(state.analysis)
                        LeroyTab.CUSTOMER -> CustomerTab(
                            analysis = state.analysis,
                            isStreaming = state.isStreaming,
                            onSendToCustomer = { data ->
                                viewModel.sendToCustomer(
                                    quote = data.quote,
                                    customerName = data.customerName,
                                    customerPhone = data.customerPhone,
                                    customerEmail = data.customerEmail,
                                )
                            },
                            authorizeState = authorizeState,
                            onResetAuthorize = { viewModel.resetAuthorizeState() },
                            repairOrderId = repairOrderId,
                            roDetail = roDetail,
                            onCreateRepairOrder = { viewModel.createRepairOrderForSession() },
                            roCreateState = roCreateState,
                            onResetRoCreateState = { viewModel.resetRoCreateState() },
                            onNavigateToEstimate = onNavigateToEstimate,
                            onNavigateToInvoice = onNavigateToInvoice,
                            onNavigateToInspection = onNavigateToInspection,
                        )
                        LeroyTab.SIGNALS -> SignalsTab(state.analysis)
                        LeroyTab.ACTIVITY -> ActivityTab(
                            changeLog = state.analysis.changeLog,
                            conversationLog = state.conversationLog,
                            priorSessions = priorSessions,
                            thinkingStream = thinkingStream,
                            progressMessages = progressMessages,
                            isStreaming = state.isStreaming,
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

@Composable
private fun CustomerConcernDialog(
    initialValue: String,
    onStart: (String) -> Unit,
    onDismissWithoutConcern: () -> Unit,
) {
    var concern by remember(initialValue) { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismissWithoutConcern,
        title = { Text("What brought the vehicle in?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Add the customer's complaint or symptoms if you have them. This is optional.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = concern,
                    onValueChange = { concern = it },
                    label = { Text("Customer concern (optional)") },
                    placeholder = { Text("Example: intermittent stall when hot") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 5,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onStart(concern.trim()) }) {
                Text("Start Analysis")
            }
        },
    )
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
        val isComplete = state.analysis.status == "complete"
        tabs.forEach { tab ->
            // Suppress badge counts until analysis is complete so partial data
            // doesn't surface through tab indicators while Leroy is still working.
            val badgeCount = if (!isComplete && tab != LeroyTab.ACTIVITY) {
                null
            } else when (tab) {
                LeroyTab.TEST_PLAN -> state.analysis.recommendedNextChecks.size.takeIf { it > 0 }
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
private fun StartingContent(progressMessages: List<String> = emptyList()) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LeroyPulseBadge(
            modifier = Modifier.size(72.dp),
            size = 72.dp,
            showWordmark = true,
            contentDescription = "Leroy",
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Connecting to Leroy…",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (progressMessages.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            ThinkingStrip(
                messages = progressMessages,
                isVisible = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
            )
        }
    }
}

// ── Thinking Strip ───────────────────────────────────────────────────────
//
// Compact, auto-scrolling rolling display of user-safe progress phrases.
// Never shows raw chain-of-thought — only the curated phrases from
// LeroyViewModel.toUserSafePhrase().  Fixed max height; older lines dim
// as they scroll up.

@Composable
fun ThinkingStrip(
    messages: List<String>,
    isVisible: Boolean,
    modifier: Modifier = Modifier,
    thinkingStream: String = "",
) {
    val listState = rememberLazyListState()
    val pulse = rememberInfiniteTransition(label = "pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dotAlpha",
    )

    // Auto-scroll progress phrases to the newest item
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    AnimatedVisibility(
        visible = isVisible && (messages.isNotEmpty() || thinkingStream.isNotEmpty()),
        enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { -it / 2 },
        exit = fadeOut(tween(400)),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                // Leroy logo + status header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 6.dp),
                ) {
                    LeroyPulseBadge(
                        modifier = Modifier.size(20.dp).alpha(dotAlpha),
                        size = 20.dp,
                        showWordmark = false,
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        if (thinkingStream.isNotEmpty()) "Leroy is reasoning" else "Leroy is thinking",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    )
                }

                // Rolling progress phrases
                if (messages.isNotEmpty()) {
                    val visibleMessages = messages.takeLast(5)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(visibleMessages.size) { index ->
                            val isLatest = index == visibleMessages.lastIndex
                            val textAlpha = when {
                                isLatest -> 0.90f
                                index == visibleMessages.lastIndex - 1 -> 0.60f
                                index == visibleMessages.lastIndex - 2 -> 0.38f
                                else -> 0.22f
                            }
                            Text(
                                text = visibleMessages[index],
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = textAlpha),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(),
                            )
                        }
                    }
                }

                // Live reasoning text (non-JSON) — only shown when present
                if (thinkingStream.isNotEmpty()) {
                    if (messages.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f),
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    val displayText = if (thinkingStream.length > 2000) {
                        "…" + thinkingStream.takeLast(2000)
                    } else {
                        thinkingStream
                    }
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

// ═════════════════════════════════════════════════════════════════════════
//  TAB 1 — Analysis (Primary/Default)
// ═════════════════════════════════════════════════════════════════════════

@Composable
private fun AnalysisTab(
    analysis: LeroyAnalysisState,
    isStreaming: Boolean,
    progressMessages: List<String> = emptyList(),
    thinkingStream: String = "",
    pendingQuestionPrompt: String? = null,
) {
    val isComplete = analysis.status == "complete"
    val showThinkingStrip = isStreaming && !isComplete

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
            // ThinkingStrip — compact rolling status at the very top while streaming
            if (showThinkingStrip) {
                item(key = "thinking-strip") {
                    ThinkingStrip(
                        messages = progressMessages,
                        isVisible = showThinkingStrip,
                        modifier = Modifier.fillMaxWidth(),
                        thinkingStream = thinkingStream,
                    )
                }
            }

            // Pre-completion states: show only a placeholder, never partial structured cards
            if (!isComplete) {
                if (isStreaming) {
                    item(key = "analyzing-placeholder") { AnalyzingPlaceholder() }
                } else if (!pendingQuestionPrompt.isNullOrBlank()) {
                    item(key = "waiting-placeholder") {
                        WaitingForInputPlaceholder(questionPrompt = pendingQuestionPrompt)
                    }
                } else {
                    // No pending question + stream ended without terminal = backend is
                    // still working internally. Show a passive "still working" indicator
                    // instead of prompting the user for input they don't need to provide.
                    item(key = "still-working-placeholder") { AnalyzingPlaceholder() }
                }
                item { Spacer(Modifier.height(8.dp)) }
                return@LazyColumn
            }

            // ── From here down: only renders once analysis.status == "complete" ──

            // Urgency/driveability banner — always first when present
            val driveabilityValue = analysis.driveability
            if (driveabilityValue != null && driveabilityValue != "no_restriction") {
                item(key = "urgency-banner") {
                    UrgencyBanner(
                        driveability = driveabilityValue,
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
            if (analysis.missingEvidence.isNotEmpty()) {
                item(key = "missing-header") {
                    @Suppress("DEPRECATION")
                    SectionHeader(Icons.Filled.Help, "Data Gaps")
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

            // Empty-state guard — if we reached here and have nothing to show
            // (all fields blank/empty), the session data isn't available locally.
            // Show a neutral card rather than a blank white screen.
            val hasContent = analysis.currentAssessment.summary.isNotBlank()
                || analysis.likelyCauses.isNotEmpty()
                || analysis.recommendedNextChecks.isNotEmpty()
                || analysis.observedSignals.isNotEmpty()
                || analysis.contradictorySignals.isNotEmpty()
                || analysis.missingEvidence.isNotEmpty()
                || analysis.faultDomain != null
                || !analysis.customerSummary.isNullOrBlank()
            if (!hasContent) {
                item(key = "no-data-placeholder") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Filled.SmartToy,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            )
                            Text(
                                "Analysis details unavailable",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "The full breakdown for this session couldn't be retrieved. " +
                                    "Tap \"Continue with Leroy\" to start a fresh analysis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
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

@Composable
private fun WaitingForInputPlaceholder(questionPrompt: String? = null) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Filled.QuestionAnswer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Leroy is waiting for your input",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                if (!questionPrompt.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        questionPrompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Answer or skip the question below to continue. Results will appear once analysis is complete.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                )
            }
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
            val displaySummary = assessment.summary
                .takeUnless { it.looksLikeRawJson() }
                ?: "Analysis complete. Open the Activity tab to see the full session log."
            Text(displaySummary, style = MaterialTheme.typography.bodyMedium)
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
    isListening: Boolean = false,
    voiceText: String = "",
    onVoiceStart: () -> Unit = {},
    onVoiceClear: () -> Unit = {},
) {
    var answer by remember(question.prompt) { mutableStateOf("") }
    var selectedOption by remember(question.prompt) { mutableStateOf<LeroyQuestionOption?>(null) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(voiceText) {
        if (voiceText.isNotBlank()) answer = voiceText
    }

    fun doSubmit() {
        val reply = selectedOption?.value ?: answer
        if (reply.isNotBlank()) {
            focusManager.clearFocus()
            onSubmit(reply)
            answer = ""
            selectedOption = null
            onVoiceClear()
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

            // Multiple choice options — only when options are present
            val hasOptions = !question.options.isNullOrEmpty()
            val showOptions = hasOptions && question.responseType != LeroyResponseType.FREE_TEXT
            // Show text field when: FREE_TEXT, HYBRID, or MULTIPLE_CHOICE with no options (fallback)
            val showTextField = question.responseType != LeroyResponseType.MULTIPLE_CHOICE || !hasOptions

            if (showOptions) {
                Spacer(Modifier.height(10.dp))
                question.options.orEmpty().forEach { option ->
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

            if (showTextField) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = answer,
                        onValueChange = { answer = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(if (isListening) "Listening..." else "Type or tap mic...") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { doSubmit() }),
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = onVoiceStart,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (isListening) MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                            else MaterialTheme.colorScheme.primaryContainer,
                        ),
                    ) {
                        Icon(
                            if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                            contentDescription = "Voice input",
                            tint = if (isListening) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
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

// ── Technician Chat Bar (always visible) ────────────────────────────────

@Composable
private fun TechnicianChatBar(
    isStreaming: Boolean,
    onSend: (String) -> Unit,
    isListening: Boolean = false,
    voiceText: String = "",
    onVoiceStart: () -> Unit = {},
    onVoiceClear: () -> Unit = {},
    onPhotoCapture: (() -> Unit)? = null,
) {
    var message by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(voiceText) {
        if (voiceText.isNotBlank()) message = voiceText
    }

    fun doSend() {
        val text = message.trim()
        if (text.isNotBlank()) {
            focusManager.clearFocus()
            onSend(text)
            message = ""
            onVoiceClear()
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth().imePadding(),
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (isStreaming) {
                Row(
                    modifier = Modifier.padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(10.dp),
                        strokeWidth = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Leroy is working — you can still ask questions",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (isListening) "Listening..." else "Ask Leroy a question...") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { doSend() }),
                    maxLines = 3,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    ),
                )
                Spacer(Modifier.width(6.dp))
                if (onPhotoCapture != null) {
                    IconButton(
                        onClick = onPhotoCapture,
                        modifier = Modifier.size(40.dp),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    ) {
                        Icon(
                            Icons.Filled.PhotoCamera,
                            contentDescription = "Attach photo",
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(
                    onClick = onVoiceStart,
                    modifier = Modifier.size(40.dp),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (isListening) MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Icon(
                        if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                        contentDescription = "Voice input",
                        modifier = Modifier.size(20.dp),
                        tint = if (isListening) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = { doSend() },
                    modifier = Modifier.size(40.dp),
                    enabled = message.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    ),
                ) {
                    @Suppress("DEPRECATION")
                    Icon(
                        Icons.Filled.Send,
                        contentDescription = "Send",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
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

// ── Test Plan Tab ────────────────────────────────────────────────────────

@Composable
private fun TestPlanTab(analysis: LeroyAnalysisState) {
    if (analysis.status != "complete") {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                "Test plan will appear once Leroy completes analysis.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val causes = analysis.likelyCauses
    val steps = analysis.recommendedNextChecks

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {

        val faultDomainValue = analysis.faultDomain
        if (faultDomainValue != null) {
            item(key = "domain") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                    ),
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Category, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Fault Domain", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(faultDomainValue.replace("_", " ").replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (causes.isNotEmpty()) {
            item(key = "hypotheses-header") {
                Text("Hypotheses to Test", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            items(causes, key = { "tp-${it.id}" }) { cause ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                cause.label.ifBlank { "Unknown cause" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            ConfidenceBadge(cause.confidence)
                        }
                        if (cause.explanation.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(cause.explanation, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!cause.whatWouldProve.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Row {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Proves it: ${cause.whatWouldProve}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (!cause.whatWouldDisprove.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Row {
                                Icon(Icons.Filled.Cancel, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Rules it out: ${cause.whatWouldDisprove}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        if (steps.isNotEmpty()) {
            item(key = "steps-header") {
                Spacer(Modifier.height(4.dp))
                Text("Next Steps", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            items(steps, key = { "tp-s-${it.id}" }) { step ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        val priorityColor = when (step.priority.lowercase()) {
                            "high" -> MaterialTheme.colorScheme.error
                            "medium" -> FtdAmber
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = priorityColor.copy(alpha = 0.15f),
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Text(
                                step.priority.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold, color = priorityColor,
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(step.action, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium)
                            if (step.rationale.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(step.rationale, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ConfidenceBadge(confidence: Double) {
    val label = when {
        confidence >= 0.75 -> "HIGH"
        confidence >= 0.4 -> "MED"
        else -> "LOW"
    }
    val color = when {
        confidence >= 0.75 -> MaterialTheme.colorScheme.primary
        confidence >= 0.4 -> FtdAmber
        else -> MaterialTheme.colorScheme.error
    }
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = 0.15f),
    ) {
        Text(
            "${(confidence * 100).toInt()}% $label",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = color),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

// ── Customer Tab ─────────────────────────────────────────────────────────

@Composable
private fun CustomerTab(
    analysis: LeroyAnalysisState,
    isStreaming: Boolean = false,
    onSendToCustomer: ((com.fullthrottlediag.app.feature.authorize.SendToCustomerData) -> Unit)? = null,
    authorizeState: LeroyViewModel.AuthorizeState = LeroyViewModel.AuthorizeState.Idle,
    onResetAuthorize: (() -> Unit)? = null,
    repairOrderId: Int? = null,
    roDetail: com.fullthrottlediag.app.core.model.RepairOrderDetail? = null,
    onCreateRepairOrder: (() -> Unit)? = null,
    roCreateState: LeroyViewModel.RoCreateState = LeroyViewModel.RoCreateState.Idle,
    onResetRoCreateState: (() -> Unit)? = null,
    onNavigateToEstimate: ((Int) -> Unit)? = null,
    onNavigateToInvoice: ((Int) -> Unit)? = null,
    onNavigateToInspection: ((Int) -> Unit)? = null,
) {
    if (analysis.status != "complete") {
        EmptyTabMessage("Customer summary will appear once Leroy completes analysis.")
        return
    }

    val hasSummary = !analysis.customerSummary.isNullOrBlank()
    val hasConsequence = !analysis.consequenceIfIgnored.isNullOrBlank()

    if (!hasSummary && !hasConsequence && analysis.driveability == null) {
        EmptyTabMessage("Customer summary will appear here once analysis is complete.")
        return
    }

    var showSendSheet by remember { mutableStateOf(false) }

    val demoQuote = remember(analysis) {
        RepairQuote(
            laborLines = analysis.recommendedNextChecks.mapIndexed { i, check ->
                LaborLine(
                    description = check.action,
                    hours = 1.0,
                    rateCents = 15000,
                    status = "provisional",
                )
            },
        )
    }

    if (showSendSheet && onSendToCustomer != null) {
        com.fullthrottlediag.app.feature.authorize.SendToCustomerSheet(
            quote = demoQuote,
            onSend = { data ->
                onSendToCustomer(data)
                showSendSheet = false
            },
            onDismiss = { showSendSheet = false },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Authorization status banner
        when (authorizeState) {
            is LeroyViewModel.AuthorizeState.Sent -> {
                item(key = "auth-sent") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Estimate sent to customer",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "They'll receive an SMS/email with a link to approve",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }
            is LeroyViewModel.AuthorizeState.Failed -> {
                item(key = "auth-error") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                authorizeState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
            else -> {}
        }

        // Driveability verdict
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
                        analysis.customerSummary.orEmpty(),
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
                            analysis.consequenceIfIgnored.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // ── AI Findings ──────────────────────────────────────────────────
        val findings = roDetail?.findings.orEmpty()
        if (findings.isNotEmpty()) {
            item(key = "findings-header") {
                SectionHeader(Icons.Filled.Search, "AI Findings (${findings.size})")
            }
            items(findings, key = { "finding-${it.id}" }) { finding ->
                CustomerFindingRow(finding)
            }
        }

        // ── Shop Actions ─────────────────────────────────────────────────
        if (!isStreaming && hasSummary) {
            item(key = "shop-actions-header") {
                Spacer(Modifier.height(4.dp))
                SectionHeader(Icons.Filled.Build, "Shop Actions")
            }

            if (repairOrderId == null) {
                item(key = "create-ro") {
                    when (roCreateState) {
                        is LeroyViewModel.RoCreateState.Creating -> {
                            OutlinedButton(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Creating Repair Order…", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        is LeroyViewModel.RoCreateState.Failed -> {
                            Column {
                                OutlinedButton(
                                    onClick = {
                                        onResetRoCreateState?.invoke()
                                        onCreateRepairOrder?.invoke()
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Retry Create Repair Order", fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.error)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    (roCreateState as LeroyViewModel.RoCreateState.Failed).message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        else -> {
                            OutlinedButton(
                                onClick = { onCreateRepairOrder?.invoke() },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Create Repair Order", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                item(key = "shop-action-chips") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val roId = repairOrderId
                        ShopActionChip(
                            icon = Icons.Filled.RequestQuote,
                            label = "Estimate",
                            onClick = { onNavigateToEstimate?.invoke(roId) },
                            modifier = Modifier.weight(1f),
                        )
                        ShopActionChip(
                            icon = Icons.Filled.Receipt,
                            label = "Invoice",
                            onClick = { onNavigateToInvoice?.invoke(roId) },
                            modifier = Modifier.weight(1f),
                        )
                        ShopActionChip(
                            icon = Icons.Filled.Checklist,
                            label = "Inspect",
                            onClick = { onNavigateToInspection?.invoke(roId) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                val roStatus = roDetail?.repairOrder?.status
                if (roStatus != null) {
                    item(key = "ro-status") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "RO #${roDetail?.repairOrder?.orderNumber ?: repairOrderId}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            ) {
                                Text(
                                    roStatus.replace("_", " ").uppercase(),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Send to Customer button
        if (!isStreaming && hasSummary && authorizeState is LeroyViewModel.AuthorizeState.Idle) {
            item(key = "send-to-customer") {
                Button(
                    onClick = { showSendSheet = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send Estimate to Customer", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (authorizeState is LeroyViewModel.AuthorizeState.Sending) {
            item(key = "send-loading") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Sending estimate…", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ShopActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CustomerFindingRow(finding: com.fullthrottlediag.app.core.model.DiagnosticFinding) {
    val severityColor = when (finding.severity?.uppercase()) {
        "SAFETY", "URGENT" -> MaterialTheme.colorScheme.error
        "WARNING" -> FtdAmber
        else -> MaterialTheme.colorScheme.primary
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(
                when (finding.severity?.uppercase()) {
                    "SAFETY", "URGENT" -> Icons.Filled.Warning
                    else -> Icons.Filled.Flag
                },
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = severityColor,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(finding.title, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold)
                val findingDescription = finding.description
                if (!findingDescription.isNullOrBlank()) {
                    Text(findingDescription, style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(modifier = Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    finding.severity?.let { sev ->
                        Surface(shape = RoundedCornerShape(4.dp), color = severityColor.copy(alpha = 0.15f)) {
                            Text(sev, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall, color = severityColor)
                        }
                    }
                    finding.source?.let { src ->
                        Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(src.replace("_", " "), modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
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
private fun SignalsTab(analysis: LeroyAnalysisState) {
    if (analysis.status != "complete") {
        EmptyTabMessage("Observed signals will appear once Leroy completes analysis.")
        return
    }
    val signals = analysis.observedSignals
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
    priorSessions: List<LeroySessionSummary> = emptyList(),
    thinkingStream: String = "",
    progressMessages: List<String> = emptyList(),
    isStreaming: Boolean = false,
) {
    val safeThinkingStream = thinkingStream.takeUnless { it.isInternalLeroyTrace() }.orEmpty()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // User-safe activity trace. Raw model/JSON deltas are intentionally
        // suppressed; structured Analysis/Signals/Test Plan tabs carry the
        // diagnostic detail.
        val hasReasoning = safeThinkingStream.isNotBlank() || progressMessages.isNotEmpty()
        if (hasReasoning) {
            item(key = "reasoning-header") {
                SectionHeader(Icons.Filled.Psychology, "Leroy's Reasoning")
            }
            if (progressMessages.isNotEmpty()) {
                item(key = "reasoning-steps") {
                    ReasoningStepsBlock(progressMessages)
                }
            }
            if (safeThinkingStream.isNotBlank()) {
                item(key = "reasoning-stream") {
                    ReasoningStreamBlock(safeThinkingStream, isStreaming)
                }
            }
            item(key = "reasoning-divider") {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
            }
        }

        // Prior sessions summary
        val completedPrior = priorSessions.filter { it.status == "completed" }
        if (completedPrior.size > 1) {
            item { SectionHeader(Icons.Filled.History, "Prior Analyses (${completedPrior.size - 1})") }
            items(completedPrior.drop(1), key = { "prior-${it.leroyId}" }) { session ->
                PriorSessionRow(session)
            }
            item {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
            }
        }

        // Activity Log (de-duplicated)
        if (changeLog.isNotEmpty()) {
            item { SectionHeader(Icons.Filled.History, "Activity Log") }
            val deduplicated = changeLog.distinctBy { it.change }
            items(deduplicated, key = { "al-${it.id}" }) { entry ->
                ActivityRow(entry.change, entry.reason)
            }
        }

        // Conversation (all entries)
        if (conversationLog.isNotEmpty()) {
            item { Spacer(Modifier.height(8.dp)) }
            item { SectionHeader(Icons.Filled.Forum, "Full Conversation (${conversationLog.size})") }
            items(conversationLog) { entry ->
                ConversationRow(entry)
            }
        }

        if (!hasReasoning && changeLog.isEmpty() && conversationLog.isEmpty() && completedPrior.size <= 1) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No activity yet — Leroy's reasoning will appear here as it works.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReasoningStepsBlock(steps: List<String>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                "Steps (${steps.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            steps.forEachIndexed { idx, step ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        "${idx + 1}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.width(24.dp),
                    )
                    Text(
                        step,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReasoningStreamBlock(text: String, isStreaming: Boolean) {
    var expanded by remember { mutableStateOf(true) }
    val previewLength = 1200
    val isLong = text.length > previewLength
    val displayText = if (!expanded && isLong) text.takeLast(previewLength) + "\n\n…(tap to show full reasoning)" else text

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = if (isStreaming) 0.45f else 0.15f),
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Live reasoning trace",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${text.length} chars",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                if (isLong) {
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = { expanded = !expanded },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(
                            if (expanded) "Collapse" else "Expand",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                displayText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = isLong) { expanded = !expanded },
            )
        }
    }
}

@Composable
private fun PriorSessionRow(session: LeroySessionSummary) {
    val dateText = session.createdAt?.take(16)?.replace("T", " ") ?: "Unknown date"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.SmartToy,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${session.messageCount} msgs",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            // session.conclusion from the backend is often a JSON blob
            // (conclusion_json column). Strip it before displaying — show
            // pathTaken instead, which is always a human-readable string.
            val conclusionDisplay = session.conclusion
                ?.takeIf { it.isNotBlank() && !it.trimStart().startsWith("{") }
                ?.take(200)
                ?.let { it + if (session.conclusion.length > 200) "…" else "" }
                ?: session.pathTaken?.replaceFirstChar { it.uppercaseChar() }
            if (!conclusionDisplay.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    conclusionDisplay,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    maxLines = 3,
                )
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

/** True when [text] looks like a raw JSON blob the user should never see. */
private fun String.isRawJsonBlob(): Boolean {
    val t = trimStart()
    return (t.startsWith("{") || t.startsWith("[")) && length > 50
}

/**
 * True when [text] looks like raw JSON or a JSON key-value fragment rather
 * than a human-readable sentence.  Used to gate display of assessment
 * summaries that the LLM sometimes populates with workspace field names.
 */
private fun String.looksLikeRawJson(): Boolean {
    val t = trim()
    if (t.isBlank()) return false
    if (t.startsWith("{") || t.startsWith("[")) return true
    // JSON key-value fragment: "some_key": "some_value"
    if (t.startsWith("\"") && t.contains("\":")) return true
    // snake_case field name followed by colon — common in leaked workspace JSON
    val snakeKeyVal = Regex("""^"?[a-z_]+[a-z]"?\s*:\s*""")
    if (snakeKeyVal.containsMatchIn(t)) return true
    return false
}

/** True when [text] is a formatted internal Leroy workspace/model trace. */
private fun String.isInternalLeroyTrace(): Boolean {
    val t = trim()
    if (t.isBlank()) return false
    if (isRawJsonBlob()) return true

    val internalMarkers = listOf(
        "Id:",
        "Label:",
        "Value:",
        "Interpretation:",
        "Current assessment:",
        "Likely causes:",
        "Observed signals:",
        "Questions for technician:",
        "Change log:",
        "User visible message:",
    )
    val markerCount = internalMarkers.count { marker -> t.contains(marker) }
    return markerCount >= 3
}

@Composable
private fun ConversationRow(entry: ConversationEntry) {
    // Ultimate safety net: if the text is a raw JSON blob that slipped through
    // all earlier filters, suppress the row entirely rather than show the user
    // a wall of curly-brace noise.
    if (entry.text.isRawJsonBlob()) return

    val isUserMessage = entry.text.startsWith("You: ")
    val icon = when {
        isUserMessage -> Icons.Filled.Person
        entry.icon == ConversationIcon.INFO -> Icons.Filled.Info
        entry.icon == ConversationIcon.PROGRESS -> Icons.Filled.Sync
        entry.icon == ConversationIcon.TOOL -> Icons.Filled.Build
        entry.icon == ConversationIcon.QUESTION -> Icons.Filled.QuestionMark
        entry.icon == ConversationIcon.ERROR -> Icons.Filled.Error
        else -> Icons.Filled.Info
    }
    val alpha = if (entry.isInternal) 0.5f else 1f

    if (isUserMessage) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp).offset(y = 2.dp),
                    tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(entry.text.removePrefix("You: "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface)
            }
        }
    } else {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeroyNotesSheet(
    notes: List<SessionNote>,
    isLoading: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onAddNote: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var noteInput by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Session Notes",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                }
            }

            Text(
                "Add customer concerns, advisor updates, or what the tech finds while diagnosing. Leroy will use these notes on the next analysis run.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                label = { Text("Add a note") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
            )

            Button(
                onClick = {
                    val text = noteInput.trim()
                    if (text.isNotBlank()) {
                        onAddNote(text)
                        noteInput = ""
                    }
                },
                enabled = noteInput.isNotBlank() && !isSaving,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (isSaving) "Saving..." else "Add Note")
            }

            errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            if (notes.isEmpty() && !isLoading) {
                Text(
                    "No notes yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                notes.forEach { note ->
                    SessionNoteCard(note)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SessionNoteCard(note: SessionNote) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    note.authorName.ifBlank { "Technician" },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                note.createdAt?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        formatSessionNoteTime(it),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(note.content, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun formatSessionNoteTime(value: String): String =
    value.replace("T", " ").removeSuffix("Z").take(16)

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
                Button(onClick = onRetry) { Text("Start Fresh Analysis") }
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

// ── Confirmed Fix Feedback Sheet ─────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeroyFeedbackSheet(
    causes: List<DiagnosticCauseItem>,
    onSubmit: (LeroyFeedbackRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    var correctIndex by remember { mutableStateOf<Int?>(null) }
    var incorrectIndices by remember { mutableStateOf(setOf<Int>()) }
    var issueResolved by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf("") }
    var actualCause by remember { mutableStateOf("") }

    val diagnosisCorrect = correctIndex != null

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "What fixed it?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Help Leroy learn from this repair. Your feedback improves future diagnoses.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (causes.isNotEmpty()) {
                Text(
                    "Which cause was correct?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                causes.forEachIndexed { index, cause ->
                    val isCorrect = correctIndex == index
                    val isWrong = index in incorrectIndices
                    val borderColor = when {
                        isCorrect -> MaterialTheme.colorScheme.primary
                        isWrong -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    val bgColor = when {
                        isCorrect -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                        isWrong -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)
                        else -> MaterialTheme.colorScheme.surface
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, borderColor, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                when {
                                    isCorrect -> {
                                        correctIndex = null
                                    }
                                    isWrong -> {
                                        incorrectIndices = incorrectIndices - index
                                    }
                                    correctIndex == null -> {
                                        correctIndex = index
                                        incorrectIndices = incorrectIndices - index
                                    }
                                    else -> {
                                        incorrectIndices = incorrectIndices + index
                                    }
                                }
                            },
                        color = bgColor,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                when {
                                    isCorrect -> Icons.Filled.CheckCircle
                                    isWrong -> Icons.Filled.Cancel
                                    else -> Icons.Filled.RadioButtonUnchecked
                                },
                                contentDescription = null,
                                tint = when {
                                    isCorrect -> MaterialTheme.colorScheme.primary
                                    isWrong -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                },
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    cause.label.ifBlank { "Cause ${index + 1}" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                if (cause.explanation.isNotBlank()) {
                                    Text(
                                        cause.explanation,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                    )
                                }
                            }
                        }
                    }
                }

                if (causes.size > 1 && correctIndex != null) {
                    Text(
                        "Tap others to mark as wrong",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (correctIndex == null) {
                OutlinedTextField(
                    value = actualCause,
                    onValueChange = { actualCause = it },
                    label = { Text("What was the actual cause?") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Issue resolved?", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.weight(1f))
                Switch(
                    checked = issueResolved,
                    onCheckedChange = { issueResolved = it },
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )

            Button(
                onClick = {
                    onSubmit(
                        LeroyFeedbackRequest(
                            diagnosisCorrect = diagnosisCorrect,
                            correctHypothesisIndex = correctIndex,
                            actualRootCause = actualCause.takeIf { it.isNotBlank() },
                            issueResolved = issueResolved,
                            incorrectHypothesisIndices = incorrectIndices.toList(),
                            technicianNotes = notes.takeIf { it.isNotBlank() },
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                @Suppress("DEPRECATION")
                Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Submit Feedback")
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

// ── PDF Report Generator ─────────────────────────────────────────────────

private fun generateReportPdf(context: android.content.Context, reportJsonStr: String): File {
    val json = Json { ignoreUnknownKeys = true }
    val root = json.parseToJsonElement(reportJsonStr).jsonObject

    val vehicle = root["vehicle"]?.jsonObject
    val session = root["session"]?.jsonObject
    val findings = root["diagnostic_findings"]?.jsonObject
    val aiAnalysis = root["ai_analysis"]?.jsonObject
    val outcome = root["repair_outcome"]?.jsonObject

    val doc = PdfDocument()
    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
    val page = doc.startPage(pageInfo)
    val canvas = page.canvas

    val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true; color = android.graphics.Color.parseColor("#E65100") }
    val headerPaint = Paint().apply { textSize = 13f; isFakeBoldText = true; color = android.graphics.Color.parseColor("#333333") }
    val bodyPaint = Paint().apply { textSize = 11f; color = android.graphics.Color.parseColor("#444444") }
    val smallPaint = Paint().apply { textSize = 9f; color = android.graphics.Color.parseColor("#888888") }

    var y = 40f
    fun drawLine(text: String, paint: Paint, indent: Float = 30f) {
        val maxWidth = pageInfo.pageWidth - indent - 30f
        val words = text.split(" ")
        val sb = StringBuilder()
        for (word in words) {
            val test = if (sb.isEmpty()) word else "$sb $word"
            if (paint.measureText(test) > maxWidth && sb.isNotEmpty()) {
                canvas.drawText(sb.toString(), indent, y, paint)
                y += paint.textSize + 4f
                sb.clear()
                sb.append(word)
            } else {
                if (sb.isNotEmpty()) sb.append(" ")
                sb.append(word)
            }
        }
        if (sb.isNotEmpty()) {
            canvas.drawText(sb.toString(), indent, y, paint)
            y += paint.textSize + 4f
        }
    }

    canvas.drawText("Full Throttle Diagnostics", 30f, y, titlePaint); y += 28f

    val vYear = vehicle?.get("year")?.jsonPrimitive?.contentOrNull ?: ""
    val vMake = vehicle?.get("make")?.jsonPrimitive?.contentOrNull ?: ""
    val vModel = vehicle?.get("model")?.jsonPrimitive?.contentOrNull ?: ""
    val vVin = vehicle?.get("vin")?.jsonPrimitive?.contentOrNull ?: ""
    drawLine("Vehicle: $vYear $vMake $vModel", headerPaint)
    if (vVin.isNotBlank()) drawLine("VIN: $vVin", bodyPaint)
    y += 6f

    val concern = session?.get("customer_concern")?.jsonPrimitive?.contentOrNull
    if (!concern.isNullOrBlank()) {
        drawLine("Customer Concern:", headerPaint)
        drawLine(concern, bodyPaint)
        y += 6f
    }

    val dtcArray = findings?.get("dtc_codes")?.let { elem ->
        try {
            val arr = elem as? kotlinx.serialization.json.JsonArray ?: return@let emptyList()
            arr.mapNotNull { it.jsonPrimitive.contentOrNull }
        } catch (_: Exception) { emptyList() }
    } ?: emptyList()
    if (dtcArray.isNotEmpty()) {
        drawLine("DTC Codes:", headerPaint)
        drawLine(dtcArray.joinToString(", "), bodyPaint)
        y += 6f
    }

    val summary = aiAnalysis?.get("summary")?.jsonPrimitive?.contentOrNull
    val leroyConclusion = aiAnalysis?.get("leroy_conclusion")?.jsonPrimitive?.contentOrNull
    val displaySummary = leroyConclusion ?: summary
    if (!displaySummary.isNullOrBlank()) {
        drawLine("AI Analysis:", headerPaint)
        drawLine(displaySummary, bodyPaint)
        y += 6f
    }

    if (outcome != null) {
        drawLine("Repair Outcome:", headerPaint)
        val resolved = outcome["issue_resolved"]?.jsonPrimitive?.contentOrNull
        val rootCause = outcome["actual_root_cause"]?.jsonPrimitive?.contentOrNull
        if (resolved != null) drawLine("Issue Resolved: $resolved", bodyPaint)
        if (!rootCause.isNullOrBlank()) drawLine("Root Cause: $rootCause", bodyPaint)
        y += 6f
    }

    val generatedAt = root["generated_at"]?.jsonPrimitive?.contentOrNull ?: ""
    y = (pageInfo.pageHeight - 30).toFloat()
    canvas.drawText("Generated: $generatedAt   |   Powered by Full Throttle Diagnostics", 30f, y, smallPaint)

    doc.finishPage(page)

    val dir = File(context.cacheDir, "reports").also { it.mkdirs() }
    val file = File(dir, "FTD_Report_${System.currentTimeMillis()}.pdf")
    doc.writeTo(file.outputStream())
    doc.close()
    return file
}
