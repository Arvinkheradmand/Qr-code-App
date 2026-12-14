package com.arvin.qrstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanFileServerTest {
    @Test fun parsesClosedAndOpenEndedRanges() {
        assertEquals(2L..5L, LanFileServer.parseRange("bytes=2-5", 10))
        assertEquals(2L..9L, LanFileServer.parseRange("bytes=2-", 10))
    }

    @Test fun parsesSuffixRanges() {
        assertEquals(7L..9L, LanFileServer.parseRange("bytes=-3", 10))
        assertEquals(0L..9L, LanFileServer.parseRange("bytes=-50", 10))
    }

    @Test fun rejectsInvalidAndOutOfBoundsRanges() {
        assertNull(LanFileServer.parseRange("bytes=10-", 10))
        assertNull(LanFileServer.parseRange("bytes=5-3", 10))
        assertNull(LanFileServer.parseRange("bytes=0-1,4-5", 10))
        assertNull(LanFileServer.parseRange("bytes=0-1", 0))
    }
}
