package com.enfold.studio

import org.junit.Assert.*
import org.junit.Test

class MemoryPreferenceDraftTest {
    @Test fun addAppendsWithoutReorderingEarlierEntriesOrChangingTheirIds() {
        val saved = listOf(SavedMemory("a", "Zebra"), SavedMemory("b", "Apple"))
        val staged = stageMemory(saved, "  中文詞組  含空格  ", "c")
        assertEquals(listOf("a", "b", "c"), staged.map(SavedMemory::id))
        assertEquals(saved, staged.take(2))
        assertEquals("中文詞組  含空格", staged.last().text)
        assertEquals(listOf("a", "b"), saved.map(SavedMemory::id))
    }

    @Test fun maximumAndDuplicatesAreRejectedWithoutChangingDraft() {
        val saved = listOf(SavedMemory("a", "Apple"))
        assertEquals(saved, stageMemory(saved, "  APPLE ", "b"))
        assertEquals(saved, stageMemory(saved, "new\nline", "b"))
        assertEquals(saved, stageMemory(saved, "a".repeat(MAX_MEMORY_CHARS + 1), "b"))
        assertEquals(saved, stageMemory(saved, "valid", "a"))
        val full = List(MAX_SAVED_MEMORIES) { SavedMemory(it.toString(), "Item $it") }
        assertEquals(full, stageMemory(full, "Extra", "extra"))
    }
}
