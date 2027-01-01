package com.enfold.studio

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock

internal enum class OrganizerPhase(@StringRes val label: Int) {
    Preparing(R.string.organizer_preparing),
    Reading(R.string.organizer_reading),
    Drafting(R.string.organizer_drafting),
}

private class OrganizerFailure(@StringRes val label: Int) : Exception()

internal object LocalSummary {
    const val modelName = "Qwen3.5-0.8B Q4_0"
    const val inputLimit = 720
    private data class Checkpoint(val asset: String, val bytes: Long, val sha: String)
    private const val asset = "Qwen3.5-0.8B-Q4_0.gguf"
    const val bytes = 563036064L
    private const val sha = "57d1997790d1744fba5b40a7317df71ea5e2acee28c47e78f0cce39c0703f8cf"
    private val engine by lazy {
        try {
            System.loadLibrary("enfold_ai")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    private val preview = Checkpoint("ReAligned-Qwen3.5-0.8B-Q4_K.gguf", 527502816L,
        "06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6")
    private val earlier = Checkpoint(asset, bytes, sha)
    private fun checkpoint(context: Context): Checkpoint? = listOf(preview, earlier).firstOrNull { model ->
        runCatching { context.assets.openFd(model.asset).use { it.length == model.bytes } }.getOrDefault(false)
    }

    @StringRes
    fun unavailable(context: Context): Int? {
        if (Build.SUPPORTED_64_BIT_ABIS.isEmpty()) return R.string.local_ai_device
        val memory = ActivityManager.MemoryInfo().also {
            context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it)
        }
        if (memory.totalMem < (3L shl 30)) return R.string.local_ai_device
        val shipped = try {
            context.assets.open(asset).use { true }
        } catch (_: FileNotFoundException) { false }
        catch (_: java.io.IOException) { false }
        if ((!shipped && checkpoint(context) == null) || !engine) return R.string.local_ai_not_packaged
        return null
    }

    private fun cacheDirectory(context: Context, model: Checkpoint) =
        File(context.noBackupFilesDir, if (model == preview) "local-ai-preview" else "local-ai")

    private fun cache(context: Context, model: Checkpoint) = LocalModelCache(cacheDirectory(context, model), model.sha)

    fun modelInfo(context: Context): Pair<String, Long> =
        if (checkpoint(context) == preview) "ReAligned Qwen3.5-0.8B Q4_K" to preview.bytes
        else modelName to bytes

    fun cacheBytes(context: Context): Long = cache(context, earlier).bytes() + cache(context, preview).bytes()

    suspend fun clearCache(context: Context): Boolean = withContext(Dispatchers.IO) {
        heavyJob.withLock { listOf(earlier, preview).map { cache(context, it).clear() }.all { it } }
    }

    private suspend fun modelPath(context: Context, model: Checkpoint): File {
        val directory = cacheDirectory(context, model)
        check(directory.isDirectory || directory.mkdirs())
        check(!Files.isSymbolicLink(directory.toPath()))
        val modelCache = LocalModelCache(directory, model.sha)
        val target = modelCache.verified
        if (target.length() == model.bytes && !Files.isSymbolicLink(target.toPath())) return target
        check(directory.usableSpace > model.bytes + (128L shl 20))
        val temporary = modelCache.staged
        Files.deleteIfExists(temporary.toPath())
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            context.assets.open(model.asset).use { source ->
                temporary.outputStream().use { stream ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= model.bytes)
                        digest.update(buffer, 0, count)
                        stream.write(buffer, 0, count)
                    }
                    stream.fd.sync()
                }
            }
            check(total == model.bytes && digest.digest().hex() == model.sha)
            Files.move(temporary.toPath(), target.toPath(), ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            return target
        } finally {
            temporary.delete()
        }
    }

    suspend fun summarize(
        context: Context, source: String, traditionalChinese: Boolean,
        organizerContext: OrganizerContext = OrganizerContext(),
        phase: (OrganizerPhase) -> Unit,
    ): OrganizerDraft = withContext(Dispatchers.IO) {
        phase(OrganizerPhase.Preparing)
        heavyJob.withLock {
            unavailable(context)?.let { throw OrganizerFailure(it) }
            val memory = ActivityManager.MemoryInfo().also {
                context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it)
            }
            if (memory.lowMemory || memory.availMem < (1200L shl 20)) {
                throw OrganizerFailure(R.string.organizer_memory)
            }
            phase(OrganizerPhase.Reading)
            val file = try {
                modelPath(context, checkpoint(context) ?: earlier)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                throw OrganizerFailure(R.string.organizer_model_read_failed)
            }
            val excerpts = RecoveredOrganizer.excerpts(source)
            require(excerpts.isNotEmpty())
            suspendCancellableCoroutine { result ->
                val cancelled = AtomicBoolean(false)
                result.invokeOnCancellation { cancelled.set(true) }
                result.resumeWith(runCatching {
                    val bytes = nativeSummarize(
                        file.path, RecoveredOrganizer.prompt(excerpts, traditionalChinese, organizerContext), cancelled, excerpts.size,
                        Runnable { if (!cancelled.get()) phase(OrganizerPhase.Drafting) },
                    ) ?: throw OrganizerFailure(R.string.organizer_engine_failed)
                    runCatching {
                        RecoveredOrganizer.read(bytes.decodeToString(throwOnInvalidSequence = true).trim(),
                            excerpts, traditionalChinese, organizerContext)
                    }
                        .getOrElse { throw OrganizerFailure(R.string.organizer_output_failed) }
                })
            }
        }
    }

    private external fun nativeSummarize(
        path: String, prompt: ByteArray, cancelled: AtomicBoolean, lineCount: Int, modelReady: Runnable,
    ): ByteArray?
}

