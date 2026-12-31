package com.enfold.studio

import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VoiceIntegrityTest {
    @get:Rule val temporary = TemporaryFolder()
    private val digest = "a".repeat(64)

    private suspend fun fixture(): Pair<CaptureStoreTest.MemoryRecords, CaptureStore> {
        val records = CaptureStoreTest.MemoryRecords()
        val store = CaptureStore(temporary.newFolder(), records) {}
        store.capture(listOf(CaptureInput("file", "entry", name = "Recording.wav", mime = "audio/wav") {
            byteArrayOf(1, 2).inputStream()
        }))
        return records to store
    }

    @Test fun micLevelUsesSignedLittleEndianSamples() {
        assertEquals(0f, pcm16Peak(byteArrayOf(0, 0), 2))
        assertEquals(0.5f, pcm16Peak(byteArrayOf(0, 64, 0, -64), 4))
        assertEquals(1f, pcm16Peak(byteArrayOf(0, -128), 2))
        assertEquals(0f, pcm16Peak(byteArrayOf(80), 1))
    }

    @Test fun recognitionCompletionKeepsReviewSavedDuringRecognition() = runBlocking {
        val (records, store) = fixture()
        val atStart = records.rows.values.single()
        val hash = requireNotNull(store.transcriptionSource(atStart.id))
        val finish = CompletableDeferred<Unit>()
        val transcribe = async {
            finish.await()
            assertTrue(store.saveRecognition(atStart.id, hash, "Recognized text", digest))
        }
        store.saveReview(atStart, """{"zone":"work","state":"draft"}""", false)
        finish.complete(Unit)
        transcribe.await()

        val current = reviewData(records.rows.values.single().review)
        assertEquals("work", current.getString("zone"))
        assertEquals("draft", current.getString("state"))
        assertEquals("Recognized text", current.getString("asr"))
        assertEquals(digest, current.getString("asrModel"))
        assertEquals(atStart.asset, records.rows.values.single().asset)
    }

    @Test fun savingAnEditedTranscriptKeepsReviewSavedWhileEditing() = runBlocking {
        val (records, store) = fixture()
        val capture = records.rows.values.single()
        assertTrue(store.saveRecognition(capture.id, requireNotNull(capture.asset), "Recognized text", digest))
        val atOpen = records.rows.values.single()
        store.saveReview(atOpen, reviewData(atOpen.review).put("zone", "work").toString(), false)

        assertTrue(store.saveTranscript(capture.id, "Hand-edited text"))

        val current = reviewData(records.rows.values.single().review)
        assertEquals("work", current.getString("zone"))
        assertEquals("Recognized text", current.getString("asr"))
        assertEquals(digest, current.getString("asrModel"))
        assertEquals("Hand-edited text", current.getString("transcript"))
    }

    @Test fun lateRecognitionCannotWriteToTrashedExcludedOrPrivateRows() = runBlocking {
        for (restriction in listOf("trash", "excluded", "private")) {
            val (records, store) = fixture()
            val started = records.rows.values.single()
            val hash = requireNotNull(store.transcriptionSource(started.id))
            when (restriction) {
                "trash" -> store.trash(started.id, true)
                "excluded" -> store.saveReview(started, "{}", true)
                "private" -> store.saveReview(started, """{"zone":"private"}""", true)
            }
            assertNull(restriction, store.transcriptionSource(started.id))
            assertFalse(restriction, store.saveRecognition(started.id, hash, "Stale result", digest))
            assertFalse(restriction, reviewData(records.rows.getValue(started.id).review).has("asr"))
        }
        // Also independently validate the private zone, not just the excluded flag.
        val (records, store) = fixture()
        val row = records.rows.values.single()
        records.writeReview(row.id, """{"zone":"private"}""", false)
        assertFalse(store.saveRecognition(row.id, requireNotNull(row.asset), "Stale result", digest))
    }

    @Test fun retainedOwnerKeepsRecognitionAliveAndTranscriptEditsByCapture() = runBlocking {
        val (records, store) = fixture()
        val row = records.rows.values.single()
        val entered = CompletableDeferred<Unit>()
        val raw = CompletableDeferred<String>()
        val issues = mutableListOf<VoiceIssue>()
        val owner = CoroutineScope(coroutineContext + Job(coroutineContext[Job]))
        val screen = CoroutineScope(coroutineContext + Job(coroutineContext[Job]))
        try {
            val work = VoiceWork(owner, store, { _, _ -> entered.complete(Unit); raw.await() }, issues::add)
            work.start(row.id, File(digest))
            withTimeout(5_000) { entered.await() }

            // Leaving the detail frees its own scope, but not the activity owner's job.
            screen.cancel()
            store.saveReview(row, """{"zone":"work"}""", false)
            raw.complete("Recognized")
            withTimeout(5_000) { work.active.first { row.id !in it } }
            assertTrue(issues.isEmpty())
            assertEquals("Recognized", reviewData(records.rows.getValue(row.id).review).getString("asr"))

            work.edit(row.id, "Unsaved draft")
            val firstScreenDraft = requireNotNull(work.drafts.value[row.id])
            val reviewed = records.rows.getValue(row.id)
            store.saveReview(reviewed, reviewData(reviewed.review).put("state", "draft").toString(), false)
            assertEquals("Unsaved draft", work.drafts.value[row.id]?.text)
            assertTrue(store.saveTranscript(row.id, firstScreenDraft.text))
            work.edit(row.id, "New edits while the save completes")
            work.clearSavedDraft(row.id, firstScreenDraft)
            assertEquals("New edits while the save completes", work.drafts.value[row.id]?.text)
        } finally {
            screen.cancel()
            owner.cancel()
        }
    }
}
