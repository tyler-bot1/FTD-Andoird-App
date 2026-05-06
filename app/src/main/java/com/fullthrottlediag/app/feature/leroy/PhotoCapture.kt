package com.fullthrottlediag.app.feature.leroy

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import android.media.ExifInterface
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Long-edge cap (pixels) we re-sample the captured JPEG to before sending.
 * 1280px balances readable detail for the vision model against upload size
 * and token cost. Gemini 3.1 Pro tokenizes ~258 tokens per 512×512 tile so
 * dropping to 1280×960 ≈ 1500 tokens per image — well inside our budget.
 */
private const val MAX_LONG_EDGE_PX = 1280

/** JPEG quality used when we re-encode the resized bitmap. */
private const val JPEG_QUALITY = 78

/**
 * Hoisted photo-capture integration for the Leroy screen.
 *
 * Uses the existing `.fileprovider` authority + `TakePicture` contract (same
 * pattern as the shop's InspectionScreen), then compresses to a capped-size
 * JPEG and base64s the bytes. The returned [PhotoCaptureController.launch]
 * lambda handles both the camera-permission request and the capture intent.
 *
 * The composable never holds the large bitmap — once we've base64-encoded
 * the payload we release the reference so the heap isn't bloated while the
 * upload is in flight.
 */
@Composable
fun rememberLeroyPhotoCapture(
    onPhotoReady: (base64: String, mimeType: String) -> Unit,
    onError: (message: String) -> Unit = {},
): PhotoCaptureController {
    val context = LocalContext.current
    val pendingUri = remember { mutableStateOf<android.net.Uri?>(null) }
    val pendingFile = remember { mutableStateOf<File?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingFile.value
        pendingUri.value = null
        pendingFile.value = null
        if (!success || file == null) {
            if (!success) onError("Photo capture cancelled")
            return@rememberLauncherForActivityResult
        }
        try {
            val base64 = compressToBase64(file)
            if (base64 != null) {
                onPhotoReady(base64, "image/jpeg")
            } else {
                onError("Could not read captured photo")
            }
        } catch (t: Throwable) {
            Timber.tag("LeroyPhoto").e(t, "compress/encode failed")
            onError(t.message ?: "Photo processing failed")
        } finally {
            runCatching { file.delete() }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchInternal(context, pendingUri, pendingFile, takePictureLauncher::launch, onError)
        } else {
            onError("Camera permission denied")
            pendingUri.value = null
            pendingFile.value = null
        }
    }

    return remember(takePictureLauncher, cameraPermLauncher) {
        PhotoCaptureController(
            launch = {
                val hasPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA,
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPerm) {
                    cameraPermLauncher.launch(Manifest.permission.CAMERA)
                } else {
                    launchInternal(context, pendingUri, pendingFile, takePictureLauncher::launch, onError)
                }
            },
        )
    }
}

class PhotoCaptureController internal constructor(
    val launch: () -> Unit,
)

private fun launchInternal(
    context: Context,
    pendingUri: androidx.compose.runtime.MutableState<android.net.Uri?>,
    pendingFile: androidx.compose.runtime.MutableState<File?>,
    launchPicture: (android.net.Uri) -> Unit,
    onError: (String) -> Unit,
) {
    try {
        val file = File(context.cacheDir, "leroy_photo_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        pendingUri.value = uri
        pendingFile.value = file
        launchPicture(uri)
    } catch (t: Throwable) {
        Timber.tag("LeroyPhoto").e(t, "failed to launch camera")
        onError(t.message ?: "Could not open camera")
    }
}

/**
 * Decode the camera output, honor EXIF rotation, downscale to
 * [MAX_LONG_EDGE_PX], re-encode as JPEG@[JPEG_QUALITY], and return a base64
 * NO_WRAP payload ready for the backend.
 *
 * Returns `null` if the file can't be decoded for any reason.
 */
private fun compressToBase64(file: File): String? {
    val sizeOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, sizeOpts)
    if (sizeOpts.outWidth <= 0 || sizeOpts.outHeight <= 0) return null

    val longEdge = maxOf(sizeOpts.outWidth, sizeOpts.outHeight)
    var sample = 1
    while (longEdge / sample > MAX_LONG_EDGE_PX * 2) sample *= 2

    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

    val rotation = runCatching {
        val exif = ExifInterface(file.absolutePath)
        when (exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)

    val rotated = if (rotation != 0f) {
        val m = Matrix().apply { postRotate(rotation) }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true).also {
            if (it !== decoded) decoded.recycle()
        }
    } else decoded

    val current = maxOf(rotated.width, rotated.height)
    val resized = if (current > MAX_LONG_EDGE_PX) {
        val scale = MAX_LONG_EDGE_PX.toFloat() / current
        val w = (rotated.width * scale).toInt().coerceAtLeast(1)
        val h = (rotated.height * scale).toInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(rotated, w, h, true).also {
            if (it !== rotated) rotated.recycle()
        }
    } else rotated

    val out = ByteArrayOutputStream()
    resized.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
    resized.recycle()
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}
