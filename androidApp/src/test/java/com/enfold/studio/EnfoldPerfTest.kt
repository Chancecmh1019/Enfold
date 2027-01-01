package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnfoldPerfTest {
    @Test fun convertsMicrosecondsToTokensPerSecond() {
        assertEquals("50.00", tokenRate(100, 2_000_000))
        assertEquals("n/a", tokenRate(0, 30))
        assertEquals("n/a", tokenRate(3, 0))
    }

    @Test fun missingNativeMeasurementsAndPartialPrefillAreNotReportedAsSuccessfulRates() {
        val timing = InferenceTiming()
        assertFalse(timing.report().contains("prefill_tok_s"))
        timing.invoked = true
        timing.native[4] = 50
        timing.native[5] = 2_000_000
        timing.native[10] = 8
        timing.native[12] = 32
        assertTrue(timing.report().contains("prefill_tok_s=n/a"))
        timing.native[10] = 0
        timing.native[12] = 50
        assertTrue(timing.report().contains("prefill_tok_s=25.00"))
    }
}
