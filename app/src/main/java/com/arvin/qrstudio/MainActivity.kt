package com.arvin.qrstudio

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val VazirmatnFamily = FontFamily(Font(R.font.vazirmatn_regular))
@Composable private fun inkColor() = MaterialTheme.colorScheme.onSurface
@Composable private fun mutedColor() = MaterialTheme.colorScheme.onSurfaceVariant
@Composable private fun primaryColor() = MaterialTheme.colorScheme.primary
@Composable private fun secondaryColor() = MaterialTheme.colorScheme.secondary
@Composable private fun canvasColor() = MaterialTheme.colorScheme.background

private val Presets = listOf(
    "Classic Black" to (0xFF17152B to 0xFFFFFFFF),
    "Ocean Blue" to (0xFF087EA4 to 0xFFFFFFFF),
    "Purple Dream" to (0xFF7158E8 to 0xFFFFFFFF),
    "Rose" to (0xFFC43D72 to 0xFFFFF7FA),
    "Forest Green" to (0xFF167A55 to 0xFFFFFFFF),
    "Midnight" to (0xFF202A44 to 0xFFEAF0FF),
    "Sunset" to (0xFFE76F51 to 0xFFFFF4E8),
    "Cyber Pink" to (0xFFD50087 to 0xFFFFF5FB),
    "Golden" to (0xFF9A6B13 to 0xFFFFF9E8),
    "Crimson" to (0xFFA4162A to 0xFFFFF4F4)
)
private val Kinds = listOf("Text", "URL", "Wi-Fi", "Email", "Phone", "SMS", "Contact", "Location", "Image", "Video")

data class HistoryEntry(val kind: String, val payload: String, val createdAt: Long)

