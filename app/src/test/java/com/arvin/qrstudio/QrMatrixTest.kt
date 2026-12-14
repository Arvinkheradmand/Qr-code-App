package com.arvin.qrstudio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrMatrixTest {
    @Test fun decodesDimensionsAndModuleBytes() {
        val bytes = byteArrayOf(21, 0, 0, 0, 21, 0, 0, 0) + ByteArray(441).also { it[10] = 1 }
        val matrix = QrMatrixRenderer.decode(bytes)
        assertTrue(matrix[2, 0])
        assertFalse(matrix[0, 0])
    }

    @Test fun rejectsTruncatedAndOutOfRangeMatrices() {
        try {
            QrMatrixRenderer.decode(ByteArray(20))
            throw AssertionError("Expected invalid matrix to be rejected")
        } catch (_: IllegalArgumentException) { }
        val invalidWidth = byteArrayOf(20, 0, 0, 0, 21, 0, 0, 0) + ByteArray(420)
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
}
