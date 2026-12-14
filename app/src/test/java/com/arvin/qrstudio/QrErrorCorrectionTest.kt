package com.arvin.qrstudio

import org.junit.Assert.assertEquals
import org.junit.Test

class QrErrorCorrectionTest {
    @Test fun mapsUiLevelsToZxingQrLevels() {
        assertEquals(2, QrErrorCorrection.zxingLevel("L"))
        assertEquals(4, QrErrorCorrection.zxingLevel("M"))
        assertEquals(6, QrErrorCorrection.zxingLevel("Q"))
        assertEquals(8, QrErrorCorrection.zxingLevel("H"))
    }
}
