package com.arvin.qrstudio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/**
 * Export settings are deliberately explicit: PNG is lossless, while JPEG quality
 * controls lossy compression. Resolution controls the actual pixel dimensions.
 */
enum class QrImageFormat { PNG, JPEG }

data class QrExportSettings(
    val width: Int = 1024,
    val height: Int = 1024,
    val format: QrImageFormat = QrImageFormat.PNG,
    val jpegQuality: Int = 95
) {
    init {
        require(width in 128..8192) { "Width must be between 128 and 8192 pixels." }
        require(height in 128..8192) { "Height must be between 128 and 8192 pixels." }
        require(jpegQuality in 1..100) { "JPEG quality must be between 1 and 100." }
    }
}

object QrExporter {
    fun encode(source: Bitmap, settings: QrExportSettings): ByteArray {
        val scaled = if (source.width == settings.width && source.height == settings.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, settings.width, settings.height, false)
        }
        val output = ByteArrayOutputStream()
        val format = when (settings.format) {
            QrImageFormat.PNG -> Bitmap.CompressFormat.PNG
            QrImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
        }
        val quality = if (settings.format == QrImageFormat.PNG) 100 else settings.jpegQuality
        check(scaled.compress(format, quality, output)) { "Could not encode image." }
        if (scaled !== source) scaled.recycle()
        return output.toByteArray()
    }

    fun decode(encoded: ByteArray): Bitmap? =
        BitmapFactory.decodeByteArray(encoded, 0, encoded.size)
}

/** Splits by Unicode code point, never in the middle of a UTF-8 character. */
object Utf8QrChunker {
    fun split(value: String, maxBytes: Int): List<String> {
        require(maxBytes > 0)
        if (value.isEmpty()) return listOf("")
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var bytes = 0
        var offset = 0
        while (offset < value.length) {
            val cp = value.codePointAt(offset)
            val part = String(Character.toChars(cp))
            val size = part.toByteArray(Charsets.UTF_8).size
            require(size <= maxBytes) { "A single Unicode character exceeds the byte limit." }
            if (bytes + size > maxBytes) {
                result += current.toString()
                current.setLength(0)
                bytes = 0
            }
            current.append(part)
            bytes += size
            offset += Character.charCount(cp)
        }
        if (current.isNotEmpty()) result += current.toString()
        return result
    }
}
