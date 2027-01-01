package com.enfold.studio

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/** Only derived model files are managed here; captures, backups and legacy ASR inputs are outside it. */
internal class LocalModelCache(private val directory: File, digest: String) {
    init { require(digest.matches(Regex("[0-9a-f]{64}"))) }

    val verified = File(directory, "$digest.gguf")
    val staged = File(directory, "installing.gguf")

    fun bytes(): Long {
        if (Files.isSymbolicLink(directory.toPath())) return 0
        return listOf(verified, staged).sumOf {
            if (Files.isRegularFile(it.toPath(), LinkOption.NOFOLLOW_LINKS)) it.length() else 0
        }
    }

    fun clear(): Boolean {
        if (Files.isSymbolicLink(directory.toPath())) return false
        val outcomes = listOf(verified, staged).map {
            !Files.exists(it.toPath(), LinkOption.NOFOLLOW_LINKS) ||
                (!Files.isDirectory(it.toPath(), LinkOption.NOFOLLOW_LINKS) && it.delete())
        }
        return outcomes.all { it }
    }
}
