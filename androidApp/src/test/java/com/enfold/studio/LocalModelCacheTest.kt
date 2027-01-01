package com.enfold.studio

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class LocalModelCacheTest {
    @Test fun onlyThePreparedCopyAndInterruptedStageAreIncluded() {
        val directory = Files.createTempDirectory("enfold-model-cache").toFile()
        try {
            val models = directory.resolve("local-ai").apply { mkdir() }
            val cache = LocalModelCache(models, "ab".repeat(32))
            cache.verified.writeText("current")
            cache.staged.writeText("temp")
            val unrelated = models.resolve("unrelated.gguf").apply { writeText("keep") }
            val original = directory.resolve("notes").apply { writeText("keep original") }
            assertEquals(11L, cache.bytes())
            assertTrue(cache.clear())
            assertTrue(cache.clear())
            assertEquals(0L, cache.bytes())
            assertEquals("keep", unrelated.readText())
            assertEquals("keep original", original.readText())
        } finally { directory.deleteRecursively() }
    }
}
