package com.arvin.qrstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class CenterLogoTest {
    @Test fun acceptsSvgFileNamesCaseInsensitively() {
        requireSvgFileName("brand.svg")
        requireSvgFileName("BRAND.SVG")
        requireSvgFileName(null, "image/svg+xml")
    }

    @Test fun rejectsRasterAndNonSvgFiles() {
        assertThrows(IllegalArgumentException::class.java) { requireSvgFileName("logo.png") }
        assertThrows(IllegalArgumentException::class.java) { requireSvgFileName("logo.xml") }
        assertThrows(IllegalArgumentException::class.java) { requireSvgFileName(null) }
        assertThrows(IllegalArgumentException::class.java) { requireSvgFileName(null, "application/xml") }
    }

    @Test fun recolorsBrandFillButPreservesWhiteAndTransparentParts() {
        val source = """<svg><path fill="#26A5E4"/><path fill="#fff"/><path fill="none"/><path stroke="#333333"/></svg>"""
        val result = recolorCenterLogoSvg(source, 0xFF9A6B13.toInt())
        assertTrue(result.contains("""fill="#9A6B13""""))
        assertTrue(result.contains("""fill="#fff""""))
        assertTrue(result.contains("""fill="none""""))
        assertTrue(result.contains("""stroke="#9A6B13""""))
        assertFalse(result.contains("#26A5E4"))
    }

    @Test fun recolorsGradientStopsAndInlineStyles() {
        val source = """<svg><linearGradient><stop stop-color="#26A5E4"/><stop stop-color="white"/></linearGradient><path style="fill:#333333;stroke:none"/></svg>"""
        val result = recolorCenterLogoSvg(source, 0xFF9A6B13.toInt())
        assertTrue(result.contains("""stop-color="#9A6B13""""))
        assertTrue(result.contains("""stop-color="white""""))
        assertTrue(result.contains("fill:#9A6B13"))
        assertTrue(result.contains("stroke:none"))
    }
}
