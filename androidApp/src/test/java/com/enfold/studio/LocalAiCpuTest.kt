package com.enfold.studio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAiCpuTest {
    private val required = "asimddp fphp asimdhp atomics crc32 asimdrdm"
    private fun supports(vararg rows: String) = LocalAiCpu.permits("aarch64") { rows.asSequence() }

    @Test fun requiresAllFeaturesOnEveryReportedArmCore() {
        assertTrue(supports("processor : 0", " Features  : $required", "Features: $required asimd"))
        for (feature in required.split(' ')) {
            val incomplete = required.split(' ').filterNot { it == feature }.joinToString(" ")
            assertFalse(feature, supports("Features: $required", "Features: $incomplete"))
        }
    }

    @Test fun failsClosedWithoutAUsableArmFeatureList() {
        assertFalse(supports("Processor: unknown"))
        assertFalse(supports("Features: "))
        assertFalse(LocalAiCpu.permits("armv7l") { sequenceOf("Features: $required") })
        assertTrue(LocalAiCpu.permits("x86_64") { error("x86 does not use the ARM probe") })
    }
}
