package com.enfold.studio

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class OrganizerImageChromeTest {
    private val source = listOf("09:47", "收藏集", "河岸活動通知", "14:30", "圖片·今天", "課程取消，請勿到場。")
    private val y = listOf(14, 32, 50, 290, 400, 803)
    private val layout = source.mapIndexed { index, text ->
        OrganizerOcrLine(text, index, index, 10, y[index], if (index == 0) 150 else 400, y[index] + 12)
    }

    @Test fun excludesOnlyStatusAndInterfaceAnchorsFromTheModelInput() {
        val raw = source.joinToString("\n")
        val chrome = OrganizerImageChrome.anchors(raw, "Screenshot.png", layout)
        assertEquals(setOf(1, 2, 5), chrome)
        val prepared = CoverageOrganizer.prepare(raw, knownChrome = chrome)
        assertEquals(source, prepared.lines)
        val prompt = CoverageOrganizer.prompt(prepared.windows.single(), Locale.TAIWAN, emptyList()).decodeToString()
        assertFalse(prompt.contains("09:47"))
        assertTrue(prompt.contains("14:30"))
        assertTrue(prompt.contains("課程取消，請勿到場。"))
    }

    @Test fun aPhotoOrEditedRecognizedTextCannotReuseScreenGeometry() {
        assertTrue(OrganizerImageChrome.anchors(source.joinToString("\n"), "poster.jpg", layout).isEmpty())
        assertTrue(OrganizerImageChrome.anchors("changed\n" + source.joinToString("\n"),
            "Screenshot.png", layout).isEmpty())
    }
}
