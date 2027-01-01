package com.enfold.studio

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class EvidenceLane(val label: Int) {
    Original(R.string.evidence_original), Attachment(R.string.evidence_attachment),
    Ocr(R.string.evidence_ocr), OcrCorrection(R.string.evidence_ocr_correction),
    Speech(R.string.evidence_speech), SpeechCorrection(R.string.evidence_speech_correction),
}

internal data class EvidenceHit(
    val lane: EvidenceLane, val revision: String,
    val start: Int, val endExclusive: Int, val quote: String,
)

internal data class EvidenceMatch(val capture: Capture, val hits: List<EvidenceHit>)

internal object LexicalEvidence {
    const val maxQuery = 256

    /** Raw offsets are half-open UTF-16 indexes, never indexes into case-folded text. */
    suspend fun search(rows: List<Capture>, query: String, asset: (String) -> File): List<EvidenceMatch> {
        val term = query.trim()
        if (term.isEmpty() || term.length > maxQuery) return emptyList()
        val context = currentCoroutineContext()
        return buildList {
            for (row in rows) {
                context.ensureActive()
                if (row.trashed || row.excluded) continue
                val review = runCatching { reviewData(row.review) }.getOrNull() ?: continue
                if (review.optString("zone") == "private") continue
                val hits = buildList {
                    fun addLane(lane: EvidenceLane, value: String?) {
                        if (value.isNullOrEmpty()) return
                        val start = value.indexOf(term, ignoreCase = true)
                        if (start < 0) return
                        val end = start + term.length
                        val revision = MessageDigest.getInstance("SHA-256").digest(value.encodeToByteArray()).hex()
                        add(EvidenceHit(lane, revision, start, end, value.substring(start, end)))
                    }
                    addLane(EvidenceLane.Original, row.text)
                    addLane(EvidenceLane.Ocr, row.ocrText)
                    addLane(EvidenceLane.OcrCorrection, row.ocrCorrection)
                    if (row.voiceSource() != null) {
                        addLane(EvidenceLane.Speech, review.opt("asr") as? String)
                        addLane(EvidenceLane.SpeechCorrection, review.opt("transcript") as? String)
                    }
                    if (row.isTextAttachment()) {
                        row.asset?.let { hash -> streamMatch(asset(hash), term, hash)?.let { add(it) } }
                    }
                }
                if (hits.isNotEmpty()) add(EvidenceMatch(row, hits))
            }
        }
    }

    /** Stream large originals, retaining only enough text for matches that cross a buffer boundary. */
    private suspend fun streamMatch(file: File, term: String, revision: String): EvidenceHit? {
        return try {
            val context = currentCoroutineContext()
            file.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(8192)
                var tail = ""
                var offset = 0
                while (true) {
                    context.ensureActive()
                    val count = reader.read(buffer)
                    if (count < 0) break
                    val window = tail + buffer.concatToString(0, count)
                    val start = window.indexOf(term, ignoreCase = true)
                    if (start >= 0) {
                        val end = start + term.length
                        return EvidenceHit(EvidenceLane.Attachment, revision, offset - tail.length + start,
                            offset - tail.length + end, window.substring(start, end))
                    }
                    offset += count
                    tail = window.takeLast(term.length - 1)
                }
            }
            null
        } catch (_: IOException) {
            null
        }
    }
}
