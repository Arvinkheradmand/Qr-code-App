package com.arvin.qrstudio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader

enum class QrModuleStyle { SQUARE, GAPPED, CIRCLE, ROUNDED, VERTICAL_BARS, HORIZONTAL_BARS, DIAMOND, SOFT_DOT, VERTICAL_PILL, CUT_CORNER }

data class QrMatrix(val width: Int, val height: Int, val modules: ByteArray) {
    init { require(width > 0 && height > 0 && modules.size == width * height) }
    operator fun get(x: Int, y: Int) = modules[y * width + x].toInt() != 0
}

object QrMatrixRenderer {
    fun decode(encoded: ByteArray): QrMatrix {
        require(encoded.size >= 9) { "Invalid native QR matrix." }
        fun intAt(offset: Int): Int = (encoded[offset].toInt() and 255) or
            ((encoded[offset + 1].toInt() and 255) shl 8) or
            ((encoded[offset + 2].toInt() and 255) shl 16) or
            ((encoded[offset + 3].toInt() and 255) shl 24)
        val width = intAt(0)
        val height = intAt(4)
        require(width == height && width in 29..185 && height in 29..185 && encoded.size == 8 + width * height) {
            "Native QR matrix dimensions are invalid."
        }
        return QrMatrix(width, height, encoded.copyOfRange(8, encoded.size))
    }

    /** Keep the three finder-pattern areas square so decorative styles do not distort detection. */
    fun isFinderPatternZone(x: Int, y: Int, width: Int, height: Int): Boolean {
        val left = x in 3..11 && y in 3..11
        val right = x in (width - 12)..(width - 4) && y in 3..11
        val bottom = x in 3..11 && y in (height - 12)..(height - 4)
        return left || right || bottom
    }

    fun render(
        matrix: QrMatrix,
        size: Int,
        foreground: Int,
        background: Int,
        style: QrModuleStyle = QrModuleStyle.SQUARE,
        gradientEnd: Int? = null,
        logo: Bitmap? = null,
        logoScale: Float = 0.18f
    ): Bitmap {
        require(size in 128..8192)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(background)
        val cellW = size.toFloat() / matrix.width
        val cellH = size.toFloat() / matrix.height
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = foreground
            if (gradientEnd != null) shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), foreground, gradientEnd, Shader.TileMode.CLAMP)
        }
        val rect = RectF()
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            if (!matrix[x, y]) continue
            val left = x * cellW
            val top = y * cellH
            val effectiveStyle = if (isFinderPatternZone(x, y, matrix.width, matrix.height)) QrModuleStyle.SQUARE else style
            when (effectiveStyle) {
                QrModuleStyle.SQUARE -> canvas.drawRect(left, top, left + cellW + .3f, top + cellH + .3f, paint)
                QrModuleStyle.GAPPED -> {
                    val insetX = cellW * .13f; val insetY = cellH * .13f
                    canvas.drawRect(left + insetX, top + insetY, left + cellW - insetX, top + cellH - insetY, paint)
                }
                QrModuleStyle.CIRCLE -> canvas.drawCircle(left + cellW / 2, top + cellH / 2, minOf(cellW, cellH) * .43f, paint)
                QrModuleStyle.ROUNDED -> {
                    rect.set(left + cellW * .06f, top + cellH * .06f, left + cellW * .94f, top + cellH * .94f)
                    canvas.drawRoundRect(rect, minOf(cellW, cellH) * .28f, minOf(cellW, cellH) * .28f, paint)
                }
                QrModuleStyle.VERTICAL_BARS -> canvas.drawRect(left + cellW * .2f, top, left + cellW * .8f, top + cellH, paint)
                QrModuleStyle.HORIZONTAL_BARS -> canvas.drawRect(left, top + cellH * .2f, left + cellW, top + cellH * .8f, paint)
                QrModuleStyle.DIAMOND -> {
                    val path = android.graphics.Path().apply {
                        moveTo(left + cellW / 2f, top); lineTo(left + cellW, top + cellH / 2f)
                        lineTo(left + cellW / 2f, top + cellH); lineTo(left, top + cellH / 2f); close()
                    }
                    canvas.drawPath(path, paint)
                }
                QrModuleStyle.SOFT_DOT -> {
                    val insetX = cellW * .12f; val insetY = cellH * .12f
                    canvas.drawOval(left + insetX, top + insetY, left + cellW - insetX, top + cellH - insetY, paint)
                }
                QrModuleStyle.VERTICAL_PILL -> {
                    rect.set(left + cellW * .2f, top, left + cellW * .8f, top + cellH)
                    canvas.drawRoundRect(rect, cellW * .3f, cellW * .3f, paint)
                }
                QrModuleStyle.CUT_CORNER -> {
                    val cutX = cellW * .16f; val cutY = cellH * .16f
                    val path = android.graphics.Path().apply {
                        moveTo(left + cutX, top); lineTo(left + cellW - cutX, top)
                        lineTo(left + cellW, top + cutY); lineTo(left + cellW, top + cellH - cutY)
                        lineTo(left + cellW - cutX, top + cellH); lineTo(left + cutX, top + cellH)
                        lineTo(left, top + cellH - cutY); lineTo(left, top + cutY); close()
                    }
                    canvas.drawPath(path, paint)
                }
            }
        }
        if (logo != null) {
            require(logoScale in 0.14f..0.22f) { "Logo size must be between 14% and 22%." }
            val tileSide = size * logoScale
            val tileLeft = (size - tileSide) / 2f
            val tileTop = (size - tileSide) / 2f
            val tile = RectF(tileLeft, tileTop, tileLeft + tileSide, tileTop + tileSide)
            val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; this.style = Paint.Style.FILL }
            canvas.drawRoundRect(tile, tileSide * 0.16f, tileSide * 0.16f, tilePaint)
            tilePaint.color = (foreground and 0x00FFFFFF) or (58 shl 24)
            tilePaint.style = Paint.Style.STROKE
            tilePaint.strokeWidth = maxOf(1f, size * 0.0015f)
            canvas.drawRoundRect(tile, tileSide * 0.16f, tileSide * 0.16f, tilePaint)
            val inset = tileSide * 0.12f
            val logoRect = RectF(tileLeft + inset, tileTop + inset, tileLeft + tileSide - inset, tileTop + tileSide - inset)
            val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(logo, null, logoRect, logoPaint)
        }
        paint.shader = null
        return bitmap
    }
}
