package com.enfold.studio.roadmap.recovery

import com.enfold.studio.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecoveryTest {
    @get:Rule val temp = TemporaryFolder()
    private fun fixture(): Pair<CaptureStoreTest.MemoryRecords, CaptureStore> {
        val records = CaptureStoreTest.MemoryRecords()
        return records to CaptureStore(temp.newFolder(), records) {}
    }

    @Test fun collisions() {
        val saved = Capture("r", "text", "entry", 0, "", "", "original", null, null, null)
        assertEquals(Collision.New, classifyRestore(saved, null))
        assertEquals(Collision.SameRecord, classifyRestore(saved, saved.copy(ocrAttempts = 2)))
        assertEquals(Collision.OriginalChanged, classifyRestore(saved, saved.copy(text = "new")))
        assertEquals(Collision.OriginalChanged, classifyRestore(saved, saved.copy(voiceAsset = "audio")))
        assertEquals(Collision.MetadataChanged, classifyRestore(saved, saved.copy(note = "edited")))
        assertEquals(Collision.Restricted, classifyRestore(saved, saved.copy(review = """{"zone":"private"}""")))
        assertEquals(Collision.Restricted, classifyRestore(saved.copy(excluded = true), saved))
    }

    @Test fun pagedRoundTrip() = runBlocking {
        val (source, first) = fixture()
        val (target, second) = fixture()
        repeat(32) { batch ->
            first.capture(List(32) { textInput("臺北票券 $batch-$it", "entry") })
        }
        val bytes = ByteArrayOutputStream().also { first.export(it) }.toByteArray()
        val cancelled = second.prepareRestore(bytes.inputStream())
        assertEquals(1024L, cancelled.preview.itemCount)
        cancelled.close()
        assertTrue(runCatching { cancelled.importInto(second) }.isFailure)
        assertTrue(target.rows.isEmpty())
        val prepared = second.prepareRestore(bytes.inputStream())
        assertEquals(ImportResult(1024, 0), prepared.importInto(second))
        assertEquals(source.rows, target.rows)
        assertEquals(1024, second.list(false, "票券").size)
        val id = target.rows.keys.first()
        second.edit(id, "Local", "Keep me")
        assertEquals(ImportResult(0, 1024), second.import(bytes.inputStream()))
        assertEquals("Keep me", target.rows.getValue(id).note)
    }

    @Test fun invalidTailCannotCommit() = runBlocking {
        val (_, from) = fixture()
        from.capture(listOf("one", "two").map { value ->
            CaptureInput("file", "file", name = "data.txt", mime = "text/plain") { value.byteInputStream() }
        })
        val bytes = ByteArrayOutputStream().also { from.export(it) }.toByteArray()
        for (omit in listOf(false, true)) {
            val (records, to) = fixture()
            to.capture(listOf(textInput("Preserve this note", "entry")))
            val before = records.rows.toMap()
            val bad = ByteArrayOutputStream()
            var assets = 0
            ZipOutputStream(bad).use { output ->
                ZipInputStream(bytes.inputStream()).use { input ->
                    while (true) {
                        val name = input.nextEntry?.name ?: break
                        val data = input.readBytes()
                        if (name.startsWith("assets/") && ++assets == 2) {
                            if (omit) continue
                            data[0] = 0
                        }
                        output.putNextEntry(ZipEntry(name))
                        output.write(data)
                        output.closeEntry()
                    }
                }
            }
            assertEquals(2, assets)
            assertTrue(runCatching { to.prepareRestore(bad.toByteArray().inputStream()).close() }.isFailure)
            assertEquals(before, records.rows)
        }
    }
}
