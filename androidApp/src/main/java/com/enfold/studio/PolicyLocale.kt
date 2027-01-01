package com.enfold.studio

import java.net.URI

internal fun policyLocale(language: String): String = when (language) {
    "zh" -> "zh-TW"
    "ja" -> "ja"
    "ko" -> "ko"
    else -> "en"
}

internal fun policyHttpsUrl(target: String): String? =
    runCatching { URI(target) }.getOrNull()?.takeIf {
        it.scheme.equals("https", ignoreCase = true) && it.host != null && it.userInfo == null
    }?.toString()

internal fun policyWebsiteUrl(locale: String): String {
    require(locale in setOf("en", "zh-TW", "ja", "ko"))
    return "https://enfoldone-official.pages.dev/$locale/privacy/"
}
