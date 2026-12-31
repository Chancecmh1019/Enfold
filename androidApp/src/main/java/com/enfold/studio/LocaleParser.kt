package com.enfold.studio

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale

internal data class ProposedDate(
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val span: IntRange? = null,
    val requiresYearConfirmation: Boolean = false,
    val ambiguous: Boolean = false,
)

internal object LocaleParser {
    private val flags = RegexOption.IGNORE_CASE
    private val dateTokens = Regex(
        """(?<![0-9a-z_/.-])(?:(?:民國\s*[0-9]{1,3}|[0-9]{3,4})\s*[年./-]\s*[0-9]{1,2}\s*[月./-]\s*[0-9]{1,2}(?:\s*日)?|[0-9]{1,2}\s*月\s*[0-9]{1,2}\s*日|[0-9]{1,2}/[0-9]{1,2})(?![0-9a-z_]|[/.-][0-9])|下(?:週|星期|禮拜)[一二三四五六日天]|大後天|今天|明天|後天|\b(?:today|tomorrow|the day after tomorrow|next (?:monday|tuesday|wednesday|thursday|friday|saturday|sunday))\b""",
        flags,
    )
    private val fullDate = Regex(
        """(?:(民國)\s*)?([0-9]{1,4})\s*(?:年\s*([0-9]{1,2})\s*月\s*([0-9]{1,2})\s*日?|([./-])\s*([0-9]{1,2})\s*\5\s*([0-9]{1,2}))""",
    )
    private val shortDate = Regex("""([0-9]{1,2})(?:\s*月\s*([0-9]{1,2})\s*日|/([0-9]{1,2}))""")
    private val chinesePeriod = "凌晨|清晨|早晨|早上|上午|中午|下午|晚上|晚間|時段不明|未知時段|傍晚|黃昏|午夜|半夜|夜間|夜晚|深夜"
    private val englishPeriod = """(?<![a-z])(?:[a-z]\.?\s*m\.?|noon|midnight|(?:morning|afternoon|evening|night)(?:\s+at)?)(?![a-z])"""
    private val timeTokens = Regex(
        """(?<![0-9:])(?:($chinesePeriod|$englishPeriod)\s*)?([0-9]{1,2})(?::([0-9]{2})|\s*點(?:\s*(半|[0-9]{1,2}\s*分))?)(?![0-9:點])(?:\s*($englishPeriod))?""",
        flags,
    )
    private val sentenceEnd = Regex("""[。；;!！?？\n\r]|[.](?=\s|$)""")
    private val clauseEnd = Regex("""[。；;!！?？,，\n\r]|[.](?=\s|$)""")
    private val dateCue = Regex(
        """(?:日期|訂於|訂在|定於|定在|約在|截止|到期|\b(?:on|date(?: is)?|due(?: on)?))\s*[:=]?\s*$""", flags,
    )
    private val nonCalendar = Regex(
        """(?:版本|版號|分數|分之|比例|比率|配比|長寬比|\b(?:version|release|build|fraction|ratio|score)\b)""", flags,
    )
    private val unitAfterSlash = Regex(
        """^\s*(?:杯|匙|公克|公斤|毫升|\b(?:cups?|tsp|tbsp|ounces?|oz|grams?|kg|liters?|ml)\b)""", flags,
    )
    private val clockJoin = Regex("""\s*(?:(?:at|on|@|於|在)\s*)?""", flags)
    private val weekdays = "一二三四五六日天"

    fun parse(text: String, reference: LocalDate): ProposedDate {
        // Fold only one-to-one characters; evidence spans must still index the original text.
        val source = buildString(text.length) {
            text.forEach { character ->
                append(when (character) {
                    in '０'..'９' -> '0' + (character - '０')
                    '：' -> ':'
                    '／' -> '/'
                    '．' -> '.'
                    '－' -> '-'
                    else -> character
                })
            }
        }
        val clocks = timeTokens.findAll(source)
            .filterNot { (nonCalendar.containsMatchIn(before(source, it)) || nonCalendar.containsMatchIn(after(source, it))) }
            .map { it to parseClock(it) }
            .toList()
        val clockMatches = clocks.map { it.first }
        val dated = dateTokens.findAll(source)
            .filterNot { it.value.any(Char::isDigit) && nonCalendar.containsMatchIn(before(source, it)) }
            .mapNotNull { match -> parseDate(match, source, reference, clockMatches) }
            .toList()
        val distinctDates = dated.map { it.date }.distinct()
        val distinctTimes = clocks.mapNotNull { it.second }.distinct()
        if (distinctDates.size > 1 || distinctTimes.size > 1) return ProposedDate(ambiguous = true)
        // Prefer a date whose year was written or unambiguously resolved over the same inferred date.
        val date = dated.firstOrNull { !it.requiresYearConfirmation } ?: dated.firstOrNull()
        val time = distinctTimes.singleOrNull()?.takeUnless {
            clocks.any { (token, value) ->
                value == null || date?.span?.let { span -> nearbyGap(source, span, token.range, 64)?.let(sentenceEnd::containsMatchIn) != false } == true
            }
        }
        return date?.copy(time = time) ?: ProposedDate(time = time)
    }

