package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PolicyLocaleTest {
    @Test fun everyAppLanguageMatchesTheWebsitePath() {
        mapOf("en" to "en", "zh" to "zh-TW", "ja" to "ja", "ko" to "ko", "fr" to "en").forEach {
            (language, locale) ->
            assertEquals(locale, policyLocale(language))
            assertEquals("https://enfoldone-official.pages.dev/$locale/privacy/", policyWebsiteUrl(locale))
        }
    }

    @Test fun onlyHttpsLinksWithoutEmbeddedCredentialsAreClickable() {
        val url = "https://example.org/policy"
        assertEquals(url, policyHttpsUrl(url))
        for (other in listOf("intent:open", "//example.org", "https://other@example.org/", "http://example.org")) {
            assertNull(policyHttpsUrl(other))
        }
    }
}
