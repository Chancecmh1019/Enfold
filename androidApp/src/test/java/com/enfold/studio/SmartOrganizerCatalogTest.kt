package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartOrganizerCatalogTest {
    @Test fun activeCatalogIsOrderedAndHasOneRecommendation() {
        val models = SmartOrganizerModel.entries
        assertEquals(listOf("play_lfm25_26b", "play_granite_dense", "play_lfm2_700m",
            "play_gemma3_1b", "play_lfm2_12b"), models.map { it.pack })
        assertEquals(listOf(SmartOrganizerModel.Lfm25_26b), models.filter { it.recommended })
        assertEquals(listOf(SmartOrganizerModel.Gemma3_1b), models.filter { it.requiresGemmaTerms })
        for (model in models) {
            assertEquals(model.pack, model.packId().module)
            assertEquals(model, model.packId().model)
            assertEquals(model.asset, model.packId().filename)
            assertTrue(model.bytes in 1..1_494_999_999L)
            assertTrue(model.sha256.matches(Regex("[a-f0-9]{64}")))
        }
    }

    @Test fun retirementDoesNotPromoteOrEraseAnOldSelection() {
        for (legacy in listOf(PlayOrganizerPack.Lfm, PlayOrganizerPack.Granite, PlayOrganizerPack.ReAligned)) {
            assertNull(SmartOrganizerModel.fromId(legacy.name))
            assertNull(legacy.model)
            assertTrue(legacy.filename.endsWith(".gguf"))
        }
        assertNull(SmartOrganizerModel.fromId(null))
        assertNull(SmartOrganizerModel.fromId("unknown"))
    }
}
