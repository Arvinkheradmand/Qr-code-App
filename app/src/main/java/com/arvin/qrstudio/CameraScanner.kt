package com.arvin.qrstudio

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.GenericMultipleBarcodeReader
import java.io.File
import java.util.EnumMap
import java.util.UUID
import java.util.concurrent.Executors
import com.yalantis.ucrop.UCrop

private fun qrHints(): EnumMap<DecodeHintType, Any> =
    EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
        put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
        put(DecodeHintType.TRY_HARDER, true)
        put(DecodeHintType.ALSO_INVERTED, true)
    }

/** Decode the original gallery image; no forced crop. Tries all right-angle orientations and both binarizers. */
internal fun decodeQrBitmap(sourceBitmap: Bitmap): List<String> {
    require(!sourceBitmap.isRecycled && sourceBitmap.width > 0 && sourceBitmap.height > 0)
    val results = linkedSetOf<String>()
    val hints = qrHints()
    for (degrees in listOf(0f, 90f, 180f, 270f)) {
        val rotated = if (degrees == 0f) sourceBitmap else {
            val matrix = Matrix().apply { postRotate(degrees) }
            Bitmap.createBitmap(sourceBitmap, 0, 0, sourceBitmap.width, sourceBitmap.height, matrix, true)
        }
        try {
            val pixels = IntArray(rotated.width * rotated.height)
            rotated.getPixels(pixels, 0, rotated.width, 0, 0, rotated.width, rotated.height)
            val luminance = RGBLuminanceSource(rotated.width, rotated.height, pixels)
            for (binarizer in listOf<(com.google.zxing.LuminanceSource) -> com.google.zxing.Binarizer>(
                { HybridBinarizer(it) }, { GlobalHistogramBinarizer(it) }
            )) {
                val reader = MultiFormatReader().apply { setHints(hints) }
                try {
                    val binary = BinaryBitmap(binarizer(luminance))
                    val decoded = try {
                        GenericMultipleBarcodeReader(reader).decodeMultiple(binary, hints).mapNotNull { it.text }
                    } catch (_: Exception) {
                        try { listOf(reader.decodeWithState(binary).text) } catch (_: Exception) { emptyList() }
                    }
                    results.addAll(decoded.filter { it.isNotBlank() })
                } finally { reader.reset() }
                if (results.isNotEmpty()) break
            }
        } finally {
            if (rotated !== sourceBitmap) rotated.recycle()
        }
        if (results.isNotEmpty()) break
    }
    return results.toList()
}

/** Reads provider content safely, bounds memory use, and retries at multiple decode sizes. */
internal fun scanQrImage(context: Context, uri: Uri): List<String> {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        ?: throw IllegalArgumentException("Could not open selected image.")
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Selected file is not a supported image." }
    val maxDimension = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (maxDimension / sample > 3000) sample *= 2
    var last: List<String> = emptyList()
    while (sample <= 16) {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IllegalArgumentException("Could not decode selected image.")
        try {
            last = decodeQrBitmap(bitmap)
            if (last.isNotEmpty()) return last
        } finally { bitmap.recycle() }
        sample *= 2
    }
    return last
}

