package com.arvin.qrstudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.caverock.androidsvg.SVG
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile

private const val MAX_DOCUMENT_BYTES = 200L * 1024L * 1024L
private const val MAX_DOCUMENT_PAGES = 100
private const val MAX_EMBEDDED_IMAGES = 100
private const val MAX_EMBEDDED_IMAGE_BYTES = 25 * 1024 * 1024

internal fun supportedQrDocumentExtension(name: String): String? {
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext.takeIf { it in setOf("pdf", "svg", "docx", "pptx", "xlsx", "odt", "odp", "ods") }
}

internal fun scanQrDocument(context: Context, uri: Uri): List<String> {
    val displayName = context.contentResolver.query(
        uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null
    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        ?: uri.lastPathSegment ?: "document"
    val mimeType = context.contentResolver.getType(uri)?.lowercase()
    val mimeExtension = when (mimeType) {
        "application/pdf" -> "pdf"
        "image/svg+xml" -> "svg"
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> "pptx"
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
        "application/vnd.oasis.opendocument.text" -> "odt"
        "application/vnd.oasis.opendocument.presentation" -> "odp"
        "application/vnd.oasis.opendocument.spreadsheet" -> "ods"
        else -> null
    }
    val extension = supportedQrDocumentExtension(displayName) ?: mimeExtension
        ?: throw IllegalArgumentException("Supported documents: PDF, SVG, DOCX, PPTX, XLSX, ODT, ODP and ODS.")
    val file = File(context.cacheDir, "qr_scan_${System.nanoTime()}.$extension")
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_DOCUMENT_BYTES) { "Documents larger than 200 MB are not supported." }
                    output.write(buffer, 0, count)
                }
            }
        } ?: throw IllegalArgumentException("Could not open the selected document.")
        return when (extension) {
            "pdf" -> scanPdfDocument(file)
            "svg" -> scanSvgDocument(file)
            else -> scanOfficeEmbeddedImages(file)
        }
    } finally {
        file.delete()
    }
}

private fun scanPdfDocument(file: File): List<String> {
    val results = linkedSetOf<String>()
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
            require(renderer.pageCount in 1..MAX_DOCUMENT_PAGES) {
                "PDF documents must contain between 1 and 100 pages."
            }
            for (index in 0 until renderer.pageCount) {
                renderer.openPage(index).use { page ->
                    val scale = minOf(
                        2.5f,
                        1800f / maxOf(page.width, page.height).toFloat(),
                        kotlin.math.sqrt(3_200_000f / (page.width.toFloat() * page.height.toFloat()))
                    )
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        val matrix = Matrix().apply { setScale(scale, scale) }
                        page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        decodeQrBitmap(bitmap).forEach { results.add("PDF page ${index + 1}:\n$it") }
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        }
    }
    return results.toList()
}

private fun scanSvgDocument(file: File): List<String> {
    require(file.length() in 1..(1024L * 1024L)) { "SVG documents are limited to 1 MB." }
    val source = file.readText(Charsets.UTF_8)
    validateSvgDocument(source)
    val svg = SVG.getFromString(source)
    val viewBox = svg.documentViewBox ?: RectF(0f, 0f, 1f, 1f)
    val aspect = if (viewBox.width() > 0f && viewBox.height() > 0f) viewBox.width() / viewBox.height() else 1f
    val width = if (aspect >= 1f) 1800 else (1800 * aspect).toInt().coerceAtLeast(1)
    val height = if (aspect >= 1f) (1800 / aspect).toInt().coerceAtLeast(1) else 1800
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    try {
        bitmap.eraseColor(android.graphics.Color.WHITE)
        svg.renderToCanvas(Canvas(bitmap), RectF(0f, 0f, width.toFloat(), height.toFloat()))
        return decodeQrBitmap(bitmap)
    } finally {
        bitmap.recycle()
    }
}

private fun scanOfficeEmbeddedImages(file: File): List<String> {
    val results = linkedSetOf<String>()
    var checked = 0
    var totalBytes = 0L
    val imageExtensions = setOf("png", "jpg", "jpeg", "bmp", "gif", "webp", "tif", "tiff")
    ZipFile(file).use { archive ->
        val entries = archive.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory) continue
            val lower = entry.name.lowercase()
            val isEmbeddedImage = ("/media/" in lower || lower.startsWith("pictures/")) &&
                lower.substringAfterLast('.', "") in imageExtensions
            if (!isEmbeddedImage) continue
            checked++
            require(checked <= MAX_EMBEDDED_IMAGES) { "Office document contains too many embedded images to scan safely." }
            val bytes = archive.getInputStream(entry).use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var countTotal = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    countTotal += count
                    require(countTotal <= MAX_EMBEDDED_IMAGE_BYTES) { "An embedded image is too large to scan." }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            totalBytes += bytes.size
            require(totalBytes <= 100L * 1024L * 1024L) { "Embedded images exceed the 100 MB scan limit." }
            decodeImageBytes(bytes)?.let { bitmap ->
                try {
                    decodeQrBitmap(bitmap).forEach { results.add("${entry.name}:\n$it") }
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }
    if (checked == 0) {
        throw IllegalArgumentException("No embedded raster images were found. Android scans embedded images in Office files; full Office page rendering is not available.")
    }
    return results.toList()
}

private fun decodeImageBytes(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 2400) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    })
}
