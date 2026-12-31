package com.enfold.studio

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

internal data class CalendarProposal(
    val subject: String,
    val date: String,
    val time: String,
    val allDay: Boolean,
    val weekly: Boolean,
    val zone: String,
) {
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

internal fun reviewConflicts(candidate: CalendarProposal, all: List<CalendarProposal>) =
    all.filter { other ->
        other.date.isNotBlank() &&
            ((candidate.subject.isNotBlank() && other.subject.isNotBlank() &&
                candidate.subject.trim() == other.subject.trim()) ||
                (other.date == candidate.date && (candidate.allDay || other.allDay ||
                    candidate.time.isNotBlank() && other.time == candidate.time)))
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
