package com.enfold.studio

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OrganizerOcrLayoutTest {
    @get:Rule val temporary = TemporaryFolder()

    private val raw = "演出資訊\n重複\n\n重複 "
    private val lines = listOf(
        OrganizerOcrLine("演出資訊", 0, 0, 0, 10, 260, 60),
        OrganizerOcrLine("重複", 0, 1, 10, 110, 100, 150),
        OrganizerOcrLine("重複", 1, 2, null, null, null, null),
    )
    private val asset = "a".repeat(64)

    @Test fun keepsOrderAndBoxesWithoutDuplicatingWords() {
        val bytes = checkNotNull(OrganizerOcrLayout.encode(raw, asset, lines))
        assertEquals(lines, OrganizerOcrLayout.decode(raw, asset, bytes))
        assertFalse(bytes.toString(Charsets.UTF_8).contains("演出資訊"))
        assertNull(OrganizerOcrLayout.decode("新內容\n重複\n\n重複 ", asset, bytes))
        assertNull(OrganizerOcrLayout.decode(raw, "b".repeat(64), bytes))
    }

    @Test fun fallsBackForMissingMisalignedOrCorruptGeometry() {
        assertNull(OrganizerOcrLayout.encode(raw, asset, lines.drop(1)))
        assertNull(OrganizerOcrLayout.encode("介面\n$raw", asset, lines))
        assertNull(OrganizerOcrLayout.encode(raw, asset, lines.toMutableList().apply { set(0, first().copy(right = -1)) }))
        val bytes = checkNotNull(OrganizerOcrLayout.encode(raw, asset, lines))
        assertNull(OrganizerOcrLayout.decode(raw, asset, bytes.copyOf(bytes.size - 1)))
        assertNull(OrganizerOcrLayout.decode(raw, asset, bytes + 0.toByte()))
    }

    @Test fun usesOnlyTheCurrentOcrTicketAndLeavesRawBackupsUntouched() = runBlocking {
        val root = File(temporary.newFolder(), "inbox")
        val records = CaptureStoreTest.MemoryRecords()
        val store = CaptureStore(root, records) {}
        store.capture(listOf(CaptureInput("image", "photo", name = "original.png") { "fixture".byteInputStream() }))
        val initial = records.rows.values.single()
        store.cancelOcr(initial.id)
        store.queueOcr(initial.id)
        val current = records.rows.getValue(initial.id)
        store.completeOcr(initial.id, checkNotNull(initial.ocrTicket), raw, layout = lines)
        assertNull(store.organizerLayout(records.rows.getValue(initial.id)))
        store.completeOcr(current.id, checkNotNull(current.ocrTicket), raw, layout = lines)
        val recognized = records.rows.getValue(current.id)
        assertEquals(raw, recognized.ocrText)
        assertEquals(lines, store.organizerLayout(recognized))
        assertEquals(lines, CaptureStore(root, records) {}.organizerLayout(recognized))
        val backup = ByteArrayOutputStream().also { store.export(it) }
        ZipInputStream(backup.toByteArray().inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                assertFalse(entry.name.contains("ocr-layout"))
            }
        }
        store.correctOcr(current.id, "手動校訂")
        val correction = records.rows.getValue(current.id)
        assertEquals(raw, correction.ocrText)
        assertEquals("手動校訂", correction.searchableOcr())
        assertNull(store.organizerLayout(correction))
        assertFalse(File(root, "ocr-layouts/${current.id}.bin").exists())
    }

    @Test fun excludesLayoutFromPrivateOrPermanentlyDeletedItems() = runBlocking {
        val root = File(temporary.newFolder(), "inbox")
        val records = CaptureStoreTest.MemoryRecords()
        val store = CaptureStore(root, records) {}
        store.capture(listOf(CaptureInput("image", "photo", name = "original.png") { "fixture".byteInputStream() }))
        val row = records.rows.values.single()
        store.completeOcr(row.id, checkNotNull(row.ocrTicket), raw, layout = lines)
        val sidecar = File(root, "ocr-layouts/${row.id}.bin")
        assertTrue(sidecar.exists())
        val recognized = records.rows.getValue(row.id)
        assertNotNull(store.organizerLayout(recognized))
        assertNull(store.organizerLayout(recognized.copy(review = "{")))
        store.saveReview(recognized, """{"zone":"private"}""", true)
        assertNull(store.organizerLayout(recognized))
        assertFalse(sidecar.exists())

        store.capture(listOf(CaptureInput("image", "photo", name = "second.png") { "fixture".byteInputStream() }))
        val second = records.rows.values.single { it.id != row.id }
        store.completeOcr(second.id, checkNotNull(second.ocrTicket), raw, layout = lines)
        val secondSidecar = File(root, "ocr-layouts/${second.id}.bin")
        assertTrue(secondSidecar.exists())
        store.trash(second.id, true)
        assertEquals(listOf(second.id), store.destroySelected(setOf(second.id)))
        assertFalse(secondSidecar.exists())
        assertTrue(store.asset(checkNotNull(row.asset)).exists())
    }
}
