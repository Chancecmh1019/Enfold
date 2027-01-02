package com.enfold.studio

import java.time.LocalDate

internal enum class OrganizerFactKind { Date, Time, Amount, Url, Phone, Address }
internal data class OrganizerFact(val kind: OrganizerFactKind, val text: String)
internal data class OrganizerLine(
    val id: Int, val text: String, val facts: List<OrganizerFact>, val sourceIds: List<Int>,
)

internal data class OrganizerSource(
    val lines: List<OrganizerLine>,
    val partial: Boolean,
    val abstain: Boolean,
)

internal object OrganizerSignals {
    const val MAX_LINES = 24
    const val MAX_CHARS = 900

    private val knownChrome = setOf(
        "收件匣", "設定", "收藏集", "新增", "加入", "搜尋", "全部", "圖片", "語音筆記", "筆記",
        "更多", "關閉", "返回", "此收藏集尚無項目", "目前沒有需要確認的事項",
        "外觀", "跟隨系統", "儲存空間", "關於", "第三方授權", "隱私政策", "使用中", "取消", "確定",
        "本週", "新增事件", "無項目", "更新", "行事曆", "系統導覽",
        "收件箱", "设置", "收藏夹", "语音笔记", "关闭", "搜索",
        "inbox", "settings", "collections", "search", "all", "photos", "notes", "add", "back",
    )
    private val cardAge = Regex(
        """^(?:圖片|照片|圖像|檔案|文件|PDF|連結|筆記|語音(?:筆記)?|image|photo|file|link|note)\s*(?:[·・•⋅|｜]\s*)?(?:今[天日]|合天|昨天|前天|明天|today|yesterday|\d+\s*(?:天前|days? ago)|(?:\d{4}[-/])?\d{1,2}[-/]\d{1,2})$""",
        RegexOption.IGNORE_CASE,
    )
    private val chromeSpace = Regex("""[\s\p{Z}]+""")
    private val calendarHeader = Regex("""^(?:週[一二三四五六日]|[0-9０-９]{1,2}\s*月)$""")
    private val bareRelative = Regex("""^(?:今天|今日|昨天|明天|後天|大後天|today|yesterday|tomorrow)$""",
        RegexOption.IGNORE_CASE)
    private val screenshotName = Regex("""(?:screenshot|screen[_ -]?shot|截圖|螢幕擷取)""", RegexOption.IGNORE_CASE)
    private val url = Regex("""(?i)https?://[^\s<>"「」，。；！？]+""")
    private val currency = Regex("""(?i)(?:(?:NT\s*\$|新臺幣|新台幣|NTD|TWD|\$)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?|[0-9][0-9,]*(?:\.[0-9]{1,2})?\s*(?:元|圓))""")
    private val phone = Regex("""(?<!\d)(?:09\d{2}[- ]?\d{3}[- ]?\d{3}|\(0[2-8]\)[ -]?\d{3,4}[- ]?\d{4}|0[2-8]-\d{3,4}-?\d{4})(?!\d)""")
    private val address = Regex("""(?:[\p{IsHan}]{1,12}[縣市區鄉鎮])?[\p{IsHan}]{1,12}[路街道](?:[一二三四五六七八九0-9]+段)?(?:[0-9]+巷)?(?:[0-9]+弄)?[0-9]+(?:之[0-9]+)?號""")
    private val dateCue = Regex("""截止|期限|繳交|報到|報名|會議|開會|集合|出發|到期|前送|開放|預約|取件|開始|結束|\b(?:deadline|due|meet|starts?|ends?)\b""", RegexOption.IGNORE_CASE)
    private val titleLike = Regex("""^[-*#•]|\d+[.、)]\s|[：:]$""")
    private val sentenceEnd = Regex("""[。！？!?：:；;]$""")
    private val explicitDate = Regex("""[0-9０-９]|下(?:週|星期|禮拜)|next """, RegexOption.IGNORE_CASE)

    fun isCardAge(text: String): Boolean = cardAge.matches(text.trim())

    fun isInterfaceLine(text: String): Boolean {
        val line = text.trim().trimEnd('。', '：', ':')
        fun label(part: String) = part.lowercase() in knownChrome || bareRelative.matches(part) ||
            calendarHeader.matches(part)
        if (isCardAge(line) || label(line)) return true
        val tokens = line.split(chromeSpace).filter(String::isNotBlank)
        return tokens.size >= 2 && tokens.all(::label)
    }

    fun facts(text: String, reference: LocalDate): List<OrganizerFact> {
        if (isInterfaceLine(text)) return emptyList()
        val links = url.findAll(text).toList()
        // A URL path or phone number must not be parsed as a date.
        val clockSource = text.toCharArray().apply {
            links.forEach { match -> match.range.forEach { this[it] = ' ' } }
            phone.findAll(text).forEach { match -> match.range.forEach { this[it] = ' ' } }
        }.concatToString()
        val date = LocaleParser.parse(clockSource, reference)
        return buildList {
            val dateSpan = date.span?.let(text::substring)
            if (date.date != null && dateSpan != null &&
                (explicitDate.containsMatchIn(dateSpan) || dateCue.containsMatchIn(text))) {
                add(OrganizerFact(OrganizerFactKind.Date, dateSpan))
            }
            if (date.time != null) add(OrganizerFact(OrganizerFactKind.Time, text))
            currency.findAll(text).forEach { add(OrganizerFact(OrganizerFactKind.Amount, it.value)) }
            links.forEach { add(OrganizerFact(OrganizerFactKind.Url, it.value.trimEnd('.', ',', ')'))) }
            phone.findAll(text).forEach { add(OrganizerFact(OrganizerFactKind.Phone, it.value)) }
            address.findAll(text).forEach { add(OrganizerFact(OrganizerFactKind.Address, it.value)) }
        }.distinct()
    }

