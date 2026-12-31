package com.enfold.studio

import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HistoryIntegrityTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun repeatedLongCorrectionsDoNotConsumePrivacyMetadataBudget() = runBlocking {
        val (records, store) = fixture()
        store.capture(listOf(CaptureInput("image", "photo", name = "original.png", mime = "image/png") {
            "immutable image payload".byteInputStream()
        }))
        val row = records.rows.values.single()
        store.completeOcr(row.id, checkNotNull(row.ocrTicket), "Original OCR")
        repeat(50) { session ->
            val key = UUID.randomUUID().toString()
            repeat(10) { edit ->
                val revision = session * 10 + edit
                store.correctOcr(row.id, revision.toString().padEnd(10_000, 'a'), key)
            }
        }
        val prior = store.ocrVersions(row.id, 0, 64)
        assertEquals(50, prior.size)
        assertEquals("Original OCR", prior.last().text)
        assertEquals("489".padEnd(10_000, 'a'), prior.first().text)
        store.queueOcr(row.id)
        store.completeOcr(row.id, checkNotNull(records.rows.getValue(row.id).ocrTicket), "z".repeat(MAX_OCR))
        assertEquals(MAX_OCR, records.rows.getValue(row.id).ocrText?.length)
        assertEquals(51, store.ocrVersions(row.id, 0, 64).size)
        val current = records.rows.getValue(row.id)
        assertEquals("499".padEnd(10_000, 'a'), current.ocrCorrection)
        store.saveReview(current, """{"zone":"private"}""", true)
        assertTrue(records.rows.getValue(row.id).excluded)
        assertEquals("immutable image payload", store.asset(checkNotNull(row.asset)).readText())
        val backup = ByteArrayOutputStream().also { store.export(it) }.toByteArray()
        val (restored, destination) = fixture()
        assertEquals(ImportResult(1, 0), destination.import(backup.inputStream()))
        assertEquals(current.ocrCorrection, restored.rows.getValue(row.id).ocrCorrection)
        assertEquals(store.ocrVersions(row.id, 0, 64), destination.ocrVersions(row.id, 0, 64))
        assertEquals(ImportResult(0, 1), destination.import(backup.inputStream()))
        assertEquals(51, destination.ocrVersions(row.id, 0, 64).size)
    }

    @Test fun addingAnAuditEntryAtTheOldLimitDoesNotBlockPrivacy() = runBlocking {
        val (records, store) = fixture()
        store.capture(listOf(CaptureInput("text", "entry", text = "Original")))
        val row = records.rows.values.single()
        val audit = JSONArray()
        val entry = JSONObject().put("decision", "confirmed").put("at", "2026-12-31T09:00:00Z")
            .put("destination", "calendar-insert")
        val review = JSONObject().put("zone", "personal").put("audit", audit)
        val entrySize = entry.toString().length + 1
        repeat((MAX_REVIEW - review.toString().length) / entrySize) { audit.put(entry) }
        val originalCount = audit.length()
        store.saveReview(row, review.toString(), false)
        val current = records.rows.getValue(row.id)
        val next = JSONObject(current.review).put("zone", "private")
            .put("audit", JSONArray().put(entry))
        store.saveReview(current, next.toString(), true)
        assertTrue(records.rows.getValue(row.id).excluded)
        assertEquals(originalCount + 1L, records.lastReviewAuditPosition(row.id))
        val backup = ByteArrayOutputStream().also { store.export(it) }.toByteArray()
        val (restored, destination) = fixture()
        assertEquals(ImportResult(1, 0), destination.import(backup.inputStream()))
        assertEquals(originalCount + 1L, restored.lastReviewAuditPosition(row.id))
        assertEquals(entry.toString(), destination.reviewAudit(row.id, originalCount, 1).single().payload)
    }

    @Test fun legacyZipFourRestoresEveryOcrAndAuditEntry() = runBlocking {
        val id = UUID.randomUUID().toString()
        val asset = "immutable original".toByteArray()
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(asset).hex()
        val ocr = JSONArray()
        val audit = JSONArray()
        repeat(75) { n ->
            ocr.put(JSONObject().put("text", "Previous capture text $n").put("manual", true)
                .put("time", "2026-12-31T09:00:00Z"))
            audit.put(JSONObject().put("decision", "confirmed").put("previous", n))
        }
        val metadata = JSONObject().put("zone", "private").put("versions", ocr).put("audit", audit)
        val row = JSONObject("""{"id":"$id","kind":"image","source":"photo","created":1,"title":"Original","note":"","text":null,"asset":"$hash","name":"image.png","mime":"image/png","trashed":false,"ocrText":"raw","ocrCorrection":"corrected","excluded":true}""")
            .put("review", metadata.toString())
        val backup = ByteArrayOutputStream()
        ZipOutputStream(backup).use { zip ->
            for ((name, content) in listOf(
                "manifest.json" to """{"schemaVersion":4,"recordCount":1}""".toByteArray(),
                "records.jsonl" to row.toString().toByteArray(),
                "collections.jsonl" to byteArrayOf(),
                "collection-items.jsonl" to byteArrayOf(),
                "assets/$hash" to asset,
            )) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
        val (records, store) = fixture()
        assertEquals(ImportResult(1, 0), store.import(backup.toByteArray().inputStream()))
        assertEquals(75L, records.lastReviewAuditPosition(id))
        assertEquals(75L, records.lastOcrVersionPosition(id))
        assertEquals("Previous capture text 0", store.ocrVersions(id, 74, 1).single().text)
        assertEquals(0, JSONObject(store.reviewAudit(id, 74, 1).single().payload).getInt("previous"))
        assertEquals("""{"zone":"private"}""", records.rows.getValue(id).review)
        assertEquals("corrected", records.rows.getValue(id).ocrCorrection)
        assertEquals("immutable original", store.asset(hash).readText())
    }

    @Test fun exactCalendarHistoryLookupIncludesOffSearchItemsButNotPrivateItems() = runBlocking {
        val (records, store) = fixture()
        store.capture(listOf(CaptureInput("text", "entry", text = "An active capture"),
            CaptureInput("text", "entry", text = "Search-visible capture")))
        val active = records.rows.values.first { it.text == "An active capture" }
        val event = JSONArray(listOf("meeting", "2027-01-15", "15:00", "false", "false", "Asia/Taipei"))
        val audit = JSONArray().put(JSONObject().put("decision", "confirmed")
            .put("destination", "calendar-insert").put("event", event))
        store.saveReview(active, JSONObject().put("audit", audit).toString(), false)
        assertTrue(store.list(false, "Search-visible").none { it.id == active.id })
        assertTrue(store.hasCalendarHandoff(event.toString()))
        val differentZone = JSONArray(event.toString()).put(5, "UTC")
        assertTrue(!store.hasCalendarHandoff(differentZone.toString()))
        store.saveReview(records.rows.getValue(active.id), """{"zone":"private"}""", true)
        assertTrue(!store.hasCalendarHandoff(event.toString()))
        assertEquals(1L, records.lastReviewAuditPosition(active.id))
    }

    @Test fun reviewWritesPreserveVoiceFieldsUpdatedSinceEditorOpened() = runBlocking {
        val (records, store) = fixture()
        store.capture(listOf(CaptureInput("file", "entry", name = "voice.wav", mime = "audio/wav") {
            "fixture".byteInputStream()
        }))
        val previous = records.rows.values.single()
        records.writeReview(previous.id, """{"asr":"raw","asrModel":"model","transcript":"edited"}""", false)
        store.saveReview(previous, """{"zone":"private"}""", true)
        val saved = reviewData(records.rows.getValue(previous.id).review)
        assertEquals("private", saved.getString("zone"))
        assertEquals("raw", saved.getString("asr"))
        assertEquals("model", saved.getString("asrModel"))
        assertEquals("edited", saved.getString("transcript"))
    }

    private fun fixture(): Pair<CaptureStoreTest.MemoryRecords, CaptureStore> {
        val records = CaptureStoreTest.MemoryRecords()
        return records to CaptureStore(temporary.newFolder(), records) {}
    }
}
