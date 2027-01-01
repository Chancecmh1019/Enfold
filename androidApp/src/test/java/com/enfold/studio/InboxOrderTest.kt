package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Test

class InboxOrderTest {
    @Test
    fun newestFirstWithStableTiesAcrossCaptureTypes() {
        fun row(id: String, created: Long, kind: String) =
            Capture(id, kind, "file", created, id, "", null, null, null, null)
        val values = listOf(row("a", 20, "text"), row("z", 3, "file"),
            row("b", 20, "image"), row("e", 100, "pdf"))
        assertEquals(listOf("e", "b", "a", "z"), chronologicalInbox(values).map { it.id })
        assertEquals(listOf("e", "b", "a", "z"), chronologicalInbox(values.reversed()).map { it.id })
    }
}
