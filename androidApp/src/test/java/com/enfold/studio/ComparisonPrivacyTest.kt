package com.enfold.studio

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ComparisonPrivacyTest {
    @get:Rule val temporary = TemporaryFolder()
    @Test fun privateReviewDoesNotEnterTableEvenWithoutExclusionFlag() = runBlocking {
        val public = Capture("open", "text", "entry", 0, "", "", "TWD 42", null, null, null)
        val private = public.copy(id = "private", text = "TWD 8434", review = """{"zone":"private"}""")
        val table = compare(listOf(public, private), Template.Offer)

        assertEquals(listOf("open"), table.map { it.first().source })
        val csv = tableCsv(table, emptySet())
        assertFalse(csv.contains("private"))
        assertFalse(csv.contains("8434"))
    }

    @Test fun stalePickerSnapshotNeverOpensDestination() = runBlocking {
        val row = Capture("offer", "text", "entry", 0, "", "", "TWD 42", null, null, null)
        val records = CaptureStoreTest.MemoryRecords()
        records.rows[row.id] = row
        val store = CaptureStore(temporary.newFolder(), records) {}
        val original = compare(listOf(row), Template.Offer)
        val snapshot = ComparisonExport(listOf(row), original, emptySet())

        // Exercise deletion, trash, exclusion, a privacy change, and changed evidence.
        // The last row still contains the original fact, but the added amount makes it ambiguous.
        val changed = listOf(null, row.copy(trashed = true), row.copy(excluded = true),
            row.copy(review = """{"zone":"private"}""", excluded = true),
            row.copy(text = "TWD 42 or TWD 68"))
        for (current in changed) {
            if (current == null) records.rows.remove(row.id) else records.rows[row.id] = current
            var opened = false
            val result = runCatching {
                store.writeComparison(snapshot) {
                    opened = true
                    ByteArrayOutputStream()
                }
            }
            assertTrue(result.exceptionOrNull() is IllegalStateException)
            assertFalse(opened)
        }
    }

    @Test fun currentEvidenceExportsSourceAndSpanWithoutChangingCapture() = runBlocking {
        val row = Capture("offer", "text", "entry", 0, "", "", "Quote: TWD 42", null, null, null)
        val records = CaptureStoreTest.MemoryRecords()
        records.rows[row.id] = row
        val store = CaptureStore(temporary.newFolder(), records) {}
        val table = compare(listOf(row), Template.Offer)

        val output = ByteArrayOutputStream()
        store.writeComparison(ComparisonExport(listOf(row), table, emptySet())) { output }
        assertTrue(output.toString(Charsets.UTF_8).contains("\"offer\",\"TWD 42\",\"7..12\""))

        val ignored = ByteArrayOutputStream()
        store.writeComparison(ComparisonExport(listOf(row), table, setOf(table.single().first()))) { ignored }
        assertTrue(ignored.toString(Charsets.UTF_8).contains("\"offer\",\"\",\"\""))
        assertFalse(ignored.toString(Charsets.UTF_8).contains("TWD 42"))
        assertEquals(row, records.rows[row.id])
    }
}
