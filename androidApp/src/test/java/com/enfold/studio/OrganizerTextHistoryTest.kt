package com.enfold.studio

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OrganizerTextHistoryTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun savesOneRevisionAtATimeAndReopensWithExactText() {
        val directory = temporary.newFolder()
        val initial = OrganizerTextHistory(directory)
        assertNull(initial.save("capture", null, "Machine draft", "Machine draft"))
        val first = checkNotNull(initial.save("capture", null, "Machine draft", "編輯第一版\n  Keep spacing."))
        val second = checkNotNull(initial.save("capture", first.number, "New machine result", "編輯第二版\n"))
        assertEquals(second, initial.save("capture", second.number, "Another machine result", second.text))

        val reopened = OrganizerTextHistory(directory)
        val page = reopened.page("capture", 0, 10)
        assertEquals("Machine draft", page.original)
        assertEquals(second, page.current)
        assertEquals(listOf(second, first), page.versions)
        assertEquals(listOf(first), reopened.page("capture", 1, 1).versions)
    }

    @Test fun staleEditorCannotOverwriteACommittedRevision() {
        val history = OrganizerTextHistory(temporary.newFolder())
        val saved = history.save("capture", null, "machine", "first edit")
        assertThrows(IllegalStateException::class.java) {
            history.save("capture", null, "machine", "stale edit")
        }
        assertEquals(saved, history.latest("capture"))
        assertEquals(1, history.page("capture", 0, 10).versions.size)
    }

    @Test fun permanentDeletionRemovesOnlyTheSelectedHistory() {
        val history = OrganizerTextHistory(temporary.newFolder())
        history.save("one", null, "draft", "saved")
        history.save("two", null, "draft", "retained")
        history.discard(listOf("one"))
        assertNull(history.latest("one"))
        assertEquals("retained", history.latest("two")?.text)
        assertThrows(IllegalArgumentException::class.java) { history.latest("../two") }
    }

    @Test fun abandonedTemporaryFilesAreNotCountedAsRevisions() {
        val directory = temporary.newFolder()
        val history = OrganizerTextHistory(directory)
        val saved = history.save("capture", null, "baseline", "edited")
        directory.resolve("capture/9.abandoned.tmp").writeText("unsaved")
        assertEquals(listOf(saved), history.page("capture", 0, 10).versions)
    }
}
