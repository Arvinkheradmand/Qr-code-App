package com.arvin.qrstudio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.provider.MediaStore
import java.io.ByteArrayOutputStream

object QrDocumentExporter {
    fun svg(matrix: QrMatrix, foreground: Int, background: Int, style: QrModuleStyle, gradientEnd: Int? = null, logo: Bitmap? = null, logoScale: Float = 0.18f, logoSvg: String? = null): String {
        val fg = String.format("#%06X", foreground and 0xFFFFFF)
        val bg = String.format("#%06X", background and 0xFFFFFF)
        val out = StringBuilder()
        out.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
        out.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ${matrix.width} ${matrix.height}\" shape-rendering=\"geometricPrecision\">")
        out.append("<rect width=\"100%\" height=\"100%\" fill=\"$bg\"/>")
        if (gradientEnd != null) {
            val end = String.format("#%06X", gradientEnd and 0xFFFFFF)
            out.append("<defs><linearGradient id=\"qrGradient\" x1=\"0%\" y1=\"0%\" x2=\"100%\" y2=\"100%\"><stop offset=\"0%\" stop-color=\"$fg\"/><stop offset=\"100%\" stop-color=\"$end\"/></linearGradient></defs>")
            out.append("<g fill=\"url(#qrGradient)\">")
        } else out.append("<g fill=\"$fg\">")
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) if (matrix[x,y]) {
            val effectiveStyle = if (QrMatrixRenderer.isFinderPatternZone(x, y, matrix.width, matrix.height)) QrModuleStyle.SQUARE else style
            when(effectiveStyle) {
                QrModuleStyle.SQUARE -> out.append("<rect x=\"$x\" y=\"$y\" width=\"1\" height=\"1\"/>")
                QrModuleStyle.GAPPED -> out.append("<rect x=\"${x+.13}\" y=\"${y+.13}\" width=\".74\" height=\".74\"/>")
                QrModuleStyle.CIRCLE -> out.append("<circle cx=\"${x+.5}\" cy=\"${y+.5}\" r=\".43\"/>")
                QrModuleStyle.ROUNDED -> out.append("<rect x=\"${x+.06}\" y=\"${y+.06}\" width=\".88\" height=\".88\" rx=\".24\"/>")
                QrModuleStyle.VERTICAL_BARS -> out.append("<rect x=\"${x+.2}\" y=\"$y\" width=\".6\" height=\"1\"/>")
                QrModuleStyle.HORIZONTAL_BARS -> out.append("<rect x=\"$x\" y=\"${y+.2}\" width=\"1\" height=\".6\"/>")
                QrModuleStyle.DIAMOND -> out.append("<path d=\"M${x+.5} $y l.5 .5 -.5 .5 -.5 -.5z\"/>")
                QrModuleStyle.SOFT_DOT -> out.append("<circle cx=\"${x+.5}\" cy=\"${y+.5}\" r=\".38\"/>")
                QrModuleStyle.VERTICAL_PILL -> out.append("<rect x=\"${x+.2}\" y=\"$y\" width=\".6\" height=\"1\" rx=\".3\"/>")
                QrModuleStyle.CUT_CORNER -> out.append("<path d=\"M${x+.16} $y h.68 l.16 .16 v.68 l-.16 .16 h-.68 l-.16 -.16 v-.68z\"/>")
            }
        }
        out.append("</g>")
        if (logo != null) {
            require(logoScale in 0.14f..0.22f) { "Logo size must be between 14% and 22%." }
            val tileSide = matrix.width * logoScale
            val left = (matrix.width - tileSide) / 2.0
            val top = (matrix.height - tileSide) / 2.0
            val inset = tileSide * 0.12
            out.append("<rect x=\"$left\" y=\"$top\" width=\"$tileSide\" height=\"$tileSide\" rx=\"${tileSide * 0.16}\" fill=\"#FFFFFF\" stroke=\"#E7E5F0\" stroke-width=\"0.04\"/>")
            if (!logoSvg.isNullOrBlank()) {
                val encodedSvg = android.util.Base64.encodeToString(logoSvg.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                out.append("<image href=\"data:image/svg+xml;base64,$encodedSvg\" x=\"${left + inset}\" y=\"${top + inset}\" width=\"${tileSide - 2 * inset}\" height=\"${tileSide - 2 * inset}\" preserveAspectRatio=\"xMidYMid meet\"/>")
            } else {
                val encoded = ByteArrayOutputStream().also { stream ->
                    check(logo.compress(Bitmap.CompressFormat.PNG, 100, stream)) { "Could not encode center logo." }
                }.toByteArray()
                val base64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
                out.append("<image href=\"data:image/png;base64,$base64\" x=\"${left + inset}\" y=\"${top + inset}\" width=\"${tileSide - 2 * inset}\" height=\"${tileSide - 2 * inset}\" preserveAspectRatio=\"xMidYMid meet\"/>")
            }
        }
        out.append("</svg>")
        return out.toString()
    }

    fun pdf(bitmap: Bitmap): ByteArray = pdf(listOf(bitmap))

    /** Creates one printable page per generated QR code, suitable for long-text batches. */
    fun pdf(bitmaps: List<Bitmap>): ByteArray {
        require(bitmaps.isNotEmpty()) { "At least one QR image is required." }
        val document = PdfDocument()
        try {
            bitmaps.forEachIndexed { index, bitmap ->
                val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, index + 1).create())
                page.canvas.drawColor(android.graphics.Color.WHITE)
                val side = 520f
                val left = (595f - side) / 2f
                val top = 120f
                val paint = Paint().apply { isFilterBitmap = false }
                page.canvas.drawBitmap(bitmap, null, RectF(left, top, left + side, top + side), paint)
                document.finishPage(page)
            }
            val stream = ByteArrayOutputStream()
            document.writeTo(stream)
            return stream.toByteArray()
        } finally {
            document.close()
        }
    }
}

fun saveQrDocument(context: Context, bytes: ByteArray, extension: String, mime: String) {
    val name = "QRStudio_" + System.currentTimeMillis() + "." + extension
    if (Build.VERSION.SDK_INT < 29) {
        val dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        java.io.File(dir, name).writeBytes(bytes)
        return
    }
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, name)
        put(MediaStore.Downloads.MIME_TYPE, mime)
        put(MediaStore.Downloads.RELATIVE_PATH, "Download/QR Studio")
    }
    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IllegalStateException("Could not create exported document.")
    try { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IllegalStateException("Could not open exported document.") }
    catch (e: Exception) { context.contentResolver.delete(uri, null, null); throw e }
}
