package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class GeneratedChineseTextTest {
    @Test fun draftUsesTaiwanCharactersAndPhrases() {
        val input = "保存网络设置到软件"
        val converted = "儲存網路設定到軟體"
        assertEquals(converted, GeneratedChineseText.draft(input, targetChinese = true))
        assertEquals(converted, GeneratedChineseText.draft(converted, targetChinese = true))
    }

    @Test fun mandarinTranscriptPreservesNumbersAndNegation() {
        assertEquals(
            "與王女士約在星期六上午9點，檔案不要傳送。",
            GeneratedChineseText.mandarinTranscript("与王女士约在星期六上午9点，文件不要发送。"),
        )
    }

    @Test fun nonChineseDraftAndMixedLanguageLinesRemainUnchanged() {
        val english = "English: release QA-91, https://example.org"
        val japanese = "日本語では「開発」と書きます。"
        val korean = "한국어는 関係라고 써요."
        val chinese = "网络设置"
        val mixed = "$chinese\r\n$english\r\n$japanese\r\n$korean\r\n"
        assertEquals(mixed, GeneratedChineseText.draft(mixed, targetChinese = false))
        assertEquals(
            "網路設定\r\n$english\r\n$japanese\r\n$korean\r\n",
            GeneratedChineseText.draft(mixed, targetChinese = true),
        )
    }
}
