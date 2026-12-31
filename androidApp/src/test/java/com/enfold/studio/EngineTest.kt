package com.enfold.studio

import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EngineTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun verifyBeforePublishingAndKeepEarlierVersion() = runBlocking {
        val data = "synthetic".toByteArray()
        val hash = MessageDigest.getInstance("SHA-256").digest(data).hex()
        val files = ModelFiles(temp.newFolder())
        assertTrue(runCatching { files.install(data.inputStream(), "0".repeat(64), "test") }.isFailure)
        assertTrue(files.packages().isEmpty())
        files.install(data.inputStream(), hash, "test")
        assertTrue(runCatching { files.install(data.inputStream(), hash, "bad") }.isFailure)
        assertEquals(hash, files.packages().single().name)
    }

    @Test fun installedModelRejectsAnIncompleteOrInconsistentManifest() = runBlocking {
        val data = "synthetic".toByteArray()
        val hash = MessageDigest.getInstance("SHA-256").digest(data).hex()
        val files = ModelFiles(temp.newFolder())
        val folder = files.install(data.inputStream(), hash, "test")
        val manifest = folder.resolve("manifest.json")
        val original = manifest.readText()
        val variants = listOf(
            original.replace("\"version\":1", "\"version\":2"),
            original.replace("\"bytes\":9", "\"bytes\":8"),
            original.replace("\"network\":false", "\"network\":true"),
            original.replace(hash, "0".repeat(64)),
            "{",
        )
        variants.forEach { invalid ->
            assertNotEquals(original, invalid)
            manifest.writeText(invalid)
            assertTrue(files.packages().isEmpty())
        }
        manifest.delete()
        assertTrue(files.packages().isEmpty())
        manifest.writeText(original)
        assertEquals(folder, files.packages().single())
    }

    @Test fun explicitVerificationDetectsSameSizeCorruption() = runBlocking {
        val data = "synthetic".toByteArray()
        val hash = MessageDigest.getInstance("SHA-256").digest(data).hex()
        val files = ModelFiles(temp.newFolder())
        val folder = files.install(data.inputStream(), hash, "test")
        val payload = folder.resolve("package")
        assertEquals(payload, files.verifiedPayload(folder))
        payload.writeBytes(data.reversedArray())
        assertEquals(listOf(folder), files.packages())
        assertTrue(runCatching { files.verifiedPayload(folder) }.isFailure)
        assertEquals(data.size.toLong(), payload.length())
    }

    @Test fun contradictoryManifestIsRejectedBeforeUnpacking() = runBlocking {
        val bytes = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bytes).use { out ->
            for (path in listOf("am/final.mdl", "conf/mfcc.conf")) {
                out.putNextEntry(java.util.zip.ZipEntry(path))
                out.write(42)
            }
        }
        val data = bytes.toByteArray()
        val hash = MessageDigest.getInstance("SHA-256").digest(data).hex()
        val files = ModelFiles(temp.newFolder())
        val folder = files.install(data.inputStream(), hash, "test")
        val stage = temp.newFolder()
        assertEquals(stage, unpackModel(folder, stage))
        val manifest = folder.resolve("manifest.json")
        manifest.writeText(manifest.readText().replace(hash, "1".repeat(64)))
        val rejected = temp.newFolder()
        assertTrue(runCatching { unpackModel(folder, rejected) }.isFailure)
        assertTrue(rejected.listFiles().orEmpty().isEmpty())
    }

    @Test fun wavAndTraversalGuards() = runBlocking {
        val header = wavHeader(32000)
        assertEquals(44, header.size)
        assertEquals(32000, java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(40))
        val bytes = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(bytes).use {
            it.putNextEntry(java.util.zip.ZipEntry("../outside"))
            it.write(42)
        }
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()).hex()
        val installed = ModelFiles(temp.newFolder()).install(bytes.toByteArray().inputStream(), hash, "test")
        val stage = temp.newFolder()
        assertTrue(runCatching { unpackModel(installed, stage) }.isFailure)
        assertFalse(java.io.File(stage.parentFile, "outside").exists())
    }

    @Test fun tablesAndFocusRespectExclusions() = runBlocking {
        val a = Capture("test", "text", "entry", 0, "A", "", "TWD 94", null, null, null,
            review = """{"state":"draft"}""")
        val rows = listOf(a, a.copy(id = "private", excluded = true), a.copy(id = "deleted", trashed = true))
        val table = compare(rows, Template.Offer)
        val price = table.single().first()
        assertEquals("test", price.source)
        assertEquals("TWD 94", price.fact?.value)
        assertTrue(tableCsv(table, emptySet()).contains("TWD 94"))
        assertFalse(tableCsv(table, setOf(price)).contains("TWD 94"))
        val today = java.time.LocalDate.of(2026, 12, 31)
        assertEquals(listOf(a), focusRows(rows, "Text", FocusTrigger.Drafts, today))
        assertTrue(focusRows(rows, "Image", FocusTrigger.Drafts, today).isEmpty())
        assertTrue(csvCell("\t=1").startsWith("\"'"))
        assertTrue(csvCell("  +1").startsWith("\"'"))
    }

    @Test fun extractedValuesAreLiteralAndExcludedItemsAbstain() = runBlocking {
        val text = "課程 NT$500 連絡 demo@example.org"
        val row = Capture("test", "text", "entry", 0, "", "", text, null, null, null)
        RuleEngine().use { engine ->
            val result = engine.run(row) as Decision.Evidence
            assertEquals(2, result.facts.size)
            result.facts.forEach { assertEquals(it.value, text.substring(it.span)) }
            assertEquals(Decision.Abstain, engine.run(row.copy(excluded = true)))
            engine.cancel()
            assertEquals(Decision.Unavailable, engine.run(row))
        }
    }
}
