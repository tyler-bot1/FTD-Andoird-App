package com.fullthrottlediag.app.feature.shop

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.fullthrottlediag.app.core.model.DiagnosticFinding
import com.fullthrottlediag.app.core.model.FindingSeverity
import com.fullthrottlediag.app.core.model.InspectionMedia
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

private val INSPECTION_CATEGORIES = listOf(
    "Brakes", "Tires & Wheels", "Under Hood", "Under Car",
    "Electrical", "Fluids", "Exterior", "Interior",
)

private val SEVERITY_OPTIONS = listOf(
    FindingSeverity.OK,
    FindingSeverity.MONITOR,
    FindingSeverity.URGENT,
    FindingSeverity.SAFETY,
)

private fun severityColor(severity: String): Color = when (severity) {
    FindingSeverity.OK -> FtdSuccess
    FindingSeverity.MONITOR -> FtdWarning
    FindingSeverity.URGENT, FindingSeverity.SAFETY -> FtdError
    else -> FtdGray400
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectionScreen(
    repairOrderId: Int,
    onBack: () -> Unit,
    viewModel: InspectionViewModel = hiltViewModel(),
) {
    TrackScreen("inspection")
    LaunchedEffect(repairOrderId) { viewModel.startInspection(repairOrderId) }
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var showAddFinding by remember { mutableStateOf(false) }
    var pendingPhotoFindingId by remember { mutableStateOf<Int?>(null) }
    var photoUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        if (success) {
            val fid = pendingPhotoFindingId
            val uri = photoUri
            if (fid != null && uri != null) {
                val bytes = context.contentResolver.openInputStream(uri)?.readBytes()
                if (bytes != null) {
                    val base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    viewModel.addMedia(
                        findingId = fid,
                        mediaType = "photo",
                        dataBase64 = base64,
                        caption = null,
                    )
                }
            }
        }
        pendingPhotoFindingId = null
        photoUri = null
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted && pendingPhotoFindingId != null) {
            val file = File(context.cacheDir, "dvi_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            photoUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    fun launchCamera(findingId: Int) {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        pendingPhotoFindingId = findingId
        if (!hasPerm) {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        val file = File(context.cacheDir, "dvi_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        photoUri = uri
        takePictureLauncher.launch(uri)
    }


    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Vehicle Inspection", color = FtdGray100, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = FtdCyan)
                    }
                },
                actions = {
                    val loaded = state as? InspectionUiState.Loaded
                    if (loaded != null && loaded.detail.inspection.status == "complete") {
                        IconButton(
                            onClick = { viewModel.sendToCustomer() },
                            enabled = !loaded.isSending,
                        ) {
                            if (loaded.isSending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = FtdCyan,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Default.Send, contentDescription = "Send to Customer", tint = FtdCyan)
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        floatingActionButton = {
            if (state is InspectionUiState.Loaded) {
                ExtendedFloatingActionButton(
                    onClick = { showAddFinding = true },
                    containerColor = FtdCyan,
                    contentColor = FtdGray950,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Finding")
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                is InspectionUiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = FtdCyan)
                    }
                }
                is InspectionUiState.Error -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(s.message, color = FtdError)
                    }
                }
                is InspectionUiState.Loaded -> {
                    InspectionContent(
                        findings = s.detail.findings,
                        media = s.detail.media,
                        isComplete = s.detail.inspection.status == "complete",
                        onComplete = { viewModel.completeInspection() },
                        onTakePhoto = { findingId -> launchCamera(findingId) },
                    )
                }
            }
        }
    }

    if (showAddFinding) {
        AddFindingDialog(
            onDismiss = { showAddFinding = false },
            onConfirm = { category, severity, title, description ->
                viewModel.addFinding(category, severity, title, description)
                showAddFinding = false
            },
        )
    }
}

