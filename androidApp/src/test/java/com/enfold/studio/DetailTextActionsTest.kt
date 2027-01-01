package com.enfold.studio

import org.junit.Assert.*
import org.junit.Test

class DetailTextActionsTest {
    private val capture = Capture("one", "image", "share", 0L, "", "not selected",
        "original", "image.png", "image/png", "asset", ocrText = "OCR raw", ocrCorrection = "校正原文，保留空白。\n")
    private val edited = OrganizedDoc(OrganizedType.Note, "整理標題", listOf(
        OrganizedSection("key", listOf(OrganizedItem("重要原句", 1, emptyList(), listOf(1)))),
    ))
    private val done = OrganizationJob(capture.id, status = "done",
        draft = OrganizerDraft("舊草稿", "general", listOf("不應混入的內容")), edited = edited)

    @Test fun organizedAndRecognizedAreSeparatePlainTextPayloads() {
        val choices = detailTextChoices(capture, done, mapOf("key" to "重點"))
        assertEquals(listOf(DetailTextKind.Organized, DetailTextKind.Recognized), choices.map { it.kind })
        assertEquals("整理標題\n\n重點\n– 重要原句", choices[0].text)
        assertEquals(capture.ocrCorrection, choices[1].text)
        assertFalse(choices.any { "original" in it.text || "asset" in it.text || "舊草稿" in it.text })
    }

    @Test fun omitAbsentAndInaccessibleChoices() {
        val recognized = DetailTextChoice(DetailTextKind.Recognized, capture.ocrCorrection!!)
        assertEquals(listOf(recognized), detailTextChoices(capture, done.copy(id = "another"), emptyMap()))
        assertEquals(listOf(recognized), detailTextChoices(capture.copy(review = """{"zone":"private"}"""), done, emptyMap()))
        assertEquals(listOf(recognized), detailTextChoices(capture,
            done.copy(status = "running", edited = null), emptyMap()))
        val noOcr = capture.copy(ocrText = null, ocrCorrection = null)
        assertTrue(detailTextChoices(noOcr, null, emptyMap()).isEmpty())
        assertEquals(DetailTextKind.Organized, detailTextChoices(noOcr, done, emptyMap()).single().kind)
    }

    @Test fun existingUnstructuredResultRemainsAvailable() {
        val choice = detailTextChoices(capture.copy(ocrText = null, ocrCorrection = null),
            done.copy(edited = null), emptyMap()).single()
        assertEquals("舊草稿\n\n不應混入的內容", choice.text)
    }

    @Test fun savedOrganizedTextRemainsTheTransferChoiceWhileAReplacementRuns() {
        val pending = done.copy(status = "running", edited = null)
        val revision = "我手動修正的內容。"
        val choices = detailTextChoices(capture, pending, emptyMap(), savedText = revision)
        assertEquals(revision, choices.first { it.kind == DetailTextKind.Organized }.text)
        assertEquals(capture.ocrCorrection, choices.first { it.kind == DetailTextKind.Recognized }.text)
        val excluded = detailTextChoices(capture.copy(excluded = true), pending, emptyMap(), savedText = revision)
        assertEquals(listOf(DetailTextKind.Recognized), excluded.map { it.kind })
    }
}
