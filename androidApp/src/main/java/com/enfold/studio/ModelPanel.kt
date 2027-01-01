package com.enfold.studio


import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
internal fun ModelPanel() {
    val capabilities = LocalReleaseCapabilities.current
    if (!capabilities.canOrganize && !capabilities.canTranscribe) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    var clearing by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val status by produceState<Int?>(R.string.local_ai_checking, context) {
        value = withContext(Dispatchers.IO) { LocalSummary.unavailable(context) }
    }
    val cacheSize by produceState(0L, context, revision) {
        value = withContext(Dispatchers.IO) { LocalSummary.cacheBytes(context) }
    }
    val modelInfo by produceState(LocalSummary.modelName to LocalSummary.bytes, context) {
        value = withContext(Dispatchers.IO) { LocalSummary.modelInfo(context) }
    }
    val experiments = remember(context) { context.getSharedPreferences("organizer_experiments", 0) }
    var structuredPreview by remember(experiments) { mutableStateOf(experiments.getBoolean("structured", false)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (capabilities.canOrganize) Text(modelInfo.first, style = MaterialTheme.typography.titleMedium)
        if (capabilities.canOrganize) Text(stringResource(status ?: R.string.local_ai_ready))
        if (capabilities.canOrganize && status == null) {
            Text(stringResource(if (modelInfo.first.startsWith("ReAligned")) R.string.model_preview_delivery else R.string.local_ai_delivery))
            Text(stringResource(R.string.local_ai_pack_size, Formatter.formatFileSize(context, modelInfo.second)))
        }
        if (capabilities.canTranscribe) Text(stringResource(R.string.model_speech_installed))
        if (capabilities.showOrganizationExperiment) {
            ToggleLine(R.string.organizer_structured_experiment, structuredPreview) { enabled ->
                experiments.edit().putBoolean("structured", enabled).apply()
                structuredPreview = enabled
            }
            Text(stringResource(R.string.organizer_structured_experiment_note),
                style = MaterialTheme.typography.bodySmall)
        }
        if (capabilities.canOrganize) {
            Text(stringResource(R.string.local_ai_cache_size, Formatter.formatFileSize(context, cacheSize)))
            if (cacheSize > 0) WallAction(R.string.local_ai_cache_clear, { confirm = true }, !clearing)
        }
        if (clearing) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failed) Text(stringResource(R.string.operation_error), color = MaterialTheme.colorScheme.error)
    }
    if (confirm) ScrollDialog(stringResource(R.string.local_ai_cache_clear), { confirm = false }) {
        Text(stringResource(R.string.local_ai_cache_warning))
        CenteredConfirmation(R.string.local_ai_cache_clear, !clearing, { confirm = false }) {
            confirm = false
            clearing = true
            scope.launch {
                try {
                    failed = !LocalSummary.clearCache(context.applicationContext)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed = true
                } finally {
                    revision++
                    clearing = false
                }
            }
        }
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
