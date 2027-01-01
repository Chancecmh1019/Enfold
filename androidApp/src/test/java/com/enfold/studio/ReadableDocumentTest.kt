package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadableDocumentTest {
    @Test fun pickerOffersOnlyReadableDocuments() {
        assertEquals(setOf("application/pdf", "text/plain", "text/markdown", "text/x-markdown"), readableDocumentMimeTypes.toSet())
    }

    @Test fun resolvesSupportedMetadataAndRejectsBlockedTypes() {
        assertEquals("pdf", readableDocument("scan.PDF", "application/octet-stream")?.kind)
        assertEquals("text/plain", readableDocument("memo.TXT", "text/plain; charset=utf-8")?.mime)
        assertEquals("text/markdown", readableDocument("memo.md", "text/plain")?.mime)
        assertEquals("pdf", readableDocument(null, "application/pdf")?.kind)
        assertEquals(null, readableDocument("archive.zip", "application/zip"))
        assertEquals(null, readableDocument("app.apk", "text/plain"))
        assertEquals(null, readableDocument("app.pdf", "application/vnd.android.package-archive"))
        assertEquals(null, readableDocument("no-type", "application/octet-stream"))
    }

    @Test fun rejectsBinaryAndCorruptTextBeforePublishing() {
        assertTrue(isReadableUtf8("臺灣文件\nPlain text\r\n\t".byteInputStream()))
        assertFalse(isReadableUtf8(byteArrayOf(80, 75, 3, 4, 0).inputStream()))
        assertFalse(isReadableUtf8(byteArrayOf(0xc3.toByte(), 0x28).inputStream()))
        assertFalse(isReadableUtf8(" \t\n".byteInputStream()))
    }
}
