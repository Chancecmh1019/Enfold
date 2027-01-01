package com.enfold.studio

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveredEvidenceTest {
    private val reference = LocalDate.of(2026, 12, 31)

    @Test fun datesPreserveCutoffsAndRangesWithoutInventingTimes() {
        val evidence = RecoveredEvidence.from(
            "報名截止：民國 115 年 1 月 15 日 24時。\n5月12日 00:00~24:00",
            reference,
        )
        assertEquals(listOf("報名截止：民國 115 年 1 月 15 日 24時", "5月12日 00:00~24:00"),
            evidence.dates.map { it.quote })
        assertTrue(evidence.dates.all { it.needsReview })
    }

    @Test fun sourceActionsKeepNegationAndDoNotTurnNarrativeIntoInstructions() {
        val evidence = RecoveredEvidence.from("老師說已寄出。\n請勿寄送附件。\n- 請帶學生證。", reference)
        assertEquals(listOf("請勿寄送附件", "請帶學生證"), evidence.actions)
    }

    @Test fun wrappedQuotationIsNotAToDo() {
        val evidence = RecoveredEvidence.from("有人在某些時候\n需要你。\n請帶雨傘。", reference)
        assertEquals(listOf("請帶雨傘"), evidence.actions)
    }

    @Test fun tableAndOutlineKeepWrittenValuesOnly() {
        val evidence = RecoveredEvidence.from(
            "| 項目 | 金額 |\n| --- | --- |\n| 書籍 | 120 元 |\n\n校務\n  - 報名\n  - 借用場地",
            reference,
        )
        assertEquals(listOf(listOf("項目", "金額"), listOf("書籍", "120 元")), evidence.table)
        assertEquals(listOf("校務" to listOf("報名", "借用場地")), evidence.branches)
        assertTrue(RecoveredEvidence.from("只有原始備註", reference).table.isEmpty())
    }
}
