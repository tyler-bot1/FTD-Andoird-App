package com.fullthrottlediag.app.feature.shop

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import coil.compose.AsyncImage
import com.fullthrottlediag.app.core.model.AiConclusion
import com.fullthrottlediag.app.core.model.Customer
import com.fullthrottlediag.app.core.model.DiagnosticFinding
import com.fullthrottlediag.app.core.model.FindingSeverity
import com.fullthrottlediag.app.core.model.LinkedSessionSummary
import com.fullthrottlediag.app.core.model.RepairOrder
import com.fullthrottlediag.app.core.model.RepairOrderEvent
import com.fullthrottlediag.app.core.model.RepairOrderMedia
import com.fullthrottlediag.app.core.model.RepairOrderStatus
import com.fullthrottlediag.app.core.model.Vehicle
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.fullthrottlediag.app.ui.theme.FtdBorder
import com.fullthrottlediag.app.ui.theme.FtdCardBg
import com.fullthrottlediag.app.ui.theme.FtdCyan
import com.fullthrottlediag.app.ui.theme.FtdError
import com.fullthrottlediag.app.ui.theme.FtdGray100
import com.fullthrottlediag.app.ui.theme.FtdGray400
import com.fullthrottlediag.app.ui.theme.FtdGray700
import com.fullthrottlediag.app.ui.theme.FtdGray950
import com.fullthrottlediag.app.ui.theme.FtdSuccess
import com.fullthrottlediag.app.ui.theme.FtdWarning
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepairOrderDetailScreen(
    repairOrderId: Int,
    onBack: () -> Unit,
    onOpenSession: (Int) -> Unit,
    onStartInspection: (Int) -> Unit = {},
    onCreateEstimate: (Int) -> Unit = {},
    onCreateInvoice: (Int) -> Unit = {},
    onSchedule: (Int) -> Unit = {},
    viewModel: RepairOrderDetailViewModel = hiltViewModel(),
) {
    TrackScreen("repair_order_detail")
    LaunchedEffect(repairOrderId) { viewModel.load(repairOrderId) }
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var photoUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var viewerMedia by remember { mutableStateOf<RepairOrderMedia?>(null) }
    var editCaptionMedia by remember { mutableStateOf<RepairOrderMedia?>(null) }
    var pendingDataBase64 by remember { mutableStateOf<String?>(null) }
    var showCaptionDialogForNew by remember { mutableStateOf(false) }

    fun encodeUriToBase64(uri: android.net.Uri): String? {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        if (success) {
            val uri = photoUri
            if (uri != null) {
                encodeUriToBase64(uri)?.let { b64 ->
                    pendingDataBase64 = b64
                    showCaptionDialogForNew = true
                }
            }
        }
        photoUri = null
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val file = File(context.cacheDir, "ro_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            photoUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            encodeUriToBase64(uri)?.let { b64 ->
                pendingDataBase64 = b64
                showCaptionDialogForNew = true
            }
        }
    }

    fun launchCamera() {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        val file = File(context.cacheDir, "ro_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        photoUri = uri
        takePictureLauncher.launch(uri)
    }

    fun launchGallery() {
        pickPhotoLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    val loadedState = state as? RepairOrderDetailUiState.Loaded
    LaunchedEffect(loadedState?.photoError) {
        val msg = loadedState?.photoError
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissPhotoError()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) { data -> Snackbar(snackbarData = data, containerColor = FtdError, contentColor = FtdGray100) } },
        topBar = {
            TopAppBar(
                title = {
                    val title = when (val s = state) {
                        is RepairOrderDetailUiState.Loaded -> "RO #${s.detail.repairOrder.orderNumber}"
                        else -> "Repair Order"
                    }
                    Text(title, color = FtdGray100, fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = FtdCyan)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                is RepairOrderDetailUiState.Idle, RepairOrderDetailUiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FtdCyan)
                    }
                }
                is RepairOrderDetailUiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(s.message, color = FtdError)
                    }
                }
                is RepairOrderDetailUiState.Loaded -> {
                    DetailContent(
                        ro = s.detail.repairOrder,
                        vehicle = s.detail.vehicle,
                        customer = s.detail.customer,
                        sessions = s.detail.sessions,
                        findings = s.detail.findings,
                        events = s.detail.events,
                        aiConclusion = s.detail.aiConclusion,
                        onStatusChange = { viewModel.changeStatus(it) },
                        onOpenSession = onOpenSession,
                        onStartInspection = { onStartInspection(repairOrderId) },
                        onCreateEstimate = { onCreateEstimate(repairOrderId) },
                        onCreateInvoice = { onCreateInvoice(repairOrderId) },
                        onSchedule = { onSchedule(repairOrderId) },
                        onNotifyCustomer = { viewModel.notifyCustomer(it) },
                        notificationHistory = s.detail.notificationHistory,
                        deferredWork = s.detail.deferredWork,
                        media = s.detail.media,
                        isUploadingPhoto = s.isUploadingPhoto,
                        onTakePhoto = { launchCamera() },
                        onPickPhoto = { launchGallery() },
                        onOpenMedia = { viewerMedia = it },
                    )
                }
            }
        }
    }

    viewerMedia?.let { media ->
        PhotoViewerDialog(
            media = media,
            onDismiss = { viewerMedia = null },
            onEditCaption = {
                editCaptionMedia = media
                viewerMedia = null
            },
            onDelete = {
                viewModel.deletePhoto(media.id)
                viewerMedia = null
            },
        )
    }

    editCaptionMedia?.let { media ->
        CaptionDialog(
            initialCaption = media.caption ?: "",
            title = "Edit caption",
            onDismiss = { editCaptionMedia = null },
            onConfirm = { caption ->
                viewModel.updatePhotoCaption(media.id, caption.ifBlank { null })
                editCaptionMedia = null
            },
        )
    }

    if (showCaptionDialogForNew) {
        CaptionDialog(
            initialCaption = "",
            title = "Add caption (optional)",
            confirmLabel = "Save photo",
            onDismiss = {
                showCaptionDialogForNew = false
                pendingDataBase64 = null
            },
            onConfirm = { caption ->
                val b64 = pendingDataBase64
                if (b64 != null) viewModel.addPhoto(b64, caption.ifBlank { null })
                pendingDataBase64 = null
                showCaptionDialogForNew = false
            },
        )
    }
}

