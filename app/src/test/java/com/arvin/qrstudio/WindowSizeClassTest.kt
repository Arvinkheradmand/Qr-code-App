package com.arvin.qrstudio

import org.junit.Assert.assertEquals
import org.junit.Test

class WindowSizeClassTest {
    @Test fun compactWindows() {
        assertEquals(WindowSizeClass.COMPACT, windowSizeClass(320))
        assertEquals(WindowSizeClass.COMPACT, windowSizeClass(599))
    }

    @Test fun mediumWindows() {
        assertEquals(WindowSizeClass.MEDIUM, windowSizeClass(600))
        assertEquals(WindowSizeClass.MEDIUM, windowSizeClass(839))
    }

    @Test fun expandedWindows() {
        assertEquals(WindowSizeClass.EXPANDED, windowSizeClass(840))
        assertEquals(WindowSizeClass.EXPANDED, windowSizeClass(1199))
    }

    @Test fun largeWindows() {
        assertEquals(WindowSizeClass.LARGE, windowSizeClass(1200))
        assertEquals(WindowSizeClass.LARGE, windowSizeClass(2400))
    }
}
