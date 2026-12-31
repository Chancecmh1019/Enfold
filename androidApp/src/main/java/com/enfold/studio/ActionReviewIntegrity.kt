package com.enfold.studio

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

internal data class CalendarProposal(
    val subject: String,
    val date: String,
    val time: String,
    val allDay: Boolean,
    val weekly: Boolean,
    val zone: String,
) {
    fun resolvedStart(): ZonedDateTime? = runCatching {
        val day = LocalDate.parse(date)
        require(day.year in 1..9999)
        if (allDay) day.atStartOfDay(ZoneOffset.UTC) else {
            val local = day.atTime(LocalTime.parse(time))
            val timeZone = ZoneId.of(zone)
            require(timeZone.rules.getValidOffsets(local).size == 1)
            local.atZone(timeZone)
        }
    }.getOrNull()

    fun key(): List<String> {
        val day = runCatching { LocalDate.parse(date) }.getOrNull()
        val clock = runCatching { LocalTime.parse(time) }.getOrNull()
        val canonicalStart = if (day != null && clock != null && !allDay) {
            runCatching { day.atTime(clock).atZone(ZoneId.of(zone)).toInstant().toString() }.getOrNull()
        } else null
        return listOf(subject.trim(), day?.toString() ?: date, if (allDay) "" else clock?.toString() ?: time,
            allDay.toString(), weekly.toString(), if (allDay) "" else zone, canonicalStart.orEmpty())
    }
}

internal fun reviewConflicts(candidate: CalendarProposal, all: List<CalendarProposal>): List<CalendarProposal> {
    val candidateStart = candidate.resolvedStart()
    val reviewZone = runCatching { ZoneId.of(candidate.zone) }.getOrNull()
    val subject = candidate.subject.trim()
    return all.filter { other ->
        if (other.date.isBlank()) return@filter false
        // Same-subject review remains independent of a potential time collision.
        if (subject.isNotEmpty() && subject == other.subject.trim()) return@filter true
        val first = candidateStart ?: return@filter false
        val second = other.resolvedStart() ?: return@filter false
        when {
            candidate.allDay && other.allDay -> first.toLocalDate() == second.toLocalDate()
            candidate.allDay && reviewZone != null ->
                first.toLocalDate() == second.withZoneSameInstant(reviewZone).toLocalDate()
            other.allDay && reviewZone != null ->
                first.withZoneSameInstant(reviewZone).toLocalDate() == second.toLocalDate()
            candidate.allDay || other.allDay -> false
            // Proposals have no end time, so compare starts, not assumed durations.
            else -> first.toInstant() == second.toInstant()
        }
    }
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

internal fun duplicateCalendarEvent(candidate: CalendarProposal, previousKeys: List<List<String>>) =
    candidate.key() in previousKeys
