package com.arvin.qrstudio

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
}