    private fun parseDate(
        match: MatchResult, text: String, reference: LocalDate, clocks: List<MatchResult>,
    ): ProposedDate? {
        val token = match.value
        val lower = token.lowercase(Locale.ROOT)
        val relative = when (lower) {
            "今天", "today" -> reference
            "明天", "tomorrow" -> reference.plusDays(1)
            "後天", "the day after tomorrow" -> reference.plusDays(2)
            "大後天" -> reference.plusDays(3)
            else -> nextWeek(token, reference)
        }
        if (relative != null) return ProposedDate(relative, span = match.range)
        fullDate.matchEntire(token)?.let { fields ->
            val groups = fields.groupValues
            val rawYear = groups[2].toInt()
            val offset = if (groups[1].isNotEmpty() || groups[2].length == 3) 1911 else 0
            val date = if (rawYear > 0) safeDate(
                rawYear + offset, groups[3].ifEmpty { groups[6] }.toInt(), groups[4].ifEmpty { groups[7] }.toInt(),
            ) else null
            return date?.let { ProposedDate(it, span = match.range) }
        }
        val short = shortDate.matchEntire(token) ?: return null
        if ('/' in token) {
            val nearbyClock = hasAdjacentClock(text, match, clocks)
            val suffix = text.substring(match.range.last + 1, (match.range.last + 33).coerceAtMost(text.length))
            // A bare slash is indistinguishable from a fraction; require a clear date cue.
            if ((!nearbyClock && !dateCue.containsMatchIn(before(text, match))) || unitAfterSlash.containsMatchIn(suffix)) return null
        }
        val month = short.groupValues[1].toInt()
        val day = short.groupValues[2].ifEmpty { short.groupValues[3] }.toInt()
        return safeDate(reference.year, month, day)?.let {
            ProposedDate(it, span = match.range, requiresYearConfirmation = true)
        }
    }

    private fun nextWeek(token: String, reference: LocalDate): LocalDate? {
        val weekday = when {
            token.startsWith("下") -> weekdays.indexOf(token.last()).takeIf { it >= 0 }?.coerceAtMost(6)
            token.startsWith("next ", ignoreCase = true) ->
                DayOfWeek.valueOf(token.substringAfter(' ').uppercase(Locale.ROOT)).value - 1
            else -> null
        } ?: return null
        return reference.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusDays(7L + weekday)
    }

    private fun safeDate(year: Int, month: Int, day: Int): LocalDate? =
        if (year !in 1..9999) null else runCatching { LocalDate.of(year, month, day) }.getOrNull()

    private fun parseClock(match: MatchResult): LocalTime? {
        val (before, hours, colonMinute, pointMinute, after) = match.destructured
        val h = hours.toInt()
        val minute = when {
            colonMinute.isNotEmpty() -> colonMinute.toInt()
            pointMinute == "半" -> 30
            pointMinute.isNotEmpty() -> pointMinute.removeSuffix("分").trim().toInt()
            else -> 0
        }
        val periods = listOf(before, after).filter { it.isNotEmpty() }.map { period ->
            when (val marker = period.lowercase(Locale.ROOT).filterNot { it == '.' || it.isWhitespace() }) {
                "凌晨", "清晨", "早晨", "早上", "上午" -> "am"
                "下午", "晚上", "晚間" -> "pm"
                else -> marker
            }
        }.distinct()
        if (periods.size > 1 || (periods.isNotEmpty() && h !in 1..12)) return null
        val hour = when (periods.singleOrNull()) {
            null -> h
            "am" -> h % 12
            "pm" -> if (h == 12 && before in setOf("晚上", "晚間")) return null else (h % 12) + 12
            "中午" -> when (h) {
                11, 12 -> h
                1 -> 13
                else -> return null
            }
            else -> return null
        }
        return runCatching { LocalTime.of(hour, minute) }.getOrNull()
    }

    private fun before(text: String, match: MatchResult): String {
        val prefix = text.substring((match.range.first - 40).coerceAtLeast(0), match.range.first)
        return clauseEnd.split(prefix).last()
    }

    private fun after(text: String, match: MatchResult): String {
        val start = match.range.last + 1
        return clauseEnd.split(text.substring(start, (start + 24).coerceAtMost(text.length))).first()
    }

    private fun nearbyGap(text: String, left: IntRange, right: IntRange, maxLength: Int): String? {
        val from = minOf(left.last, right.last) + 1
        val to = maxOf(left.first, right.first)
        return if (to - from in 0..maxLength) text.substring(from, to) else null
    }

    private fun hasAdjacentClock(text: String, match: MatchResult, clocks: List<MatchResult>): Boolean {
        // Inspect only immediate clock neighbors; no quadratic scan over OCR text.
        val index = clocks.binarySearchBy(match.range.first) { it.range.first }.let { if (it >= 0) it else -it - 1 }
        return listOfNotNull(clocks.getOrNull(index - 1), clocks.getOrNull(index)).any {
            nearbyGap(text, match.range, it.range, 12)?.let(clockJoin::matches) == true
        }
    }
}
