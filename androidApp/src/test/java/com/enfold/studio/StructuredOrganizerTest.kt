package com.enfold.studio

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredOrganizerTest {
    private val reference = LocalDate.of(2027, 1, 1)

    @Test fun ownInboxAbstainsWithoutPromotingCardMetadataToDates() {
        val source = "7:32\n收件匣\n設定\n搜尋\n收藏集\n圖片·今天\n圖）\n合天"
        val boxes = source.lines().mapIndexed { index, line ->
            val top = if (index == 0) 6 else 100 + index * 25
            OrganizerOcrLine(line, index, index, 20, top, 270, top + 15)
        }
        val result = OrganizerSignals.prepare(source, "2176.png", true, boxes, reference)
        assertTrue(result.abstain)
        assertTrue(result.lines.all { it.facts.isEmpty() })
        val dateFacts = RecoveredEvidence.from("圖片·今天\n今天\n1月15日下午3點報到", reference)
        assertEquals(listOf("1月15日下午3點報到"), dateFacts.dates.map(EvidenceDate::quote))
    }

    @Test fun sameBlockWrapPreservesBothSourceIdsAndRawFacts() {
        val boxes = listOf(
            OrganizerOcrLine("校外參訪請於明天下午三點", 0, 0, 35, 120, 650, 145),
            OrganizerOcrLine("到市立圖書館北門集合。", 0, 1, 35, 151, 610, 176),
            OrganizerOcrLine("材料費 120 元。", 1, 2, 35, 210, 380, 235),
        )
        val result = OrganizerSignals.prepare(boxes.joinToString("\n") { it.text }, "photo.png", true, boxes, reference)
        assertFalse(result.abstain)
        assertEquals(listOf(1, 2), result.lines.first().sourceIds)
        assertEquals("校外參訪請於明天下午三點到市立圖書館北門集合。", result.lines.first().text)
        assertEquals(listOf(OrganizerFact(OrganizerFactKind.Amount, "120 元")), result.lines.last().facts)
    }

    @Test fun shortRealNotesAreNotRejected() {
        for (note in listOf("買牛奶", "要寄登記表", "明天 15:30", "https://example.com/1/15", "材料費 NT$120")) {
            val parsed = OrganizerSignals.prepare(note, null, false, null, reference)
            assertFalse(note, parsed.abstain)
        }
    }

    @Test fun characterBudgetCannotTurnAClippedSpanIntoAFalseFact() {
        for (original in listOf("NT\$ 850", "15:30", "115/01/15", "6月13日")) {
            val source = "甲".repeat(897) + "\n" + original
            val result = OrganizerSignals.prepare(source, null, false, null, reference)
            assertTrue(original, result.partial)
            assertTrue(result.lines.all { it.facts.isEmpty() })
            assertEquals(listOf("甲".repeat(897)), result.lines.map(OrganizerLine::text))
        }
        val cutoff = "甲".repeat(23_994) + "。NT\$ 850"
        val result = OrganizerSignals.prepare(cutoff, null, false, null, reference)
        assertTrue(result.partial)
        assertTrue(result.lines.flatMap(OrganizerLine::facts).isEmpty())
    }

    @Test fun validatesEmptySectionsDuplicateIdsAndHeadings() {
        val lines = OrganizerSignals.prepare("材料費 120 元\n請勿攜帶相機", null, false, null, reference).lines
        val doc = OrganizedDoc.read(
            """{"type":"receipt","title":"材料費120元","sections":[{"h":"cost","ids":[1]}]}""",
            lines, Locale.TAIWAN, false,
        )
        assertEquals(lines[0].text, doc.sections.first().items.single().text)
        assertEquals(doc, OrganizedDoc.decode(doc.encode()))
        assertTrue(OrganizedDoc.read("""{"type":"other","title":"收件匣","sections":[]}""",
            lines, Locale.TAIWAN, false).sections.isEmpty())
        for (bad in listOf(
            """{"type":"receipt","title":"材料費130元","sections":[]}""",
            """{"type":"receipt","title":"材料費","sections":[{"h":"費用合計","ids":[1]}]}""",
            """{"type":"note","title":"費用","sections":[{"h":"cost","ids":[1]},{"h":"key","ids":[1]}]}""",
            """{"type":"note","title":"費用","sections":[{"h":"cost","ids":[3]}]}""",
        )) assertThrows(IllegalArgumentException::class.java) { OrganizedDoc.read(bad, lines, Locale.TAIWAN, false) }
    }
}