@Composable
private fun DetailContent(
    ro: RepairOrder,
    vehicle: Vehicle?,
    customer: Customer?,
    sessions: List<LinkedSessionSummary>,
    findings: List<DiagnosticFinding>,
    events: List<RepairOrderEvent>,
    aiConclusion: AiConclusion?,
    onStatusChange: (String) -> Unit,
    onOpenSession: (Int) -> Unit,
    onStartInspection: () -> Unit,
    onCreateEstimate: () -> Unit,
    onCreateInvoice: () -> Unit,
    onSchedule: () -> Unit,
    onNotifyCustomer: (String) -> Unit,
    notificationHistory: List<com.fullthrottlediag.app.core.model.NotificationLogEntry>,
    deferredWork: List<com.fullthrottlediag.app.core.model.DeferredWork>,
    media: List<RepairOrderMedia>,
    isUploadingPhoto: Boolean,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onOpenMedia: (RepairOrderMedia) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { HeaderCard(ro = ro, vehicle = vehicle, customer = customer) }

        if (aiConclusion != null && aiConclusion.summary.isNotBlank()) {
            item { AiDiagnosisBanner(aiConclusion) }
        }

        item { StatusChipsRow(currentStatus = ro.status, onStatusChange = onStatusChange) }

        item { ActionsRow(ro.status, onStartInspection, onCreateEstimate, onCreateInvoice, onSchedule, onNotifyCustomer) }

        item {
            PhotosSection(
                media = media,
                isUploading = isUploadingPhoto,
                onTakePhoto = onTakePhoto,
                onPickPhoto = onPickPhoto,
                onOpenMedia = onOpenMedia,
            )
        }

        if (sessions.isNotEmpty()) {
            item {
                Text("Diagnostic Sessions", color = FtdGray100, fontWeight = FontWeight.SemiBold)
            }
            items(sessions) { session ->
                SessionRow(session = session, onClick = { onOpenSession(session.id) })
            }
        }
        if (findings.isNotEmpty()) {
            item {
                Text("Findings (${findings.size})", color = FtdGray100, fontWeight = FontWeight.SemiBold)
            }
            items(findings) { FindingRow(finding = it) }
        }
        if (deferredWork.isNotEmpty()) {
            item {
                Text("Previously Recommended", color = FtdWarning, fontWeight = FontWeight.SemiBold)
            }
            items(deferredWork) { DeferredWorkRow(deferred = it) }
        }
        if (notificationHistory.isNotEmpty()) {
            item {
                Text("Notifications (${notificationHistory.size})", color = FtdGray100, fontWeight = FontWeight.SemiBold)
            }
            items(notificationHistory) { NotificationRow(entry = it) }
        }
        if (events.isNotEmpty()) {
            item {
                Text("Activity", color = FtdGray100, fontWeight = FontWeight.SemiBold)
            }
            items(events) { EventRow(event = it) }
        }
    }
}

