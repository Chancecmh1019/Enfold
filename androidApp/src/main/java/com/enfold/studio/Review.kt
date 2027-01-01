package com.enfold.studio

import com.enfold.studio.roadmap.transcripts.timedQuotes
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant
import org.json.JSONObject

internal const val MAX_REVIEW = 262144
internal fun reviewData(raw: String): JSONObject {
    require(raw.length <= MAX_REVIEW)
    val obj = JSONObject(raw)
    require(obj.optString("zone", "personal") in setOf("personal", "work", "private"))
    require(obj.optString("state", "") in setOf("", "draft", "rejected", "confirmed"))
    return obj
}

internal fun Capture.transcript(): String? = if (voiceSource() != null) reviewData(review).let { data ->
    val reviewed = data.opt("transcript") as? String
    if (reviewed != null) reviewed.takeIf(String::isNotBlank)
    else data.optString("asr").takeIf(String::isNotBlank)?.let { raw ->
        // Playback coordinates are evidence metadata, not words to search or turn into events.
        timedQuotes(raw, Long.MAX_VALUE)?.joinToString("\n") { raw.substring(it.start, it.end) } ?: raw
    }
} else null
internal fun Capture.evidence() = text ?: searchableOcr() ?: transcript().orEmpty()
internal fun Capture.proposal(zone: ZoneId = ZoneId.systemDefault()) =
    LocaleParser.parse(evidence(), Instant.ofEpochMilli(created).atZone(zone).toLocalDate())

internal fun Capture.expired(today: LocalDate = LocalDate.now()): Boolean =
    runCatching { LocalDate.parse(reviewData(review).optString("expires")).isBefore(today) }.getOrDefault(false)