@Composable
fun ScanScreen(fa: Boolean, result: String, onResult: (String) -> Unit, onCopy: () -> Unit, onOpen: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var cameraError by remember { mutableStateOf(false) }
    var checkingImage by remember { mutableStateOf(false) }
    var choices by remember { mutableStateOf(emptyList<String>()) }
    var chooseResult by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val scanSelectedImage: (Uri) -> Unit = { selectedUri ->
        checkingImage = true
        Thread({
            val outcome: Pair<List<String>, String?> = try {
                scanQrImage(context, selectedUri) to null
            } catch (e: Exception) {
                emptyList<String>() to (e.localizedMessage ?: "Could not scan selected image.")
            }
            val values = outcome.first
            val error = outcome.second
            ContextCompat.getMainExecutor(context).execute {
                checkingImage = false
                if (error != null) Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                else {
                    choices = values.distinct()
                    if (choices.size == 1) onResult(choices.first())
                    else if (choices.size > 1) chooseResult = true
                    else Toast.makeText(context, if (fa) "در محدودهٔ برش‌خورده QR پیدا نشد." else "No QR code was found in the cropped area.", Toast.LENGTH_LONG).show()
                }
            }
        }, "qr-gallery-decoder").apply { isDaemon = true }.start()
    }
    val cropper = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val croppedUri = activityResult.data?.let { UCrop.getOutput(it) }
            if (croppedUri != null) scanSelectedImage(croppedUri)
            else Toast.makeText(context, if (fa) "خروجی برش تصویر در دسترس نیست." else "Could not read the cropped image.", Toast.LENGTH_LONG).show()
        } else if (activityResult.resultCode == UCrop.RESULT_ERROR) {
            val error = activityResult.data?.let { UCrop.getError(it) }
            Toast.makeText(context, error?.localizedMessage ?: if (fa) "برش تصویر ناموفق بود." else "Image cropping failed.", Toast.LENGTH_LONG).show()
        }
        // RESULT_CANCELED is intentional: the user can cancel cropping without starting a scan.
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val destination = Uri.fromFile(File(context.cacheDir, "qr_crop_${UUID.randomUUID()}.jpg"))
            val options = UCrop.Options().apply {
                setFreeStyleCropEnabled(true)
                setShowCropGrid(true)
                setShowCropFrame(true)
                setCompressionFormat(Bitmap.CompressFormat.JPEG)
                setCompressionQuality(95)
                setToolbarTitle(if (fa) "برش دلخواه تصویر" else "Crop image")
            }
            try {
                cropper.launch(UCrop.of(uri, destination).withOptions(options).getIntent(context))
            } catch (e: Exception) {
                Toast.makeText(context, e.localizedMessage ?: if (fa) "باز کردن ابزار برش ممکن نشد." else "Could not open image cropper.", Toast.LENGTH_LONG).show()
            }
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (fa) "اسکن زنده QR" else "Live QR scanner", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(if (fa) "کد را داخل کادر قرار بده؛ شناسایی بدون گرفتن عکس انجام می‌شود. در گالری می‌توانی محدودهٔ دلخواه را خودت برش بزنی." else "Align a code in the frame. For gallery images, choose the crop area yourself.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(26.dp)).background(Color(0xFF17152B)), contentAlignment = Alignment.Center) {
            if (granted) {
                LiveCameraPreview(Modifier.fillMaxSize(), { if (it != result) onResult(it) }, { cameraError = true })
                Box(Modifier.size(260.dp).border(BorderStroke(3.dp, Color(0xFF31C7B0)), RoundedCornerShape(24.dp)))
                Text(if (fa) "کد را داخل کادر نگه دار" else "Keep the QR inside the frame", color = Color.White, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Filled.CameraAlt, null, tint = Color(0xFF31C7B0), modifier = Modifier.size(54.dp))
                    Text(if (fa) "برای اسکن زنده، دسترسی دوربین لازم است." else "Camera permission is needed for live scanning.", color = Color.White)
                    Button(onClick = { permission.launch(Manifest.permission.CAMERA) }) { Text(if (fa) "اجازه دسترسی دوربین" else "Allow camera") }
                }
            }
            if (cameraError) Text(if (fa) "راه‌اندازی دوربین ناموفق بود. مجوز و دسترسی دوربین را بررسی کن." else "Could not start camera. Check permission and camera availability.", color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { gallery.launch("image/*") }, enabled = !checkingImage, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)) {
            Icon(Icons.Filled.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text(if (checkingImage) if (fa) "در حال بررسی..." else "Scanning..." else if (fa) "انتخاب تصویر از گالری" else "Choose image from gallery")
        }
        if (result.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp)) {
                    Text(if (fa) "نتیجه اسکن" else "Scan result", style = MaterialTheme.typography.titleMedium)
                    Text(result, color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onCopy) { Icon(Icons.Filled.ContentCopy, null); Text(if (fa) "کپی" else "Copy") }
                        if (result.startsWith("http://") || result.startsWith("https://")) Button(onClick = onOpen) { Icon(Icons.Filled.OpenInBrowser, null); Text(if (fa) "باز کردن" else "Open") }
                    }
                }
            }
        }
    }
    if (chooseResult) AlertDialog(
        onDismissRequest = { chooseResult = false },
        title = { Text(if (fa) "کد موردنظر را انتخاب کن" else "Choose a QR code") },
        text = { Column { choices.forEachIndexed { index, value -> TextButton(onClick = { onResult(value); chooseResult = false }, modifier = Modifier.fillMaxWidth()) { Text("${index + 1}. ${value.take(100)}") } } } },
        confirmButton = { TextButton(onClick = { chooseResult = false }) { Text(if (fa) "بستن" else "Close") } }
    )
}

@Composable
private fun LiveCameraPreview(modifier: Modifier, onDetected: (String) -> Unit, onError: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val latestDetected by rememberUpdatedState(onDetected)
    val latestError by rememberUpdatedState(onError)
    val reader = remember {
        MultiFormatReader().apply { setHints(qrHints()) }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val controller = remember(context) {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        }
    }
    DisposableEffect(controller, owner) {
        controller.setImageAnalysisAnalyzer(executor) { proxy ->
            try {
                val decoded = decodeCameraFrame(proxy, reader)
                if (!decoded.isNullOrBlank()) ContextCompat.getMainExecutor(context).execute { latestDetected(decoded) }
            } catch (_: Exception) {
            } finally { proxy.close() }
        }
        try { controller.bindToLifecycle(owner) } catch (_: Exception) { latestError() }
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            executor.shutdown()
            reader.reset()
        }
    }
    AndroidView(modifier = modifier, factory = { ctx ->
        PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            this.controller = controller
        }
    })
}

private fun decodeCameraFrame(proxy: androidx.camera.core.ImageProxy, reader: MultiFormatReader): String? {
    val width = proxy.width
    val height = proxy.height
    val plane = proxy.planes.firstOrNull() ?: return null
    val buffer = plane.buffer.duplicate()
    val bytes = ByteArray(width * height)
    val limit = buffer.limit()
    for (row in 0 until height) {
        val rowStart = row * plane.rowStride
        for (column in 0 until width) {
            val index = rowStart + column * plane.pixelStride
            if (index >= limit) return null
            bytes[row * width + column] = buffer.get(index)
        }
    }
    var source: com.google.zxing.LuminanceSource =
        PlanarYUVLuminanceSource(bytes, width, height, 0, 0, width, height, false)
    val turns = ((360 - proxy.imageInfo.rotationDegrees) % 360) / 90
    repeat(turns) { if (source.isRotateSupported) source = source.rotateCounterClockwise() }
    return try { reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text }
    catch (_: Exception) { null }
    finally { reader.reset() }
}
