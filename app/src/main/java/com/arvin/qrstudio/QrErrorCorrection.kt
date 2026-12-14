package com.arvin.qrstudio

/** ZXing-C++ maps QR ECC to even levels 2/4/6/8 for L/M/Q/H. */
object QrErrorCorrection {
    fun zxingLevel(level: String): Int = when (level.uppercase()) {
        "L" -> 2
        "M" -> 4
        "Q" -> 6
        "H" -> 8
        else -> 4
    }
}
