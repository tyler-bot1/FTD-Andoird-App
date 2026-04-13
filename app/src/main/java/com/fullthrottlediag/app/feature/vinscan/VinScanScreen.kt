package com.fullthrottlediag.app.feature.vinscan

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fullthrottlediag.app.core.repository.VinDecodeResult
import com.fullthrottlediag.app.core.telemetry.TrackScreen
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VinScanScreen(
    onDismiss: () -> Unit,
    onApplyVin: (VinDecodeResult) -> Unit,
    viewModel: VinScanViewModel = hiltViewModel(),
) {
    TrackScreen("vin_scan")
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ui by viewModel.ui.collectAsState()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        BarcodeScanning.getClient()
    }

    DisposableEffect(Unit) {
        onDispose {
            try { barcodeScanner.close() } catch (_: Exception) {}
            cameraExecutor.shutdown()
            try { ProcessCameraProvider.getInstance(context).get().unbindAll() } catch (_: Exception) {}
            viewModel.clear()
        }
    }

    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) return@LaunchedEffect

        val cameraProvider = withContext(Dispatchers.IO) {
            ProcessCameraProvider.getInstance(context).get()
        }
        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(cameraExecutor) { imageProxy ->
            processImageProxy(imageProxy, barcodeScanner, viewModel)
        }
        withContext(Dispatchers.Main) {
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
            } catch (e: Exception) {
                Timber.tag("VinScan").e(e, "bind camera")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan VIN Barcode") },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surface),
        ) {
            if (!hasCameraPermission) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Camera permission is required to scan the VIN barcode.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.size(16.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Grant camera access")
                    }
                }
                return@Box
            }

            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize(),
            )

            // Scan hint overlay in the centre
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxWidth().size(width = 300.dp, height = 80.dp)) {
                    val strokePx = 3.dp.toPx()
                    val cornerLen = 24.dp.toPx()
                    val w = size.width
                    val h = size.height
                    val paint = androidx.compose.ui.graphics.Paint().apply {
                        color = androidx.compose.ui.graphics.Color.White
                        strokeWidth = strokePx
                        style = androidx.compose.ui.graphics.PaintingStyle.Stroke
                    }
                    drawContext.canvas.apply {
                        // top-left
                        drawLine(androidx.compose.ui.geometry.Offset(0f, cornerLen), androidx.compose.ui.geometry.Offset(0f, 0f), paint)
                        drawLine(androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(cornerLen, 0f), paint)
                        // top-right
                        drawLine(androidx.compose.ui.geometry.Offset(w - cornerLen, 0f), androidx.compose.ui.geometry.Offset(w, 0f), paint)
                        drawLine(androidx.compose.ui.geometry.Offset(w, 0f), androidx.compose.ui.geometry.Offset(w, cornerLen), paint)
                        // bottom-left
                        drawLine(androidx.compose.ui.geometry.Offset(0f, h - cornerLen), androidx.compose.ui.geometry.Offset(0f, h), paint)
                        drawLine(androidx.compose.ui.geometry.Offset(0f, h), androidx.compose.ui.geometry.Offset(cornerLen, h), paint)
                        // bottom-right
                        drawLine(androidx.compose.ui.geometry.Offset(w - cornerLen, h), androidx.compose.ui.geometry.Offset(w, h), paint)
                        drawLine(androidx.compose.ui.geometry.Offset(w, h - cornerLen), androidx.compose.ui.geometry.Offset(w, h), paint)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (val s = ui) {
                    is VinScanUiState.Previewing -> {
                        Text(
                            "Point the camera at the VIN barcode (door jamb label or windshield sticker).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    is VinScanUiState.Decoding -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                            Text("Decoding ${s.vin}…", fontWeight = FontWeight.Medium)
                        }
                    }
                    is VinScanUiState.DecodeError -> {
                        Text(
                            s.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.size(8.dp))
                        TextButton(onClick = { viewModel.resumePreview() }) {
                            Text("Try again")
                        }
                    }
                    is VinScanUiState.Decoded -> {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    "Decoded vehicle",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    listOfNotNull(
                                        s.result.modelYear,
                                        s.result.make,
                                        s.result.model,
                                    ).joinToString(" "),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    "VIN ${s.result.vin}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                )
                                Spacer(Modifier.size(12.dp))
                                Button(
                                    onClick = {
                                        onApplyVin(s.result)
                                        onDismiss()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Use this vehicle")
                                }
                                TextButton(
                                    onClick = { viewModel.resumePreview() },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Scan again")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun processImageProxy(
    imageProxy: ImageProxy,
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    viewModel: VinScanViewModel,
) {
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    scanner.process(image)
        .addOnSuccessListener { barcodes ->
            for (barcode in barcodes) {
                val raw = barcode.rawValue ?: continue
                // VIN barcodes are 17-char alphanumeric (Code 39 / Code 128 / PDF417)
                // Accept any barcode whose value looks like a VIN
                val candidate = raw.uppercase().replace(Regex("[^A-HJ-NPR-Z0-9]"), "")
                if (candidate.length >= 17) {
                    val vin = candidate.take(17)
                    Timber.tag("VinScan").i(
                        "Barcode detected format=${barcode.format} raw_len=${raw.length} vin=***${vin.takeLast(4)}"
                    )
                    viewModel.onOcrText(vin) // reuse existing decode pipeline
                    return@addOnSuccessListener
                }
            }
        }
        .addOnFailureListener { Timber.tag("VinScan").w(it, "Barcode scan error") }
        .addOnCompleteListener { imageProxy.close() }
}
