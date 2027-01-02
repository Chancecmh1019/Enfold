package com.enfold.studio

/** Mark only recognizably screen-shaped chrome, without rewriting a capture's OCR. */
internal object OrganizerImageChrome {
    private val screenshotName = Regex("""screenshot|screen[_ -]?shot|截圖|螢幕擷取|スクリーンショット|스크린샷""", RegexOption.IGNORE_CASE)
    private val topClock = Regex("""^(?:(?:上午|下午|午前|午後|오전|오후)\s*)?\d{1,2}[:：]\d{2}(?:\s*(?:AM|PM))?$""", RegexOption.IGNORE_CASE)
    private val physicalLines = Regex("""\r\n|\r|\n""")

    fun anchors(raw: String, name: String?, layout: List<OrganizerOcrLine>): Set<Int> {
        if (layout.isEmpty()) return emptySet()
        val source = raw.split(physicalLines).withIndex().filter { it.value.isNotBlank() }
        if (source.size != layout.size || layout.indices.any {
            layout[it].order != it || layout[it].text.trim() != source[it].value.trim()
        }) return emptySet()
        val interfaceRows = layout.filter { OrganizerSignals.isInterfaceLine(it.text) }
        val knownScreenshot = name?.let(screenshotName::containsMatchIn) == true ||
            (interfaceRows.map { it.text.trim() }.distinct().size >= 3 &&
                interfaceRows.map { it.block }.distinct().size >= 2)
        if (!knownScreenshot) return emptySet()

        return layout.mapIndexedNotNull { index, line ->
            val label = line.text.trim()
            val top = line.top
            val bottom = line.bottom
            val edge = top != null && bottom != null && (bottom <= 65 || top >= 930)
            val left = line.left
            val right = line.right
            val statusClock = bottom != null && bottom <= 50 && left != null && right != null &&
                left <= 230 && right - left <= 220 && topClock.matches(label)
            val isChrome = statusClock || OrganizerSignals.isCardAge(label) ||
                (edge && OrganizerSignals.isInterfaceLine(label))
            (source[index].index + 1).takeIf { isChrome }
        }.toSet()
    }
}
