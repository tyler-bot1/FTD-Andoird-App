package com.fullthrottlediag.app.feature.shop

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.RepairOrderStatus
import com.fullthrottlediag.app.core.model.RepairOrderSummary
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdWarning
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowBoardScreen(
    onOpenRepairOrder: (Int) -> Unit,
    onNewRepairOrder: () -> Unit,
    viewModel: WorkflowBoardViewModel = hiltViewModel(),
) {
    TrackScreen("workflow_board")
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingPhotoRoId by remember { mutableStateOf<Int?>(null) }
    var photoUri by remember { mutableStateOf<android.net.Uri?>(null) }

    fun encodeUriToBase64(uri: android.net.Uri): String? {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        if (success) {
            val roId = pendingPhotoRoId
            val uri = photoUri
            if (roId != null && uri != null) {
                encodeUriToBase64(uri)?.let { b64 ->
                    viewModel.quickAddPhoto(roId, b64)
                }
            }
        }
        pendingPhotoRoId = null
        photoUri = null
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val roId = pendingPhotoRoId
            if (roId != null) {
                val file = File(context.cacheDir, "ro_${roId}_${System.currentTimeMillis()}.jpg")
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                photoUri = uri
                takePictureLauncher.launch(uri)
            }
        } else {
            pendingPhotoRoId = null
        }
    }

    fun launchCameraFor(roId: Int) {
        pendingPhotoRoId = roId
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        val file = File(context.cacheDir, "ro_${roId}_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        photoUri = uri
        takePictureLauncher.launch(uri)
    }

    val loadedState = state as? WorkflowBoardUiState.Loaded
    LaunchedEffect(loadedState?.photoMessage) {
        val msg = loadedState?.photoMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissPhotoMessage()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(snackbarData = data, containerColor = FtdCardBg, contentColor = FtdGray100)
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Workflow Board", fontWeight = FontWeight.Bold, color = FtdGray100)
                        Text("Live shop status", fontSize = 12.sp, color = FtdGray400)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = FtdCyan)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewRepairOrder,
                containerColor = FtdCyan,
                contentColor = FtdGray950,
            ) { Icon(Icons.Default.Add, contentDescription = "New repair order") }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                is WorkflowBoardUiState.Idle, WorkflowBoardUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FtdCyan)
                    }
                }
                is WorkflowBoardUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(s.message, color = FtdError, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                is WorkflowBoardUiState.Loaded -> {
                    BoardColumns(
                        columns = s.board.columns,
                        grouped = s.board.grouped,
                        uploadingPhotoRoId = s.uploadingPhotoRoId,
                        onOpenRepairOrder = onOpenRepairOrder,
                        onQuickPhoto = { roId -> launchCameraFor(roId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BoardColumns(
    columns: List<String>,
    grouped: Map<String, List<RepairOrderSummary>>,
    uploadingPhotoRoId: Int?,
    onOpenRepairOrder: (Int) -> Unit,
    onQuickPhoto: (Int) -> Unit,
) {
    // Visual affordances that the row scrolls horizontally:
    //   1. Edge fades that appear only on the side(s) with more content.
    //   2. Chevron icons that pulse/fade in sync with those edges.
    //   3. A dot pager beneath showing column index, so technicians know
    //      "I'm on column 3 of 7" without needing to swipe to discover it.
    // These were missing — users couldn't tell the board scrolled at all.
    val listState = rememberLazyListState()
    val canScrollLeft by remember { derivedStateOf { listState.canScrollBackward } }
    val canScrollRight by remember { derivedStateOf { listState.canScrollForward } }
    val visibleColumnIndex by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Width tuned so two full columns + a peek of the next one fit on a
            // typical phone landscape — that "peek" is the strongest possible
            // affordance for "this scrolls".
            val phoneColumnWidth = (maxWidth * 0.45f).coerceIn(220.dp, 280.dp)

            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(columns) { column ->
                    val orders = grouped[column] ?: emptyList()
                    BoardColumn(
                        columnKey = column,
                        orders = orders,
                        uploadingPhotoRoId = uploadingPhotoRoId,
                        onOpenRepairOrder = onOpenRepairOrder,
                        onQuickPhoto = onQuickPhoto,
                        columnWidth = phoneColumnWidth,
                    )
                }
            }

            ScrollEdgeAffordance(
                visible = canScrollLeft,
                alignment = Alignment.CenterStart,
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            )
            ScrollEdgeAffordance(
                visible = canScrollRight,
                alignment = Alignment.CenterEnd,
                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            )
        }

        if (columns.size > 1) {
            ColumnPagerIndicator(
                count = columns.size,
                activeIndex = visibleColumnIndex,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            )
        }
    }
}

/**
 * Edge fade + chevron that fades in when the underlying [LazyRow] can scroll
 * further in that direction. The fade is wide enough that a partially-visible
 * column behind it still reads as "more content beyond" rather than "the row
 * just ends here".
 */
@Composable
private fun BoxScope.ScrollEdgeAffordance(
    visible: Boolean,
    alignment: Alignment,
    icon: ImageVector,
) {
    val targetAlpha = if (visible) 1f else 0f
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 180),
        label = "edgeAffordanceAlpha",
    )
    if (alpha <= 0.01f) return
    val isLeft = alignment == Alignment.CenterStart
    val gradient = Brush.horizontalGradient(
        colors = if (isLeft) {
            listOf(FtdGray950.copy(alpha = 0.85f), Color.Transparent)
        } else {
            listOf(Color.Transparent, FtdGray950.copy(alpha = 0.85f))
        },
    )
    Box(
        modifier = Modifier
            .align(alignment)
            .fillMaxHeight()
            .width(36.dp)
            .background(gradient)
            .alpha(alpha),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = if (isLeft) "Scroll left for more columns" else "Scroll right for more columns",
            tint = FtdGray100,
        )
    }
}

