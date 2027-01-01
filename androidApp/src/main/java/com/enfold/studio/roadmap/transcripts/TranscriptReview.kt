package com.enfold.studio.roadmap.transcripts

import com.enfold.studio.Capture
import com.enfold.studio.MAX_TEXT
import com.enfold.studio.allowsTranscription
import com.enfold.studio.reviewData

internal data class TimedQuote(val fromMs: Long, val untilMs: Long, val start: Int, val end: Int)
internal data class Revision(val text: String, val recordedAt: Long?, val human: Boolean)

private val segment = Regex("""(?m)^\[(\d{1,10})–(\d{1,10}) ms] ([^\r\n]+)""")

/** Return no inferred timing for free-form human revisions or unparseable engine output. */
internal fun timedQuotes(raw: String, durationMs: Long): List<TimedQuote>? {
    if (durationMs <= 0 || raw.isBlank() || raw.length > MAX_TEXT) return null
    val result = mutableListOf<TimedQuote>()
    var cursor = 0
    var lastEnd = 0L
    for (match in segment.findAll(raw)) {
        if (raw.substring(cursor, match.range.first).isNotBlank()) return null
        val start = match.groupValues[1].toLong()
        val end = match.groupValues[2].toLong()
        val quote = match.groups[3] ?: return null
        if (quote.value.isBlank() || start < lastEnd || end <= start || end > durationMs) return null
        result.add(TimedQuote(start, end, quote.range.first, quote.range.last + 1))
        cursor = match.range.last + 1
        lastEnd = end
    }
    return result.takeIf { it.isNotEmpty() && raw.substring(cursor).isBlank() }
}

private data class VoiceSource(
    val id: String, val asset: String, val raw: String, val model: String, val correction: String?, val zone: String,
)

private fun source(row: Capture?): VoiceSource? = runCatching {
    if (row == null || !row.allowsTranscription()) return null
    val data = reviewData(row.review)
    val raw = data.opt("asr") as? String ?: return null
    if (raw.isBlank() || raw.length > MAX_TEXT) return null
    val correction = if (data.has("transcript")) data.opt("transcript") as? String ?: return null else null
    VoiceSource(row.id, requireNotNull(row.voiceSource()), raw, data.optString("asrModel"), correction,
        data.optString("zone", "personal"))
}.getOrNull()

/** One foreground review session. Serialization belongs to the capture transaction owner. */
internal class TranscriptReview private constructor(
    private val expected: VoiceSource, private val entries: List<Revision>,
) {
    companion object {
        fun open(row: Capture): TranscriptReview? {
            val expected = source(row) ?: return null
            return TranscriptReview(expected, buildList {
                add(Revision(expected.raw, null, false))
                expected.correction?.let { add(Revision(it, null, true)) }
            })
        }
    }

    fun history(live: Capture?): List<Revision>? = if (source(live) == expected) entries.toList() else null

    fun edit(live: Capture?, text: String, at: Long): TranscriptReview? {
        if (source(live) != expected || text.isBlank() || text.length > MAX_TEXT || text == entries.last().text ||
            at < 0 || at < (entries.last().recordedAt ?: 0) || entries.size >= 64) return null
        return TranscriptReview(expected, entries + Revision(text, at, true))
    }
}
