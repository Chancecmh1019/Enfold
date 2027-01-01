package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RecoveredOrganizerTest {
    @Test fun returnsOriginalEvidenceWithoutNormalization() {
        val source = listOf("不寄附件", "下午 3 點報到", "記得帶学生证")
        val draft = RecoveredOrganizer.read(
            """{"title":"會議","category":"work","highlights":[3,1]}""", source, false,
        )
        assertEquals(listOf(source[2], source[0]), draft.evidence)
    }

    @Test fun rejectsFabricatedSourceReferences() {
        assertThrows(IllegalArgumentException::class.java) {
            RecoveredOrganizer.read("""{"title":"Notice","category":"general","highlights":[2]}""",
                listOf("Only one excerpt"), false)
        }
    }
}
