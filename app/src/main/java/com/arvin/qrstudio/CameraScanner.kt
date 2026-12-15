package com.arvin.qrstudio

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.net.Uri
import android.content.Intent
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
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
private const val MAX_GALLERY_IMAGE_BYTES = 100 * 1024 * 1024

internal fun scanQrImage(context: Context, uri: Uri): List<String> {
    // Read provider content once. Some cloud/gallery providers expose one-shot streams.
    val encoded = context.contentResolver.openInputStream(uri)?.use { input ->
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= MAX_GALLERY_IMAGE_BYTES) { "Images larger than 100 MB are not supported." }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: (if (uri.scheme == "file") {
        uri.path?.let { path -> File(path).takeIf { it.isFile && it.canRead() }?.readBytes() }
    } else null) ?: throw IllegalArgumentException("Android could not read this image from the selected gallery provider.")
    require(encoded.isNotEmpty()) { "The selected image file is empty." }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(encoded, 0, encoded.size, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "The selected file is not a supported image." }
    val maxDimension = maxOf(bounds.outWidth, bounds.outHeight)
    var sample = 1
    while (maxDimension / sample > 3000) sample *= 2
    repeat(5) {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeByteArray(encoded, 0, encoded.size, options)
            ?: throw IllegalArgumentException("The selected image could not be decoded. Try saving it locally as PNG or JPEG.")
        try {
            val found = decodeQrBitmap(bitmap)
            if (found.isNotEmpty()) return found
        } finally { bitmap.recycle() }
        sample = (sample * 2).coerceAtMost(1 shl 20)
    }
    return emptyList()
}

