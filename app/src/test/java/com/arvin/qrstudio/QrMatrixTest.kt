package com.arvin.qrstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrMatrixTest {
    @Test fun decodesDimensionsAndModuleBytes() {
        val bytes = byteArrayOf(29, 0, 0, 0, 29, 0, 0, 0) + ByteArray(841).also { it[150] = 1 }
        val matrix = QrMatrixRenderer.decode(bytes)
        assertTrue(matrix[5, 5])
        assertFalse(matrix[0, 0])
    }

    @Test fun rejectsTruncatedAndOutOfRangeMatrices() {
        try {
            QrMatrixRenderer.decode(ByteArray(20))
            throw AssertionError("Expected invalid matrix to be rejected")
        } catch (_: IllegalArgumentException) { }
        val invalidWidth = byteArrayOf(28, 0, 0, 0, 29, 0, 0, 0) + ByteArray(812)
        try {
            QrMatrixRenderer.decode(invalidWidth)
            throw AssertionError("Expected invalid dimensions to be rejected")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun finderPatternZonesAreIdentified() {
        assertTrue(QrMatrixRenderer.isFinderPatternZone(7, 7, 29, 29))
        assertTrue(QrMatrixRenderer.isFinderPatternZone(21, 7, 29, 29))
        assertTrue(QrMatrixRenderer.isFinderPatternZone(7, 21, 29, 29))
        assertFalse(QrMatrixRenderer.isFinderPatternZone(15, 15, 29, 29))
    }
    @Test fun kotlinEncoderProducesAValidQrMatrixWithoutNativeCode() {
        val encoded = KotlinQr.encodeModules("https://example.com/qr-studio", QrErrorCorrection.zxingLevel("H"))
        val matrix = QrMatrixRenderer.decode(encoded)
        assertTrue(matrix.width >= 29)
        assertEquals(matrix.width, matrix.height)
        assertTrue(matrix.modules.any { it.toInt() != 0 })
    }

    @Test fun allDesktopModuleStylesAreAvailable() {
        assertEquals(10, QrModuleStyle.values().size)
        assertTrue(QrModuleStyle.values().contains(QrModuleStyle.DIAMOND))
        assertTrue(QrModuleStyle.values().contains(QrModuleStyle.SOFT_DOT))
        assertTrue(QrModuleStyle.values().contains(QrModuleStyle.VERTICAL_PILL))
        assertTrue(QrModuleStyle.values().contains(QrModuleStyle.CUT_CORNER))
    }
}