@Composable
private fun AiDiagnosisBanner(ai: AiConclusion) {
    val borderColor = when {
        ai.safetyRisk -> FtdError
        ai.urgency == "immediate" || ai.urgency == "within_48_hours" -> FtdWarning
        else -> FtdCyan
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (ai.safetyRisk) Icons.Default.Warning else Icons.Default.Build,
                    contentDescription = null,
                    tint = borderColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "AI Diagnosis",
                    color = borderColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.weight(1f))
                val confPct = (ai.confidence * 100).toInt()
                if (confPct > 0) {
                    Box(
                        modifier = Modifier
                            .background(borderColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text("${confPct}%", color = borderColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            val displayText = ai.customerSummary ?: ai.summary
            Text(displayText, color = FtdGray100, fontSize = 14.sp, lineHeight = 20.sp)

            val badges = mutableListOf<Pair<String, Color>>()
            ai.urgency?.let { u ->
                val label = u.replace('_', ' ').replaceFirstChar { it.uppercase() }
                val color = when (u) {
                    "immediate" -> FtdError
                    "within_48_hours" -> FtdWarning
                    else -> FtdCyan
                }
                badges.add(label to color)
            }
            ai.driveability?.let { d ->
                val label = d.replace('_', ' ').replaceFirstChar { it.uppercase() }
                val color = if (d == "do_not_drive") FtdError else FtdWarning
                badges.add(label to color)
            }
            if (ai.safetyRisk) {
                badges.add("Safety Risk" to FtdError)
            }

            if (badges.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    badges.forEach { (label, color) ->
                        Box(
                            modifier = Modifier
                                .background(color.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            ai.consequenceIfIgnored?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    "If ignored: $it",
                    color = FtdWarning.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }

            ai.safetyNotes?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = FtdError.copy(alpha = 0.9f), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ActionsRow(
    roStatus: String,
    onStartInspection: () -> Unit,
    onCreateEstimate: () -> Unit,
    onCreateInvoice: () -> Unit,
    onSchedule: () -> Unit,
    onNotifyCustomer: (String) -> Unit,
) {
    // Schedule only makes sense after diagnosis is done — otherwise the
    // technician has nothing concrete to schedule for. Gate the chip behind
    // the diagnosis-complete statuses so we don't offer scheduling for an
    // RO that still has open scan/review work.
    val scheduleEnabled = roStatus in SCHEDULE_ELIGIBLE_STATUSES

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            AssistChip(
                onClick = onStartInspection,
                label = { Text("Inspect", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = FtdCardBg, labelColor = FtdCyan, leadingIconContentColor = FtdCyan),
                border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.3f)),
            )
        }
        item {
            AssistChip(
                onClick = onCreateEstimate,
                label = { Text("Estimate", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = FtdCardBg, labelColor = FtdCyan, leadingIconContentColor = FtdCyan),
                border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.3f)),
            )
        }
        item {
            AssistChip(
                onClick = onCreateInvoice,
                label = { Text("Invoice", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = FtdCardBg, labelColor = FtdCyan, leadingIconContentColor = FtdCyan),
                border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.3f)),
            )
        }
        if (scheduleEnabled) {
            item {
                AssistChip(
                    onClick = onSchedule,
                    label = { Text("Schedule", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = FtdCardBg, labelColor = FtdCyan, leadingIconContentColor = FtdCyan),
                    border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.3f)),
                )
            }
        }
        item {
            AssistChip(
                onClick = { onNotifyCustomer("status_update") },
                label = { Text("Notify", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = FtdCardBg, labelColor = FtdCyan, leadingIconContentColor = FtdCyan),
                border = BorderStroke(1.dp, FtdCyan.copy(alpha = 0.3f)),
            )
        }
    }
}

// Statuses where the diagnosis has been done and scheduling follow-up work
// (or a re-check appointment) actually makes sense.
private val SCHEDULE_ELIGIBLE_STATUSES = setOf(
    RepairOrderStatus.WAITING_APPROVAL,
    RepairOrderStatus.APPROVED,
    RepairOrderStatus.IN_REPAIR,
    RepairOrderStatus.QC_VERIFICATION,
    RepairOrderStatus.READY_PICKUP,
    RepairOrderStatus.CLOSED,
)

@Composable
private fun DeferredWorkRow(deferred: com.fullthrottlediag.app.core.model.DeferredWork) {
    val color = when (deferred.severity) {
        FindingSeverity.SAFETY, FindingSeverity.URGENT -> FtdError
        FindingSeverity.OK -> FtdSuccess
        else -> FtdWarning
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Flag, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(deferred.title, color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                deferred.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = FtdGray400, fontSize = 12.sp, maxLines = 2)
                }
                Row(modifier = Modifier.padding(top = 2.dp)) {
                    Text(FindingSeverity.displayName(deferred.severity).uppercase(), color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    deferred.costFormatted?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(it, color = FtdGray400, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(entry: com.fullthrottlediag.app.core.model.NotificationLogEntry) {
    val statusColor = if (entry.status == "sent") FtdSuccess else FtdError
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Notifications, contentDescription = null, tint = statusColor, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${entry.channel.uppercase()} · ${entry.template.replace('_', ' ')}",
                color = FtdGray100, fontSize = 12.sp,
            )
            Text("To: ${entry.recipient}", color = FtdGray400, fontSize = 10.sp)
            entry.createdAt?.let { Text(it, color = FtdGray400, fontSize = 10.sp) }
        }
        Text(entry.status.uppercase(), color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HeaderCard(ro: RepairOrder, vehicle: Vehicle?, customer: Customer?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                vehicle?.displayTitle ?: "Unassigned vehicle",
                color = FtdGray100,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
            vehicle?.vin?.let {
                Text("VIN $it", color = FtdGray400, fontSize = 12.sp)
            }
            vehicle?.licensePlate?.let {
                Text("Plate $it", color = FtdGray400, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            customer?.let { c ->
                Text(c.displayName, color = FtdCyan, fontSize = 14.sp)
                c.phone?.let { Text(it, color = FtdGray400, fontSize = 12.sp) }
            }
            ro.customerConcern?.takeIf { it.isNotBlank() }?.let { concern ->
                Spacer(Modifier.height(10.dp))
                Text("Concern", color = FtdGray400, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(concern, color = FtdGray100, fontSize = 14.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row {
                StatusBadge(ro.status)
                if (ro.isWaiter) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(FtdWarning.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("WAITER", color = FtdWarning, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                ro.bayNumber?.let {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(FtdGray700, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("Bay $it", color = FtdGray100, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(status: String) {
    val color = when (status) {
        RepairOrderStatus.CLOSED -> FtdSuccess
        RepairOrderStatus.ON_HOLD -> FtdError
        RepairOrderStatus.WAITING_APPROVAL -> FtdWarning
        else -> FtdCyan
    }
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(RepairOrderStatus.displayName(status), color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StatusChipsRow(currentStatus: String, onStatusChange: (String) -> Unit) {
    Column {
        Text("Move to…", color = FtdGray400, fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(RepairOrderStatus.boardOrder.filter { it != currentStatus }) { target ->
                AssistChip(
                    onClick = { onStatusChange(target) },
                    label = { Text(RepairOrderStatus.displayName(target), fontSize = 12.sp) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = FtdCardBg,
                        labelColor = FtdGray100,
                    ),
                    border = BorderStroke(1.dp, FtdBorder),
                )
            }
        }
    }
}

@Composable
private fun SessionRow(session: LinkedSessionSummary, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(session.title, color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            session.aiSummary?.take(140)?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = FtdGray400, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun FindingRow(finding: DiagnosticFinding) {
    val color = when (finding.severity) {
        FindingSeverity.SAFETY, FindingSeverity.URGENT -> FtdError
        FindingSeverity.OK -> FtdSuccess
        else -> FtdWarning
    }
    val icon = when (finding.severity) {
        FindingSeverity.SAFETY -> Icons.Default.Warning
        FindingSeverity.OK -> Icons.Default.Check
        else -> Icons.Default.Flag
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(finding.title, color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                finding.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = FtdGray400, fontSize = 12.sp, maxLines = 2)
                }
                Row(modifier = Modifier.padding(top = 2.dp)) {
                    Text(FindingSeverity.displayName(finding.severity).uppercase(), color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(finding.source.replace('_', ' '), color = FtdGray400, fontSize = 10.sp)
                }
            }
            if (finding.confirmedByTech) {
                Icon(Icons.Default.Check, contentDescription = "Confirmed", tint = FtdSuccess, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun EventRow(event: RepairOrderEvent) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Build, contentDescription = null, tint = FtdCyan, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            val label = when (event.eventType) {
                "status_change" -> "Status → ${event.toStatus?.let { RepairOrderStatus.displayName(it) }}"
                "closed" -> "Closed"
                "created" -> "Created"
                "session_linked" -> "Scan session linked"
                "finding_added" -> "Finding added"
                "tech_assigned" -> "Tech assigned"
                "advisor_assigned" -> "Advisor assigned"
                "bay_assigned" -> "Bay assigned"
                "media_added" -> "Photo added"
                "media_deleted" -> "Photo deleted"
                else -> event.eventType.replace('_', ' ')
            }
            Text(label, color = FtdGray100, fontSize = 12.sp)
            event.createdAt?.let {
                Text(it, color = FtdGray400, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun PhotosSection(
    media: List<RepairOrderMedia>,
    isUploading: Boolean,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onOpenMedia: (RepairOrderMedia) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (media.isEmpty()) "Photos" else "Photos (${media.size})",
                    color = FtdGray100,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                if (isUploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = FtdCyan,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                IconButton(onClick = onPickPhoto, modifier = Modifier.size(36.dp), enabled = !isUploading) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Pick from gallery", tint = FtdCyan, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onTakePhoto, modifier = Modifier.size(36.dp), enabled = !isUploading) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Take photo", tint = FtdCyan, modifier = Modifier.size(20.dp))
                }
            }

            if (media.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Document the vehicle — damage, VIN plate, odometer, wear items.",
                    color = FtdGray400,
                    fontSize = 12.sp,
                )
            } else {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(media, key = { it.id }) { m ->
                        ThumbnailCard(media = m, onClick = { onOpenMedia(m) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ThumbnailCard(media: RepairOrderMedia, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(96.dp)
            .background(FtdGray700.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val source = media.thumbnailUrl ?: media.url ?: media.storageKey
        AsyncImage(
            model = source,
            contentDescription = media.caption ?: "Repair order photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
        )
        if (!media.caption.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Text(
                    media.caption,
                    color = FtdGray100,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PhotoViewerDialog(
    media: RepairOrderMedia,
    onDismiss: () -> Unit,
    onEditCaption: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(FtdGray950, RoundedCornerShape(12.dp))
                .padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Photo",
                    color = FtdGray100,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onEditCaption) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit caption", tint = FtdCyan)
                }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = FtdError)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = FtdGray100)
                }
            }
            Spacer(Modifier.height(8.dp))
            val source = media.url ?: media.storageKey
            AsyncImage(
                model = source,
                contentDescription = media.caption ?: "Repair order photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .background(Color.Black, RoundedCornerShape(8.dp)),
            )
            media.caption?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = FtdGray100, fontSize = 13.sp)
            }
            media.createdAt?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = FtdGray400, fontSize = 11.sp)
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = FtdCardBg,
            title = { Text("Delete photo?", color = FtdGray100) },
            text = { Text("This cannot be undone.", color = FtdGray400) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete", color = FtdError) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = FtdGray400) }
            },
        )
    }
}

@Composable
private fun CaptionDialog(
    initialCaption: String,
    title: String,
    confirmLabel: String = "Save",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var caption by remember { mutableStateOf(initialCaption) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FtdCardBg,
        title = { Text(title, color = FtdGray100) },
        text = {
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                label = { Text("Caption") },
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = FtdBorder,
                    focusedBorderColor = FtdCyan,
                    unfocusedTextColor = FtdGray100,
                    focusedTextColor = FtdGray100,
                    cursorColor = FtdCyan,
                    unfocusedLabelColor = FtdGray400,
                    focusedLabelColor = FtdCyan,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(caption.trim()) }) {
                Text(confirmLabel, color = FtdCyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = FtdGray400) }
        },
    )
}
