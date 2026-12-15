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
private val svgColorPattern = Regex("""(\bfill\s*=\s*)["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val svgStopPattern = Regex("""(stop-color\s*=\s*)["']#[0-9a-fA-F]{3,8}["']""", RegexOption.IGNORE_CASE)
private val svgStrokePattern = Regex("""(\bstroke\s*=\s*)["'](?!none|white|#fff(?:fff)?["'])[^"']+["']""", RegexOption.IGNORE_CASE)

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

internal fun renderCenterLogo(context: Context, key: String, foreground: Int): Bitmap {
    val source = when (key.lowercase(Locale.ROOT)) {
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
    val color = String.format(Locale.US, "#%06X", foreground and 0xFFFFFF)
    val recolored = source
        .replace(svgColorPattern) { match ->
            val value = match.groupValues[2].trim().lowercase(Locale.ROOT)
            if (value in listOf("#fff", "#ffffff", "white", "none", "transparent")) match.value
            else match.groupValues[1] + "\"" + color + "\""
        }
        .replace(svgStopPattern) { it.groupValues[1] + "\"" + color + "\"" }
        .replace(svgStrokePattern) { it.groupValues[1] + "\"" + color + "\"" }

    val svg = SVG.getFromString(recolored)
    val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.TRANSPARENT)
    val canvas = Canvas(bitmap)
    svg.renderToCanvas(canvas, RectF(0f, 0f, 512f, 512f))
    return bitmap
}


internal fun centerLogoSvgSource(context: Context, key: String, foreground: Int): String {
    val source = when (key.lowercase(Locale.ROOT)) {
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
    val color = String.format(Locale.US, "#%06X", foreground and 0xFFFFFF)
    return source
        .replace(svgColorPattern) { match ->
            val value = match.groupValues[2].trim().lowercase(Locale.ROOT)
            if (value in listOf("#fff", "#ffffff", "#ffffffff", "white", "none", "transparent") || value.startsWith("url(")) match.value
            else match.groupValues[1] + "\"" + color + "\""
        }
        .replace(svgStopPattern) { it.groupValues[1] + "\"" + color + "\"" }
        .replace(svgStrokePattern) { it.groupValues[1] + "\"" + color + "\"" }
}
