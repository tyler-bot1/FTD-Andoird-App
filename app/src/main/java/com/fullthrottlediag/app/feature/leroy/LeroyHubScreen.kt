package com.fullthrottlediag.app.feature.leroy

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.LeroyHubItem
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray950

/**
 * Leroy Hub — paginated cross-session history of Leroy chats and AI diagnoses.
 *
 * Replaces the old "Chat with Leroy" floating FAB. Reached via the bottom-nav
 * "Leroy" tab (inserted right after "Tools" in every nav variant).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeroyHubScreen(
    onBack: () -> Unit,
    onOpenChat: (leroyId: String?) -> Unit,
    onOpenDiagnosis: (sessionId: Int, leroyId: String) -> Unit,
    viewModel: LeroyHubViewModel = hiltViewModel(),
) {
    TrackScreen("leroy_hub")

    val tab by viewModel.selectedTab.collectAsState()
    val chats by viewModel.chats.collectAsState()
    val diagnoses by viewModel.diagnoses.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Leroy") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FtdGray950,
                    titleContentColor = FtdGray100,
                    navigationIconContentColor = FtdGray100,
                ),
            )
        },
        floatingActionButton = {
            if (tab == LeroyHubTab.Chats) {
                ExtendedFloatingActionButton(
                    onClick = { onOpenChat(null) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("New chat") },
                    containerColor = FtdCyan,
                    contentColor = FtdGray950,
                )
            }
        },
        containerColor = FtdGray950,
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            TabRow(
                selectedTabIndex = tab.ordinal,
                containerColor = FtdGray950,
                contentColor = FtdGray100,
            ) {
                LeroyHubTab.entries.forEach { entry ->
                    Tab(
                        selected = tab == entry,
                        onClick = { viewModel.selectTab(entry) },
                        text = {
                            Text(
                                when (entry) {
                                    LeroyHubTab.Chats -> "Chats"
                                    LeroyHubTab.Diagnoses -> "AI Diagnoses"
                                },
                            )
                        },
                        icon = {
                            Icon(
                                when (entry) {
                                    LeroyHubTab.Chats -> Icons.Filled.Forum
                                    LeroyHubTab.Diagnoses -> Icons.Filled.Analytics
                                },
                                contentDescription = null,
                            )
                        },
                    )
                }
            }

            val page = when (tab) {
                LeroyHubTab.Chats -> chats
                LeroyHubTab.Diagnoses -> diagnoses
            }

            HistoryList(
                page = page,
                tab = tab,
                onLoadMore = { viewModel.loadMore(tab) },
                onItemClick = { item ->
                    when (tab) {
                        LeroyHubTab.Chats -> onOpenChat(item.leroyId)
                        LeroyHubTab.Diagnoses -> item.sessionId?.let { onOpenDiagnosis(it, item.leroyId) }
                    }
                },
            )
        }
    }
}

@Composable
private fun HistoryList(
    page: com.fullthrottlediag.app.feature.leroy.LeroyHubPage,
    tab: LeroyHubTab,
    onLoadMore: () -> Unit,
    onItemClick: (LeroyHubItem) -> Unit,
) {
    val listState = rememberLazyListState()

    // Trigger pagination when the viewport is within 4 items of the tail.
    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 4
        }
    }
    LaunchedEffect(shouldLoadMore, page.hasMore, page.isLoading) {
        if (shouldLoadMore && page.hasMore && !page.isLoading) onLoadMore()
    }

    when {
        page.items.isEmpty() && page.isLoading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = FtdCyan)
            }
        }
        page.items.isEmpty() && page.error != null -> {
            EmptyState(
                title = "Couldn't load history",
                subtitle = page.error,
            )
        }
        page.items.isEmpty() -> {
            EmptyState(
                title = when (tab) {
                    LeroyHubTab.Chats -> "No Leroy chats yet"
                    LeroyHubTab.Diagnoses -> "No AI diagnoses yet"
                },
                subtitle = when (tab) {
                    LeroyHubTab.Chats -> "Tap \"New chat\" to start a conversation with Leroy."
                    LeroyHubTab.Diagnoses -> "Run an AI diagnosis from any diagnostic session and it'll show up here."
                },
            )
        }
        else -> {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(page.items, key = { it.leroyId }) { item ->
                    HubCard(item = item, tab = tab, onClick = { onItemClick(item) })
                }
                if (page.isLoading) {
                    item {
                        Box(
                            Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = FtdCyan)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubCard(
    item: LeroyHubItem,
    tab: LeroyHubTab,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when (tab) {
                        LeroyHubTab.Chats -> Icons.Filled.Forum
                        LeroyHubTab.Diagnoses -> Icons.Filled.Analytics
                    },
                    contentDescription = null,
                    tint = FtdCyan,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.size(10.dp))
                val title = item.vehicleSummary?.takeIf { it.isNotBlank() }
                    ?: when (tab) {
                        LeroyHubTab.Chats -> "Chat with Leroy"
                        LeroyHubTab.Diagnoses -> "AI Diagnosis"
                    }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = FtdGray100,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // conclusionExcerpt from the backend can be the first N chars of
            // conclusion_json — a raw JSON blob. Strip it; fall back to pathTaken.
            val rawExcerpt = item.conclusionExcerpt
            val safeExcerpt = rawExcerpt
                ?.takeIf { it.isNotBlank() && !it.trimStart().startsWith("{") && !it.trimStart().startsWith("[") }
                ?: item.pathTaken?.replaceFirstChar { it.uppercaseChar() }
            if (!safeExcerpt.isNullOrBlank()) {
                Text(
                    safeExcerpt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = FtdGray100.copy(alpha = 0.85f),
                    maxLines = 3,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusChip(item.status)
                item.pathTaken?.takeIf { it.isNotBlank() }?.let { path ->
                    MetaChip(label = path, bg = FtdGray950, fg = FtdGray400)
                }
                if (item.messageCount > 0) {
                    MetaChip(
                        label = "${item.messageCount} msg${if (item.messageCount == 1) "" else "s"}",
                        bg = FtdGray950,
                        fg = FtdGray400,
                    )
                }
                Spacer(Modifier.fillMaxWidth().weight(1f))
                val timeLabel = formatRelativeTime(item.completedAt ?: item.createdAt)
                if (timeLabel != null) {
                    Text(timeLabel, style = MaterialTheme.typography.bodySmall, color = FtdGray400)
                }
            }
        }
    }
}

@Composable
private fun StatusChip(status: String) {
    val (bg, fg) = when (status.lowercase()) {
        "complete", "completed", "success", "succeeded", "done" -> FtdCyan.copy(alpha = 0.15f) to FtdCyan
        "error", "failed", "cancelled", "canceled" -> Color(0xFF5A1F1F) to Color(0xFFFF8A80)
        "awaiting-reply", "running", "in_progress", "pending" -> Color(0xFF3A2E10) to Color(0xFFFFC66D)
        else -> FtdGray950 to FtdGray400
    }
    MetaChip(label = status, bg = bg, fg = fg)
}

@Composable
private fun MetaChip(label: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(label, fontSize = 11.sp, color = fg, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String?) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.Forum,
                contentDescription = null,
                tint = FtdBorder,
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = FtdGray100)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = FtdGray400,
                )
            }
        }
    }
}

/**
 * Very small relative-time formatter. Server sends ISO-8601 UTC; we render
 * "just now" / "5m ago" / "3h ago" / "2d ago", falling back to the first 10
 * chars (`yyyy-MM-dd`) for anything older than a week.
 */
private fun formatRelativeTime(iso: String?): String? {
    if (iso.isNullOrBlank()) return null
    return try {
        val instant = java.time.Instant.parse(iso)
        val now = java.time.Instant.now()
        val secs = java.time.Duration.between(instant, now).seconds
        when {
            secs < 60 -> "just now"
            secs < 3_600 -> "${secs / 60}m ago"
            secs < 86_400 -> "${secs / 3_600}h ago"
            secs < 7 * 86_400 -> "${secs / 86_400}d ago"
            else -> iso.take(10)
        }
    } catch (_: Exception) {
        iso.take(10)
    }
}
