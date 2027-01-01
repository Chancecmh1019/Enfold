package com.enfold.studio

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VoiceDraftFilesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun recordingIsPrivateUntilTheExplicitCommitAndRetryIsIdempotent() = runBlocking {
        val records = CaptureStoreTest.MemoryRecords()
        val store = CaptureStore(temp.newFolder(), records) {}
        val folder = temp.newFolder()
        val files = VoiceDraftFiles(folder) {}
        val file = requireNotNull(files.start())
        file.writeBytes(wavHeader(0) + byteArrayOf(0, 1, 2, 3))
        files.finalize(file)
        files.stopped(file)
        val confirmation = VoiceConfirmation(store)
        assertFalse(confirmation.alreadySaved(file))
        assertTrue(records.rows.isEmpty())
        assertNull(files.takeLatest())

        confirmation.send(file)
        assertTrue(confirmation.alreadySaved(file))
        val beforeRetry = records.rows.toMap()
        val collision = temp.newFolder().resolve(file.name).apply {
            writeBytes(wavHeader(2) + byteArrayOf(0, 1))
        }
        assertTrue(runCatching { confirmation.send(collision) }.isFailure)
        assertEquals(beforeRetry, records.rows)
        // Simulate an abrupt exit after Room committed but before the staging draft was deleted.
        val recovered = VoiceDraftFiles(folder) {}
        val sameFile = requireNotNull(recovered.takeLatest())
        VoiceConfirmation(store).send(sameFile)
        assertEquals(beforeRetry, records.rows)
        recovered.remove(sameFile)
        assertFalse(sameFile.exists())
        val asset = store.asset(requireNotNull(records.rows.values.single().asset))
        assertArrayEquals(wavHeader(4) + byteArrayOf(0, 1, 2, 3), asset.readBytes())
    }

    @Test fun interruptedPcmCanBeReviewedOrDiscardedWithoutPublishing() {
        val folder = temp.newFolder()
        var syncs = 0
        val files = VoiceDraftFiles(folder) { syncs++ }
        val draft = requireNotNull(files.start())
        assertNull(files.start())
        draft.writeBytes(wavHeader(0) + byteArrayOf(0, 1, 2))
        files.release(draft)
        val recovered = requireNotNull(files.takeLatest())
        assertEquals(draft, recovered)
        files.finalize(recovered)
        assertArrayEquals(wavHeader(2) + byteArrayOf(0, 1), recovered.readBytes())
        files.remove(recovered)
        assertNull(files.takeLatest())
        assertEquals(2, syncs)
    }

    @Test fun rejectsUnrelatedFilesAndKeepsOriginalBytesForUnsupportedHeader() {
        val folder = temp.newFolder()
        val files = VoiceDraftFiles(folder) {}
        val invalid = File(folder, "voice-invalid.wav").apply { writeBytes(ByteArray(50)) }
        assertNull(voiceDraftId(invalid))
        assertNull(files.takeLatest())

        val candidate = requireNotNull(files.start())
        val bytes = ByteArray(46) { 7 }
        candidate.writeBytes(bytes)
        assertTrue(runCatching { files.finalize(candidate) }.isFailure)
        assertArrayEquals(bytes, candidate.readBytes())
    }
}
