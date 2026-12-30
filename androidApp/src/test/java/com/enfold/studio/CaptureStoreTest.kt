package com.enfold.studio

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CaptureStoreTest {
    @get:Rule val temporary = TemporaryFolder()

    private class MemoryRecords : Records {
        val rows = linkedMapOf<String, Capture>()
        val index = mutableMapOf<String, Set<String>>()
        override suspend fun list(trashed: Boolean) = rows.values.filter { it.trashed == trashed }
        override suspend fun match(trashed: Boolean, gram: String) =
            list(trashed).filter { gram in index[it.id].orEmpty() }
        override suspend fun all() = rows.values.toList()
        override suspend fun insert(rows: List<Capture>) {
            require(rows.none { it.id in this.rows })
            rows.forEach {
                this.rows[it.id] = it
                index[it.id] = it.grams().map(SearchGram::gram).toSet()
            }
        }
        override suspend fun edit(id: String, title: String, note: String) {
            val row = rows.getValue(id).copy(title = title, note = note)
            rows[id] = row
            index[id] = row.grams().map(SearchGram::gram).toSet()
        }
        override suspend fun trash(id: String, trashed: Boolean) {
            rows[id] = rows.getValue(id).copy(trashed = trashed)
        }
        override suspend fun delete(id: String) {
            if (rows[id]?.trashed == true) { rows.remove(id); index.remove(id) }
        }
    }

    private fun fixture(): Triple<File, MemoryRecords, CaptureStore> {
        val root = temporary.newFolder()
        val records = MemoryRecords()
        return Triple(root, records, CaptureStore(root, records) {})
    }

    private fun file(content: String = "original bytes") =
        CaptureInput("file", "file", name = "臺灣備忘.txt", mime = "text/plain") { content.byteInputStream() }

    @Test fun interruptedSaveLeavesNoRecordOrPublishedAsset() = runBlocking {
        val (root, records, store) = fixture()
        val broken = CaptureInput("file", "file", name = "broken.txt") {
            object : InputStream() {
                private var n = 0
                override fun read(): Int = if (n++ < 50) 42 else throw IOException("Interruption")
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (n++ > 0) throw IOException("Interruption")
                    b[off] = 42
                    return 1
                }
            }
        }
        assertTrue(runCatching { store.capture(listOf(file(), broken)) }.exceptionOrNull() is IOException)
        assertTrue(records.rows.isEmpty())
        assertTrue(File(root, "assets").listFiles().orEmpty().isEmpty())
        File(root, "staging").resolve("leftover.part").writeText("partial")
        store.recover()
        assertTrue(File(root, "staging").listFiles().orEmpty().isEmpty())
    }

    @Test fun backupRoundTripRejectsOverwriting() = runBlocking {
        val (_, original, source) = fixture()
        val (_, restored, dest) = fixture()
        source.capture(listOf(file(), file(), textInput("https://example.org", "entry")))
        source.trash(original.rows.values.first().id, true)
        val output = ByteArrayOutputStream()
        source.export(output)
        val bytes = output.toByteArray()
        dest.import(ByteArrayInputStream(bytes))
        assertEquals(original.rows, restored.rows)
        val asset = restored.rows.values.first().asset!!
        assertEquals("original bytes", dest.asset(asset).readText())
        assertTrue(runCatching { dest.import(ByteArrayInputStream(bytes)) }.isFailure)
        assertEquals(original.rows, restored.rows)

        val (_, rejected, fresh) = fixture()
        fun modified(traversal: Boolean): ByteArray {
            val result = ByteArrayOutputStream()
            ZipInputStream(bytes.inputStream()).use { input ->
                ZipOutputStream(result).use { zip ->
                    while (true) {
                        val entry = input.nextEntry ?: break
                        val assetEntry = entry.name.startsWith("assets/")
                        zip.putNextEntry(ZipEntry(if (assetEntry && traversal) "../escape" else entry.name))
                        if (assetEntry && !traversal) zip.write("tampered bytes".toByteArray()) else input.copyTo(zip)
                        zip.closeEntry()
                    }
                }
            }
            return result.toByteArray()
        }
        assertTrue(runCatching { fresh.import(modified(traversal = false).inputStream()) }.isFailure)
        assertTrue(runCatching { fresh.import(modified(traversal = true).inputStream()) }.isFailure)
        assertTrue(rejected.rows.isEmpty())
    }

    @Test fun chineseSearchUsesBigramsAndSingleCharacterFallback() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(file(), textInput("今日整理臺灣資料", "entry")))
        val textId = records.rows.values.last().id
        store.edit(textId, "閱讀清單", "明早備忘")
        assertEquals(2, store.list(false, "臺灣").size)
        assertEquals(2, store.list(false, "臺").size)
        assertEquals(listOf(textId), store.list(false, "閱讀").map(Capture::id))
        assertEquals(listOf(textId), store.list(false, "明早").map(Capture::id))
        assertTrue(store.list(false, "備忘讀").isEmpty())
    }

    @Test fun sharedAssetSurvivesUntilLastTrashedReferenceIsDeleted() = runBlocking {
        val (_, records, store) = fixture()
        store.capture(listOf(file(), file()))
        val (first, second) = records.rows.values.toList()
        assertNotEquals(first.id, second.id)
        assertEquals(first.asset, second.asset)
        val asset = store.asset(first.asset!!)
        store.trash(first.id, true)
        store.trash(second.id, true)
        store.destroy(first.id)
        assertTrue(asset.exists())
        store.trash(second.id, false)
        store.destroy(second.id)
        assertTrue(asset.exists())
        store.trash(second.id, true)
        store.destroy(second.id)
        assertFalse(asset.exists())
    }
}
