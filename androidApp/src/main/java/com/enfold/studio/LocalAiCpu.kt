package com.enfold.studio

import java.io.File

internal object LocalAiCpu {
    // Open Essential b6ff737's pre-load guard informed this check; see NOTICE.
    // Clang -march=armv8.2-a also enables LSE atomics, CRC32 and RDM.
    private val requiredArm = setOf("asimddp", "fphp", "asimdhp", "atomics", "crc32", "asimdrdm")
    private val spaces = Regex("\\s+")

    internal fun permits(arch: String?, cpuInfo: () -> Sequence<String>): Boolean = when (arch) {
        // The x86_64 build has no app-specific ARM or host-native flags.
        "x86_64", "amd64" -> true
        "aarch64", "arm64" -> {
            val rows = cpuInfo().mapNotNull { row ->
                if (row.substringBefore(':').trim() != "Features") null
                else row.substringAfter(':', "").trim().split(spaces).toSet()
            }.toList()
            rows.isNotEmpty() && rows.all { it.containsAll(requiredArm) }
        }
        else -> false
    }

    val supported: Boolean by lazy {
        // An inconclusive probe must never load an architecture-specific SO.
        runCatching {
            permits(System.getProperty("os.arch")) { File("/proc/cpuinfo").readLines().asSequence() }
        }.getOrDefault(false)
    }
}
