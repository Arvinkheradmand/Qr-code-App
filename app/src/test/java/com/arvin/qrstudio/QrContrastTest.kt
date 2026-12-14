package com.arvin.qrstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrContrastTest {
    @Test fun blackOnWhiteHasMaximumContrast() {
        assertEquals(21.0, QrContrast.ratio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.001)
    }

    @Test fun whiteOnWhiteIsNotRecommended() {
        assertFalse(QrContrast.isRecommended(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt()))
    }

    @Test fun darkOnLightPassesRecommendedThreshold() {
        assertTrue(QrContrast.isRecommended(0xFF17152B.toInt(), 0xFFFFFFFF.toInt()))
    }
}
