package com.enfold.studio.roadmap.retrieval

import com.enfold.studio.Capture
import com.enfold.studio.reviewData
import com.enfold.studio.shared.SearchText
import java.time.LocalDate

internal enum class Scope { Personal, Work }
internal enum class Evidence { Original, Ocr, OcrCorrection, Asr, TranscriptCorrection }
internal enum class Reason { ExactPhrase, AllTerms }
internal data class Match(val start: Int, val end: Int, val quote: String)
internal data class LexicalHit(
    val id: String, val lane: Evidence, val matches: List<Match>, val reason: Reason, val created: Long,
) {
    val width = matches.maxOf { it.end } - matches.minOf { it.start }
}

private val order = compareBy<LexicalHit> { it.reason }.thenBy { it.width }
    .thenByDescending { it.created }.thenByDescending { it.id }.thenBy { it.lane }

private fun Capture.sources(scope: Scope, today: LocalDate): List<Pair<Evidence, String>> {
    if (trashed || excluded || id.isBlank()) return emptyList()
    val data = runCatching { reviewData(review) }.getOrNull() ?: return emptyList()
    if (data.optString("zone", "personal") != scope.name.lowercase()) return emptyList()
    val expiry = data.optString("expires")
    if (expiry.isNotEmpty() && runCatching { LocalDate.parse(expiry) >= today }.getOrDefault(false).not()) {
        return emptyList()
    }
    return buildList {
        text?.let { add(Evidence.Original to it) }
        searchableOcr()?.let { add((if (ocrCorrection == null) Evidence.Ocr else Evidence.OcrCorrection) to it) }
        if (voiceSource() != null) {
            val corrected = data.has("transcript")
            val value = data.opt(if (corrected) "transcript" else "asr") as? String
            if (value != null) add((if (corrected) Evidence.TranscriptCorrection else Evidence.Asr) to value)
        }
    }
}

private fun String.findTerm(term: String): Match? {
    val offset = indexOf(term, ignoreCase = true)
    if (offset < 0) return null
    val end = offset + term.length
    return Match(offset, end, substring(offset, end))
}

/** All returned offsets refer to this snapshot. Replace results on every revision. */
internal fun retrieve(rows: List<Capture>, scope: Scope, today: LocalDate, query: String): List<LexicalHit> {
    if (rows.size > 128 || query.length !in 1..128 || query.isBlank()) return emptyList()
    if (rows.distinctBy { it.id }.size != rows.size) return emptyList()
    val phrase = query.trim()
    val terms = phrase.split(Regex("""\s+""")).distinctBy(SearchText::normalize)
    if (terms.size > 8 || terms.any { it.encodeToByteArray().decodeToString() != it }) return emptyList()
    return rows.mapNotNull { row ->
        row.sources(scope, today).mapNotNull source@{ (lane, text) ->
            if (text.length > 8192) return@source null
            val literal = text.findTerm(phrase)
            val matches = if (literal != null) listOf(literal)
                else terms.map { text.findTerm(it) ?: return@source null }
            LexicalHit(row.id, lane, matches, if (literal != null) Reason.ExactPhrase else Reason.AllTerms, row.created)
        }.minWithOrNull(order)
    }.sortedWith(order).take(5)
}
