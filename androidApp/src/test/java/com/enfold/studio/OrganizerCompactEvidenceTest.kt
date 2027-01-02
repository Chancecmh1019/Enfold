package com.enfold.studio

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class OrganizerCompactEvidenceTest {
    @Test fun keepsEvidenceAndCorrectionWithoutInventingAnAction() {
        val source = listOf("首頁", "遠足行程異動", "請從車站北門集合。",
            "原訂 5 月 3 日的場次取消，請勿前往。", "取消")
        val doc = checkNotNull(CoverageOrganizer.compactEvidenceDraft(
            CoverageOrganizer.prepare(source.joinToString("\n"), grounded = true), "Draft", LocalDate.of(2027, 1, 1),
        ))
        assertEquals("遠足行程異動", doc.title)
        val evidence = doc.sections.flatMap(OrganizedSection::items)
        assertEquals(setOf(3, 4), evidence.map { it.sourceLineId }.toSet())
        assertEquals(source[3], doc.sections.single { it.heading == "warning" }.items.single().text)
        assertFalse(doc.sections.any { it.heading == "todo" })
    }

    @Test fun noisyFragmentsAndLongSourcesStillNeedTheModel() {
        val date = LocalDate.of(2027, 1, 1)
        val fragments = CoverageOrganizer.prepare("九號\n旁邊\n前台\n校方說明")
        assertNull(CoverageOrganizer.compactEvidenceDraft(fragments, "Draft", date))
        val long = CoverageOrganizer.prepare((1..12).joinToString("\n") { "第 ${it} 次會議完整紀錄，詳述兩個決議。" })
        assertNull(CoverageOrganizer.compactEvidenceDraft(long, "Draft", date))
    }
}
