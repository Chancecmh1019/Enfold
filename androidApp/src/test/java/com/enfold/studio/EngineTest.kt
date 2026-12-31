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