/**
 * Tiny dot strip beneath the board so the user has an absolute "X of N"
 * affordance even before they start dragging. The active dot tracks the
 * left-most fully visible column.
 */
@Composable
private fun ColumnPagerIndicator(
    count: Int,
    activeIndex: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val isActive = index == activeIndex
            val color = if (isActive) FtdCyan else FtdGray400.copy(alpha = 0.35f)
            val size = if (isActive) 8.dp else 6.dp
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(size)
                    .background(color, CircleShape),
            )
        }
    }
}

@Composable
private fun BoardColumn(
    columnKey: String,
    orders: List<RepairOrderSummary>,
    uploadingPhotoRoId: Int?,
    onOpenRepairOrder: (Int) -> Unit,
    onQuickPhoto: (Int) -> Unit,
    columnWidth: Dp = 280.dp,
) {
    Column(
        modifier = Modifier
            .width(columnWidth)
            .fillMaxSize()
            .background(FtdGray700.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                RepairOrderStatus.displayName(columnKey),
                color = FtdGray100,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${orders.size}",
                color = FtdGray400,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(orders) { order ->
                OrderCard(
                    order = order,
                    isUploadingPhoto = uploadingPhotoRoId == order.id,
                    onClick = { onOpenRepairOrder(order.id) },
                    onQuickPhoto = { onQuickPhoto(order.id) },
                )
            }
        }
    }
}

@Composable
private fun OrderCard(
    order: RepairOrderSummary,
    isUploadingPhoto: Boolean,
    onClick: () -> Unit,
    onQuickPhoto: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = FtdCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("#${order.orderNumber}", color = FtdCyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (order.isWaiter) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(FtdWarning.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text("WAITER", color = FtdWarning, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (order.photoCount > 0) {
                    PhotoCountBadge(count = order.photoCount)
                    Spacer(Modifier.width(6.dp))
                }
                QuickPhotoButton(
                    isUploading = isUploadingPhoto,
                    onClick = onQuickPhoto,
                )
                order.bayNumber?.let {
                    Spacer(Modifier.width(6.dp))
                    Text("Bay $it", color = FtdGray400, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                order.vehicleLabel,
                color = FtdGray100,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Icon(Icons.Default.Person, contentDescription = null, tint = FtdGray400, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    order.customerLabel,
                    color = FtdGray400,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            order.customerConcern?.takeIf { it.isNotBlank() }?.let { concern ->
                Spacer(Modifier.height(6.dp))
                Text(
                    concern,
                    color = FtdGray400,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            order.techDisplayName?.let { tech ->
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.HourglassTop, contentDescription = null, tint = FtdCyan, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tech, color = FtdCyan, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun PhotoCountBadge(count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(FtdCyan.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = FtdCyan, modifier = Modifier.size(11.dp))
        Spacer(Modifier.width(3.dp))
        Text("$count", color = FtdCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun QuickPhotoButton(isUploading: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .background(FtdGray700.copy(alpha = 0.6f), CircleShape)
            .clickable(enabled = !isUploading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isUploading) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = FtdCyan,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                Icons.Default.CameraAlt,
                contentDescription = "Quick photo",
                tint = FtdCyan,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
