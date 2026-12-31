package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test fun timedConflictUsesTheInstantRatherThanLocalClockText() {
        val sameInstant = other.copy(time = "07:00", zone = "UTC")
        val sameClock = other.copy(time = "15:00", zone = "UTC")
        assertEquals(listOf(sameInstant), reviewConflicts(event, listOf(sameClock, sameInstant)))
    }

    @Test fun allDayConflictsUseReviewZoneDatesWithoutTreatingDraftAsBusy() {
        val allDay = event.copy(allDay = true, time = "17:49")
        val previousUtcDay = other.copy(date = "2027-01-14", time = "23:30", zone = "UTC")
        val nextTaipeiDay = other.copy(time = "23:45", zone = "UTC")
        val unknownTime = other.copy(time = "")
        val alsoAllDay = other.copy(allDay = true, time = "", zone = "UTC")
        assertEquals(
            listOf(previousUtcDay, alsoAllDay),
            reviewConflicts(allDay, listOf(previousUtcDay, nextTaipeiDay, unknownTime, alsoAllDay)),
        )
        assertEquals(listOf(alsoAllDay), reviewConflicts(event, listOf(alsoAllDay)))
    }

    @Test fun invalidOrAmbiguousClockCannotInventATimedCollision() {
        val repeatedTime = event.copy(date = "2027-11-07", time = "01:30", zone = "America/New_York")
        val otherUnresolved = repeatedTime.copy(subject = "Other")
        val skippedTime = event.copy(date = "2027-03-14", time = "02:30", zone = "America/New_York")
        assertTrue(reviewConflicts(repeatedTime, listOf(otherUnresolved)).isEmpty())
        assertTrue(reviewConflicts(skippedTime, listOf(skippedTime.copy(subject = "Other"))).isEmpty())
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
}
