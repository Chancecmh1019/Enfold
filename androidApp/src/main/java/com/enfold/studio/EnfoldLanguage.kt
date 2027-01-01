package com.enfold.studio

import java.util.Locale

/** These picker labels are endonyms, not translatable string resources. */
internal enum class EnfoldLanguage(val tag: String?, val label: String) {
    System(null, "系統預設"),
    TraditionalChinese("zh-TW", "繁體中文（臺灣）"),
    English("en", "English"),
    Japanese("ja", "日本語"),
    Korean("ko", "한국어");

    fun locale() = tag?.let(Locale::forLanguageTag)

    companion object {
        fun fromTag(tag: String?): EnfoldLanguage = fromLocale(tag?.let(Locale::forLanguageTag))
            ?: System

        fun effective(choice: EnfoldLanguage, system: List<Locale>): Locale =
            requireNotNull((choice.takeUnless { it == System }
                ?: system.firstNotNullOfOrNull(::fromLocale) ?: English).locale())

        private fun fromLocale(locale: Locale?): EnfoldLanguage? = when (locale?.language) {
            "zh" -> TraditionalChinese
            "en" -> English
            "ja" -> Japanese
            "ko" -> Korean
            else -> null
        }
    }
}