@Composable
internal fun LocalSummaryPanel(row: Capture, model: CaptureModel) {
    val source = row.evidence()
    if (source.isBlank()) return
    val context = LocalContext.current
    val chinese = LocalConfiguration.current.locales[0].language == "zh"
    val memory by model.organizerMemory.collectAsState()
    var sessionOptOut by remember(row.id) { mutableStateOf(false) }
    var runOptOut by remember(row.id, source) { mutableStateOf(false) }
    var memoryAtStart by remember(row.id, source) { mutableStateOf<OrganizerMemory?>(null) }
    var usedContext by remember(row.id, source, chinese) { mutableStateOf(OrganizerContext()) }
    var generation by remember(row.id, source, chinese) { mutableIntStateOf(0) }
    var requested by remember(row.id, source, chinese) { mutableStateOf(false) }
    var draft by remember(row.id, source, chinese) { mutableStateOf<OrganizerDraft?>(null) }
    val phases = remember(row.id, source, chinese) {
        kotlinx.coroutines.flow.MutableStateFlow(OrganizerPhase.Preparing)
    }
    val phase by phases.collectAsState()
    var failure by remember(row.id, source, chinese) { mutableStateOf<Int?>(null) }
    LaunchedEffect(memory) {
        if (requested && memoryAtStart != memory) {
            requested = false
            draft = null
            failure = null
        }
    }
    LaunchedEffect(row.id, source, chinese, requested, generation) {
        if (requested) {
            phases.value = OrganizerPhase.Preparing
            draft = null
            failure = null
            try {
                draft = withTimeout(150_000) {
                    val selected = model.organizationContext(row, source, runOptOut)
                    usedContext = selected
                    LocalSummary.summarize(context.applicationContext, source, chinese, selected) { step ->
                        phases.value = step
                    }
                }
            } catch (_: TimeoutCancellationException) {
                failure = R.string.organizer_timeout
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: OrganizerFailure) {
                failure = problem.label
            } catch (_: OutOfMemoryError) {
                failure = R.string.organizer_memory
            } catch (_: Exception) {
                failure = R.string.local_ai_error
            }
        }
    }
    fun organize() {
        runOptOut = sessionOptOut
        memoryAtStart = memory
        generation++
        requested = true
    }
    val result = draft
    val isWorking = requested && result == null && failure == null
    val colors = MaterialTheme.colorScheme
    if (!isWorking && memory?.enabled == true) {
        ToggleLine(R.string.memory_skip_once, sessionOptOut) { sessionOptOut = it }
    }
    when {
        isWorking -> Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card,
            color = colors.surfaceContainer) {
            Column(Modifier.padding(EnfoldDesign.large), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                Text(stringResource(phase.label), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall)
                LinearProgressIndicator(Modifier.fillMaxWidth())
                EnfoldTextButton(onClick = { requested = false }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cancel), textAlign = TextAlign.Center)
                }
            }
        }
        result != null -> {
            Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card,
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.outlineVariant)) {
                Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                    val category = when (result.category) {
                        "work" -> R.string.draft_category_work
                        "study" -> R.string.draft_category_study
                        "personal" -> R.string.draft_category_personal
                        "reference" -> R.string.draft_category_reference
                        else -> R.string.draft_category_general
                    }
                    Text(stringResource(R.string.organizer_draft), style = MaterialTheme.typography.labelLarge,
                        color = colors.primary)
                    if (!usedContext.isEmpty) Text(
                        stringResource(R.string.memory_used_summary, usedContext.preferences.size, usedContext.relatedTitles.size),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    )
                    SelectionContainer {
                        Text(result.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    }
                    Surface(shape = EnfoldDesign.pill, color = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer) {
                        Text(stringResource(R.string.organizer_category, stringResource(category)),
                            Modifier.padding(horizontal = EnfoldDesign.medium,
                            vertical = EnfoldDesign.tiny), style = MaterialTheme.typography.labelMedium)
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Text(stringResource(R.string.organizer_key_points), Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleSmall)
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                            result.evidence.forEach { excerpt ->
                                Row(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                                    Text("•", color = colors.primary)
                                    Text(excerpt, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                    if (source.length > LocalSummary.inputLimit) {
                        Text(stringResource(R.string.local_ai_excerpt, LocalSummary.inputLimit),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            EnfoldOutlinedButton(onClick = ::organize,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.organizer_again), textAlign = TextAlign.Center)
            }
        }
        else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            failure?.let {
                Text(stringResource(it), Modifier.fillMaxWidth(), color = colors.error, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall)
            }
            EnfoldButton(onClick = ::organize, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(if (failure == null) R.string.recovery_organize else R.string.organizer_retry),
                    textAlign = TextAlign.Center)
            }
        }
    }
}
