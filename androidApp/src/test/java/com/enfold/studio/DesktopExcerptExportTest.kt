package com.enfold.studio

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class DesktopExcerptExportTest {
    @get:Rule val temporary = TemporaryFolder()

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

    @Test fun rechecksTheReviewedSnapshotBeforeOpeningTheDestination() = runBlocking {
        val records = CaptureStoreTest.MemoryRecords()
        val store = CaptureStore(temporary.newFolder(), records) {}
        store.capture(listOf(CaptureInput("text", "entry", text = "Reviewed excerpts only")))
        val row = records.rows.values.single()
        val list = store.createCollection("Reviewed collection")
        store.setCollectionItem(list, row.id, true)
        store.saveReview(row, """{"zone":"personal","mcp":true}""", false)
        val approved = store.previewDesktopExcerpts(list)
        assertEquals("Reviewed excerpts only", approved.items.single().excerpt)
        val valid = ByteArrayOutputStream()
        store.writeDesktopExcerpts(approved) { valid }
        assertEquals(approved.encode(), valid.toString(Charsets.UTF_8.name()))

        val changed = records.rows.values.single()
        store.saveReview(changed, """{"zone":"private","mcp":false}""", true)
        var opened = false
        assertTrue(runCatching {
            store.writeDesktopExcerpts(approved) {
                opened = true
                ByteArrayOutputStream()
            }
        }.isFailure)
        assertFalse(opened)
    }

    private fun row(review: String = """{"zone":"personal","mcp":true}""") =
        Capture(UUID.randomUUID().toString(), "text", "entry", 1, "Title", "private-note", "Excerpt",
            "private-attachment", null, null, review = review)
}
