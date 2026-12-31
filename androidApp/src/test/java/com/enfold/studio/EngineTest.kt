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
        assertEquals(listOf(a), focusRows(rows, "Text"))
        assertTrue(focusRows(rows, "Image").isEmpty())
        assertTrue(csvCell("\t=1").startsWith("\"'"))
        assertTrue(csvCell("  +1").startsWith("\"'"))
    }

    @Test fun focusIgnoresPrivateZoneEvenWhenExclusionFlagIsMissing() {
        val visible = Capture("visible", "text", "entry", 0, "", "", "Action", null, null, null,
            review = """{"state":"draft","zone":"work"}""")
        val hidden = visible.copy(id = "private", review = """{"state":"draft","zone":"private"}""")
        assertEquals(listOf(visible), focusRows(listOf(visible, hidden), "All"))
        assertTrue(focusRows(listOf(hidden), "Text").isEmpty())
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
