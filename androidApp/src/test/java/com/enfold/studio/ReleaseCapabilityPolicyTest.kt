package com.enfold.studio

import org.junit.Assert.*
import org.junit.Test

class ReleaseCapabilityPolicyTest {
    @Test fun stockReleaseDoesNotOfferModelOrDeveloperControls() {
        val result = ReleaseCapabilities.from("release", organizerUsable = false, speechUsable = false)
        assertFalse(result.canOrganize)
        assertFalse(result.canTranscribe)
        assertFalse(result.showDiagnostics)
        assertFalse(result.showOrganizationExperiment)
        assertFalse(result.mayGenerate(needsTranscript = false))
        assertFalse(result.mayRunBackground(needsTranscript = false))
        assertFalse(result.mayRunBackground(needsTranscript = true))
    }

    @Test fun modelsEnableOnlyTheWorkThePackageCanPerform() {
        val speechOnly = ReleaseCapabilities.from("preview", organizerUsable = false, speechUsable = true)
        assertTrue(speechOnly.canTranscribe)
        assertFalse(speechOnly.mayGenerate(needsTranscript = false))
        assertTrue(speechOnly.mayRunBackground(needsTranscript = true))
        assertFalse(speechOnly.mayRunBackground(needsTranscript = false))
        assertTrue(speechOnly.showDiagnostics)
        assertFalse(speechOnly.showOrganizationExperiment)

        val organizerOnly = ReleaseCapabilities.from("preview", organizerUsable = true, speechUsable = false)
        assertTrue(organizerOnly.mayGenerate(needsTranscript = false))
        assertFalse(organizerOnly.mayGenerate(needsTranscript = true))
        assertTrue(organizerOnly.showOrganizationExperiment)

        val productionWithModels = ReleaseCapabilities.from("release", organizerUsable = true, speechUsable = true)
        assertTrue(productionWithModels.mayGenerate(needsTranscript = true))
        assertFalse(productionWithModels.showDiagnostics)
        assertFalse(productionWithModels.showOrganizationExperiment)

        val debugWithoutModels = ReleaseCapabilities.from("debug", organizerUsable = false, speechUsable = false)
        assertTrue(debugWithoutModels.showDiagnostics)
        assertFalse(debugWithoutModels.showOrganizationExperiment)
    }

    @Test fun savedTranscriptRemainsEditableWithoutWeightsButNotForProtectedRows() {
        val row = Capture("capture", "file", "entry", 0, "", "", null, null, "audio/wav", "audio",
            review = """{"asr":"Previously recognized","transcript":"Edited text"}""")
        assertTrue(row.hasEditableTranscript())
        assertTrue(row.copy(review = """{"transcript":"Edited text"}""").hasEditableTranscript())
        assertTrue(row.copy(review = """{"asr":"Previously recognized","transcript":""}""").hasEditableTranscript())
        assertFalse(row.copy(review = """{"asr":null,"transcript":""}""").hasEditableTranscript())
        assertFalse(row.copy(review = """{"zone":"private","asr":"Private"}""").hasEditableTranscript())
        assertFalse(row.copy(excluded = true).hasEditableTranscript())
        assertFalse(row.copy(trashed = true).hasEditableTranscript())
        assertFalse(row.copy(review = """{"asr":""}""").hasEditableTranscript())
        assertFalse(row.copy(review = "invalid").hasEditableTranscript())
    }
}
