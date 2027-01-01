package com.enfold.studio

import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrganizerPipelineTest {
    @Test fun normalizesChinesePunctuationAndScriptBeforePromptWithoutChangingLiteralValues() {
        val source = "请确认: 今天 15:30, 金额 3.14 元(含税). 网址 https://example.org/a?b=1, 代码 `f(x)`."
        val expected = "請確認： 今天 15:30， 金額 3.14 元（含稅）。 網址 https://example.org/a?b=1， 程式碼 `f(x)`。"
        assertEquals(expected, GeneratedChineseText.organizerInput(source))
        assertTrue(RecoveredOrganizer.prompt(listOf(source), Locale.TAIWAN).decodeToString().contains("1: $expected"))
        val draft = RecoveredOrganizer.read(
            """{"title":"会议: 重要","category":"work","highlights":[1]}""", listOf(source), Locale.TAIWAN,
        )
        assertEquals("會議： 重要", draft.title)
        assertEquals(listOf(source), draft.evidence)
    }

    @Test fun englishAndJapanesePunctuationRemainUnchanged() {
        val mixed = "Read: https://example.org.\n明日は雨です?\n下午 3:00, 到站."
        assertEquals("Read: https://example.org.\n明日は雨です?\n下午 3:00， 到站。", GeneratedChineseText.organizerInput(mixed))
    }

    @Test fun twoJobsOverlapWithoutRunningAnItemTwice() = runBlocking<Unit> {
        withTimeout(2_000L) {
            val twoStarted = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val seen = mutableListOf<Int>()
            var inFlight = 0
            var peak = 0
            val scan = launch {
                forEachOrganizerJob((1..6).toList(), 8) { id ->
                    inFlight++
                    peak = maxOf(peak, inFlight)
                    seen += id
                    if (inFlight == 2) twoStarted.complete(Unit)
                    release.await()
                    inFlight--
                }
            }
            twoStarted.await()
            assertEquals(2, seen.size)
            release.complete(Unit)
            scan.join()
            assertEquals(2, peak)
            assertEquals((1..6).toList(), seen.sorted())
        }
    }

    @Test fun adaptsWorkerCountToMemoryAndCpuButNeverExceedsTwo() {
        val gib = 1L shl 30
        assertEquals(2, organizerPipelineWidth(false, 8 * gib, 3 * gib, 8))
        assertEquals(2, organizerPipelineWidth(false, 32 * gib, 16 * gib, 16))
        assertEquals(1, organizerPipelineWidth(true, 8 * gib, 3 * gib, 8))
        assertEquals(1, organizerPipelineWidth(false, 4 * gib, 3 * gib, 8))
        assertEquals(1, organizerPipelineWidth(false, 8 * gib, gib, 8))
        assertEquals(1, organizerPipelineWidth(false, 8 * gib, 3 * gib, 2))
    }
}
