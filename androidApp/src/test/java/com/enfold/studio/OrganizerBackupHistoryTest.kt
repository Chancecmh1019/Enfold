package com.enfold.studio

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OrganizerBackupHistoryTest {
    @get:Rule val temporary = TemporaryFolder()

    private data class Fixture(val root: File, val records: CaptureStoreTest.MemoryRecords, val store: CaptureStore)

    private fun fixture(): Fixture {
        val root = temporary.newFolder()
        val records = CaptureStoreTest.MemoryRecords()
        return Fixture(root, records, CaptureStore(root, records) {})
    }

    private suspend fun capture(fixture: Fixture, text: String): Capture {
        fixture.store.capture(listOf(CaptureInput("text", "entry", text = text)))
        return fixture.records.rows.values.last()
    }

    private suspend fun CaptureStore.zip(scope: BackupScope = BackupScope.All): ByteArray =
        ByteArrayOutputStream().also { export(it, scope) }.toByteArray()

    @Test fun plainAndSelectedBackupsPreserveEveryRevisionAndUnchangedOriginal() = runBlocking {
        val source = fixture()
        val row = capture(source, "Unchanged source")
        capture(source, "Not selected")
        // Supplementary character straddles a piece boundary. Avoid loss or surrogate substitution.
        val original = "甲".repeat(23_999) + "𠮷" + "\u0001".repeat(26_000) + "\n  preserved"
        val first = checkNotNull(source.store.saveOrganizedText(row.id, null, original, "第一版\n"))
        var current = first
        repeat(24) { n ->
            current = checkNotNull(source.store.saveOrganizedText(row.id, current.number, "ignored", "Correction $n"))
        }
        source.records.putReviewAudit(listOf(ReviewAudit(row.id, source.records.lastReviewAuditPosition(row.id) + 1L,
            """{"destination":"local","decision":"draft"}""")))
        val before = source.store.organizedTextPage(row.id, 0, 64)
        assertEquals(original, before.original)
        assertEquals(current, before.current)
        assertEquals(25, before.versions.size)
        assertEquals(first, before.versions.last())
        assertEquals(1, source.store.reviewAudit(row.id, 0, 16).size)

        val target = fixture()
        assertEquals(ImportResult(1, 0), target.store.import(source.store.zip(BackupScope.Items(setOf(row.id))).inputStream()))
        assertEquals(before, target.store.organizedTextPage(row.id, 0, 64))
        assertEquals(row, target.records.rows.getValue(row.id))
        val markdown = ByteArrayOutputStream().also { target.store.readable(it, Readable.Markdown) }.toString("UTF-8")
        assertTrue("Organized text before editing" in markdown)
        assertTrue("Correction 23" in markdown && "第一版" in markdown)
        assertEquals(1, target.store.reviewAudit(row.id, 0, 64).size)

        // Repeated restore preserves newer local edits and does not merge backup history.
        val edited = target.store.saveOrganizedText(row.id, current.number, "ignored", "Local edit")
        assertEquals(ImportResult(1, 1), target.store.import(source.store.zip().inputStream()))
        assertEquals(edited, target.store.organizedTextLatest(row.id))
        assertEquals(26, target.store.organizedTextPage(row.id, 0, 64).versions.size)
    }

    @Test fun encryptedBackupUsesTheSameOrganizerHistoryAndRetainsTheSource() = runBlocking {
        val source = fixture()
        val row = capture(source, "原稿")
        source.store.saveOrganizedText(row.id, null, "原始機器草稿", "修訂後的內容\n")
        val out = ByteArrayOutputStream()
        EncryptedBackup.encrypt(out, "history backup test".toCharArray(), source.store::export)
        val destination = fixture()
        assertEquals(ImportResult(1, 0), destination.store.importEncrypted(
            out.toByteArray().inputStream(), "history backup test".toCharArray()))
        assertEquals(source.store.organizedTextPage(row.id, 0, 16), destination.store.organizedTextPage(row.id, 0, 16))
        assertEquals("原稿", destination.records.rows.getValue(row.id).text)
    }

    @Test fun incompleteHistoryCannotImportTheCaptureOrLeaveStaging() = runBlocking {
        val source = fixture()
        val row = capture(source, "Original")
        source.store.saveOrganizedText(row.id, null, "machine", "𠮷".repeat(14_000))
        val reordered = rewrite(source.store.zip()) { name, bytes ->
            if (name == "review-audit.jsonl") {
                val lines = bytes.decodeToString().trimEnd().split('\n')
                check(lines.size == 3)
                (lines.dropLast(1).joinToString("\n") + "\n").encodeToByteArray()
            } else bytes
        }
        val target = fixture()
        assertTrue(runCatching { target.store.import(reordered.inputStream()) }.isFailure)
        assertTrue(target.records.rows.isEmpty())
        assertTrue(target.root.resolve("staging").listFiles().orEmpty().isEmpty())
    }

    @Test fun legacySidecarIsMigratedOnceWithoutRemovingIt() = runBlocking {
        val source = fixture()
        val row = capture(source, "Original capture")
        val directory = temporary.newFolder()
        val legacy = OrganizerTextHistory(directory)
        val first = checkNotNull(legacy.save(row.id, null, "Original organizer", "First edit"))
        val second = checkNotNull(legacy.save(row.id, first.number, "Ignored", "Second edit"))
        source.store.legacyOrganizerHistory = legacy
        val target = fixture()
        assertEquals(ImportResult(1, 0), target.store.import(source.store.zip().inputStream()))
        assertEquals(legacy.page(row.id, 0, 16), target.store.organizedTextPage(row.id, 0, 16))
        assertEquals(second, legacy.latest(row.id))
        val third = source.store.saveOrganizedText(row.id, second.number, "Ignored again", "DB-only edit")
        assertEquals(third, source.store.organizedTextLatest(row.id))
        assertEquals(second, legacy.latest(row.id))
        assertTrue(directory.resolve(row.id).isDirectory)
    }

    @Test fun oldVersionsStillRestoreWithoutBorrowingHistoryFromAnOrphan() = runBlocking {
        val source = fixture()
        val row = capture(source, "Legacy source")
        for (version in 1..6) {
            val destination = fixture()
            val legacy = OrganizerTextHistory(temporary.newFolder())
            legacy.save(row.id, null, "Old original", "Orphaned edit")
            destination.store.legacyOrganizerHistory = legacy
            val oldZip = rewrite(source.store.zip()) { name, bytes ->
                when {
                    name == "manifest.json" ->
                        JSONObject(bytes.decodeToString()).put("schemaVersion", version).toString().encodeToByteArray()
                    name in setOf("collections.jsonl", "collection-items.jsonl") && version < 3 -> null
                    name in setOf("ocr-versions.jsonl", "review-audit.jsonl") && version < 5 -> null
                    else -> bytes
                }
            }
            assertEquals("v$version", ImportResult(1, 0), destination.store.import(oldZip.inputStream()))
            assertEquals(row, destination.records.rows.getValue(row.id))
            assertNull(destination.store.organizedTextLatest(row.id))
            assertEquals("Orphaned edit", legacy.latest(row.id)?.text)
            assertTrue(destination.store.reviewAudit(row.id, 0, 16).isEmpty())
            // The device-local orphan marker is deliberately not part of a portable backup.
            val secondDestination = fixture()
            assertEquals(ImportResult(1, 0), secondDestination.store.import(destination.store.zip().inputStream()))
            assertNull(secondDestination.store.organizedTextLatest(row.id))
        }
    }

    private fun rewrite(input: ByteArray, transform: (String, ByteArray) -> ByteArray?): ByteArray {
        val out = ByteArrayOutputStream()
        ZipInputStream(input.inputStream()).use { before ->
            ZipOutputStream(out).use { after ->
                while (true) {
                    val entry = before.nextEntry ?: break
                    val data = transform(entry.name, before.readBytes())
                    if (data != null) {
                        after.putNextEntry(ZipEntry(entry.name))
                        after.write(data)
                        after.closeEntry()
                    }
                }
            }
        }
        return out.toByteArray()
    }
}
