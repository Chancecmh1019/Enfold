package com.enfold.studio

import java.time.LocalDate
import java.time.LocalTime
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

internal data class ProposedDate(val date: LocalDate?, val time: LocalTime?, val span: IntRange?)
internal object LocaleParser {
    private val dates = Regex("""(?<![0-9])(?:(民國)?(\d{3,4})[年./-](\d{1,2})[月./-](\d{1,2})日?(?!\d)|今天|明天|後天|\btoday\b|\btomorrow\b)""", RegexOption.IGNORE_CASE)
    private val times = Regex("""(?<![\d:])(?:(上午|下午)\s*)?(\d{1,2}):([0-5]\d)(?![\d:])""")
    fun parse(text: String, reference: LocalDate): ProposedDate {
        val hit = dates.findAll(text).singleOrNull() ?: return ProposedDate(null, null, null)
        val (era, year, month, day) = hit.destructured
        val date = runCatching {
            when (hit.value.lowercase()) {
                "今天", "today" -> reference
                "明天", "tomorrow" -> reference.plusDays(1)
                "後天" -> reference.plusDays(2)
                else -> {
                    require(year.length == 4 || era.isNotEmpty() || hit.value.contains('年'))
                    val y = year.toInt() + if (era.isNotEmpty() || year.length == 3) 1911 else 0
                    LocalDate.of(y, month.toInt(), day.toInt())
                }
            }
        }.getOrNull()
        val time = times.findAll(text).singleOrNull()?.let { m ->
            val (period, hour, minute) = m.destructured
            val h = hour.toInt()
            if (period.isNotEmpty() && h !in 1..12 || Regex("""(?i)^\s*(am|pm)\b""").containsMatchIn(text.substring(m.range.last+1))) null
            else runCatching { LocalTime.of(when (period) {
                "下午" -> h % 12 + 12
                "上午" -> h % 12
                else -> h
            }, minute.toInt()) }.getOrNull()
        }
        return ProposedDate(date, time, hit.range)
    }
}

internal fun Capture.transcript(): String? = if (mime == "audio/wav") reviewData(review).let {
    it.optString("transcript", it.optString("asr")).takeIf(String::isNotBlank)
} else null
internal fun Capture.evidence() = text ?: searchableOcr() ?: transcript().orEmpty()
internal fun Capture.proposal(zone: ZoneId = ZoneId.systemDefault()) =
    LocaleParser.parse(evidence(), Instant.ofEpochMilli(created).atZone(zone).toLocalDate())

internal fun Capture.expired(today: LocalDate = LocalDate.now()): Boolean =
    runCatching { LocalDate.parse(reviewData(review).optString("expires")).isBefore(today) }.getOrDefault(false)
