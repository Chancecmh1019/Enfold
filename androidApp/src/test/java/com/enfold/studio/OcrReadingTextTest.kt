package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OcrReadingTextTest {
    @Test fun chineseProseUsesFullWidthPunctuationWithoutChangingLiterals() {
        assertEquals(
            "提醒：開會時間 13:30，網址 https://example.org/a?q=1，金額 2,500.50 元。",
            OcrReadingText.line("提醒:開會時間 13:30,網址 https://example.org/a?q=1,金額 2,500.50 元."),
        )
        assertEquals("修正 DNS，聯絡 help@example.org。",
            OcrReadingText.line("修正 DNS,聯絡 help@example.org."))
        assertEquals("請執行 `print(x)`，然後繼續。",
            OcrReadingText.line("請執行 `print(x)`,然後繼續."))
    }

    @Test fun otherLanguagesAndIndependentEnglishSentencesAreNotConverted() {
        for (text in listOf("Keep this version, please.", "Le total est 12,50 euros.",
            "漢字を読みます, 例です.", "한글과 漢字, 함께.", "val message = \"中文, 請保留.\"")) {
            assertEquals(text, OcrReadingText.line(text))
        }
        assertEquals("Read this, please. 文件已更新，請重新開啟。",
            OcrReadingText.line("Read this, please. 文件已更新,請重新開啟."))
    }

    @Test fun joinsAVisibleWrapWithoutMergingDifferentBlocksAndKeepsGeometryReadable() {
        val input = listOf(
            row("這一段說明剛好在這裡折行", 0, 0, 100, 880),
            row("下一行只是延續說明.", 0, 1, 140, 490),
            row("日期: 2027/01/01", 1, 2, 240, 420),
        )
        val page = OcrReadingText.format(input.joinToString("\n") { it.text }, input)
        assertEquals("這一段說明剛好在這裡折行下一行只是延續說明。\n日期： 2027/01/01", page.text)
        val asset = "a".repeat(64)
        val layout = requireNotNull(page.layout)
        val encoded = OrganizerOcrLayout.encode(page.text, asset, layout)
        assertNotNull(encoded)
        assertEquals(layout, OrganizerOcrLayout.decode(page.text, asset, requireNotNull(encoded)))
    }

    @Test fun noLayoutOrConflictingLayoutChangesNoNewlines() {
        val text = "第一行,\n\n第二行."
        val page = OcrReadingText.format(text, listOf(row("Not the source text", 0, 0, 100, 880)))
        assertEquals("第一行，\n\n第二行。", page.text)
        assertNull(page.layout)
    }

    @Test fun preservesListsColumnShiftsAndDistantRows() {
        val input = listOf(
            row("這段內容可能是不同區塊的文字", 0, 0, 100, 880),
            row("這一行距離前一行太遠", 0, 1, 210, 880),
            row("1. 這對應一筆清單資料", 0, 2, 250, 700),
            row("這行不應合併到上面", 0, 3, 290, 500).copy(left = 330),
        )
        assertEquals(4, OcrReadingText.format(input.joinToString("\n") { it.text }, input).text.lines().size)
    }

    private fun row(text: String, block: Int, order: Int, top: Int, right: Int) =
        OrganizerOcrLine(text, block, order, 100, top, right, top + 33)
}
