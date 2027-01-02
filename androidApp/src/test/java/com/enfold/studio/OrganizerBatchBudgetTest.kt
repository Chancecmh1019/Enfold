package com.enfold.studio

import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test fun resumesAThirteenPlusWindowSourceWithoutPublishingAPartialDraft() = runBlocking {
        val tail = "The previous date is cancelled. Do not submit the form before the corrected notice."
        val text = (1..80).joinToString("\n") { row ->
            "Detail $row: " + "synthetic paragraph content ".repeat(10).trim() + "."
        } + "\n" + tail
        val source = CoverageOrganizer.prepare(text)
        assertTrue(source.windows.size >= 13)
        val saved = hashMapOf<Int, OrganizedDoc>()
        val passes = mutableListOf<Int>()
        var final: OrganizedDoc? = null
        repeat(source.windows.size) {
            if (final != null) return@repeat
            val budget = OrganizerBatchBudget { 0L }
            var newWindows = 0
            try {
                final = CoverageOrganizer.run(source, "Draft", false, {}) { window ->
                    val index = source.windows.indexOf(window)
                    saved[index]?.let { return@run it }
                    if (budget.shouldYield()) throw OrganizerBatchYield()
                    val local = window.core.indexOfFirst { it.raw.contains(tail) } + 1
                    val json = if (local > 0) {
                        """{"type":"notice","title":"Draft","sections":[{"h":"warning","ids":[$local]}]}"""
                    } else """{"type":"other","title":"Draft","sections":[]}"""
                    CoverageOrganizer.readWindow(json, window, source, Locale.ENGLISH).also {
                        saved[index] = it
                        newWindows++
                        budget.record(true)
                    }
                }
            } catch (_: OrganizerBatchYield) {
                assertNull(final)
            }
            passes += newWindows
        }
        assertTrue(passes.size > 1)
        assertTrue(passes.all { it in 1..12 })
        assertEquals(source.windows.size, passes.sum())
        val warning = checkNotNull(final).sections.single()
        assertEquals("warning", warning.heading)
        assertEquals(tail, warning.items.single().text)
    }

    @Test fun boundsFastWindowsToo() {
        val budget = OrganizerBatchBudget { 0L }
        repeat(11) { budget.record(true) }
        assertFalse(budget.shouldYield())
        budget.record(true)
        assertTrue(budget.shouldYield())
    }
}
