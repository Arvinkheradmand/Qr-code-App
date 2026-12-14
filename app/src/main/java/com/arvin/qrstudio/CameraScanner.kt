package com.arvin.qrstudio

import android.Manifest
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.OpenInBrowser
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
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.yalantis.ucrop.UCrop
import java.io.File

@Composable
fun ScanScreen(fa: Boolean, result: String, onResult: (String) -> Unit, onCopy: () -> Unit, onOpen: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    var cameraError by remember { mutableStateOf(false) }
    var checkingImage by remember { mutableStateOf(false) }
    var choices by remember { mutableStateOf(emptyList<String>()) }
    var chooseResult by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val crop = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { response ->
        if (response.resultCode == android.app.Activity.RESULT_OK) {
            val cropped = response.data?.let { UCrop.getOutput(it) }
            if (cropped != null) {
                checkingImage = true
                scanCroppedImage(context, cropped) { values, error ->
                    checkingImage = false
                    if (error != null) Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                    else {
                        choices = values.distinct()
                        if (choices.size == 1) onResult(choices.first())
                        else if (choices.size > 1) chooseResult = true
                        else Toast.makeText(context, if (fa) "در بخش برش‌خورده QR پیدا نشد." else "No QR code found in the cropped area.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        } else if (response.resultCode == UCrop.RESULT_ERROR) {
            val error = response.data?.let { UCrop.getError(it) }
            Toast.makeText(context, error?.localizedMessage ?: "Image crop failed", Toast.LENGTH_LONG).show()
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val destinationFile = File(context.cacheDir, "qr-crop-" + System.currentTimeMillis() + ".jpg")
                if (destinationFile.exists()) destinationFile.delete()
                val destination = Uri.fromFile(destinationFile)
                crop.launch(UCrop.of(uri, destination).withMaxResultSize(2400, 2400).withAspectRatio(1f, 1f).getIntent(context))
            } catch (error: Exception) {
                checkingImage = false
                Toast.makeText(context, error.localizedMessage ?: "Could not open selected image.", Toast.LENGTH_LONG).show()
            }
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (fa) "اسکن زنده QR" else "Live QR scanner", style = MaterialTheme.typography.titleLarge, color = Color(0xFF252344))
        Spacer(Modifier.height(6.dp))
        Text(if (fa) "کد را داخل کادر قرار بده؛ شناسایی بدون گرفتن عکس انجام می‌شود." else "Align a code in the frame. It is detected without taking a photo.", color = Color(0xFF777493))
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
            if (cameraError) Text(if (fa) "راه‌اندازی دوربین ناموفق بود." else "Could not start camera.", color = Color.White, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { gallery.launch("image/*") }, enabled = !checkingImage, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Color(0xFF7158E8))) {
            Icon(Icons.Filled.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text(if (checkingImage) if (fa) "در حال بررسی..." else "Checking image..." else if (fa) "انتخاب تصویر از گالری و برش" else "Import from gallery & crop")
        }
        if (result.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(14.dp)) {
                    Text(if (fa) "نتیجه اسکن" else "Scan result", style = MaterialTheme.typography.titleMedium)
                    Text(result, color = Color(0xFF252344))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onCopy) { Icon(Icons.Filled.ContentCopy, null); Text(if (fa) "کپی" else "Copy") }
                        if (result.startsWith("http://") || result.startsWith("https://")) Button(onClick = onOpen) { Icon(Icons.Filled.OpenInBrowser, null); Text(if (fa) "باز کردن" else "Open") }
                    }
                }
            }
        }
    }
    if (chooseResult) AlertDialog(onDismissRequest = { chooseResult = false }, title = { Text(if (fa) "کد موردنظر را انتخاب کن" else "Choose a QR code") }, text = { Column { choices.forEachIndexed { index, value -> TextButton(onClick = { onResult(value); chooseResult = false }, modifier = Modifier.fillMaxWidth()) { Text("${index + 1}. ${value.take(100)}") } } } }, confirmButton = { TextButton(onClick = { chooseResult = false }) { Text(if (fa) "بستن" else "Close") } })
}

@Composable
private fun LiveCameraPreview(modifier: Modifier, onDetected: (String) -> Unit, onError: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scanner = remember { BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()) }
    val latestDetected by rememberUpdatedState(onDetected)
    val latestError by rememberUpdatedState(onError)
    DisposableEffect(scanner) { onDispose { scanner.close() } }
    AndroidView(modifier = modifier, factory = { ctx ->
        val preview = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
        val controller = LifecycleCameraController(ctx).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            setImageAnalysisAnalyzer(ContextCompat.getMainExecutor(ctx), MlKitAnalyzer(listOf(scanner), CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED, ContextCompat.getMainExecutor(ctx)) { result ->
                result.getValue(scanner)?.firstOrNull { it.format == Barcode.FORMAT_QR_CODE }?.rawValue?.let(latestDetected)
            })
        }
        preview.controller = controller
        try { controller.bindToLifecycle(owner) } catch (_: Exception) { latestError() }
        preview
    })
}

private fun scanCroppedImage(context: Context, uri: Uri, done: (List<String>, String?) -> Unit) {
    try {
        val image = InputImage.fromFilePath(context, uri)
        val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
        scanner.process(image).addOnSuccessListener { barcodes ->
            try { done(barcodes.mapNotNull { it.rawValue }, null) } finally { scanner.close() }
        }.addOnFailureListener { error ->
            try { done(emptyList(), error.localizedMessage ?: "Could not scan image") } finally { scanner.close() }
        }
    } catch (error: Exception) { done(emptyList(), error.localizedMessage ?: "Could not open image") }
}