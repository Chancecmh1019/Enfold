package com.enfold.studio

import com.enfold.studio.roadmap.automation.Choice
import com.enfold.studio.roadmap.automation.Reason
import com.enfold.studio.roadmap.automation.Signal
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.json.JSONObject

class LiveOfflineReviewTest {
    @get:Rule val tmp = TemporaryFolder()
    private val today = LocalDate.parse("2027-03-10")
    private fun store() = CaptureStoreTest.MemoryRecords().let { it to CaptureStore(tmp.newFolder(), it) {} }

    @Test fun reviewedCollectionChangeAndReceiptShareOneDurableTransaction() = runBlocking {
        val (db, store) = store()
        store.capture(listOf(CaptureInput("text", "entry", text = "Keep this original")))
        val row = db.rows.values.single()
        val id = store.createCollection("Proof")
        val test = requireNotNull(store.previewCollectionRule(row.id, id, Signal.Saved, true, today))
        assertEquals(Reason.TestOnly, store.decideCollectionRule(test, Choice.Confirm, today))
        assertTrue(store.library().items.isEmpty())
        val preview = requireNotNull(store.previewCollectionRule(row.id, id, Signal.Saved, false, today))
        assertEquals(Reason.Confirmed, store.decideCollectionRule(preview, Choice.Confirm, today))
        assertEquals(listOf(CollectionItem(id, row.id)), store.library().items)
        assertEquals("Keep this original", db.find(row.id)?.text)
        // Neither going through the ViewModel again nor an undone membership erases the receipt.
        store.setCollectionItem(id, row.id, false)
        assertEquals(Reason.Duplicate, store.decideCollectionRule(preview, Choice.Confirm, today))
        assertTrue(store.library().items.isEmpty())
        assertEquals(1, store.reviewAudit(row.id, 0, 16).size)
    }

    @Test fun revokedOrChangedSourcesCannotApplyAFrozenPreview() = runBlocking {
        val (db, store) = store()
        store.capture(listOf(CaptureInput("text", "entry", text = "Original")))
        val row = db.rows.values.single()
        val id = store.createCollection("Review")
        val shown = requireNotNull(store.previewCollectionRule(row.id, id, Signal.Saved, false, today))
        store.renameCollection(id, "Renamed")
        assertEquals(Reason.Changed, store.decideCollectionRule(shown, Choice.Confirm, today))
        val next = requireNotNull(store.previewCollectionRule(row.id, id, Signal.Saved, false, today))
        db.writeReview(row.id, JSONObject().put("zone", "private").toString(), false)
        assertEquals(Reason.Unavailable, store.decideCollectionRule(next, Choice.Confirm, today))
        assertTrue(store.library().items.isEmpty())
        assertTrue(store.reviewAudit(row.id, 0, 16).isEmpty())
    }

    @Test fun organizerPromptReferencesRequireExplicitSourceAndCurrentConsent() = runBlocking {
        val (db, store) = store()
        store.capture(listOf(
            CaptureInput("text", "entry", text = "校務登記報名事項"),
            CaptureInput("text", "share", text = "校務登記報名截止"),
        ))
        val subject = db.rows.values.first { it.source == "entry" }
        val reference = db.rows.values.first { it.source == "share" }
        db.writeReview(reference.id, JSONObject().put("pin", true).toString(), false)
        val settings = OrganizerMemory(enabled = true, referencePinned = true)
        val consented = settings.copy(referenceSources = setOf(MemorySource.Shared))
        suspend fun titles(memory: OrganizerMemory) =
            organizationContextFor(store, memory, subject, subject.text.orEmpty(), false).relatedTitles
        assertTrue(titles(settings).isEmpty())
        assertEquals(listOf(reference.title), titles(consented))
        assertTrue(titles(consented.copy(referenceSources = setOf(MemorySource.Entered))).isEmpty())
        db.writeReview(reference.id, JSONObject().put("pin", true).put("zone", "private").toString(), false)
        assertTrue(titles(consented).isEmpty())
    }
}