@Composable
fun ScanScreen(fa: Boolean, result: String, onResult: (String) -> Unit, onCopy: () -> Unit, onOpen: () -> Unit, onUse: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var cameraError by remember { mutableStateOf(false) }
    var checkingImage by remember { mutableStateOf(false) }
    var checkingDocument by remember { mutableStateOf(false) }
    var choices by remember { mutableStateOf(emptyList<String>()) }
    var chooseResult by remember { mutableStateOf(false) }
    var pendingCropFile by remember { mutableStateOf<File?>(null) }
    var pendingSourceFile by remember { mutableStateOf<File?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            checkingDocument = true
            Thread({
                val outcome = try {
                    scanQrDocument(context, uri) to null
                } catch (e: Exception) {
                    emptyList<String>() to (e.localizedMessage ?: "Could not scan the selected document.")
                }
                ContextCompat.getMainExecutor(context).execute {
                    checkingDocument = false
                    val values = outcome.first.distinct()
                    if (outcome.second != null) {
                        Toast.makeText(context, outcome.second, Toast.LENGTH_LONG).show()
                    } else if (values.isNotEmpty()) {
                        onResult(values.joinToString("\n\n"))
                    } else {
                        Toast.makeText(context, if (fa) "کد QR در سند پیدا نشد." else "No QR code was found in this document.", Toast.LENGTH_LONG).show()
                    }
                }
            }, "qr-document-decoder").apply { isDaemon = true }.start()
        }
    }

    val scanSelectedImage: (Uri, File?) -> Unit = { selectedUri, temporaryFile ->
        checkingImage = true
        Thread({
            val outcome: Pair<List<String>, String?> = try {
                scanQrImage(context, selectedUri) to null
            } catch (e: Exception) {
                emptyList<String>() to (e.localizedMessage ?: "Could not scan selected image.")
            }
            temporaryFile?.delete()
            ContextCompat.getMainExecutor(context).execute {
                checkingImage = false
                val values = outcome.first
                val scanError = outcome.second
                if (scanError != null) Toast.makeText(context, scanError, Toast.LENGTH_LONG).show()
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
            val temporaryFile = pendingCropFile
            pendingCropFile = null
            pendingSourceFile?.delete()
            pendingSourceFile = null
            if (croppedUri != null) {
                val outputFile = temporaryFile ?: croppedUri.path?.let(::File)
                if (outputFile == null || !outputFile.isFile || outputFile.length() <= 0L) {
                    outputFile?.delete()
                    Toast.makeText(context, if (fa) "فایل برش‌خورده ساخته نشد؛ دوباره امتحان کن." else "The cropped image was not created. Please try again.", Toast.LENGTH_LONG).show()
                } else {
                    // uCrop writes to our app-private cache destination. Decode that exact file,
                    // avoiding provider/temporary URI grants that may expire after the crop screen closes.
                    scanSelectedImage(Uri.fromFile(outputFile), outputFile)
                }
            } else {
                temporaryFile?.delete()
                Toast.makeText(context, if (fa) "خروجی برش تصویر در دسترس نیست." else "Could not read the cropped image.", Toast.LENGTH_LONG).show()
            }
        } else if (activityResult.resultCode == UCrop.RESULT_ERROR) {
            pendingCropFile?.delete()
            pendingCropFile = null
            pendingSourceFile?.delete()
            pendingSourceFile = null
            val cropError = activityResult.data?.let { UCrop.getError(it) }
            Toast.makeText(context, cropError?.localizedMessage ?: if (fa) "برش تصویر ناموفق بود." else "Image cropping failed.", Toast.LENGTH_LONG).show()
        } else {
            pendingCropFile?.delete()
            pendingCropFile = null
            pendingSourceFile?.delete()
            pendingSourceFile = null
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val sourceCopy = File(context.cacheDir, "qr_source_${UUID.randomUUID()}.jpg")
            val output = File(context.cacheDir, "qr_crop_${UUID.randomUUID()}.jpg")
            try {
                // Import provider/cloud content into private storage before opening uCrop.
                context.contentResolver.openInputStream(uri)?.use { input ->
                    sourceCopy.outputStream().use { target ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= 100L * 1024L * 1024L) { "Images larger than 100 MB are not supported." }
                            target.write(buffer, 0, count)
                        }
                    }
                } ?: throw IllegalArgumentException("Could not read the selected image from the gallery.")
                require(sourceCopy.length() > 0L) { "The selected image is empty." }
            } catch (e: Exception) {
                sourceCopy.delete()
                Toast.makeText(context, e.localizedMessage ?: "Could not import selected image.", Toast.LENGTH_LONG).show()
                return@rememberLauncherForActivityResult
            }
            pendingCropFile?.delete()
            pendingSourceFile?.delete()
            pendingSourceFile = sourceCopy
            pendingCropFile = output
            val destination = Uri.fromFile(output)
            val options = UCrop.Options().apply {
                setFreeStyleCropEnabled(true)
                setShowCropGrid(true)
                setShowCropFrame(true)
                setHideBottomControls(true)
                setCompressionFormat(Bitmap.CompressFormat.JPEG)
                setCompressionQuality(95)
                setToolbarTitle(if (fa) "برش دلخواه تصویر" else "Crop image")
                setStatusBarColor(android.graphics.Color.BLACK)
                setToolbarColor(android.graphics.Color.WHITE)
                setToolbarWidgetColor(android.graphics.Color.BLACK)
                setRootViewBackgroundColor(android.graphics.Color.BLACK)
            }
            try {
                val intent = UCrop.of(Uri.fromFile(sourceCopy), destination).withOptions(options).getIntent(context)
                    .setClass(context, QrCropActivity::class.java)
                cropper.launch(intent)
            } catch (e: Exception) {
                output.delete()
                sourceCopy.delete()
                pendingSourceFile = null
                pendingCropFile = null
                Toast.makeText(context, e.localizedMessage ?: if (fa) "باز کردن ابزار برش ممکن نشد." else "Could not open image cropper.", Toast.LENGTH_LONG).show()
            }
        }
    }

    val title: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (fa) "اسکن زنده QR" else "Live QR scanner", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (fa) "کد را داخل کادر قرار بده؛ شناسایی بدون گرفتن عکس انجام می‌شود. در گالری می‌توانی محدودهٔ دلخواه را خودت برش بزنی."
                else "Align a code in the frame. For gallery images, choose the crop area yourself.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    val camera: @Composable (Modifier) -> Unit = { modifier ->
        ScanCameraPanel(
            fa = fa,
            granted = granted,
            cameraError = cameraError,
            onRequestPermission = { permission.launch(Manifest.permission.CAMERA) },
            onDetected = { if (it != result) onResult(it) },
            onError = { cameraError = true },
            modifier = modifier
        )
    }

    val galleryButton: @Composable () -> Unit = {
        OutlinedButton(
            onClick = { gallery.launch(arrayOf("image/*")) },
            enabled = !checkingImage,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Icon(Icons.Filled.PhotoLibrary, null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (checkingImage) if (fa) "در حال بررسی تصویر..." else "Scanning image..."
                else if (fa) "انتخاب تصویر از گالری و برش" else "Choose and crop gallery image",
                maxLines = 2,
                softWrap = true,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }


    val documentButton: @Composable () -> Unit = {
        OutlinedButton(
            onClick = { documentPicker.launch(arrayOf(
                "application/pdf",
                "image/svg+xml",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.oasis.opendocument.text",
                "application/vnd.oasis.opendocument.presentation",
                "application/vnd.oasis.opendocument.spreadsheet"
            )) },
            enabled = !checkingDocument && !checkingImage,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Icon(Icons.Filled.Description, null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (checkingDocument) if (fa) "در حال بررسی سند..." else "Scanning document..."
                else if (fa) "اسکن PDF، SVG و اسناد آفیس" else "Scan PDF, SVG or Office document",
                maxLines = 2, softWrap = true,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }

    val resultCard: @Composable () -> Unit = {
        if (result.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(if (fa) "نتیجهٔ اسکن" else "Scan result", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    SelectionContainer {
                        Text(
                            result.chunked(30).joinToString("\u200B"),
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                            softWrap = true,
                            overflow = TextOverflow.Clip
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onCopy,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (fa) "کپی" else "Copy", maxLines = 2, softWrap = true)
                        }
                        if (result.startsWith("http://") || result.startsWith("https://")) {
                            Button(
                                onClick = onOpen,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Filled.OpenInBrowser, null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (fa) "باز کردن" else "Open", maxLines = 2, softWrap = true)
                            }
                        }
                    }
                    Button(onClick = onUse, modifier = Modifier.fillMaxWidth(), enabled = result.isNotBlank()) {
                        Text(if (fa) "استفاده در سازنده QR" else "Use in QR generator")
                    }
                }
            }
        }
    }

    if (landscape) {
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1.1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                title()
                camera(Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 340.dp))
                galleryButton()
                documentButton()
            }
            Column(modifier = Modifier.weight(0.9f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                resultCard()
                if (result.isBlank()) {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Text(
                            if (fa) "پس از شناسایی کد، نتیجه در این بخش نمایش داده می‌شود."
                            else "The decoded result will appear here.",
                            modifier = Modifier.padding(18.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            title()
            camera(Modifier.fillMaxWidth().heightIn(min = 260.dp, max = 390.dp))
            galleryButton()
            documentButton()
            resultCard()
            Spacer(Modifier.height(8.dp))
        }
    }

    if (chooseResult) AlertDialog(
        onDismissRequest = { chooseResult = false },
        title = { Text(if (fa) "کد موردنظر را انتخاب کن" else "Choose a QR code") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                choices.forEachIndexed { index, value ->
                    TextButton(onClick = { onResult(value); chooseResult = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("${index + 1}. ${value.chunked(24).joinToString("\u200B")}", softWrap = true)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { chooseResult = false }) { Text(if (fa) "بستن" else "Close") } }
    )
}

@Composable
private fun ScanCameraPanel(
    fa: Boolean,
    granted: Boolean,
    cameraError: Boolean,
    onRequestPermission: () -> Unit,
    onDetected: (String) -> Unit,
    onError: () -> Unit,
    modifier: Modifier
) {
    Box(modifier = modifier.clip(RoundedCornerShape(26.dp)).background(Color(0xFF17152B)), contentAlignment = Alignment.Center) {
        if (granted) {
            LiveCameraPreview(Modifier.fillMaxSize(), onDetected, onError)
            Box(Modifier.fillMaxWidth(0.78f).aspectRatio(1f).border(BorderStroke(3.dp, Color(0xFF31C7B0)), RoundedCornerShape(24.dp)))
            Text(if (fa) "کد را داخل کادر نگه دار" else "Keep the QR inside the frame", color = Color.White, modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp))
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(24.dp)) {
                Icon(Icons.Filled.CameraAlt, null, tint = Color(0xFF31C7B0), modifier = Modifier.size(48.dp))
                Text(if (fa) "برای اسکن زنده، دسترسی دوربین لازم است." else "Camera permission is needed for live scanning.", color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Button(onClick = onRequestPermission) {
                    Text(if (fa) "اجازه دسترسی دوربین" else "Allow camera", maxLines = 2, softWrap = true)
                }
            }
        }
        if (cameraError) {
            Text(if (fa) "راه‌اندازی دوربین ناموفق بود. مجوز و دسترسی دوربین را بررسی کن." else "Could not start camera. Check permission and camera availability.", color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp))
        }
    }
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
