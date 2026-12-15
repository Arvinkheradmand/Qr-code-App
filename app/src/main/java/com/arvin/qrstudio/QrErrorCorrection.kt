package com.arvin.qrstudio

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** ZXing QR error-correction levels used by the Kotlin QR encoder. */
object QrErrorCorrection {
    fun zxingLevel(level: String): ErrorCorrectionLevel = when (level.uppercase()) {
        "L" -> ErrorCorrectionLevel.L
        "M" -> ErrorCorrectionLevel.M
        "Q" -> ErrorCorrectionLevel.Q
        "H" -> ErrorCorrectionLevel.H
        else -> ErrorCorrectionLevel.M
    }
}
