package com.enfold.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureTitleTest {
    @Test fun filenameOrFirstLinePlaceholdersAreNotUserTitles() {
        assertNull(userCaptureTitle("2176.png", "2176.png", null))
        assertNull(userCaptureTitle("voice-012.wav", "voice-012.wav", null))
        assertNull(userCaptureTitle("Natural first line", null, "Natural first line\nSecond line"))
        assertNull(userCaptureTitle("", null, null))
    }

    @Test fun explicitTitleTakesPrecedenceOverCapturedNameOrText() {
        assertEquals("Exhibition plan", userCaptureTitle("Exhibition plan", "2176.png", null))
        assertEquals("Meeting notes", userCaptureTitle("Meeting notes", null, "Original first line"))
    }
    @Test fun generatedTitleReplacesTheFilenameOnlyWhenAvailable() {
        assertNull(effectiveCaptureTitle("2176.png", "2176.png", null, CaptureTitleProgress(null, true)))
        val done = CaptureTitleProgress("Collection overview", false)
        assertEquals("Collection overview", effectiveCaptureTitle("2176.png", "2176.png", null, done))
        assertEquals("My notes", effectiveCaptureTitle("My notes", "2176.png", null, done))
    }
}
