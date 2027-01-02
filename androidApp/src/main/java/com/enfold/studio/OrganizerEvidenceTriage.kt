package com.enfold.studio

/** Experimental routing: identify unambiguous reference statements without rewriting source. */
internal object OrganizerEvidenceTriage {
    private val reference = Regex(
        """^(?:舊通知|舊版(?:公告|通知|存檔)|歷史資料|往年資料|參考範例|其他(?:班級|場次|活動)|另一(?:場|組)|隔壁(?:展區|店家)|去年|上次主持人|過去整修|另有讀者建議|報價單原列|(?:old plan|previous notice|reference example|for reference|other venues?)\b|昨年|ほかの催し|지난달|다른 강의실)""",
        RegexOption.IGNORE_CASE,
    )
    private val active = Regex(
        """本(?:案|次|班|週|日)|最新(?:通知|公告)|已(?:更正|撤銷)|改(?:到|從|至|為)|取消|前繳回|當日|\b(?:current|updated|rescheduled|cancelled|canceled|this time)\b|本日|変更され|이번|취소""",
        RegexOption.IGNORE_CASE,
    )
    private val protected = Regex(
        """已失效|已撤銷|已取消|尚未|未(?:公布|確認)|不(?:適用|代表|得|能|可)|勿|禁止|除非|但(?:是|請)?[，,]|僅限|(?:せず|行いません|対象外|中止)|(?:않|취소|금지)|\b(?:no longer|do not|must not|unless|except|cancelled|canceled|not applicable)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun referenceOnly(lines: List<String>): Set<Int> {
        val normalized = lines.map { it.trim().trimStart('#', '-', '•', ' ').trim() }
        // A history article or a stand-alone reference note can be the whole subject.
        if (normalized.none { !reference.containsMatchIn(it) && active.containsMatchIn(it) }) return emptySet()
        return normalized.mapIndexedNotNull { index, line ->
            (index + 1).takeIf {
                reference.containsMatchIn(line) && !active.containsMatchIn(line) && !protected.containsMatchIn(line)
            }
        }.toSet()
    }

    fun filterCandidates(source: CompleteOrganizerSource): CompleteOrganizerSource {
        val referenceIds = referenceOnly(source.lines)
        if (referenceIds.isEmpty()) return source
        // Preserve anchor IDs, original text, and ambiguous context. Only mask selection.
        fun route(slice: OrganizerSlice): OrganizerSlice =
            if (slice.anchor in referenceIds) slice.copy(selectable = false) else slice
        return source.copy(
            decorations = source.decorations + referenceIds,
            windows = source.windows.map { window ->
                window.copy(before = window.before?.let(::route), core = window.core.map(::route),
                    after = window.after?.let(::route))
            },
        )
    }
}
