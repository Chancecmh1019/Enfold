package com.enfold.studio

import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EncryptedBackupTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun encryptedBackupRoundTrip() = runBlocking {
        val (source, original) = sourceFixture()
        val encrypted = encrypt(source)
        val target = fixture()
        val input = encrypted.inputStream().buffered()
        assertTrue(EncryptedBackup.isEncrypted(input))
        assertEquals(ImportResult(2, 0), target.store.importEncrypted(input, password()))
        assertEquals(original.rows, target.records.rows)
        val hash = original.rows.values.firstNotNullOf(Capture::asset)
        assertArrayEquals(source.asset(hash).readBytes(), target.store.asset(hash).readBytes())
        assertStagingEmpty(target.root)
    }

    @Test fun wrongPasswordIsRejectedWithoutImporting() = runBlocking {
        val (source) = sourceFixture()
        val encrypted = encrypt(source)
        val target = fixture()
        val result = runCatching {
            target.store.importEncrypted(encrypted.inputStream(), "not the password".toCharArray())
        }
        assertTrue(result.exceptionOrNull() is EncryptedBackup.AuthenticationException)
        assertNothingImported(target)
    }

    @Test fun tamperedOrTruncatedBackupIsRejectedIncludingAfterAnAuthenticatedPrefix() = runBlocking {
        val (source) = sourceFixture()
        val encrypted = encrypt(source)
        assertTrue(encrypted.size > 64 * 1024 + 25)
        val changed = encrypted.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        // An intact first ciphertext segment is not enough to make the archive valid.
        val truncated = encrypted.copyOf(encrypted.size - 5)
        val appended = encrypted + 0.toByte()
        for (malformed in listOf(changed, truncated, appended)) {
            val target = fixture()
            val result = runCatching {
                target.store.importEncrypted(malformed.inputStream(), password())
            }
            assertTrue(result.exceptionOrNull() is EncryptedBackup.AuthenticationException)
            assertNothingImported(target)
        }
    }

    private data class Fixture(val root: File, val records: CaptureStoreTest.MemoryRecords, val store: CaptureStore)

    private fun fixture(): Fixture {
        val root = temporary.newFolder()
        val records = CaptureStoreTest.MemoryRecords()
        return Fixture(root, records, CaptureStore(root, records) {})
    }

    private fun assertStagingEmpty(root: File) {
        assertTrue(File(root, "staging").listFiles().orEmpty().isEmpty())
    }

    private fun assertNothingImported(target: Fixture) {
        assertTrue(target.records.rows.isEmpty())
        assertTrue(File(target.root, "assets").listFiles().orEmpty().isEmpty())
        assertStagingEmpty(target.root)
    }

    private suspend fun sourceFixture(): Pair<CaptureStore, CaptureStoreTest.MemoryRecords> {
        val (_, records, store) = fixture()
        // Poorly compressible data spans more than one encrypted segment.
        val asset = Random(121).nextBytes(96_000)
        store.capture(listOf(
            textInput("Meeting notes", "entry"),
            CaptureInput("file", "file", name = "fixture.bin", mime = "application/octet-stream") { asset.inputStream() },
        ))
        return store to records
    }

    private fun password() = "enfold 繁體中文 test password".toCharArray()

    private suspend fun encrypt(store: CaptureStore): ByteArray {
        val out = ByteArrayOutputStream()
        EncryptedBackup.encrypt(out, password(), store::export)
        return out.toByteArray()
    }
}
