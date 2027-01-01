package com.enfold.studio

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LexicalEvidenceTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun capture(id: String = "capture", text: String? = null) =
        Capture(id, "text", "entry", 1, "metadata only", "", text, null, null, null)

    @Test fun rawAndCorrectedSourcesHaveSeparateExactRevisionsAndUtf16Offsets() = runBlocking {
        val text = "前𠮷\r\n台北"
        val row = capture(text = text).copy(ocrText = "台北原稿", ocrCorrection = "手改台北",
            voiceAsset = "voice-id", review = """{"asr":"台北舊音","transcript":"說到台北"}""")
        val hits = LexicalEvidence.search(listOf(row), "台北") { error("Unexpected asset read") }.single().hits
        assertEquals(listOf(EvidenceLane.Original, EvidenceLane.Ocr, EvidenceLane.OcrCorrection,
            EvidenceLane.Speech, EvidenceLane.SpeechCorrection), hits.map(EvidenceHit::lane))
        val raw = hits.first()
        assertEquals(5, raw.start)
        assertEquals(7, raw.endExclusive)
        assertEquals(text.substring(raw.start, raw.endExclusive), raw.quote)
        assertEquals(5, hits.map(EvidenceHit::revision).toSet().size)
        assertTrue(hits.all { it.revision.length == 64 && it.quote == "台北" })
        val corrected = LexicalEvidence.search(listOf(row.copy(ocrCorrection = "新手改台北")), "台北") { error("Unexpected asset read") }
            .single().hits.first { it.lane == EvidenceLane.OcrCorrection }
        assertNotEquals(hits[2].revision, corrected.revision)
    }

    @Test fun privateExcludedTrashedAndMalformedRecordsAreNotRead() = runBlocking {
        val row = capture().copy(kind = "file", mime = "text/plain", name = "captured-text.txt", asset = "asset")
        val protectedRows = listOf(row.copy(review = """{"zone":"private"}"""), row.copy(excluded = true),
            row.copy(trashed = true), row.copy(review = "invalid"))
        assertTrue(LexicalEvidence.search(protectedRows, "needle") { error("Protected original was opened") }.isEmpty())
        assertTrue(LexicalEvidence.search(listOf(capture()), "metadata") { error("Unexpected read") }.isEmpty())
    }

    @Test fun storedTextAttachmentMatchesAcrossReadBoundaryAndAfterReviewChanges() = runBlocking {
        val root = temporary.newFolder()
        val records = CaptureStoreTest.MemoryRecords()
        val store = CaptureStore(root, records) {}
        val original = "𠮷".repeat(4095) + "台北市" + "後".repeat(MAX_TEXT)
        store.capture(listOf(CaptureInput("text", "entry", text = original)))
        val row = store.list(false, "").single()
        assertTrue(row.isTextAttachment())
        val hit = LexicalEvidence.search(store.list(false, ""), "台北市", store::asset).single().hits.single()
        assertEquals(EvidenceLane.Attachment, hit.lane)
        assertEquals(row.asset, hit.revision)
        assertEquals(8190, hit.start)
        assertEquals(8193, hit.endExclusive)
        assertEquals(original.substring(hit.start, hit.endExclusive), hit.quote)
        records.writeReview(row.id, """{"zone":"private"}""", false)
        assertTrue(LexicalEvidence.search(store.list(false, ""), "台北市", store::asset).isEmpty())
    }
}