@Composable
private fun InspectionContent(
    findings: List<DiagnosticFinding>,
    media: List<InspectionMedia>,
    isComplete: Boolean,
    onComplete: () -> Unit,
    onTakePhoto: (findingId: Int) -> Unit,
) {
    val findingsByCategory = findings.groupBy { it.category ?: "Uncategorized" }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SummaryHeader(findings = findings, isComplete = isComplete, onComplete = onComplete) }

        items(INSPECTION_CATEGORIES) { category ->
            val categoryFindings = findingsByCategory[category].orEmpty()
            val categoryMedia = categoryFindings.flatMap { finding ->
                media.filter { it.findingId == finding.id }
            }
            CategorySection(
                category = category,
                findings = categoryFindings,
                mediaCount = categoryMedia.size,
                onTakePhoto = onTakePhoto,
            )
        }

        val uncategorized = findingsByCategory.filterKeys { it !in INSPECTION_CATEGORIES }
        uncategorized.forEach { (category, catFindings) ->
            item {
                CategorySection(
                    category = category,
                    findings = catFindings,
                    mediaCount = media.count { m -> catFindings.any { it.id == m.findingId } },
                    onTakePhoto = onTakePhoto,
                )
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun SummaryHeader(
    findings: List<DiagnosticFinding>,
    isComplete: Boolean,
    onComplete: () -> Unit,
) {
    val okCount = findings.count { it.severity == FindingSeverity.OK }
    val monitorCount = findings.count { it.severity == FindingSeverity.MONITOR }
    val urgentCount = findings.count { it.severity == FindingSeverity.URGENT || it.severity == FindingSeverity.SAFETY }

    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Inspection Summary", color = FtdGray100, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SummaryBadge(label = "OK", count = okCount, color = FtdSuccess)
                SummaryBadge(label = "Monitor", count = monitorCount, color = FtdWarning)
                SummaryBadge(label = "Attention", count = urgentCount, color = FtdError)
            }
            if (!isComplete && findings.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onComplete, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = FtdCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mark Complete", color = FtdCyan)
                }
            }
            if (isComplete) {
                Spacer(Modifier.height(8.dp))
                Text("✓ Inspection Complete", color = FtdSuccess, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun SummaryBadge(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
        )
        Text(text = label, color = FtdGray400, fontSize = 12.sp)
    }
}

@Composable
private fun CategorySection(
    category: String,
    findings: List<DiagnosticFinding>,
    mediaCount: Int,
    onTakePhoto: (findingId: Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(findings.isNotEmpty()) }

    Card(
        colors = CardDefaults.cardColors(containerColor = FtdCardBg),
        border = BorderStroke(1.dp, FtdBorder),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = category,
                    color = FtdGray100,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                )
                if (findings.isNotEmpty()) {
                    FindingCountBadges(findings)
                    Spacer(Modifier.width(8.dp))
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = FtdGray400,
                    modifier = Modifier.size(20.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    if (findings.isEmpty()) {
                        Text("No findings", color = FtdGray400, fontSize = 13.sp)
                    } else {
                        findings.forEach { finding ->
                            FindingRow(
                                finding = finding,
                                onTakePhoto = { finding.id?.let { onTakePhoto(it) } },
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    if (mediaCount > 0) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Image, contentDescription = null, tint = FtdGray400, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("$mediaCount media attached", color = FtdGray400, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FindingCountBadges(findings: List<DiagnosticFinding>) {
    val grouped = findings.groupBy { it.severity }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        grouped.forEach { (severity, items) ->
            Box(
                modifier = Modifier
                    .background(
                        color = severityColor(severity).copy(alpha = 0.15f),
                        shape = RoundedCornerShape(6.dp),
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "${items.size}",
                    color = severityColor(severity),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun FindingRow(
    finding: DiagnosticFinding,
    onTakePhoto: () -> Unit,
) {
    val color = severityColor(finding.severity)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(FtdGray700.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(finding.title, color = FtdGray100, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!finding.description.isNullOrBlank()) {
                Text(finding.description, color = FtdGray400, fontSize = 12.sp, maxLines = 2)
            }
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = FindingSeverity.displayName(finding.severity),
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (finding.id != null) {
            IconButton(onClick = onTakePhoto, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.CameraAlt,
                    contentDescription = "Take Photo",
                    tint = FtdGray400,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddFindingDialog(
    onDismiss: () -> Unit,
    onConfirm: (category: String, severity: String, title: String, description: String?) -> Unit,
) {
    var selectedCategory by remember { mutableStateOf(INSPECTION_CATEGORIES.first()) }
    var selectedSeverity by remember { mutableStateOf(FindingSeverity.MONITOR) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var categoryExpanded by remember { mutableStateOf(false) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        unfocusedBorderColor = FtdBorder,
        focusedBorderColor = FtdCyan,
        unfocusedTextColor = FtdGray100,
        focusedTextColor = FtdGray100,
        cursorColor = FtdCyan,
        unfocusedLabelColor = FtdGray400,
        focusedLabelColor = FtdCyan,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FtdCardBg,
        title = { Text("Add Finding", color = FtdGray100) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = it },
                ) {
                    OutlinedTextField(
                        value = selectedCategory,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        colors = textFieldColors,
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false },
                    ) {
                        INSPECTION_CATEGORIES.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat, color = FtdGray100) },
                                onClick = {
                                    selectedCategory = cat
                                    categoryExpanded = false
                                },
                            )
                        }
                    }
                }

                Text("Severity", color = FtdGray400, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SEVERITY_OPTIONS.forEach { sev ->
                        val selected = selectedSeverity == sev
                        val color = severityColor(sev)
                        FilterChip(
                            selected = selected,
                            onClick = { selectedSeverity = sev },
                            label = { Text(FindingSeverity.displayName(sev)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = color.copy(alpha = 0.2f),
                                selectedLabelColor = color,
                                labelColor = FtdGray400,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                borderColor = if (selected) color else FtdBorder,
                                selectedBorderColor = color,
                                enabled = true,
                                selected = selected,
                            ),
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    maxLines = 4,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedCategory, selectedSeverity, title, description.ifBlank { null }) },
                enabled = title.isNotBlank(),
            ) {
                Text("Add", color = if (title.isNotBlank()) FtdCyan else FtdGray400)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = FtdGray400)
            }
        },
    )
}
