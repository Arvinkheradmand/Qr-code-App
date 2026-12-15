package com.arvin.qrstudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import com.caverock.androidsvg.SVG
import java.io.File
import java.io.InputStream
import java.util.Locale

private const val MAX_SVG_BYTES = 1_000_000

internal fun requireSvgFileName(displayName: String?, mimeType: String? = null) {
    val namedSvg = !displayName.isNullOrBlank() && displayName.substringAfterLast('/').endsWith(".svg", ignoreCase = true)
    val mimeSvg = displayName.isNullOrBlank() && mimeType.equals("image/svg+xml", ignoreCase = true)
    require(namedSvg || mimeSvg) {
        "Only .svg files can be used as a center logo."
    }
}

internal fun readSvgDocument(context: Context, uri: Uri): String {
    val displayName = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
    requireSvgFileName(displayName, context.contentResolver.getType(uri))
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        input.readBounded(MAX_SVG_BYTES)
    } ?: throw IllegalArgumentException("Could not open the selected SVG file.")
    val source = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
    validateSvgDocument(source)
    return source
}

private fun InputStream.readBounded(limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        total += count
        require(total <= limit) { "SVG file is too large (maximum 1 MB)." }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

internal fun validateSvgDocument(source: String) {
    require(source.length <= MAX_SVG_BYTES) { "SVG file is too large (maximum 1 MB)." }
    require(Regex("""<svg(?:\s|>)""", RegexOption.IGNORE_CASE).containsMatchIn(source)) {
        "The selected file is not an SVG document."
    }
    require(!Regex("""<(script|foreignObject)\b""", RegexOption.IGNORE_CASE).containsMatchIn(source)) {
        "SVG scripts and embedded HTML are not supported."
    }
    require(!Regex("""\bon[a-z]+\s*=""", RegexOption.IGNORE_CASE).containsMatchIn(source)) {
        "SVG event handlers are not supported."
    }
    require(!Regex("""(?:href|xlink:href)\s*=\s*["']\s*(?:https?:|file:|javascript:|//)""", RegexOption.IGNORE_CASE).containsMatchIn(source)) {
        "External SVG resources are not supported."
    }
    SVG.getFromString(source)
}

internal fun saveCustomSvg(context: Context, source: String) {
    validateSvgDocument(source)
    val target = File(context.filesDir, "qr_center_logo.svg")
    val temp = File(context.filesDir, "qr_center_logo.svg.tmp")
    temp.writeText(source, Charsets.UTF_8)
    if (!temp.renameTo(target)) {
        temp.copyTo(target, overwrite = true)
        temp.delete()
    }
}

internal fun deleteCustomSvg(context: Context) {
    File(context.filesDir, "qr_center_logo.svg").delete()
    File(context.filesDir, "qr_center_logo.svg.tmp").delete()
}

/**
 * Recolors SVG artwork to the QR foreground while preserving white negative
 * space, transparency and gradient references. This mirrors desktop behavior.
 */
internal fun recolorCenterLogoSvg(source: String, foreground: Int): String {
    val color = String.format(Locale.US, "#%06X", foreground and 0xFFFFFF)
    val whiteOrEmpty = setOf("none", "transparent", "white", "#fff", "#ffffff", "#ffffffff")
    fun recolor(value: String): String {
        val normalized = value.trim().lowercase(Locale.ROOT)
        return if (normalized in whiteOrEmpty || normalized.startsWith("url(")) value else color
    }

    var result = Regex(
        """(\b(?:fill|stroke|stop-color)\s*=\s*)(["'])(.*?)\2""",
        RegexOption.IGNORE_CASE
    ).replace(source) { match ->
        match.groupValues[1] + match.groupValues[2] +
            recolor(match.groupValues[3]) + match.groupValues[2]
    }

    // SVGs often place paint declarations inside style="..." rather than
    // individual attributes. Recolor those too, without touching unrelated CSS.
    result = Regex("""(\bstyle\s*=\s*)(["'])(.*?)\2""", RegexOption.IGNORE_CASE).replace(result) { match ->
        val style = Regex("""(\b(?:fill|stroke|stop-color)\s*:\s*)([^;}"']+)""", RegexOption.IGNORE_CASE)
            .replace(match.groupValues[3]) { declaration ->
                declaration.groupValues[1] + recolor(declaration.groupValues[2])
            }
        match.groupValues[1] + match.groupValues[2] + style + match.groupValues[2]
    }
    return result
}

/**
 * Normalize SVG intrinsic dimensions before drawing into a fixed square canvas.
 * Preserve the original viewBox and letterbox non-square artwork.
 */
internal fun prepareSvgForSquareViewport(svg: SVG) {
    val viewBox = svg.documentViewBox
    if (viewBox == null || viewBox.width() <= 0f || viewBox.height() <= 0f) {
        val width = svg.documentWidth
        val height = svg.documentHeight
        require(width.isFinite() && height.isFinite() && width > 0f && height > 0f) {
            "SVG must define a valid viewBox or positive width and height."
        }
        svg.setDocumentViewBox(0f, 0f, width, height)
    }
    svg.setDocumentWidth("100%")
    svg.setDocumentHeight("100%")
    svg.setDocumentPreserveAspectRatio(com.caverock.androidsvg.PreserveAspectRatio.LETTERBOX)
}

internal fun renderCenterLogo(context: Context, key: String, foreground: Int): Bitmap {
    val svg = SVG.getFromString(centerLogoSvgSource(context, key, foreground))
    prepareSvgForSquareViewport(svg)
    val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.TRANSPARENT)
    svg.renderToCanvas(Canvas(bitmap), RectF(0f, 0f, 512f, 512f))
    return bitmap
}

internal fun centerLogoSvgSource(context: Context, key: String, foreground: Int): String {
    val source = when (key.lowercase()) {
        "eitaa" -> context.assets.open("qr_logos/eitaa.svg").use { it.readBounded(MAX_SVG_BYTES).toString(Charsets.UTF_8) }
        "instagram" -> context.assets.open("qr_logos/instagram.svg").use { it.readBounded(MAX_SVG_BYTES).toString(Charsets.UTF_8) }
        "whatsapp" -> context.assets.open("qr_logos/whatsapp.svg").use { it.readBounded(MAX_SVG_BYTES).toString(Charsets.UTF_8) }
        "telegram" -> context.assets.open("qr_logos/telegram.svg").use { it.readBounded(MAX_SVG_BYTES).toString(Charsets.UTF_8) }
        "custom" -> {
            val file = File(context.filesDir, "qr_center_logo.svg")
            require(file.isFile && file.length() in 1..MAX_SVG_BYTES.toLong()) { "Custom SVG file is missing or invalid." }
            file.readText(Charsets.UTF_8)
        }
        else -> throw IllegalArgumentException("Unknown SVG logo preset.")
    }
    validateSvgDocument(source)
    return recolorCenterLogoSvg(source, foreground)
}
