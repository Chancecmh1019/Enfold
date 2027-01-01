package com.enfold.studio.roadmap.tables

import com.enfold.studio.Capture
import org.junit.Assert.*
import org.junit.Test

class TableReviewTest {
    private val receipt = Capture("r", "text", "manual", 0, "", "",
        "Vendor: 𠮷屋\r\nTotal: NT$1,200.50\r\nQuantity: 2 公斤", null, null, null)
    private fun draft(text: String, template: Template) =
        TableRow.draft(receipt.copy(text = text), Lane.Original, template)!!
    private fun TableRow.acceptAll() = cells.fold(this) { row, cell -> row.accept(cell.field) }

    @Test fun receiptOffsetsAndConflict() {
        val locator = Locator(0, receipt.text!!.length, 3, "s2")
        val row = TableRow.draft(receipt, Lane.Original, Template.Expense, listOf(locator))!!
        val ref = row.cells[1].citation!!
        assertEquals(receipt.text!!.indexOf("NT"), ref.start)
        assertEquals("NT$1,200.50", ref.resolve(receipt))
        assertEquals(locator, ref.locator)
        assertEquals("2 公斤", row.cells.last().value)
        assertEquals(Review.Unknown, draft("總計: USD 12\n總計: USD 21", Template.Expense).cells[1].state)
    }

    @Test fun event() {
        assertEquals("2026-12-01", draft("活動：會議\n日期：2026-12-01", Template.Appointment).cells[1].value)
        val uncertain = draft("Date: 2026-12-01 or 2026-12-02", Template.Appointment)
        assertTrue(uncertain.cells.all { it.state == Review.Unknown })
    }

    @Test fun notice() {
        val row = draft("事項：不得轉寄\n期限：2026-12-24", Template.Notice)
        assertEquals("不得轉寄", row.cells.first().value)
        assertEquals(Review.Unknown, draft("期限：待定", Template.Notice).cells[1].state)
    }

    @Test fun lanesAndRevocation() {
        val sample = receipt.copy(ocrText = "Vendor: raw", ocrCorrection = "Vendor: edited",
            voiceAsset = "voice", review = """{"asr":"Vendor: heard","transcript":"Vendor: typed"}""")
        assertEquals(listOf("𠮷屋", "raw", "edited", "heard", "typed"), Lane.entries.map {
            TableRow.draft(sample, it, Template.Expense)!!.cells.first().citation!!.resolve(sample)
        })
        val row = TableRow.draft(receipt, Lane.Original, Template.Expense)!!.acceptAll()
        val ref = row.cells.first().citation!!
        assertNull(ref.copy(start = ref.start + 1).resolve(receipt))
        assertNull(ref.copy(end = -1).resolve(receipt))
        assertNull(ref.copy(end = 999).resolve(receipt))
        for (live in listOf(null, receipt.copy(trashed = true), receipt.copy(excluded = true),
                receipt.copy(review = """{"zone":"private"}"""), receipt.copy(text = receipt.text + "!"))) {
            assertNull(ref.resolve(live))
            assertNull(renderReviewed(listOf(row), Format.Csv) { live })
        }
    }

    @Test fun reviewedExport() {
        val draft = TableRow.draft(receipt, Lane.Original, Template.Expense)!!
        assertNull(renderReviewed(listOf(draft), Format.Csv) { receipt })
        for (formula in listOf("=1", "\t+2", "\uFEFF@x", " －3", "\n-1")) {
            val row = draft.edit(Field.Vendor, formula + "|<b>").reject(Field.Quantity).accept(Field.Total)
            val csv = renderReviewed(listOf(row), Format.Csv) { receipt }!!
            assertTrue(csv.contains("\"'" + formula))
            assertTrue(csv.contains("\"Corrected\",\"\",\"\""))
            assertFalse(csv.contains("公斤"))
            assertTrue(renderReviewed(listOf(row), Format.Markdown) { receipt }!!.contains("&#124;&lt;b&gt;"))
        }
    }
}
