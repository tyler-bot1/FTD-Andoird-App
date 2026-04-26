package com.fullthrottlediag.app.feature.sessions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Refresh

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.components.LeroyPulseBadge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdHudTileLabel
import com.fullthrottlediag.app.ui.theme.FtdInfo
import com.fullthrottlediag.app.ui.theme.FtdOrange
import com.fullthrottlediag.app.ui.theme.FtdSparkline

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
    onSessionClick: (Int) -> Unit,
    onNewSessionClick: () -> Unit,
    viewModel: SessionsViewModel = hiltViewModel(),
) {
    TrackScreen("sessions")
    val sessions by viewModel.sessions.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val isLoading = uiState is SessionsUiState.Loading
    val isError = uiState is SessionsUiState.Error
    val errorMessage = (uiState as? SessionsUiState.Error)?.message

    var pendingDelete by remember { mutableStateOf<DiagnosticSession?>(null) }
    val pullState = rememberPullToRefreshState()

    var currentPage by remember { mutableStateOf(0) }
    val pageCount = ((sessions.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
    LaunchedEffect(sessions.size) {
        if (currentPage >= pageCount) currentPage = 0
    }
    val pageItems = sessions.drop(currentPage * PAGE_SIZE).take(PAGE_SIZE)

    LaunchedEffect(Unit) { viewModel.refresh() }

    pendingDelete?.let { session ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete session?") },
            text = { Text("Remove \"${session.title}\"? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        viewModel.deleteSession(session.id)
                    },
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Session History",
                            fontWeight = FontWeight.Bold,
                            color = FtdGray100,
                        )
                        Text(
                            "DIAGNOSTIC SESSION LOG",
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Filled.Refresh, "Refresh", tint = FtdGray400)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FtdGray950,
                    titleContentColor = FtdGray100,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewSessionClick,
                containerColor = FtdOrange,
            ) {
                Icon(Icons.Filled.Add, "New session", tint = FtdGray950)
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isLoading && sessions.isNotEmpty(),
            onRefresh = { viewModel.refresh() },
            state = pullState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(Modifier.fillMaxSize()) {
                if (isError && errorMessage != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(errorMessage, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { viewModel.clearError(); viewModel.refresh() }) {
                                Text("Retry")
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    when {
                        isLoading && sessions.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }
                        sessions.isEmpty() && !isLoading -> {
                            EmptySessionsList(onNewSession = onNewSessionClick)
                        }
                        else -> {
                            Column(Modifier.fillMaxSize()) {
                                LazyColumn(
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                ) {
                                    items(pageItems, key = { it.id }) { session ->
                                        SessionListItem(
                                            session = session,
                                            onClick = { onSessionClick(session.id) },
                                            onDelete = { pendingDelete = session },
                                        )
                                    }
                                }
                                if (pageCount > 1) {
                                    PaginationBar(
                                        currentPage = currentPage,
                                        pageCount = pageCount,
                                        onPageChange = { currentPage = it },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val PAGE_SIZE = 10

@Composable
private fun PaginationBar(
    currentPage: Int,
    pageCount: Int,
    onPageChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { if (currentPage > 0) onPageChange(currentPage - 1) },
            enabled = currentPage > 0,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Previous page",
                tint = if (currentPage > 0) FtdGray100 else FtdGray400.copy(alpha = 0.4f),
            )
        }

        // Compact page list with ellipsis around current page when many pages.
        val pages = remember(currentPage, pageCount) { buildPageNumbers(currentPage, pageCount) }
        pages.forEach { entry ->
            when (entry) {
                is PageEntry.Number -> {
                    val active = entry.page == currentPage
                    Surface(
                        onClick = { if (!active) onPageChange(entry.page) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (active) FtdOrange else FtdCardBg,
                        border = BorderStroke(1.dp, if (active) FtdOrange else FtdBorder),
                        modifier = Modifier.padding(horizontal = 3.dp),
                    ) {
                        Text(
                            "${entry.page + 1}",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (active) FtdGray950 else FtdGray100,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
                PageEntry.Ellipsis -> {
                    Text(
                        "…",
                        modifier = Modifier.padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.labelMedium.copy(color = FtdGray400),
                    )
                }
            }
        }

        IconButton(
            onClick = { if (currentPage < pageCount - 1) onPageChange(currentPage + 1) },
            enabled = currentPage < pageCount - 1,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Next page",
                tint = if (currentPage < pageCount - 1) FtdGray100 else FtdGray400.copy(alpha = 0.4f),
            )
        }
    }
}

private sealed interface PageEntry {
    data class Number(val page: Int) : PageEntry
    data object Ellipsis : PageEntry
}

private fun buildPageNumbers(current: Int, total: Int): List<PageEntry> {
    if (total <= 7) return (0 until total).map { PageEntry.Number(it) }
    val out = mutableListOf<PageEntry>()
    out += PageEntry.Number(0)
    val windowStart = (current - 1).coerceAtLeast(1)
    val windowEnd = (current + 1).coerceAtMost(total - 2)
    if (windowStart > 1) out += PageEntry.Ellipsis
    for (i in windowStart..windowEnd) out += PageEntry.Number(i)
    if (windowEnd < total - 2) out += PageEntry.Ellipsis
    out += PageEntry.Number(total - 1)
    return out
}

@Composable
private fun EmptySessionsList(onNewSession: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(
            onClick = onNewSession,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            colors = CardDefaults.cardColors(containerColor = FtdCardBg),
            border = BorderStroke(1.dp, FtdBorder),
        ) {
            Column(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Filled.DirectionsCar,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = FtdOrange,
                )
                Spacer(Modifier.height(8.dp))
                Text("No sessions yet", style = MaterialTheme.typography.titleMedium.copy(color = FtdGray100))
                Text(
                    "Tap + to start a diagnostic session",
                    style = FtdHudTileLabel.copy(color = FtdGray400),
                )
            }
        }
    }
}

@Composable
private fun SessionListItem(
    session: DiagnosticSession,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    // Deterministic pseudo-waveform seeded from session id so each card looks unique
    val waveValues = remember(session.id) {
        val seed = session.id.toLong()
        val rng = java.util.Random(seed)
        List(24) { rng.nextDouble() }
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
    ) {
        Column {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    Icons.Filled.DirectionsCar,
                    contentDescription = null,
                    tint = FtdOrange,
                    modifier = Modifier.size(24.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        session.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = FtdGray100,
                        ),
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${session.vehicleYear} ${session.vehicleMake} ${session.vehicleModel}",
                        style = FtdHudTileLabel.copy(color = FtdGray400),
                    )
                    if (!session.customerConcern.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            session.customerConcern,
                            style = FtdHudTileLabel.copy(color = FtdGray400),
                            maxLines = 1,
                        )
                    }
                    if (!session.aiSummary.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            session.aiSummary.lineSequence().firstOrNull()?.take(80) ?: "",
                            style = FtdHudTileLabel.copy(color = FtdSparkline.copy(alpha = 0.8f)),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Session status badge
                    val (badgeText, badgeColor) = when {
                        session.autoClosedAt != null -> "AUTO CLOSED" to FtdInfo
                        session.status == "complete" -> "DONE" to FtdAmber
                        else -> "ACTIVE" to FtdOrange
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = badgeColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            badgeText,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = FtdHudTileLabel.copy(
                                color = badgeColor,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    // AI analysis status indicator
                    val aiStatus = deriveAiStatus(session)
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = aiStatus.color.copy(alpha = 0.14f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            if (aiStatus.hasLeroy) {
                                LeroyPulseBadge(
                                    modifier = Modifier.size(14.dp),
                                    size = 14.dp,
                                    showWordmark = false,
                                )
                            }
                            Text(
                                aiStatus.label,
                                style = FtdHudTileLabel.copy(
                                    color = aiStatus.color,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, "Delete", tint = FtdGray400)
                }
            }
            // Decorative waveform strip at bottom of card
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                if (waveValues.size < 2) return@Canvas
                val stepX = size.width / (waveValues.size - 1).coerceAtLeast(1)
                val path = Path()
                waveValues.forEachIndexed { i, v ->
                    val x = i * stepX
                    val y = size.height * (1f - v.toFloat()) * 0.85f + size.height * 0.075f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path  = path,
                    color = FtdSparkline.copy(alpha = 0.5f),
                    style = Stroke(width = 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

private data class AiStatusInfo(
    val label: String,
    val color: androidx.compose.ui.graphics.Color,
    val hasLeroy: Boolean,
)

@Composable
private fun deriveAiStatus(session: DiagnosticSession): AiStatusInfo {
    val hasAnalysis = !session.aiSummary.isNullOrBlank()
    val hasLeroyRun = session.leroyRunId != null
    return when {
        hasAnalysis -> AiStatusInfo("Analyzed", FtdSparkline, hasLeroy = true)
        hasLeroyRun -> AiStatusInfo("In Progress", FtdAmber, hasLeroy = true)
        else -> AiStatusInfo("No AI", FtdGray400, hasLeroy = false)
    }
}
