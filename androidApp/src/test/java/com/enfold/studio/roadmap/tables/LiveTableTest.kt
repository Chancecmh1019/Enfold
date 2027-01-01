package com.enfold.studio.roadmap.tables

import com.enfold.studio.Capture
import com.enfold.studio.CaptureStore
import com.enfold.studio.CaptureStoreTest
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LiveTableTest {
    @get:Rule val temporary = TemporaryFolder()
    private val original = Capture("table-test", "image", "share", 0L, "", "", null, null, null, null,
        ocrText = "商家：𠮷屋\n總計：NT$26", ocrCorrection = "商家：𠮷屋\n總計：NT$28")
    private val key = TableKey(original.id, Lane.OcrCorrection, Template.Expense)

    @Test fun savedReviewReloadsWithExactEvidenceAndDistinctUserCorrection() = runBlocking {
        val records = CaptureStoreTest.MemoryRecords().also { it.rows[original.id] = original }
        val root = temporary.newFolder()
        val store = CaptureStore(root, records) {}
        val session = store.loadTable(key)!!
        val amount = session.row.cells.single { it.field == Field.Total }.citation!!
        assertEquals("NT$28", store.resolveTableCitation(amount))
        val review = session.row.accept(Field.Total).edit(Field.Vendor, "Reviewed vendor")
        val saved = store.saveTable(session, review)
        val restarted = CaptureStore(root, records) {}
        val restored = restarted.loadTable(key)!!
        assertEquals(saved.revision, restored.revision)
        assertEquals(review.cells, restored.row.cells)
        for (format in Format.entries) {
            val out = ByteArrayOutputStream()
            restarted.exportTable(restored, format) { out }
            assertTrue(out.toString("UTF-8").contains("Reviewed vendor"))
            assertTrue(out.toString("UTF-8").contains("NT$28"))
        }
        assertEquals(original, records.rows[original.id])
    }

    @Test fun changedOrPrivateSourcesNeverOpenExportDestinationAndOldEditorCannotOverwrite() = runBlocking {
        val records = CaptureStoreTest.MemoryRecords().also { it.rows[original.id] = original }
        val store = CaptureStore(temporary.newFolder(), records) {}
        val first = store.loadTable(key)!!
        val reviewed = first.row.accept(Field.Total).accept(Field.Vendor)
        val saved = store.saveTable(first, reviewed)
        assertTrue(runCatching { store.saveTable(first, reviewed) }.exceptionOrNull() is TableConflict)
        for (changed in listOf(original.copy(ocrCorrection = original.ocrCorrection + "!"),
            original.copy(review = """{"zone":"private"}"""), original.copy(trashed = true),
            original.copy(excluded = true))) {
            records.rows[original.id] = changed
            var opened = false
            val error = runCatching {
                store.exportTable(saved, Format.Csv) { opened = true; ByteArrayOutputStream() }
            }.exceptionOrNull()
            assertTrue(error is TableConflict)
            assertFalse(opened)
        }
    }

    @Test fun deletingCaptureAlsoRemovesItsSavedReview() = runBlocking {
        val records = CaptureStoreTest.MemoryRecords().also { it.rows[original.id] = original }
        val store = CaptureStore(temporary.newFolder(), records) {}
        val first = store.loadTable(key)!!
        store.saveTable(first, first.row.accept(Field.Total).accept(Field.Vendor))
        store.destroy(original.id)
        records.rows[original.id] = original
        assertNull(store.loadTable(key)!!.revision)
    }
}
