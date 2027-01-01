package com.enfold.studio


import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import org.json.JSONObject

internal val heavyJob = Mutex()
internal class ModelFiles(private val root: File) {
    fun packages() = root.listFiles().orEmpty().filter { SHA.matches(it.name) && it.isDirectory }
        .sortedByDescending { it.lastModified() }

    suspend fun install(input: InputStream, checksum: String, identity: String): File {
        require(SHA.matches(checksum) && identity.isNotBlank())
        check(root.isDirectory || root.mkdirs())
        val stage = Files.createTempDirectory(root.toPath(), ".pending-").toFile()
        try {
            val md = MessageDigest.getInstance("SHA-256")
            var size = 0L
            File(stage, "package").outputStream().use { out ->
                val buffer = ByteArray(65536)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    size += count
                    require(size <= 2147483648L && root.usableSpace > 33554432L)
                    md.update(buffer, 0, count)
                    out.write(buffer, 0, count)
                }
                out.fd.sync()
            }
            require(size > 0 && md.digest().hex() == checksum)
            val target = File(root, checksum)
            require(!target.exists())
            val meta = JSONObject().put("version", 1).put("identity", identity)
                .put("sha256", checksum).put("bytes", size).put("network", false)
            File(stage, "manifest.json").writeText(meta.toString())
            Files.move(stage.toPath(), target.toPath(), ATOMIC_MOVE)
            return target
        } finally { stage.deleteRecursively() }
    }
}

@Composable
internal fun ExtractPanel(row: Capture) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.inspect_facts), style = MaterialTheme.typography.titleMedium)
        val decision by produceState<Decision?>(null, row) {
            value = withContext(Dispatchers.Default) { RuleEngine().use { it.run(row) } }
        }
        when (val result = decision) {
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is Decision.Evidence -> result.facts.forEach {
                Text("${it.span.first}–${it.span.last}  ·  ${it.value}")
            }
            else -> Text(stringResource(R.string.no_facts))
        }
    }
}
