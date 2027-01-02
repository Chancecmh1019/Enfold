package com.enfold.studio

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReleaseDataStressTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test(timeout = 60_000)
    fun concurrentIngestRepeatedMembershipAndBackupRestorePreserveOriginals() = runBlocking {
        val originalRecords = CaptureStoreTest.MemoryRecords()
        val source = CaptureStore(temporary.newFolder("source"), originalRecords) {}
        val created = (0 until 8).map { worker ->
            async(Dispatchers.IO) {
                (0 until 32).map { slot ->
                    val sequence = worker * 32 + slot
                    val original = "原始內容，使用者的文字。 $sequence"
                    val row = source.captureAndReturn(listOf(
                        CaptureInput("file", "share", name = "fixture-$sequence.md", mime = "text/markdown") {
                            original.byteInputStream()
                        },
                    )).single()
                    row.id to original
                }
            }
        }.awaitAll().flatten()
        val originals = created.toMap()
        assertEquals(256, originals.size)
        assertEquals(originals.keys, source.list(false, "").mapTo(hashSetOf(), Capture::id))
        val discarded = created.filterIndexed { index, _ -> index % 4 == 0 }.map { it.first }
        val recovered = discarded.take(32).toSet()
        val keptInTrash = discarded.toSet() - recovered
        source.trashSelected(discarded.toSet())
        source.restoreSelected(recovered)
        assertEquals(keptInTrash, source.list(true, "").mapTo(hashSetOf(), Capture::id))

        val collections = (0 until 4).map { source.createCollection("Stress group $it") }
        val requested = collections.associateWith { originals.keys }
        (0 until 8).map {
            async(Dispatchers.IO) { source.addCollectionDestinations(requested) }
        }.awaitAll()
        val actual = source.library()
        assertEquals(896, actual.items.size)
        assertEquals(collections.toSet(), actual.collections.mapTo(hashSetOf(), ManualCollection::id))
        assertEquals(originals.keys - keptInTrash, actual.items.mapTo(hashSetOf(), CollectionItem::captureId))

        val bytes = ByteArrayOutputStream().also { source.export(it) }.toByteArray()
        val restored = CaptureStore(temporary.newFolder("restored"), CaptureStoreTest.MemoryRecords()) {}
        assertEquals(ImportResult(256, 0), restored.import(bytes.inputStream()))
        assertEquals(ImportResult(0, 256), restored.import(bytes.inputStream()))
        assertEquals(actual.collections.toSet(), restored.library().collections.toSet())
        assertEquals(actual.items.toSet(), restored.library().items.toSet())
        val restoredActive = restored.list(false, "")
        val restoredTrash = restored.list(true, "")
        assertEquals(keptInTrash, restoredTrash.mapTo(hashSetOf(), Capture::id))
        assertEquals(originals, (restoredActive + restoredTrash).associate { row ->
            row.id to restored.asset(requireNotNull(row.asset)).readText()
        })
        assertTrue((restoredActive + restoredTrash).all { it.kind == "file" && it.source == "share" })
    }
}
