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