    fun prepare(
        source: String, imageName: String?, isOcr: Boolean,
        geometry: List<OrganizerOcrLine>?, reference: LocalDate,
    ): OrganizerSource {
        val bounded = source.take(24_000)
        var partial = source.length > bounded.length
        val sample = if (!partial || source.getOrNull(bounded.length) == '\n') bounded else {
            // A hard input boundary cannot turn the beginning of a fact into a valid source line.
            val end = bounded.indexOfLast { it == '\n' || it in "。！？；" }
            bounded.take(end + 1)
        }
        val input = geometry?.take(400) ?: sample.lineSequence().take(400)
            .flatMapIndexed { index, text ->
                val parts = if (text.length > MAX_CHARS) {
                    text.splitToSequence(Regex("(?<=[。！？；])"))
                } else sequenceOf(text)
                parts.map { OrganizerOcrLine(it, index, index, null, null, null, null) }
            }.take(400).toList()
        if ((geometry?.size ?: sample.count { it == '\n' } + 1) > 400) partial = true
        val screen = isOcr && (imageName?.let(screenshotName::containsMatchIn) == true ||
            input.count { isInterfaceLine(it.text) } >= 3)
        val filtered = input.filter { line ->
            val text = line.text.trim()
            val outside = screen && (line.bottom?.let { it <= 45 } == true ||
                line.top?.let { it >= 955 } == true)
            !outside && text.isNotEmpty() && !(isOcr && isInterfaceLine(text)) &&
                (text.count(Char::isLetterOrDigit) >= 2 || facts(text, reference).isNotEmpty())
        }
        data class Group(val last: OrganizerOcrLine, val text: String, val sourceIds: List<Int>)
        val merged = mutableListOf<Group>()
        for (line in filtered) {
            val text = line.text.trim()
            val previous = merged.lastOrNull()
            if (previous != null && canJoin(previous.last, previous.text, line, text)) {
                val bothHan = isHan(previous.text.last()) && isHan(text.first())
                val joined = previous.text + (if (bothHan) "" else " ") + text
                merged[merged.lastIndex] = Group(line, joined, previous.sourceIds + (line.order + 1))
            } else merged.add(Group(line, text, listOf(line.order + 1)))
        }
        var left = MAX_CHARS
        val lines = buildList {
            for ((_, text, sourceIds) in merged) {
                if (size >= MAX_LINES || left <= 0) {
                    partial = true
                    break
                }
                // A model can quote any offered line verbatim. Omit an over-budget complete
                // line rather than offering fake amounts, dates, times or truncated identifiers.
                if (text.length > left) {
                    partial = true
                    continue
                }
                add(OrganizerLine(size + 1, text, facts(text, reference), sourceIds))
                left -= text.length
            }
        }
        val substantive = lines.count { it.text.count(Char::isLetterOrDigit) >= 8 }
        val anyFact = lines.any { it.facts.isNotEmpty() }
        val chromeCount = input.count { isInterfaceLine(it.text) }
        val mostlyChrome = chromeCount >= 3 && chromeCount >= lines.size
        // Do not apply the screenshot-length rule to plain notes or prose photographs.
        // A one-line date, URL or actionable note can still be worth organizing.
        val actionable = lines.any { dateCue.containsMatchIn(it.text) ||
            it.text.any { ch -> ch in "。；！？" } }
        val fragmentsOnly = lines.all { it.text.count(Char::isLetterOrDigit) <= 2 }
        val abstain = lines.isEmpty() ||
            (screen && !anyFact && !actionable && (fragmentsOnly || (mostlyChrome && substantive < 3)))
        return OrganizerSource(lines, partial, abstain)
    }

    private fun canJoin(previous: OrganizerOcrLine, accumulated: String, line: OrganizerOcrLine, text: String): Boolean {
        if (previous.block != line.block || line.order != previous.order + 1 ||
            accumulated.length + text.length > 160 || sentenceEnd.containsMatchIn(accumulated) ||
            titleLike.containsMatchIn(text) || titleLike.containsMatchIn(accumulated)) return false
        val bottom = previous.bottom ?: return false
        val top = line.top ?: return false
        val previousLeft = previous.left ?: return false
        val width = previous.right?.minus(previousLeft) ?: return false
        val height = bottom - (previous.top ?: return false)
        val difference = kotlin.math.abs((line.left ?: return false) - previousLeft)
        return width >= 150 && height > 0 && top - bottom in -3..(height * 0.8).toInt() && difference <= 30
    }

    private fun isHan(c: Char) = Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN
}
