package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ActionReviewIntegrityTest {
    private val event = CalendarProposal("Checkup", "2027-01-15", "15:00", false, false, "Asia/Taipei")
    private val other = CalendarProposal("Other", "2027-01-15", "15:00", false, false, "Asia/Taipei")

    @Test fun conflictLookupDoesNotDependOnVisibleSearchResults() {
        assertEquals(listOf(other), reviewConflicts(event, listOf(other)))
    }

    @Test fun blankSubjectsDoNotMatchAcrossDates() {
        val blank = event.copy(subject = "  ")
        val differentDay = other.copy(subject = "  ", date = "2027-01-16")
        assertFalse(reviewConflicts(blank, listOf(differentDay)).isNotEmpty())
    }

    @Test fun failedExternalLaunchDoesNotRecordConfirmation() {
        val calls = mutableListOf<String>()
        assertFalse(launchAndConfirm({ calls += "launch"; error("No calendar") }) { calls += "confirmed" })
        assertEquals(listOf("launch"), calls)
    }

    @Test fun launchRunsBeforeConfirmation() {
        val calls = mutableListOf<String>()
        assertTrue(launchAndConfirm({ calls += "launch" }) { calls += "confirmed" })
        assertEquals(listOf("launch", "confirmed"), calls)
    }

    @Test fun identicalProposalsPreviouslyHandedOffRequireWarning() {
        assertTrue(duplicateCalendarEvent(event, listOf(event.key())))
        assertFalse(duplicateCalendarEvent(event, listOf(other.key())))
        assertFalse(duplicateCalendarEvent(event.copy(weekly = true), listOf(event.key())))
    }

    @Test fun matchingStartInstantsUseTheEventZonesNotTheWrittenClock() {
        val utc = other.copy(time = "07:00", zone = "UTC")
        assertEquals(listOf(utc), reviewConflicts(event, listOf(utc, utc.copy(time = "15:00"))))
    }

    @Test fun allDayUsesTheDisplayedCivilDayNotUtcMidnight() {
        val allDay = event.copy(allDay = true)
        val lateUtc = other.copy(date = "2027-01-14", time = "17:10", zone = "UTC")
        assertEquals(listOf(lateUtc), reviewConflicts(allDay, listOf(lateUtc), ZoneId.of("Asia/Taipei")))
        assertEquals(emptyList<CalendarProposal>(), reviewConflicts(allDay, listOf(lateUtc), ZoneId.of("UTC")))
    }

    @Test fun weeklyRecurrenceCanMeetAMuchLaterSingleEvent() {
        val weekly = event.copy(date = "2026-01-16", weekly = true)
        val sunday = other.copy(date = "2027-01-17")
        assertEquals(listOf(other), reviewConflicts(weekly, listOf(other, sunday)))
    }

    @Test fun dstGapsAndOverlapsDoNotPickAnOffset() {
        val gap = event.copy(date = "2027-03-14", time = "02:30", zone = "America/New_York")
        val fold = gap.copy(date = "2027-11-07", time = "01:30")
        assertNull(gap.start())
        assertNull(fold.start())
    }

    @Test fun equivalentOneOffHandoffsMatchButWeeklyZonesRemainDistinct() {
        val utc = event.copy(time = "07:00", zone = "UTC")
        assertTrue(duplicateCalendarEvent(event, listOf(utc.key())))
        assertFalse(duplicateCalendarEvent(event.copy(weekly = true), listOf(utc.copy(weekly = true).key())))
    }

    @Test fun aWeeklyDraftSkipsAnUnresolvableFutureWallClock() {
        val weekly = event.copy(date = "2027-03-07", time = "02:30", zone = "America/New_York", weekly = true)
        val impossible = other.copy(date = "2027-03-14", time = "07:30", zone = "UTC")
        assertTrue(reviewConflicts(weekly, listOf(impossible)).isEmpty())
    }
    @Test fun aLegacyAuditMatchesAcrossZonesButAnImportedForgedInstantDoesNot() {
        val utc = event.copy(time = "07:00", zone = "UTC")
        assertTrue(sameCalendarHandoff(event.key(), utc.key().take(6)))
        val forged = utc.copy(time = "08:00").key().toMutableList().apply { this[6] = event.key()[6] }
        assertFalse(sameCalendarHandoff(event.key(), forged))
    }
}
