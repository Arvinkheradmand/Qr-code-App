package com.arvin.qrstudio

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** WCAG relative luminance and contrast helpers for QR foreground/background colors. */
object QrContrast {
    private fun linear(channel: Int): Double {
        val value = channel.coerceIn(0, 255) / 255.0
        return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }

    fun luminance(color: Int): Double {
        val red = linear(android.graphics.Color.red(color))
        val green = linear(android.graphics.Color.green(color))
        val blue = linear(android.graphics.Color.blue(color))
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue
    }

    fun ratio(foreground: Int, background: Int): Double {
        val a = luminance(foreground)
        val b = luminance(background)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    fun isRecommended(foreground: Int, background: Int): Boolean =
        ratio(foreground, background) >= 4.5
}
