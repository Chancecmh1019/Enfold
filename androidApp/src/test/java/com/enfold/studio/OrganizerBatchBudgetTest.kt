package com.enfold.studio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganizerBatchBudgetTest {
    @Test fun neverYieldsWithoutDurableForwardProgress() {
        var now = 0L
        val budget = OrganizerBatchBudget { now }
        now = 130_000
        assertFalse(budget.shouldYield())
        budget.record(false)
        repeat(15) { budget.record(true) }
        assertFalse(budget.shouldYield())
    }

    @Test fun yieldsByTimeOnlyAfterAWindowIsSaved() {
        var now = 0L
        val budget = OrganizerBatchBudget { now }
        budget.record(true)
        now = 119_999
        assertFalse(budget.shouldYield())
        now = 120_000
        assertTrue(budget.shouldYield())
        assertFalse(OrganizerBatchBudget { now }.shouldYield())
    }

    @Test fun boundsFastWindowsToo() {
        val budget = OrganizerBatchBudget { 0L }
        repeat(11) { budget.record(true) }
        assertFalse(budget.shouldYield())
        budget.record(true)
        assertTrue(budget.shouldYield())
    }
}