object KotlinQr {
    /** Pure JVM QR generation through ZXing. No JNI, CMake, NDK or native engine. */
    fun encodeModules(payload: String, errorCorrection: com.google.zxing.qrcode.decoder.ErrorCorrectionLevel): ByteArray {
        require(payload.isNotEmpty()) { "QR content cannot be empty." }
        val hints = java.util.EnumMap<com.google.zxing.EncodeHintType, Any>(com.google.zxing.EncodeHintType::class.java).apply {
            put(com.google.zxing.EncodeHintType.CHARACTER_SET, "UTF-8")
            put(com.google.zxing.EncodeHintType.ERROR_CORRECTION, errorCorrection)
            put(com.google.zxing.EncodeHintType.MARGIN, 4)
        }
        val encoded = com.google.zxing.qrcode.QRCodeWriter().encode(
            payload, com.google.zxing.BarcodeFormat.QR_CODE, 1, 1, hints
        )
        val width = encoded.width
        val height = encoded.height
        require(width == height && width in 29..185) { "Generated QR matrix dimensions are invalid." }
        return ByteArray(8 + width * height).also { bytes ->
            for (i in 0..3) {
                bytes[i] = (width ushr (i * 8)).toByte()
                bytes[4 + i] = (height ushr (i * 8)).toByte()
            }
            for (y in 0 until height) for (x in 0 until width) {
                bytes[8 + y * width + x] = if (encoded.get(x, y)) 1 else 0
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { QRStudioApp() }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QRStudioApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("qr_studio", 0) }
    var persian by rememberSaveable { mutableStateOf(prefs.getBoolean("persian", false)) }
    var themeMode by rememberSaveable { mutableStateOf(prefs.getString("theme_mode", "System") ?: "System") }
    val darkTheme = when (themeMode) { "Dark" -> true; "Light" -> false; else -> isSystemInDarkTheme() }
    var page by rememberSaveable { mutableStateOf("Home") }
    var kind by rememberSaveable { mutableStateOf("Text") }
    var input by rememberSaveable { mutableStateOf("") }
    var second by rememberSaveable { mutableStateOf("") }
    var third by rememberSaveable { mutableStateOf("") }
    var fourth by rememberSaveable { mutableStateOf("") }
    var fifth by rememberSaveable { mutableStateOf("") }
    var foreground by rememberSaveable { mutableLongStateOf(prefs.getLong("foreground", Presets[0].second.first)) }
    var background by rememberSaveable { mutableLongStateOf(prefs.getLong("background", Presets[0].second.second)) }
    var errorCorrection by rememberSaveable { mutableStateOf(prefs.getString("error_correction", "M") ?: "M") }
    var qrStyle by rememberSaveable { mutableStateOf(prefs.getString("qr_style", "SQUARE") ?: "SQUARE") }
    var foregroundHex by rememberSaveable { mutableStateOf(prefs.getString("foreground_hex", "17152B") ?: "17152B") }
    var backgroundHex by rememberSaveable { mutableStateOf(prefs.getString("background_hex", "FFFFFF") ?: "FFFFFF") }
    var gradientHex by rememberSaveable { mutableStateOf(prefs.getString("gradient_hex", "7158E8") ?: "7158E8") }
    var gradientEnabled by rememberSaveable { mutableStateOf(prefs.getBoolean("gradient_enabled", false)) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var qrBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    var payload by rememberSaveable { mutableStateOf("") }
    var payloadPages by remember { mutableStateOf(emptyList<String>()) }
    var payloadErrorCorrection by rememberSaveable { mutableStateOf("M") }
    var scanResult by rememberSaveable { mutableStateOf("") }
    var exportFormat by rememberSaveable { mutableStateOf(prefs.getString("export_format", "PNG") ?: "PNG") }
    var exportResolution by rememberSaveable { mutableIntStateOf(prefs.getInt("export_resolution", 2048)) }
    var jpegQuality by rememberSaveable { mutableIntStateOf(prefs.getInt("jpeg_quality", 95)) }
    var error by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(loadHistory(prefs)) }
    var logoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var logoKey by rememberSaveable { mutableStateOf(prefs.getString("logo_key", "") ?: "") }
    var hasCustomSvg by remember { mutableStateOf(java.io.File(context.filesDir, "qr_center_logo.svg").isFile) }
    var logoLoading by remember { mutableStateOf(false) }
    var logoScale by rememberSaveable { mutableFloatStateOf(prefs.getFloat("logo_scale", 0.18f)) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(foreground, background, errorCorrection, qrStyle, foregroundHex, backgroundHex, gradientHex, gradientEnabled, exportFormat, exportResolution, jpegQuality, logoScale) {
        prefs.edit()
            .putLong("foreground", foreground)
            .putLong("background", background)
            .putString("error_correction", errorCorrection)
            .putString("qr_style", qrStyle)
            .putString("foreground_hex", foregroundHex)
            .putString("background_hex", backgroundHex)
            .putString("gradient_hex", gradientHex)
            .putBoolean("gradient_enabled", gradientEnabled)
            .putString("export_format", exportFormat)
            .putInt("export_resolution", exportResolution)
            .putInt("jpeg_quality", jpegQuality)
            .putFloat("logo_scale", logoScale)
            .apply()
    }
    var mediaServer by remember { mutableStateOf<LanFileServer?>(null) }
    var mediaLink by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (kind == "Image" || kind == "Video") input = ""
    }
    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                var copied: java.io.File? = null
                try {
                    val copiedFile = withContext(Dispatchers.IO) { copySelectedMedia(context, uri) }
                    copied = copiedFile
                    val server = LanFileServer(copiedFile, copiedFile.name)
                    val link = withContext(Dispatchers.IO) { server.start() }
                    mediaServer?.stop()
                    mediaServer = server
                    mediaLink = link
                    input = link
                    bitmap = null
                    qrBitmaps = emptyList()
                    error = ""
                } catch (e: Exception) {
                    copied?.delete()
                    Toast.makeText(context, e.localizedMessage ?: "Could not share selected file.", Toast.LENGTH_LONG).show()
                } finally { busy = false }
            }
        }
    }
    DisposableEffect(mediaServer) {
        onDispose { mediaServer?.stop() }
    }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                logoLoading = true
                try {
                    val source = withContext(Dispatchers.IO) { readSvgDocument(context, uri) }
                    withContext(Dispatchers.IO) { saveCustomSvg(context, source) }
                    hasCustomSvg = true
                    logoKey = "custom"
                    prefs.edit().putString("logo_key", "custom").apply()
                    errorCorrection = "H"
                    bitmap = null
                    qrBitmaps = emptyList()
                    error = ""
                } catch (e: Exception) {
                    error = e.localizedMessage ?: "Could not load the selected SVG."
                    Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                } finally {
                    logoLoading = false
                }
            }
        }
    }
    LaunchedEffect(logoKey, foreground) {
        logoLoading = logoKey.isNotBlank()
        try {
            val rendered = withContext(Dispatchers.IO) {
                if (logoKey.isBlank()) null else renderCenterLogo(context, logoKey, foreground.toInt())
            }
            logoBitmap?.takeUnless { it.isRecycled }?.recycle()
            logoBitmap = rendered
            bitmap = null
            qrBitmaps = emptyList()
            if (logoKey.isNotBlank() && rendered == null) {
                error = if (persian) "پردازش SVG لوگو ناموفق بود." else "Could not render the selected SVG logo."
            }
        } catch (e: Exception) {
            logoBitmap?.takeUnless { it.isRecycled }?.recycle()
            logoBitmap = null
            error = e.localizedMessage ?: "Could not render SVG logo."
        } finally {
            logoLoading = false
        }
    }
    val isFa = persian
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val screenHeightDp = configuration.screenHeightDp
    val compactHeight = screenHeightDp < 480
    val windowClass = windowSizeClass(screenWidthDp)
    val responsiveHorizontalPadding = when (windowClass) { WindowSizeClass.COMPACT -> if (screenWidthDp < 360) 12.dp else 16.dp; WindowSizeClass.MEDIUM -> 24.dp; WindowSizeClass.EXPANDED -> 32.dp; WindowSizeClass.LARGE -> 40.dp }
    fun label(en: String, fa: String) = if (isFa) fa else en

    CompositionLocalProvider(LocalLayoutDirection provides if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr) {
    val appColors = if (darkTheme) darkColorScheme(
        primary = Color(0xFFB8AAFF),
        secondary = Color(0xFF65DCCB),
        background = Color(0xFF12111A),
        surface = Color(0xFF211F2D),
        onPrimary = Color(0xFF211A45),
        onBackground = Color(0xFFF4F1FF),
        onSurface = Color(0xFFF4F1FF),
        onSurfaceVariant = Color(0xFFBDB8D1)
    ) else lightColorScheme(
        primary = Color(0xFF7158E8),
        secondary = Color(0xFF31C7B0),
        background = Color(0xFFF5F4FC),
        surface = Color.White,
        onPrimary = Color.White,
        onBackground = Color(0xFF252344),
        onSurface = Color(0xFF252344),
        onSurfaceVariant = Color(0xFF777493)
    )
    MaterialTheme(colorScheme = appColors, typography = Typography()) {
        val destinations = listOf(
            Triple("Home", Icons.Filled.Home, label("Home", "خانه")),
            Triple("Create", Icons.Filled.QrCode2, label("Create", "ساخت")),
            Triple("Scan", Icons.Filled.CenterFocusStrong, label("Scan", "اسکن")),
            Triple("History", Icons.Filled.History, label("History", "تاریخچه")),
            Triple("Settings", Icons.Filled.Settings, label("Settings", "تنظیمات"))
        )
        CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodyLarge.copy(fontFamily = if (isFa) VazirmatnFamily else FontFamily.SansSerif)) {
        Scaffold(
            containerColor = canvasColor(),
            bottomBar = {
                if (windowClass == WindowSizeClass.COMPACT) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
                        destinations.forEach { (key, icon, title) ->
                            NavigationBarItem(
                                selected = page == key,
                                onClick = { page = key },
                                icon = { Icon(icon, contentDescription = title) },
                                label = if (screenWidthDp >= 360) ({ Text(title, maxLines = 1) }) else null
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (windowClass != WindowSizeClass.COMPACT) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        destinations.forEach { (key, icon, title) ->
                            NavigationRailItem(
                                selected = page == key,
                                onClick = { page = key },
                                icon = { Icon(icon, contentDescription = title) },
                                label = { Text(title, maxLines = 1) }
                            )
                        }
                    }
                }
                Box(
                    Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                Column(
                    Modifier.widthIn(max = if (windowClass == WindowSizeClass.LARGE) 1440.dp else if (windowClass == WindowSizeClass.EXPANDED) 1280.dp else 920.dp).fillMaxSize().padding(horizontal = if (compactHeight) 12.dp else responsiveHorizontalPadding)
                ) {
                Row(
                    Modifier.fillMaxWidth().padding(top = if (compactHeight) 6.dp else 18.dp, bottom = if (compactHeight) 8.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val desktopAppIcon = remember {
                        val svg = com.caverock.androidsvg.SVG.getFromAsset(context.assets, "qr_studio_app_icon.svg")
                        Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).also { iconBitmap ->
                            svg.renderToCanvas(android.graphics.Canvas(iconBitmap), android.graphics.RectF(0f, 0f, 512f, 512f))
                        }
                    }
                    Image(
                        bitmap = desktopAppIcon.asImageBitmap(),
                        contentDescription = "QR Studio",
                        modifier = Modifier.size(if (compactHeight) 36.dp else 48.dp).clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("QR Studio", style = if (compactHeight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = inkColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!compactHeight) Text(label("Create • Scan • Share", "ساخت • اسکن • اشتراک‌گذاری"), style = MaterialTheme.typography.labelMedium, color = mutedColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { page = "Settings" }) { Icon(Icons.Filled.Tune, label("Open settings", "باز کردن تنظیمات"), tint = mutedColor()) }
                }

                when (page) {
                    "Home" -> HomeScreen(
                        isFa, bitmap, history.size,
                        onCreate = { page = "Create" },
                        onScan = { page = "Scan" },
                        onHistory = { page = "History" }
                    )
                    "Create" -> CreateScreen(
                        isFa, kind, {
                            if (it != kind) {
                                mediaServer?.stop()
                                mediaServer = null
                                mediaLink = ""
                                kind = it; input = ""; second = ""; third = ""; fourth = ""; fifth = ""; error = ""; bitmap = null; qrBitmaps = emptyList(); pageIndex = 0
                            }
                        },
                        input, { input = it; bitmap = null; qrBitmaps = emptyList() }, second, { second = it; bitmap = null; qrBitmaps = emptyList() }, third, { third = it; bitmap = null; qrBitmaps = emptyList() },
                        fourth, { fourth = it; bitmap = null; qrBitmaps = emptyList() }, fifth, { fifth = it; bitmap = null; qrBitmaps = emptyList() },
                        foreground, background,
                        logoBitmap = logoBitmap, logoKey = logoKey, logoScale = logoScale, logoLoading = logoLoading,
                        onLogoPick = { logoPicker.launch(arrayOf("image/svg+xml")) },
                        onLogoSelect = { key -> if (key != logoKey) { logoLoading = true; logoKey = key; prefs.edit().putString("logo_key", key).apply(); errorCorrection = "H"; bitmap = null; qrBitmaps = emptyList() } },
                        onLogoClear = { logoKey = ""; prefs.edit().remove("logo_key").apply(); deleteCustomSvg(context); logoBitmap?.takeUnless { it.isRecycled }?.recycle(); logoBitmap = null; hasCustomSvg = false; bitmap = null; qrBitmaps = emptyList() },
                        hasCustomSvg = hasCustomSvg,
                        onLogoScale = { logoScale = it; bitmap = null; qrBitmaps = emptyList() },
                        onSelectMedia = { mediaKind -> mediaPicker.launch(arrayOf(if (mediaKind == "Image") "image/*" else "video/*")) },
                        mediaLink = mediaLink,
                        onStopMedia = { mediaServer?.stop(); mediaServer = null; mediaLink = ""; input = ""; bitmap = null; qrBitmaps = emptyList() },
                        onPreset = { fg, bg -> foreground = fg; background = bg; foregroundHex = String.format("%06X", fg.toInt() and 0xFFFFFF); backgroundHex = String.format("%06X", bg.toInt() and 0xFFFFFF) },
                        qrStyle = qrStyle, onQrStyle = { qrStyle = it },
                        errorCorrection = errorCorrection, onErrorCorrection = { errorCorrection = it },
                        foregroundHex = foregroundHex, onForegroundHex = { foregroundHex = it; parseHexColor(it)?.let { color -> foreground = color.toLong() } },
                        backgroundHex = backgroundHex, onBackgroundHex = { backgroundHex = it; parseHexColor(it)?.let { color -> background = color.toLong() } },
                        gradientHex = gradientHex, onGradientHex = { gradientHex = it }, gradientEnabled = gradientEnabled, onGradientEnabled = { gradientEnabled = it },
                        exportFormat = exportFormat, onExportFormat = { exportFormat = it },
                        exportResolution = exportResolution, onExportResolution = { exportResolution = it },
                        jpegQuality = jpegQuality, onJpegQuality = { jpegQuality = it },
                        bitmap = bitmap, pageIndex = pageIndex, pageCount = qrBitmaps.size,
                        onPage = { index -> pageIndex = index; bitmap = qrBitmaps.getOrNull(index) },
                        busy = busy, error = error,
                        onGenerate = {
                            val data = makePayload(kind, input, second, third, fourth, fifth)
                            if (data.isBlank()) {
                                error = label("Please fill in the required field.", "لطفاً فیلد ضروری را تکمیل کن.")
                            } else {
                                busy = true; error = ""
                                scope.launch {
                                    try {
                                        val plan = if (kind == "Text") QrPayloadBuilder.planText(data, errorCorrection, logoKey.isNotBlank())
                                            else QrTextPlan(listOf(data), if (logoKey.isNotBlank()) "H" else errorCorrection)
                                        val effectiveErrorCorrection = plan.errorCorrection
                                        val pagePayloads = plan.pages
                                        val result = withContext(Dispatchers.Default) { pagePayloads.map { makeBitmap(it, foreground, background, qrStyle, effectiveErrorCorrection, if (gradientEnabled) parseHexColor(gradientHex)?.toLong() else null, logo = logoBitmap, logoScale = logoScale) } }
                                        qrBitmaps = result
                                        payloadPages = pagePayloads
                                        payloadErrorCorrection = effectiveErrorCorrection
                                        pageIndex = 0
                                        bitmap = result.firstOrNull()
                                        payload = data
                                        history = (listOf(HistoryEntry(kind, data, System.currentTimeMillis())) + history).take(50)
                                        saveHistory(prefs, history)
                                    } catch (e: Exception) {
                                        error = e.message ?: label("Could not create this QR code.", "ساخت QR ناموفق بود.")
                                    } finally { busy = false }
                                }
                            }
                        },
                        onSave = {
                            bitmap?.let {
                                scope.launch {
                                    busy = true
                                    try {
                                        when (exportFormat) {
                                            "SVG" -> {
                                                val source = payloadPages.getOrNull(pageIndex) ?: payload
                                                val matrix = withContext(Dispatchers.Default) {
                                                    QrMatrixRenderer.decode(KotlinQr.encodeModules(source, QrErrorCorrection.zxingLevel(payloadErrorCorrection)))
                                                }
                                                val style = try { QrModuleStyle.valueOf(qrStyle) } catch (_: Exception) { QrModuleStyle.SQUARE }
                                                val logoSvg = if (logoKey.isNotBlank()) withContext(Dispatchers.IO) { centerLogoSvgSource(context, logoKey, foreground.toInt()) } else null
                                                val svg = QrDocumentExporter.svg(matrix, foreground.toInt(), background.toInt(), style, if (gradientEnabled) parseHexColor(gradientHex) else null, logoBitmap, logoScale, logoSvg)
                                                withContext(Dispatchers.IO) { saveQrDocument(context, svg.toByteArray(Charsets.UTF_8), "svg", "image/svg+xml") }
                                            }
                                            "PDF" -> {
                                                val pdf = withContext(Dispatchers.Default) { QrDocumentExporter.pdf(qrBitmaps.ifEmpty { listOfNotNull(bitmap) }) }
                                                withContext(Dispatchers.IO) { saveQrDocument(context, pdf, "pdf", "application/pdf") }
                                            }
                                            else -> {
                                                val pages = payloadPages.ifEmpty { listOf(payload) }
                                                val settings = QrExportSettings(exportResolution, exportResolution, if (exportFormat == "JPG") QrImageFormat.JPEG else QrImageFormat.PNG, jpegQuality)
                                                withContext(Dispatchers.IO) {
                                                    val images = pages.asSequence().map { pageData ->
                                                        makeBitmap(pageData, foreground, background, qrStyle, payloadErrorCorrection, if (gradientEnabled) parseHexColor(gradientHex)?.toLong() else null, exportResolution, logoBitmap, logoScale)
                                                    }
                                                    saveExportToGallery(context, images, settings, pages.size)
                                                }
                                            }
                                        }
                                        Toast.makeText(context, label("Saved", "ذخیره شد"), Toast.LENGTH_SHORT).show()
                                    } catch (e: Exception) {
                                        Toast.makeText(context, e.message ?: "Save failed", Toast.LENGTH_LONG).show()
                                    } finally { busy = false }
                                }
                            }
                        },
                        onShare = {
                            bitmap?.let { image ->
                                try {
                                    if (qrBitmaps.size > 1) sharePdf(context, QrDocumentExporter.pdf(qrBitmaps))
                                    else shareBitmap(context, image)
                                } catch (_: Exception) {
                                    Toast.makeText(context, label("Sharing failed", "اشتراک‌گذاری ناموفق بود"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onCopyImage = {
                            bitmap?.let { image ->
                                try {
                                    copyBitmapToClipboard(context, image)
                                    Toast.makeText(context, label("QR image copied", "تصویر QR کپی شد"), Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, e.localizedMessage ?: label("Copy failed", "کپی تصویر ناموفق بود"), Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    )
                    "Scan" -> ScanScreen(isFa, scanResult,
                        onResult = { scanResult = it },
                        onCopy = { copyText(context, scanResult); Toast.makeText(context, label("Copied", "کپی شد"), Toast.LENGTH_SHORT).show() },
                        onOpen = { openResult(context, scanResult) },
                        onUse = {
                            kind = "Text"
                            input = scanResult
                            second = ""; third = ""; fourth = ""; fifth = ""
                            payload = scanResult
                            payloadPages = emptyList()
                            bitmap = null; qrBitmaps = emptyList(); pageIndex = 0
                            error = ""
                            page = "Create"
                        }
                    )
                    "History" -> HistoryScreen(isFa, history,
                        onSelect = { entry ->
                            kind = "Text"; input = entry.payload; second = ""; third = ""; payload = entry.payload; page = "Create"
                            busy = true; error = ""
                            scope.launch {
                                try {
                                    val plan = QrPayloadBuilder.planText(entry.payload, errorCorrection, logoKey.isNotBlank())
                                    val pages = plan.pages
                                    val images = withContext(Dispatchers.Default) { pages.map { makeBitmap(it, foreground, background, qrStyle, plan.errorCorrection, if (gradientEnabled) parseHexColor(gradientHex)?.toLong() else null, logo = logoBitmap, logoScale = logoScale) } }
                                    payloadPages = pages
                                    payloadErrorCorrection = plan.errorCorrection
                                    qrBitmaps = images; pageIndex = 0; bitmap = images.firstOrNull()
                                } catch (e: Exception) {
                                    error = e.message ?: label("Could not restore this QR code.", "بازیابی کد ناموفق بود.")
                                } finally { busy = false }
                            }
                        },
                        onClear = { history = emptyList(); saveHistory(prefs, history) }
                    )
                    else -> SettingsScreen(
                        fa = isFa,
                        onLanguage = {
                            persian = it
                            prefs.edit().putBoolean("persian", it).apply()
                        },
                        themeMode = themeMode,
                        onThemeMode = {
                            themeMode = it
                            prefs.edit().putString("theme_mode", it).apply()
                        }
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

@Composable
private fun HomeScreen(
    fa: Boolean, bitmap: Bitmap?, count: Int,
    onCreate: () -> Unit, onScan: () -> Unit, onHistory: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF29244F)),
            shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(22.dp)) {
                Text(if (fa) "ایده‌ات را به QR تبدیل کن" else "Turn anything into a QR",
                    color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(if (fa) "سریع، ساده و کاملاً روی دستگاه خودت." else "Fast, simple and generated right on your device.",
                    color = Color(0xFFD8D4F5), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(20.dp))
                Button(onClick = onCreate, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = secondaryColor()), shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp)); Text(if (fa) "ساخت QR جدید" else "Create a QR code")
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickCard(Modifier.weight(1f), Icons.Filled.CenterFocusStrong, if (fa) "اسکن کد" else "Scan code", onScan)
            QuickCard(Modifier.weight(1f), Icons.Filled.History, if (fa) "تاریخچه" else "History ($count)", onHistory)
        }
        Spacer(Modifier.height(20.dp))
        Text(if (fa) "آخرین کد ساخته‌شده" else "Latest QR preview", fontWeight = FontWeight.Bold, color = inkColor())
        Spacer(Modifier.height(10.dp))
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(if (LocalConfiguration.current.screenWidthDp >= 840) 300.dp else 220.dp), contentAlignment = Alignment.Center) {
                if (bitmap != null) Image(bitmap.asImageBitmap(), null, modifier = Modifier.size(if (LocalConfiguration.current.screenWidthDp >= 840) 240.dp else 190.dp))
                else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.QrCode2, null, tint = Color(0xFFB8B4D1), modifier = Modifier.size(68.dp))
                    Text(if (fa) "هنوز کدی نساخته‌ای" else "Your QR preview will appear here", color = mutedColor())
                }
            }
        }
    }
}

@Composable
private fun QuickCard(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Icon(icon, null, tint = primaryColor(), modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(12.dp))
            Text(title, fontWeight = FontWeight.SemiBold, color = inkColor(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CreateScreen(
    fa: Boolean, kind: String, onKind: (String) -> Unit,
    input: String, onInput: (String) -> Unit, second: String, onSecond: (String) -> Unit,
    third: String, onThird: (String) -> Unit,
    fourth: String, onFourth: (String) -> Unit, fifth: String, onFifth: (String) -> Unit,
    foreground: Long, background: Long,
    logoBitmap: Bitmap?, logoKey: String, logoScale: Float, logoLoading: Boolean, hasCustomSvg: Boolean, onLogoPick: () -> Unit, onLogoSelect: (String) -> Unit, onLogoClear: () -> Unit, onLogoScale: (Float) -> Unit,
    onSelectMedia: (String) -> Unit, mediaLink: String, onStopMedia: () -> Unit,
    onPreset: (Long, Long) -> Unit,
    qrStyle: String, onQrStyle: (String) -> Unit,
    errorCorrection: String, onErrorCorrection: (String) -> Unit,
    foregroundHex: String, onForegroundHex: (String) -> Unit,
    backgroundHex: String, onBackgroundHex: (String) -> Unit,
    gradientHex: String, onGradientHex: (String) -> Unit,
    gradientEnabled: Boolean, onGradientEnabled: (Boolean) -> Unit,
    exportFormat: String, onExportFormat: (String) -> Unit,
    exportResolution: Int, onExportResolution: (Int) -> Unit,
    jpegQuality: Int, onJpegQuality: (Int) -> Unit,
    bitmap: Bitmap?, pageIndex: Int, pageCount: Int, onPage: (Int) -> Unit,
    busy: Boolean, error: String, onGenerate: () -> Unit,
    onSave: () -> Unit, onShare: () -> Unit, onCopyImage: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    val availableWidth = maxWidth
    Column(Modifier.widthIn(max = if (availableWidth >= 1200.dp) 1120.dp else if (availableWidth >= 840.dp) 980.dp else 920.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text(if (fa) "نوع کد" else "QR content type", color = inkColor(), fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Kinds) { item ->
                FilterChip(selected = kind == item, onClick = { onKind(item) }, label = { Text(kindLabel(item, fa)) })
            }
        }
        Spacer(Modifier.height(16.dp))
        when (kind) {
            "Wi-Fi" -> {
                InputField(if (fa) "نام شبکه (SSID)" else "Network name (SSID)", input, onInput)
                Text(if (fa) "نوع امنیت شبکه" else "Network security", color = inkColor(), fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("WPA", "WEP", "nopass").forEach { security ->
                        val title = when (security) {
                            "WPA" -> if (fa) "WPA / WPA2 / WPA3" else "WPA / WPA2 / WPA3"
                            "WEP" -> "WEP"
                            else -> if (fa) "بدون رمز" else "Open"
                        }
                        FilterChip(selected = (third.ifBlank { "WPA" }) == security, onClick = { onThird(security) }, label = { Text(title) })
                    }
                }
                if (third != "nopass") InputField(if (fa) "رمز عبور شبکه" else "Network password", second, onSecond)
            }
            "Email" -> {
                InputField(if (fa) "آدرس ایمیل" else "Email address", input, onInput)
                InputField(if (fa) "موضوع (اختیاری)" else "Subject (optional)", second, onSecond)
                InputField(if (fa) "متن پیام (اختیاری)" else "Message (optional)", third, onThird, true)
            }
            "SMS" -> {
                InputField(if (fa) "شماره تلفن" else "Phone number", input, onInput)
                InputField(if (fa) "پیام" else "Message", second, onSecond, true)
            }
            "Contact" -> {
                InputField(if (fa) "نام کامل" else "Full name", input, onInput)
                InputField(if (fa) "شماره تلفن" else "Phone number", second, onSecond)
                InputField(if (fa) "ایمیل (اختیاری)" else "Email (optional)", third, onThird)
                InputField(if (fa) "سازمان (اختیاری)" else "Organization (optional)", fourth, onFourth)
                InputField(if (fa) "وب‌سایت (اختیاری)" else "Website (optional)", fifth, onFifth)
            }
            "Location" -> {
                InputField(if (fa) "عرض جغرافیایی" else "Latitude", input, onInput)
                InputField(if (fa) "طول جغرافیایی" else "Longitude", second, onSecond)
            }
            "Image", "Video" -> {
                Text(if (fa) "فایل فقط روی شبکه محلی و بدون بارگذاری اینترنتی به اشتراک گذاشته می‌شود." else "The file is shared on your local network only. It is not uploaded to the internet.", color = mutedColor())
                OutlinedButton(onClick = { onSelectMedia(kind) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(if (kind == "Image") Icons.Filled.Image else Icons.Filled.VideoLibrary, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (fa) "انتخاب فایل" else "Choose ${kind.lowercase()} file", maxLines = 2, softWrap = true)
                }
                if (mediaLink.isNotBlank() && input == mediaLink) {
                    Text(mediaLink, color = primaryColor(), style = MaterialTheme.typography.bodySmall)
                    Text(if (fa) "هر دو دستگاه باید به یک شبکه متصل باشند و QR Studio باز بماند." else "Keep QR Studio open and connect both devices to the same Wi-Fi network.", color = mutedColor(), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onStopMedia) { Text(if (fa) "توقف اشتراک‌گذاری" else "Stop sharing") }
                }
            }
            else -> InputField(when (kind) {
                "URL" -> if (fa) "نشانی وب" else "Website URL"
                "Phone" -> if (fa) "شماره تلفن" else "Phone number"
                else -> if (fa) "متن" else "Text"
            }, input, onInput, true)
        }
        Spacer(Modifier.height(16.dp))
        Text(if (fa) "رنگ‌بندی" else "Color theme", color = inkColor(), fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(Presets) { preset ->
                val selected = foreground == preset.second.first && background == preset.second.second
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp)).border(if (selected) 2.dp else 1.dp, if (selected) primaryColor() else Color(0xFFE7E5F0), RoundedCornerShape(14.dp))
                        .clickable { onPreset(preset.second.first, preset.second.second) }.padding(9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(preset.second.first)).border(3.dp, Color(preset.second.second), CircleShape))
                    Text(preset.first, style = MaterialTheme.typography.labelSmall, color = mutedColor())
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(if (fa) "رنگ‌های دلخواه (HEX)" else "Custom colors (HEX)", color = inkColor(), fontWeight = FontWeight.Bold)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 380.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = foregroundHex, onValueChange = onForegroundHex, label = { Text(if (fa) "رنگ QR" else "QR color") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = backgroundHex, onValueChange = onBackgroundHex, label = { Text(if (fa) "پس‌زمینه" else "Background") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = foregroundHex, onValueChange = onForegroundHex, label = { Text(if (fa) "رنگ QR" else "QR color") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(value = backgroundHex, onValueChange = onBackgroundHex, label = { Text(if (fa) "پس‌زمینه" else "Background") }, modifier = Modifier.weight(1f), singleLine = true)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = gradientEnabled, onCheckedChange = onGradientEnabled)
            Text(if (fa) "گرادیان رنگ" else "Gradient color", color = inkColor())
        }
        if (gradientEnabled) OutlinedTextField(value = gradientHex, onValueChange = onGradientHex, label = { Text(if (fa) "رنگ دوم گرادیان (HEX)" else "Gradient end color (HEX)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        val contrastRatio = minOf(QrContrast.ratio(foreground.toInt(), background.toInt()), if (gradientEnabled) parseHexColor(gradientHex)?.let { QrContrast.ratio(it, background.toInt()) } ?: 0.0 else 21.0)
        if (contrastRatio < 4.5) {
            Text(
                if (fa) "هشدار: کنتراست رنگ‌ها پایین است (${String.format(Locale.US, "%.2f", contrastRatio)}:1) و ممکن است اسکن QR دشوار شود."
                else "Low contrast (${String.format(Locale.US, "%.2f", contrastRatio)}:1). Scanning may be unreliable.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(if (fa) "تصحیح خطا" else "Error correction", color = inkColor(), fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("L", "M", "Q", "H").forEach { level ->
                FilterChip(selected = errorCorrection == level, enabled = logoKey.isBlank() || level == "H", onClick = { onErrorCorrection(level) }, label = { Text("$level · " + when(level) { "L" -> "7%"; "M" -> "15%"; "Q" -> "25%"; else -> "30%" }) })
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(if (fa) "لوگوی وسط QR" else "Center logo", color = inkColor(), fontWeight = FontWeight.Bold)
        LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("eitaa", "instagram", "whatsapp", "telegram")) { key ->
                val title = when (key) {
                    "eitaa" -> "Eitaa"
                    "instagram" -> "Instagram"
                    "whatsapp" -> "WhatsApp"
                    else -> "Telegram"
                }
                FilterChip(
                    selected = logoKey == key,
                    onClick = { onLogoSelect(key) },
                    enabled = !logoLoading,
                    label = { Text(title, maxLines = 1) }
                )
            }
        }
        if (hasCustomSvg) {
            Spacer(Modifier.height(6.dp))
            FilterChip(
                selected = logoKey == "custom",
                onClick = { onLogoSelect("custom") },
                enabled = !logoLoading,
                label = { Text(if (fa) "لوگوی سفارشی" else "Custom SVG", maxLines = 1) }
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onLogoPick, enabled = !logoLoading, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.UploadFile, null)
                Spacer(Modifier.width(6.dp))
                Text(if (fa) "افزودن فایل SVG" else "Import SVG", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (logoKey.isNotBlank()) {
                TextButton(onClick = onLogoClear, enabled = !logoLoading) { Text(if (fa) "حذف لوگو" else "Remove") }
            }
        }
        if (logoLoading) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(if (fa) "در حال پردازش SVG..." else "Rendering SVG…", color = mutedColor())
            }
        }
        if (logoBitmap != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(logoBitmap.asImageBitmap(), null, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) {
                    Text(if (fa) "اندازه لوگو: ${(logoScale * 100).toInt()}٪" else "Logo size: ${(logoScale * 100).toInt()}%", color = mutedColor())
                    Slider(value = logoScale, onValueChange = onLogoScale, valueRange = 0.14f..0.22f)
                }
            }
            Text(if (fa) "برای حفظ قابلیت اسکن، سطح تصحیح خطا روی H تنظیم شده است." else "Error correction is locked to H while a center logo is active.", color = mutedColor(), style = MaterialTheme.typography.bodySmall)
        }
        Text(if (fa) "سبک نقاط QR" else "QR module style", color = inkColor(), fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items(listOf("SQUARE", "GAPPED", "CIRCLE", "ROUNDED", "VERTICAL_BARS", "HORIZONTAL_BARS", "DIAMOND", "SOFT_DOT", "VERTICAL_PILL", "CUT_CORNER")) { style ->
                val title = when (style) { "SQUARE" -> if (fa) "مربع" else "Square"; "GAPPED" -> if (fa) "فاصله‌دار" else "Gapped"; "CIRCLE" -> if (fa) "دایره" else "Circle"; "ROUNDED" -> if (fa) "گرد" else "Rounded"; "VERTICAL_BARS" -> if (fa) "خط عمودی" else "Vertical"; "HORIZONTAL_BARS" -> if (fa) "خط افقی" else "Horizontal"; "DIAMOND" -> if (fa) "لوزی" else "Diamond"; "SOFT_DOT" -> if (fa) "نقطه نرم" else "Soft Dot"; "VERTICAL_PILL" -> if (fa) "کپسول عمودی" else "Vertical Pill"; else -> if (fa) "گوشه‌بریده" else "Cut Corner" }
                FilterChip(selected = qrStyle == style, onClick = { onQrStyle(style) }, label = { Text(title) })
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(if (fa) "کیفیت و فرمت خروجی" else "Export format & quality", color = inkColor(), fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = exportFormat == "PNG", onClick = { onExportFormat("PNG") }, label = { Text("PNG") })
            FilterChip(selected = exportFormat == "JPG", onClick = { onExportFormat("JPG") }, label = { Text("JPG") })
            FilterChip(selected = exportFormat == "SVG", onClick = { onExportFormat("SVG") }, label = { Text("SVG") })
            FilterChip(selected = exportFormat == "PDF", onClick = { onExportFormat("PDF") }, label = { Text("PDF") })
        }
        Text(if (fa) "وضوح: $exportResolution × $exportResolution پیکسل" else "Resolution: $exportResolution × $exportResolution px", color = mutedColor())
        Slider(value = exportResolution.toFloat(), onValueChange = { onExportResolution(it.toInt()) }, valueRange = 256f..8192f, steps = 14)
        if (exportFormat == "JPG") {
            Text(if (fa) "کیفیت JPG: $jpegQuality از ۱۰۰" else "JPEG quality: $jpegQuality / 100", color = mutedColor())
            Slider(value = jpegQuality.toFloat(), onValueChange = { onJpegQuality(it.toInt().coerceIn(1, 100)) }, valueRange = 1f..100f)
        } else if (exportFormat == "SVG") Text(if (fa) "خروجی برداری و مقیاس‌پذیر" else "Scalable vector export", color = mutedColor())
        else if (exportFormat == "PDF") Text(if (fa) "خروجی سند PDF" else "PDF document export", color = mutedColor())
        else Text(if (fa) "PNG بدون افت کیفیت است." else "PNG is lossless.", color = mutedColor())
        Button(onClick = onGenerate, enabled = !busy && !logoLoading, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(17.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
            else { Icon(Icons.Filled.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text(if (fa) "ساخت QR" else "Generate QR code", maxLines = 2, softWrap = true) }
        }
        if (error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(18.dp))
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (fa) "پیش‌نمایش" else "Live preview", fontWeight = FontWeight.Bold, color = inkColor())
                Spacer(Modifier.height(12.dp))
                if (bitmap != null) {
                    Image(bitmap.asImageBitmap(), null, modifier = Modifier.size(minOf(availableWidth * 0.62f, 300.dp)).background(Color.White))
                    if (pageCount > 1) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IconButton(onClick = { onPage((pageIndex - 1).coerceAtLeast(0)) }, enabled = pageIndex > 0) { Icon(Icons.Filled.ChevronLeft, if (fa) "قبلی" else "Previous") }
                            Text(if (fa) "صفحه ${pageIndex + 1} از $pageCount" else "Page ${pageIndex + 1} of $pageCount", color = mutedColor())
                            IconButton(onClick = { onPage((pageIndex + 1).coerceAtMost(pageCount - 1)) }, enabled = pageIndex < pageCount - 1) { Icon(Icons.Filled.ChevronRight, if (fa) "بعدی" else "Next") }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onSave, enabled = !busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
                            Icon(Icons.Filled.Download, null); Spacer(Modifier.width(5.dp)); Text(if (fa) "ذخیره" else "Save", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(onClick = onShare, enabled = !busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
                            Icon(Icons.Filled.Share, null); Spacer(Modifier.width(5.dp)); Text(if (fa) "اشتراک" else "Share", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    OutlinedButton(onClick = onCopyImage, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.ContentCopy, null); Spacer(Modifier.width(6.dp))
                        Text(if (fa) "کپی تصویر QR" else "Copy QR image")
                    }
                } else {
                    Icon(Icons.Filled.QrCode2, null, tint = Color(0xFFB8B4D1), modifier = Modifier.size(100.dp))
                    Text(if (fa) "پس از ساخت، کد اینجا نمایش داده می‌شود" else "Your generated QR code appears here", color = mutedColor())
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(if (fa) "توجه: اطلاعات فقط روی دستگاه پردازش می‌شود." else "Privacy: QR content is encoded locally on your device.", color = mutedColor(), style = MaterialTheme.typography.labelSmall)
    }
    }
}

@Composable
private fun InputField(label: String, value: String, onValue: (String) -> Unit, multiline: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = onValue, label = { Text(label) },
        modifier = Modifier.fillMaxWidth().padding(bottom = 9.dp),
        minLines = if (multiline) 3 else 1, maxLines = if (multiline) 6 else 1,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun HistoryScreen(fa: Boolean, entries: List<HistoryEntry>, onSelect: (HistoryEntry) -> Unit, onClear: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (fa) "کدهای اخیر" else "Recent codes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onClear, enabled = entries.isNotEmpty()) { Text(if (fa) "پاک کردن" else "Clear") }
        }
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (fa) "هنوز تاریخچه‌ای وجود ندارد." else "No generated QR codes yet.", color = mutedColor())
            }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(entries) { entry ->
                Card(Modifier.fillMaxWidth().clickable { onSelect(entry) }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.QrCode2, null, tint = primaryColor(), modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(kindLabel(entry.kind, fa), fontWeight = FontWeight.Bold)
                            Text(entry.payload, color = mutedColor(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            Text(SimpleDateFormat("yyyy-MM-dd  HH:mm", Locale.getDefault()).format(Date(entry.createdAt)), color = mutedColor(), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(fa: Boolean, onLanguage: (Boolean) -> Unit, themeMode: String, onThemeMode: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(if (fa) "تنظیمات" else "Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(18.dp)) {
                Text(if (fa) "زبان برنامه" else "App language", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(selected = !fa, onClick = { onLanguage(false) }, label = { Text("English") })
                    FilterChip(selected = fa, onClick = { onLanguage(true) }, label = { Text("فارسی") })
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(18.dp)) {
                Text(if (fa) "ظاهر برنامه" else "Appearance", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("System", "Light", "Dark").forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onThemeMode(mode) },
                            label = { Text(when (mode) { "System" -> if (fa) "سیستم" else "System"; "Light" -> if (fa) "روشن" else "Light"; else -> if (fa) "تیره" else "Dark" }) }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(18.dp)) {
                Text("QR Studio", fontWeight = FontWeight.Bold)
                Text(if (fa) "نسخه 1.0.0 • موتور بومی C++" else "Version 1.0.0 • Native C++ engine", color = mutedColor())
                Spacer(Modifier.height(6.dp))
                Text(if (fa) "سازنده: آروین خردمند" else "Developer: Arvin Kheradmand", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(if (fa) "ساخت QR روی دستگاه انجام می‌شود. فایل‌های انتخابی فقط از طریق شبکه محلی و تا زمان باز بودن برنامه در دسترس هستند." else "QR codes are generated on-device. Selected media is served only over your local network while the app remains open.", color = mutedColor())
            }
        }
    }
}


private fun copySelectedMedia(context: android.content.Context, uri: android.net.Uri): java.io.File {
    val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: "shared_file"
    val extension = name.substringAfterLast('.', "").filter { it.isLetterOrDigit() }.take(8)
    val safeName = "qr_shared_${System.currentTimeMillis()}" + if (extension.isNotBlank()) ".$extension" else ".bin"
    val target = java.io.File(context.cacheDir, safeName)
    try {
        val source = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Could not read the selected file.")
        source.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 200L * 1024L * 1024L) { "Files larger than 200 MB are not supported by local sharing." }
                    output.write(buffer, 0, count)
                }
            }
        }
        return target
    } catch (e: Exception) {
        target.delete()
        throw e
    }
}

private fun loadLogoBitmap(context: android.content.Context, uri: android.net.Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 1024) sample *= 2
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inMutable = false
    }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?.takeUnless { it.isRecycled }
}

private fun saveLogoBitmap(context: android.content.Context, bitmap: Bitmap): Boolean {
    context.openFileOutput("qr_center_logo.png", android.content.Context.MODE_PRIVATE).use { output ->
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
            throw IllegalStateException("Could not save the selected logo.")
        }
        output.flush()
    }
    return true
}

private fun loadSavedLogoBitmap(context: android.content.Context): Bitmap? {
    val file = java.io.File(context.filesDir, "qr_center_logo.png")
    if (!file.isFile || file.length() <= 0L) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 1024) sample *= 2
    return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    })
}

private fun parseHexColor(raw: String): Int? {
    val value = raw.trim().removePrefix("#")
    if (!value.matches(Regex("[0-9a-fA-F]{6}([0-9a-fA-F]{2})?"))) return null
    return try { android.graphics.Color.parseColor(if (value.length == 6) "#FF$value" else "#$value") } catch (_: Exception) { null }
}

private fun kindLabel(kind: String, fa: Boolean): String = if (!fa) kind else when (kind) {
    "Text" -> "متن"; "URL" -> "پیوند"; "Wi-Fi" -> "وای‌فای"; "Email" -> "ایمیل"
    "Phone" -> "تلفن"; "SMS" -> "پیامک"; "Contact" -> "مخاطب"; "Location" -> "موقعیت"; "Image" -> "تصویر"; "Video" -> "ویدئو"
    else -> kind
}

private fun escapeWifi(value: String) = value.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:")
private fun makePayload(kind: String, a: String, b: String, c: String, d: String = "", e: String = ""): String =
    QrPayloadBuilder.build(kind, a, b, c, d, e)

private fun splitTextPayload(text: String, errorCorrection: String = "M"): List<String> =
    QrPayloadBuilder.planText(text, errorCorrection, errorCorrection == "H").pages
private fun makeBitmap(data: String, foreground: Long, background: Long, styleName: String = "SQUARE", errorCorrection: String = "M", gradientEnd: Long? = null, size: Int = 640, logo: Bitmap? = null, logoScale: Float = 0.18f): Bitmap {
    val capacity = when (errorCorrection) { "L" -> 2953; "M" -> 2331; "Q" -> 1663; "H" -> 1273; else -> 2331 }
    require(data.toByteArray(Charsets.UTF_8).size <= capacity) { "This content exceeds the selected QR error-correction capacity. Split it into pages or choose a lower correction level." }
    require(size in 128..8192) { "Output resolution must be between 128 and 8192 pixels." }
    val matrix = QrMatrixRenderer.decode(KotlinQr.encodeModules(data, QrErrorCorrection.zxingLevel(errorCorrection)))
    val style = try { QrModuleStyle.valueOf(styleName) } catch (_: Exception) { QrModuleStyle.SQUARE }
    return QrMatrixRenderer.render(matrix, size, foreground.toInt(), background.toInt(), style, gradientEnd?.toInt(), logo, logoScale)
}


private fun saveExportToGallery(context: android.content.Context, bitmaps: Sequence<Bitmap>, settings: QrExportSettings, totalCount: Int) {
    require(totalCount > 0) { "No QR pages to export." }
    bitmaps.forEachIndexed { index, bitmap ->
        try {
            val bytes = QrExporter.encode(bitmap, settings)
            val png = settings.format == QrImageFormat.PNG
            val ext = if (png) "png" else "jpg"
            val mime = if (png) "image/png" else "image/jpeg"
            val suffix = if (totalCount > 1) "_${(index + 1).toString().padStart(2, '0')}" else ""
            val name = "QRStudio_${System.currentTimeMillis()}$suffix.$ext"
            if (Build.VERSION.SDK_INT < 29) {
                val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES) ?: context.filesDir
                java.io.File(dir, name).writeBytes(bytes)
            } else {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QR Studio")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create gallery file.")
                try {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: throw IllegalStateException("Could not open gallery file.")
                } catch (e: Exception) {
                    context.contentResolver.delete(uri, null, null)
                    throw e
                }
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }
}
private fun saveToGallery(context: android.content.Context, bitmap: Bitmap) {
    val name = "QRStudio_${System.currentTimeMillis()}.png"
    if (Build.VERSION.SDK_INT < 29) {
        val directory = context.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val file = java.io.File(directory, name)
        file.outputStream().use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw IllegalStateException("Could not encode PNG.")
        }
        return
    }
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/QR Studio")
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw IllegalStateException("Could not create gallery file.")
    try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) throw IllegalStateException("Could not encode PNG.")
        } ?: throw IllegalStateException("Could not open gallery file.")
    } catch (e: Exception) {
        context.contentResolver.delete(uri, null, null)
        throw e
    }
}

private fun copyBitmapToClipboard(context: android.content.Context, bitmap: Bitmap) {
    val file = java.io.File(context.cacheDir, "qr_clipboard.png")
    file.outputStream().use { output ->
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Could not encode QR image." }
    }
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    clipboard.setPrimaryClip(android.content.ClipData.newUri(context.contentResolver, "QR Studio image", uri))
}
private fun sharePdf(context: android.content.Context, bytes: ByteArray) {
    val file = java.io.File(context.cacheDir, "qr_studio_batch.pdf")
    file.writeBytes(bytes)
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share QR pages"))
}

private fun shareBitmap(context: android.content.Context, bitmap: Bitmap) {
    val file = java.io.File(context.cacheDir, "shared_qr.png")
    file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share QR code"))
}

private fun copyText(context: android.content.Context, text: String) {
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("QR result", text))
}

private fun openResult(context: android.content.Context, text: String) {
    try { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(text))) }
    catch (_: Exception) { Toast.makeText(context, "No app can open this link.", Toast.LENGTH_SHORT).show() }
}

private fun loadHistory(prefs: android.content.SharedPreferences): List<HistoryEntry> {
    return try {
        val array = JSONArray(prefs.getString("history", "[]"))
        (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            HistoryEntry(item.optString("kind"), item.optString("payload"), item.optLong("createdAt"))
        }
    } catch (_: Exception) { emptyList() }
}

private fun saveHistory(prefs: android.content.SharedPreferences, entries: List<HistoryEntry>) {
    val array = JSONArray()
    entries.forEach { entry ->
        array.put(JSONObject().put("kind", entry.kind).put("payload", entry.payload).put("createdAt", entry.createdAt))
    }
    prefs.edit().putString("history", array.toString()).apply()
}