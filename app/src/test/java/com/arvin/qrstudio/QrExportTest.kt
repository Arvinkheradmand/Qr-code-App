package com.arvin.qrstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class QrExportTest {
    @Test fun exportSettingsValidateResolutionAndQuality() {
        assertEquals(95, QrExportSettings().jpegQuality)
        assertThrows(IllegalArgumentException::class.java) { QrExportSettings(jpegQuality = 0) }
        assertThrows(IllegalArgumentException::class.java) { QrExportSettings(width = 64) }
        assertThrows(IllegalArgumentException::class.java) { QrExportSettings(height = 9000) }
    }

    @Test fun utf8ChunkerPreservesPersianEmojiAndEveryCharacter() {
        val source = "سلام دنیا 🌍 فارسی و English"
        val chunks = Utf8QrChunker.split(source, 12)
        assertEquals(source, chunks.joinToString(""))
        chunks.forEach { assertTrue(it.toByteArray(Charsets.UTF_8).size <= 12) }
    }

    @Test fun utf8ChunkerHandlesSupplementaryCharacters() {
        val source = "A😀B🧪C"
        assertEquals(source, Utf8QrChunker.split(source, 5).joinToString(""))
    }

    @Test fun emptyTextProducesOneEmptyChunk() {
        assertEquals(listOf(""), Utf8QrChunker.split("", 10))
    }
}
