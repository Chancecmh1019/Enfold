package com.enfold.studio

import java.time.LocalDate
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class DesktopExcerptExportTest {
    private val collection = "83d8867a-774b-4a75-9b43-4c921575c311"
    private val today = LocalDate.parse("2027-01-01")

    @Test fun onlySelectedAndExplicitlyAllowedRowsCanAppearInDesktopExcerpts() {
        val allowed = row()
        val rows = listOf(allowed, row("""{"zone":"private","mcp":true}"""),
            row("""{"zone":"work","mcp":false}"""), row("""{"zone":"work","mcp":true,"expires":"2026-12-31"}"""),
            row("""{"zone":"work","mcp":true,"expires":"invalid"}"""),
            row().copy(trashed = true), row().copy(excluded = true))
        val snapshot = desktopExcerptSnapshot(collection, rows.map { it.id }.toSet(), rows + row(), today)
        assertEquals(listOf(allowed.id), snapshot.items.map { it.id })
        assertFalse(snapshot.encode().contains("private-note"))
        assertFalse(snapshot.encode().contains("private-attachment"))
        assertFalse(snapshot.encode().contains("review"))
    }

    @Test fun exportsOnlyOneApprovedFieldAndKeepsUnicodeBoundaries() {
        val source = row().copy(text = null, ocrText = "old-transcript-must-not-be-exported", ocrCorrection = "𠮷".repeat(240) + "cut")
        val snapshot = desktopExcerptSnapshot(collection, setOf(source.id), listOf(source), today)
        val item = snapshot.items.single()
        assertEquals("ocr", item.field)
        assertEquals("𠮷".repeat(240), item.excerpt)
        assertFalse(snapshot.encode().contains("old-transcript-must-not-be-exported"))
    }

    private fun row(review: String = """{"zone":"personal","mcp":true}""") =
        Capture(UUID.randomUUID().toString(), "text", "entry", 1, "Title", "private-note", "Excerpt",
            "private-attachment", null, null, review = review)
}
