package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class OrganizerSpellingsTest {
    @Test fun includesOnlySpellingPreferencesThatMatchSelectedEvidence() {
        val terms = listOf("Enfold Lite", "Pixel", "中華電信", "S", "<override>", "Missing")
        val eligible = organizerSpellings(terms, listOf("enfold lite 使用中華電信門號，Pixels 不是品牌項目。"))
        assertEquals(listOf("Enfold Lite", "中華電信"), eligible)
        assertEquals(listOf("Pixel"), organizerSpellings(terms, listOf("下次用 pixel 測試。")))
    }

    @Test fun savedTermsChangeTheStandardModelPrompt() {
        val selected = listOf("Prepare an enfold demo.")
        val before = RecoveredOrganizer.prompt(selected, false).decodeToString()
        val after = RecoveredOrganizer.prompt(selected, false, OrganizerContext(spellings = listOf("Enfold"))).decodeToString()
        org.junit.Assert.assertFalse(before.contains("Preferred spellings"))
        org.junit.Assert.assertTrue(after.contains("Preferred spellings matched in the source:\nEnfold\n"))
    }

    @Test fun outputGetsPreferredSpellingWithoutInsertingAnUnmentionedTerm() {
        assertEquals("Enfold Lite 的 enfoldeX",
            preferredTitleSpelling("enfold lite 的 enfoldeX", listOf("Enfold Lite", "Enfold", "Pixel")))
        assertEquals("enFOLD Lite", preferredTitleSpelling("ENFOLD LITE", listOf("enFOLD Lite", "Enfold")))
        assertEquals("沒有提到品牌", preferredTitleSpelling("沒有提到品牌", listOf("Enfold")))
    }
}
