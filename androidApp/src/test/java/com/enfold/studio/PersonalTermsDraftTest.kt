package com.enfold.studio

import org.junit.Assert.*
import org.junit.Test

class PersonalTermsDraftTest {
    @Test fun aLongPhraseIsOneStagedEntryAndKeepsInternalSpaces() {
        val saved = "臺南，  API"
        val phrase = "南科實中  高中部（雙語部）".repeat(12)
        val staged = stagePersonalTerm(saved, "  $phrase  ")!!
        assertEquals(listOf("臺南", "API"), personalTerms(saved).map(PersonalTerm::text))
        assertEquals(listOf("臺南", "API", phrase), personalTerms(staged).map(PersonalTerm::text))
        assertEquals(saved, removePersonalTerm(staged, personalTerms(staged).last()))
    }

    @Test fun oneSubmissionDoesNotCreateMultipleTermsAndNeverTruncates() {
        assertNull(stagePersonalTerm("", "乙,丙"))
        assertNull(stagePersonalTerm("", "乙，丙"))
        assertNull(stagePersonalTerm("", "乙\n丙"))
        assertNull(stagePersonalTerm("臺南", " 臺南 "))
        assertNull(stagePersonalTerm("甲", "𠮷".repeat(2048)))
        assertEquals(4096, stagePersonalTerm("", "甲".repeat(4096))!!.length)
        assertNull(stagePersonalTerm("", "甲".repeat(4097)))
    }
}
