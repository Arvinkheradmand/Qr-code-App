package com.arvin.qrstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrDocumentScannerTest {
    @Test fun acceptsOnlySupportedDocumentExtensions() {
        assertEquals("pdf", supportedQrDocumentExtension("scan.PDF"))
        assertEquals("svg", supportedQrDocumentExtension("qr.svg"))
        assertEquals("docx", supportedQrDocumentExtension("report.docx"))
        assertEquals("xlsx", supportedQrDocumentExtension("sheet.xlsx"))
        assertEquals("pptx", supportedQrDocumentExtension("slides.pptx"))
        assertNull(supportedQrDocumentExtension("report.doc"))
        assertNull(supportedQrDocumentExtension("photo.png"))
    }
}
