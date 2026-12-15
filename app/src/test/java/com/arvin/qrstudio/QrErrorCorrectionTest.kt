package com.arvin.qrstudio

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class QrErrorCorrectionTest {
    @Test fun mapsUiLevelsToZxingQrLevels() {
        assertEquals(ErrorCorrectionLevel.L, QrErrorCorrection.zxingLevel("L"))
        assertEquals(ErrorCorrectionLevel.M, QrErrorCorrection.zxingLevel("M"))
        assertEquals(ErrorCorrectionLevel.Q, QrErrorCorrection.zxingLevel("Q"))
        assertEquals(ErrorCorrectionLevel.H, QrErrorCorrection.zxingLevel("H"))
    }
}
