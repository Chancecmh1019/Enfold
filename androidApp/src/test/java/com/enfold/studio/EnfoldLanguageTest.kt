package com.enfold.studio

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class EnfoldLanguageTest {
    @Test fun pickerNamesAreFixedEndonyms() {
        assertEquals(listOf("系統預設", "繁體中文（臺灣）", "English", "日本語", "한국어"),
            EnfoldLanguage.entries.map { it.label })
    }

    @Test fun systemChineseAlwaysUsesTaiwanTraditionalChinese() {
        for (tag in listOf("zh", "zh-TW", "zh-Hans-CN", "zh-Hant-HK")) {
            assertEquals("zh-TW", EnfoldLanguage.effective(EnfoldLanguage.System,
                listOf(Locale.forLanguageTag(tag))).toLanguageTag())
        }
    }

    @Test fun unsupportedSystemLocaleFallsBackToNextSupportedChoiceOrEnglish() {
        assertEquals("ko", EnfoldLanguage.effective(EnfoldLanguage.System,
            listOf(Locale.FRENCH, Locale.KOREA, Locale.ENGLISH)).toLanguageTag())
        assertEquals(Locale.ENGLISH, EnfoldLanguage.effective(EnfoldLanguage.System, listOf(Locale.FRENCH)))
    }

    @Test fun explicitChoiceSurvivesSystemLanguageChange() {
        for (choice in EnfoldLanguage.entries.filterNot { it == EnfoldLanguage.System }) {
            assertEquals(choice, EnfoldLanguage.fromTag(choice.tag))
            assertEquals(choice.locale(), EnfoldLanguage.effective(choice, listOf(Locale.TAIWAN)))
        }
    }
}
