package com.fullthrottlediag.app.feature.leroy

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.R
import com.fullthrottlediag.app.core.model.LeroyEvent
import com.fullthrottlediag.app.core.model.LeroyQuestionOption
import com.fullthrottlediag.app.core.model.LeroyResponseType
import com.fullthrottlediag.app.core.voice.VoiceCallState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeroyChatScreen(
    onBack: () -> Unit,
    viewModel: LeroyChatViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val thinkingText by viewModel.thinkingText.collectAsState()
    val voiceManager = viewModel.voiceCallManager
    val voiceState by voiceManager.state.collectAsState()
    val voiceError by voiceManager.error.collectAsState()
    val voiceTranscript by voiceManager.transcript.collectAsState()
    val speakingWords by voiceManager.speakingWords.collectAsState()
    val speakingWordIndex by voiceManager.speakingWordIndex.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(voiceError) {
        val err = voiceError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        voiceManager.clearError()
    }

    var isListening by remember { mutableStateOf(false) }
    var voiceText by remember { mutableStateOf("") }
    val hasAudioPermission = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasAudioPermission.value = granted }

    fun startVoice() {
        if (!hasAudioPermission.value) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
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

    Scaffold(
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_leroy),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp).clip(CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Chat with Leroy", style = MaterialTheme.typography.titleMedium)
                            val sessionLabel = viewModel.sessionId?.let { "Session #$it" } ?: "General"
                            Text(
                                sessionLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val isVoiceActive = voiceState != VoiceCallState.IDLE && voiceState != VoiceCallState.ERROR
                    IconButton(
                        onClick = {
                            if (!hasAudioPermission.value) {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else if (isVoiceActive) {
                                voiceManager.endCall()
                            } else {
                                voiceManager.startCall(context)
                            }
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (isVoiceActive) MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                            else Color.Transparent,
                        ),
                    ) {
                        Icon(
                            if (isVoiceActive) Icons.Filled.CallEnd else Icons.Filled.Phone,
                            contentDescription = if (isVoiceActive) "End voice call" else "Start voice call",
                            tint = if (isVoiceActive) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
        bottomBar = {
            val active = uiState as? ChatUiState.Active
            val pq = active?.pendingQuestion
            if (pq != null) {
                ChatQuestionBar(
                    question = pq,
                    onSubmit = { viewModel.submitReply(it) },
                    onSkip = { viewModel.skipQuestion() },
                    isListening = isListening,
                    voiceText = voiceText,
                    onVoiceStart = { startVoice() },
                    onVoiceClear = { voiceText = "" },
                )
            } else {
                ChatInputBar(
                    isStreaming = active?.isStreaming == true,
                    onSend = { viewModel.sendMessage(it) },
                    isListening = isListening,
                    voiceText = voiceText,
                    onVoiceStart = { startVoice() },
                    onVoiceClear = { voiceText = "" },
                )
            }
        },
    ) { padding ->
        val active = uiState as? ChatUiState.Active
        val chatMessages = active?.messages ?: emptyList()
        val isStreaming = active?.isStreaming == true
        val voiceActive = voiceState != VoiceCallState.IDLE && voiceState != VoiceCallState.ERROR

        val voiceMessages = voiceTranscript
            .filter { it.role != "system" }
            .map { vt -> ChatMessage(id = vt.id, role = vt.role, text = vt.text) }

        val allMessages = when {
            voiceMessages.isNotEmpty() && chatMessages.isEmpty() -> voiceMessages
            voiceMessages.isNotEmpty() -> chatMessages + voiceMessages
            else -> chatMessages
        }

        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Compact voice indicator bar — replaces full-screen overlay
            AnimatedVisibility(
                visible = voiceActive,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                VoiceIndicatorBar(
                    voiceState = voiceState,
                    onEndCall = { voiceManager.endCall() },
                )
            }

            ChatMessageList(
                messages = allMessages,
                isStreaming = isStreaming,
                thinkingText = thinkingText,
                speakingWords = if (voiceActive) speakingWords else emptyList(),
                speakingWordIndex = speakingWordIndex,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceIndicatorBar(
    voiceState: VoiceCallState,
    onEndCall: () -> Unit,
) {
    val isSpeaking = voiceState == VoiceCallState.SPEAKING
    val isThinking = voiceState == VoiceCallState.THINKING
    val FtdCyan = Color(0xFF00BCD4)
    val FtdAmber = Color(0xFFFFC107)
    val accentColor = when {
        isSpeaking -> FtdCyan
        isThinking -> FtdAmber
        else -> MaterialTheme.colorScheme.primary
    }

    val pulse = rememberInfiniteTransition(label = "bar-pulse")
    val dotScale by pulse.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(when {
                isSpeaking -> 450
                isThinking -> 650
                else -> 900
            }, easing = LinearEasing),
            RepeatMode.Reverse,
        ),
        label = "dotScale",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Pulsing dot
                Box(
                    modifier = Modifier
                        .size(10.dp * dotScale)
                        .background(accentColor, CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                // Leroy avatar
                Image(
                    painter = painterResource(id = R.drawable.ic_leroy),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (voiceState) {
                        VoiceCallState.CONNECTING -> "Connecting..."
                        VoiceCallState.THINKING -> "Leroy thinking..."
                        VoiceCallState.SPEAKING -> "Leroy speaking"
                        else -> "Listening"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // End call pill
            Surface(
                onClick = onEndCall,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.CallEnd,
                        contentDescription = "End call",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "End",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageList(
    messages: List<ChatMessage>,
    isStreaming: Boolean,
    thinkingText: String,
    modifier: Modifier = Modifier,
    speakingWords: List<String> = emptyList(),
    speakingWordIndex: Int = -1,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, isStreaming) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1 + if (isStreaming) 1 else 0)
        }
    }

    if (messages.isEmpty() && !isStreaming) {
        EmptyChat(modifier = modifier)
    } else {
        LazyColumn(
            state = listState,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                val isLastLeroy = msg.role == "leroy" && msg == messages.lastOrNull { it.role == "leroy" }
                val showHighlight = isLastLeroy && speakingWords.isNotEmpty() && speakingWordIndex >= 0
                ChatBubble(
                    msg = msg,
                    highlightWords = if (showHighlight) speakingWords else emptyList(),
                    highlightedIndex = if (showHighlight) speakingWordIndex else -1,
                )
            }
            if (isStreaming && thinkingText.isNotBlank()) {
                item(key = "thinking") {
                    ThinkingBubble(thinkingText)
                }
            } else if (isStreaming) {
                item(key = "typing") {
                    TypingIndicator()
                }
            }
        }
    }
}

@Composable
private fun EmptyChat(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_leroy),
            contentDescription = "Leroy",
            modifier = Modifier.size(72.dp).clip(CircleShape),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Ask Leroy anything",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Vehicle diagnostics, past visits, repair history...",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChatBubble(
    msg: ChatMessage,
    highlightWords: List<String> = emptyList(),
    highlightedIndex: Int = -1,
) {
    val isUser = msg.role == "user"
    val alignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    val FtdCyan = Color(0xFF00BCD4)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = alignment,
    ) {
        Row(
            modifier = Modifier.widthIn(max = 320.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (!isUser) {
                Image(
                    painter = painterResource(id = R.drawable.ic_leroy),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(8.dp))
            }

            Surface(
                shape = RoundedCornerShape(
                    topStart = if (isUser) 16.dp else 4.dp,
                    topEnd = if (isUser) 4.dp else 16.dp,
                    bottomStart = 16.dp,
                    bottomEnd = 16.dp,
                ),
                color = when {
                    msg.isError -> MaterialTheme.colorScheme.errorContainer
                    isUser -> MaterialTheme.colorScheme.primary
                    msg.toolName != null -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (msg.toolName != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            Icon(
                                Icons.Filled.Build,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                msg.toolName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (highlightWords.isNotEmpty() && !isUser) {
                        // Word-by-word highlighted text while Leroy speaks
                        val baseColor = MaterialTheme.colorScheme.onSurface
                        val annotated = buildAnnotatedString {
                            highlightWords.forEachIndexed { i, word ->
                                val isPast = i < highlightedIndex
                                val isCurrent = i == highlightedIndex
                                withStyle(
                                    androidx.compose.ui.text.SpanStyle(
                                        color = when {
                                            isCurrent -> FtdCyan
                                            isPast -> baseColor
                                            else -> baseColor.copy(alpha = 0.35f)
                                        },
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        background = if (isCurrent) FtdCyan.copy(alpha = 0.12f) else Color.Transparent,
                                    ),
                                ) { append(word) }
                                if (i < highlightWords.lastIndex) append(" ")
                            }
                        }
                        Text(
                            text = annotated,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text(
                            msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                msg.isError -> MaterialTheme.colorScheme.onErrorContainer
                                isUser -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingBubble(text: String) {
    val pulse = rememberInfiniteTransition(label = "think-pulse")
    val alpha by pulse.animateFloat(
        initialValue = 0.4f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "thinkAlpha",
    )

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Row(modifier = Modifier.widthIn(max = 320.dp), verticalAlignment = Alignment.Top) {
            Image(
                painter = painterResource(id = R.drawable.ic_leroy),
                contentDescription = null,
                modifier = Modifier.size(24.dp).clip(CircleShape),
                alpha = alpha,
            )
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Leroy is thinking",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    val displayText = if (text.length > 2000) "…" + text.takeLast(2000) else text
                    Text(
                        displayText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 8,
                    )
                }
            }
        }
    }
}

@Composable
private fun TypingIndicator() {
    val pulse = rememberInfiniteTransition(label = "typing")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.3f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
        label = "dotAlpha",
    )

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(id = R.drawable.ic_leroy),
                contentDescription = null,
                modifier = Modifier.size(24.dp).clip(CircleShape),
                alpha = dotAlpha,
            )
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ) {
                Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    repeat(3) { i ->
                        val offset = i * 200
                        val thisPulse = rememberInfiniteTransition(label = "dot$i")
                        val thisAlpha by thisPulse.animateFloat(
                            initialValue = 0.3f, targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                tween(700, delayMillis = offset, easing = LinearEasing),
                                RepeatMode.Reverse,
                            ),
                            label = "d$i",
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = thisAlpha),
                                    CircleShape,
                                ),
                        )
                        if (i < 2) Spacer(Modifier.width(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatInputBar(
    isStreaming: Boolean,
    onSend: (String) -> Unit,
    isListening: Boolean,
    voiceText: String,
    onVoiceStart: () -> Unit,
    onVoiceClear: () -> Unit,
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
                        modifier = Modifier.size(10.dp), strokeWidth = 1.5.dp,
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
                    placeholder = { Text(if (isListening) "Listening..." else "Ask Leroy anything...") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { doSend() }),
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    ),
                )
                Spacer(Modifier.width(6.dp))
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
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatQuestionBar(
    question: LeroyEvent.Question,
    onSubmit: (String) -> Unit,
    onSkip: () -> Unit,
    isListening: Boolean,
    voiceText: String,
    onVoiceStart: () -> Unit,
    onVoiceClear: () -> Unit,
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
            if (question.options != null && question.responseType != LeroyResponseType.FREE_TEXT) {
                Spacer(Modifier.height(6.dp))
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
                        Text(option.label, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (question.responseType != LeroyResponseType.MULTIPLE_CHOICE) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = answer,
                        onValueChange = { answer = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(if (isListening) "Listening..." else "Your answer...") },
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
                            tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row {
                androidx.compose.material3.TextButton(onClick = onSkip, modifier = Modifier.weight(1f)) {
                    Text("Skip")
                }
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Button(
                    onClick = { doSubmit() },
                    modifier = Modifier.weight(2f),
                    enabled = selectedOption != null || answer.isNotBlank(),
                ) { Text("Submit") }
            }
        }
    }
}
