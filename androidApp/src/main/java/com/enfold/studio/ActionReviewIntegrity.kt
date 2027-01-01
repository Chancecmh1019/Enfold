package com.enfold.studio

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

internal data class CalendarProposal(
    val subject: String,
    val date: String,
    val time: String,
    val allDay: Boolean,
    val weekly: Boolean,
    val zone: String,
) {
    fun day(): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()?.takeIf { it.year in 1..9999 }

    fun start(on: LocalDate? = day()): ZonedDateTime? = runCatching {
        val local = requireNotNull(on)
        require(local.year in 1..9999)
        if (allDay) return@runCatching local.atStartOfDay(ZoneOffset.UTC)
        val zoned = ZoneId.of(zone)
        val point = local.atTime(LocalTime.parse(time))
        // A DST gap is not an appointment and an overlap is not an offset choice.
        val offset = zoned.rules.getValidOffsets(point).single()
        ZonedDateTime.ofStrict(point, offset, zoned)
    }.getOrNull()

    fun key(): List<String> = listOf(
        subject.trim(), day()?.toString() ?: date,
        if (allDay) "" else runCatching { LocalTime.parse(time).toString() }.getOrDefault(time),
        allDay.toString(), weekly.toString(), if (allDay) "" else zone,
        if (allDay) "" else start()?.toInstant()?.toString().orEmpty(),
    )
}

/** This can compare start points and civil days, not durations or external calendars. */
internal fun reviewConflicts(
    candidate: CalendarProposal,
    all: List<CalendarProposal>,
    viewZone: ZoneId = ZoneOffset.UTC,
) = all.filter { other ->
    val first = candidate.day() ?: return@filter false
    val second = other.day() ?: return@filter false
    val related = candidate.subject.isNotBlank() && other.subject.isNotBlank() &&
        candidate.subject.trim() == other.subject.trim()
    if (related) return@filter true
    // Start near the later schedule's first date so old weekly drafts require no long scan.
    // Two civil dates can differ by up to two days across the International Date Line.
    val near = maxOf(first, second)
    val from = near.minusDays(2)
    val until = near.plusWeeks(8)
    val left = candidate.occurrences(first, from, until)
    val right = other.occurrences(second, from, until)
    left.any { a ->
        right.any { b ->
            when {
                candidate.allDay && other.allDay -> a.toLocalDate() == b.toLocalDate()
                candidate.allDay -> a.toLocalDate() == b.withZoneSameInstant(viewZone).toLocalDate()
                other.allDay -> a.withZoneSameInstant(viewZone).toLocalDate() == b.toLocalDate()
                else -> a.toInstant() == b.toInstant()
            }
        }
    }
}

private fun CalendarProposal.occurrences(first: LocalDate, from: LocalDate, until: LocalDate): List<ZonedDateTime> {
    if (!weekly) return listOfNotNull(start(first))
    // Do not extend a weekly event whose original start itself could not be resolved.
    if (start(first) == null) return emptyList()
    val weeks = ChronoUnit.WEEKS.between(first, from).coerceAtLeast(0)
    return generateSequence(first.plusWeeks(weeks)) { it.plusWeeks(1) }
        .dropWhile { it < from }.takeWhile { it <= until }.mapNotNull(::start).toList()
}

internal fun launchAndConfirm(launch: () -> Unit, confirm: () -> Unit): Boolean {
    try {
        launch()
    } catch (_: RuntimeException) {
        return false
    }
    confirm()
    return true
}

private fun calendarAuditKey(fields: List<String>): List<String>? {
    // Version 6 audit rows omitted the instant. Recompute it from the recorded input,
    // and never trust a derived instant from an imported row over those input fields.
    if (fields.size !in 6..7) return null
    val allDay = fields[3].toBooleanStrictOrNull() ?: return null
    val weekly = fields[4].toBooleanStrictOrNull() ?: return null
    val proposal = CalendarProposal(fields[0], fields[1], fields[2], allDay, weekly, fields[5])
    if (proposal.start() == null || proposal.subject.isBlank()) return null
    return proposal.key()
}

internal fun sameCalendarHandoff(candidate: List<String>, previous: List<String>): Boolean {
    val a = calendarAuditKey(candidate) ?: return false
    val b = calendarAuditKey(previous) ?: return false
    if (a[0] != b[0] || a[3] != b[3] || a[4] != b[4]) return false
    return when {
        a[3] == "true" -> a[1] == b[1]
        a[4] == "false" -> a[6] == b[6]
        // Matching the first instant is not sufficient for recurring events.
        else -> a == b
    }
}

internal fun duplicateCalendarEvent(candidate: CalendarProposal, previousKeys: List<List<String>>) =
    previousKeys.any { sameCalendarHandoff(candidate.key(), it) }
