package com.enfold.studio

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecordingEnvelopeTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun measuredWaveUsesRecordedAudioInTimeOrder() {
        val pcm = ByteArray(32_000)
        for (index in pcm.size / 2 until pcm.size step 2) {
            pcm[index + 1] = 0x40
        }
        val file = temporary.newFile()
        file.writeBytes(wavHeader(pcm.size) + pcm)
        val preview = recordingEnvelope(file)
        assertEquals(1000L, preview.duration)
        assertEquals(48, preview.peaks.size)
        assertTrue(preview.peaks.take(24).all { it == 0f })
        assertTrue(preview.peaks.drop(24).all { it == 0.5f })
    }

    @Test fun missingRecordingHasNoInventedWaveform() {
        val missing = File(temporary.newFolder(), "missing.wav")
        assertEquals(RecordingEnvelope(), recordingEnvelope(missing))
    }
}
