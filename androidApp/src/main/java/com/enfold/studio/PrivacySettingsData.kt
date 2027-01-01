package com.enfold.studio

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

internal enum class PrivacyReason { Private, Excluded, SharedExcerpt, Expired }

internal fun Capture.privacyReasons(today: LocalDate): Set<PrivacyReason> {
    if (trashed) return emptySet()
    val data = runCatching { reviewData(review) }.getOrNull()
    return buildSet {
        val privateZone = data?.optString("zone") == "private"
        if (privateZone) add(PrivacyReason.Private)
        else if (excluded) add(PrivacyReason.Excluded)
        if (!privateZone && !excluded && data?.optBoolean("mcp") == true) add(PrivacyReason.SharedExcerpt)
        if (expired(today)) add(PrivacyReason.Expired)
    }
}

internal fun List<Capture>.privacyMatches(query: String, today: LocalDate): List<Capture> {
    val needle = query.trim().lowercase(Locale.ROOT)
    return filter { row ->
        !row.trashed && if (needle.isEmpty()) row.privacyReasons(today).isNotEmpty()
        else row.title.lowercase(Locale.ROOT).contains(needle) ||
            row.name.orEmpty().lowercase(Locale.ROOT).contains(needle)
    }
}

internal fun expiryPickerMillis(raw: String): Long? = runCatching {
    LocalDate.parse(raw).takeIf { it.year in 1..9999 }
        ?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
}.getOrNull()

internal fun expiryFromPickerMillis(millis: Long): String =
    Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDate().toString()

internal data class PersonalTerm(val text: String, val source: IntRange)

internal fun personalTerms(raw: String): List<PersonalTerm> =
    Regex("[^,，]+").findAll(raw).mapNotNull { match ->
        match.value.trim().takeIf(String::isNotEmpty)?.let { PersonalTerm(it, match.range) }
    }.toList()

internal fun removePersonalTerm(raw: String, term: PersonalTerm): String {
    val span = term.source
    require(span.first >= 0 && span.last < raw.length && raw.substring(span).trim() == term.text)
    return when {
        span.last + 1 < raw.length -> raw.removeRange(span.first, span.last + 2)
        span.first > 0 -> raw.removeRange(span.first - 1, span.last + 1)
        else -> ""
    }
}

internal fun addPersonalTerm(raw: String, entered: String): String {
    val term = entered.trim()
    if (term.isEmpty() || term.any { it == ',' || it == '，' } ||
        personalTerms(raw).any { it.text == term }) return raw
    return if (raw.isEmpty() || raw.endsWith(',') || raw.endsWith('，')) raw + term else "$raw,$term"
}

internal const val PERSONAL_TERMS_LIMIT = 4096

/** A single submitted phrase is staged as one entry in the existing delimiter format. */
internal fun stagePersonalTerm(raw: String, entered: String): String? {
    if (entered.any { it.isISOControl() }) return null
    val next = addPersonalTerm(raw, entered)
    return next.takeIf { it != raw && it.length <= PERSONAL_TERMS_LIMIT &&
        it.encodeToByteArray().decodeToString() == it }
}

internal fun itemPrivacyToken(row: Capture): String {
    val data = reviewData(row.review)
    return org.json.JSONArray().put(row.excluded).put(data.optString("zone", "personal"))
        .put(data.optBoolean("pin")).put(data.optBoolean("mcp")).put(data.optString("expires")).toString()
}
