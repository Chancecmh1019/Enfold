package com.enfold.studio

import android.app.ActivityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal enum class OrganizerPhase(@StringRes val label: Int) {
    Preparing(R.string.organizer_preparing),
    Reading(R.string.organizer_reading),
    Drafting(R.string.organizer_drafting),
}

internal class OrganizerFailure(@StringRes val label: Int) : Exception()

internal object LocalSummary {
    const val modelName = "Qwen3.5-0.8B Q4_0"
    const val inputLimit = 720
    private const val nativeBudgetMs = 120_000L
    private val inferenceLane = Mutex()
    private data class Checkpoint(val asset: String, val bytes: Long, val sha: String)
    private const val asset = "Qwen3.5-0.8B-Q4_0.gguf"
    const val bytes = 563036064L
    private const val sha = "57d1997790d1744fba5b40a7317df71ea5e2acee28c47e78f0cce39c0703f8cf"
    private val engine by lazy {
        try {
            if (!LocalAiCpu.supported) false else {
                System.loadLibrary("enfold_ai")
                true
            }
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

    private fun hasEnoughMemory(context: Context): Boolean {
        val memory = ActivityManager.MemoryInfo().also {
            context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it)
        }
        return memory.totalMem >= (3L shl 30)
    }

    fun hasInferenceMemory(context: Context): Boolean {
        val memory = ActivityManager.MemoryInfo().also {
            context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it)
        }
        return !memory.lowMemory && memory.availMem >= (1200L shl 20)
    }

    fun supportsSmartModel(context: Context): Boolean =
        Build.SUPPORTED_64_BIT_ABIS.isNotEmpty() && hasEnoughMemory(context) && LocalAiCpu.supported && engine

    suspend fun <T> whenInferenceIdle(work: suspend () -> T): T = inferenceLane.withLock { work() }

    /** Basic device smoke test with built-in synthetic text; never use the user's library. */
    suspend fun smokeSmartModel(context: Context, model: SmartOrganizerModel, file: File): Boolean =
        withContext(Dispatchers.IO) {
            inferenceLane.withLock {
                if (!supportsSmartModel(context)) return@withLock false
                val format = model.promptFormat()
                val source = CoverageOrganizer.prepare("此為內建測試。請在一月十五日下午三點前完成報名。")
                val window = source.windows.single()
                val locale = java.util.Locale.TAIWAN
                val prompt = adaptOrganizerPrompt(CoverageOrganizer.prompt(window, locale, emptyList()), format)
                val timing = InferenceTiming()
                val matches = kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { result ->
                    val cancelled = AtomicBoolean(false)
                    result.invokeOnCancellation { cancelled.set(true) }
                    result.resumeWith(runCatching {
                        val response = nativeSummarize(file.path, prompt, cancelled, window.core.size, true,
                            format == OrganizerPromptFormat.Lfm, Runnable { }, 90_000L, timing.native,
                            CoverageOrganizer.selectableMask(window), false) ?: return@runCatching false
                        CoverageOrganizer.readWindow(response.decodeToString(throwOnInvalidSequence = true),
                            window, source, locale)
                        true
                    })
                }
                android.util.Log.i(ENFOLD_PERF_TAG, "Model readiness: valid=$matches native_status=${timing.native[10]}")
                matches
            }
        }

    @StringRes
    fun unavailable(context: Context): Int? {
        if (Build.SUPPORTED_64_BIT_ABIS.isEmpty() || !hasEnoughMemory(context)) return R.string.local_ai_device
        if (BuildConfig.PLAY_AI_DELIVERY || BuildConfig.SIDELOAD_AI_DELIVERY) {
            if (!LocalAiCpu.supported) return R.string.local_ai_cpu_unsupported
            if (!engine || SmartModelRuntime.get(context).installedFile() == null) return R.string.local_ai_not_packaged
            return null
        }
        val shipped = try {
            context.assets.open(asset).use { true }
        } catch (_: FileNotFoundException) { false }
        catch (_: java.io.IOException) { false }
        if (!shipped && checkpoint(context) == null) return R.string.local_ai_not_packaged
        if (!LocalAiCpu.supported) return R.string.local_ai_cpu_unsupported
        if (!engine) return R.string.local_ai_not_packaged
        return null
    }

    private fun cacheDirectory(context: Context, model: Checkpoint) =
        File(context.noBackupFilesDir, if (model == preview) "local-ai-preview" else "local-ai")

    private fun cache(context: Context, model: Checkpoint) = LocalModelCache(cacheDirectory(context, model), model.sha)

    fun modelInfo(context: Context): Pair<String, Long> =
        SmartModelRuntime.get(context).installedFile()?.model?.let { it.label to it.bytes }
            ?: if (checkpoint(context) == preview) "ReAligned Qwen3.5-0.8B Q4_K" to preview.bytes
            else modelName to bytes

    fun cacheBytes(context: Context): Long = cache(context, earlier).bytes() + cache(context, preview).bytes()

    suspend fun clearCache(context: Context): Boolean = withContext(Dispatchers.IO) {
        inferenceLane.withLock { listOf(earlier, preview).map { cache(context, it).clear() }.all { it } }
    }

    private suspend fun modelPath(context: Context, model: Checkpoint, timing: InferenceTiming): File {
        val directory = cacheDirectory(context, model)
        check(directory.isDirectory || directory.mkdirs())
        check(!Files.isSymbolicLink(directory.toPath()))
        val modelCache = LocalModelCache(directory, model.sha)
        val target = modelCache.verified
        if (target.length() == model.bytes && !Files.isSymbolicLink(target.toPath())) return target
        check(directory.usableSpace > model.bytes + (128L shl 20))
        val temporary = modelCache.staged
        Files.deleteIfExists(temporary.toPath())
        val copyStart = perfNow()
        timing.copied = true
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
            timing.copyMs = perfMs(copyStart)
            temporary.delete()
        }
    }

    suspend fun overallTitle(
        context: Context, evidence: List<OrganizerTitleEvidence>, locale: Locale,
        phase: (OrganizerPhase) -> Unit,
    ): String? = kotlinx.coroutines.withTimeoutOrNull(35_000L) {
        try {
            summarize(context, emptyList(), locale, titleEvidence = evidence, phase = phase)
                .title.takeIf(String::isNotBlank)
        } catch (_: OrganizerFailure) {
            null
        }
    }

    suspend fun summarize(
        context: Context, excerpts: List<String>, locale: Locale,
        organizerContext: OrganizerContext = OrganizerContext(),
        timing: InferenceTiming = InferenceTiming(),
        structure: List<OrganizerLine>? = null,
        coverage: Pair<CompleteOrganizerSource, OrganizerWindow>? = null,
        force: Boolean = false,
        titleEvidence: List<OrganizerTitleEvidence>? = null,
        phase: (OrganizerPhase) -> Unit,
    ): OrganizerDraft = withContext(Dispatchers.IO) {
        val start = perfNow()
        suspend fun run(): OrganizerDraft {
            timing.queueMs = perfMs(start)
            return runInference(context, excerpts, locale, organizerContext, phase, timing, structure, coverage, force, titleEvidence)
        }
        try {
            phase(OrganizerPhase.Preparing)
            val result = inferenceLane.withLock {
                if (organizerPipelineWidth(context) > 1) run() else heavyJob.withLock { run() }
            }
            timing.result = "ok"
            result
        } catch (failure: Throwable) {
            timing.result = when (failure) {
                is TimeoutCancellationException -> "timeout"
                is CancellationException -> "cancelled"
                is OutOfMemoryError -> "memory"
                is OrganizerFailure -> when (failure.label) {
                    R.string.organizer_memory -> "memory"
                    R.string.organizer_timeout -> "timeout"
                    R.string.organizer_model_read_failed -> "model_copy"
                    R.string.organizer_engine_failed -> "native"
                    R.string.organizer_output_failed -> "output"
                    R.string.local_ai_device, R.string.local_ai_cpu_unsupported -> "unsupported_device"
                    R.string.local_ai_not_packaged -> "model_unavailable"
                    else -> "failed"
                }
                else -> "failed"
            }
            throw failure
        } finally {
            timing.totalMs = perfMs(start)
            android.util.Log.i(ENFOLD_PERF_TAG, timing.report())
        }
    }

    private suspend fun runInference(
        context: Context, excerpts: List<String>, locale: Locale,
        organizerContext: OrganizerContext, phase: (OrganizerPhase) -> Unit, timing: InferenceTiming,
        structure: List<OrganizerLine>?, coverage: Pair<CompleteOrganizerSource, OrganizerWindow>?, force: Boolean,
        titleEvidence: List<OrganizerTitleEvidence>?,
    ): OrganizerDraft = withTimeout(150_000L) {
        unavailable(context)?.let { throw OrganizerFailure(it) }
        if (!hasInferenceMemory(context)) throw OrganizerFailure(R.string.organizer_memory)
        phase(OrganizerPhase.Reading)
        val installed = if (BuildConfig.PLAY_AI_DELIVERY || BuildConfig.SIDELOAD_AI_DELIVERY) SmartModelRuntime.get(context).installedFile()
            ?: throw OrganizerFailure(R.string.local_ai_not_packaged) else null
        val format = installed?.model?.promptFormat() ?: OrganizerPromptFormat.Qwen
        val file = try {
            installed?.file ?: modelPath(context, checkpoint(context) ?: earlier, timing)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw OrganizerFailure(R.string.organizer_model_read_failed)
        }
        require(excerpts.isNotEmpty() || !titleEvidence.isNullOrEmpty())
        suspendCancellableCoroutine { result ->
            val cancelled = AtomicBoolean(false)
            result.invokeOnCancellation { cancelled.set(true) }
            result.resumeWith(runCatching {
                val started = android.os.SystemClock.elapsedRealtime()
                val prompt = if (titleEvidence != null) OverallOrganizerTitle.prompt(titleEvidence, locale)
                    else if (coverage != null)
                    CoverageOrganizer.prompt(coverage.second, locale, organizerContext.preferences + organizerContext.spellings, force)
                    else if (structure == null) RecoveredOrganizer.prompt(excerpts, locale, organizerContext)
                    else StructuredPrompt.build(structure, chineseInstructions = true,
                        preferences = organizerContext.preferences, spellings = organizerContext.spellings,
                        relatedTitles = organizerContext.relatedTitles)
                timing.buildInfo = nativeBuildInfo()
                timing.invoked = true
                val bytes = nativeSummarize(
                    file.path, adaptOrganizerPrompt(prompt, format), cancelled, coverage?.second?.core?.size ?: structure?.size ?: excerpts.size,
                    coverage != null || structure != null, format == OrganizerPromptFormat.Lfm, Runnable { if (!cancelled.get()) phase(OrganizerPhase.Drafting) },
                    if (titleEvidence != null) 25_000L else nativeBudgetMs, timing.native,
                    coverage?.let { CoverageOrganizer.selectableMask(it.second) } ?: 0, titleEvidence != null,
                ) ?: throw OrganizerFailure(
                    when {
                        timing.native[10] == 10L -> R.string.organizer_output_failed
                        android.os.SystemClock.elapsedRealtime() - started >= nativeBudgetMs -> R.string.organizer_timeout
                        else -> R.string.organizer_engine_failed
                    },
                )
                runCatching {
                    val output = bytes.decodeToString(throwOnInvalidSequence = true).trim()
                    if (titleEvidence != null) {
                        OrganizerDraft(OverallOrganizerTitle.read(output, titleEvidence, locale).orEmpty(), "general", emptyList())
                    } else if (coverage != null) {
                        val doc = CoverageOrganizer.readWindow(output, coverage.second, coverage.first, locale)
                        OrganizerDraft(doc.title, "general", doc.evidence, doc)
                    } else if (structure == null) RecoveredOrganizer.read(output, excerpts, locale, organizerContext)
                    else OrganizedDoc.read(output, structure, locale, organizerContext.deadlinesFirst).let { doc ->
                        val title = if (organizerContext.isEmpty || structure.any { it.text.contains(doc.title, ignoreCase = true) }) {
                            doc.title
                        } else {
                            val original = (doc.evidence.firstOrNull() ?: structure.first().text)
                                .filterNot(Char::isISOControl).trim()
                            original.take(original.offsetByCodePoints(0, minOf(24, original.codePointCount(0, original.length))))
                                .ifBlank { doc.title }
                        }
                        val titled = doc.copy(title = preferredTitleSpelling(title, organizerContext.spellings))
                        OrganizerDraft(titled.title, "general", titled.evidence, titled)
                    }
                }
                    .getOrElse {
                        if (it is IncompleteOrganizerSource) throw it
                        throw OrganizerFailure(R.string.organizer_output_failed)
                    }
            })
        }
    }

    private external fun nativeBuildInfo(): String?

    private external fun nativeSummarize(
        path: String, prompt: ByteArray, cancelled: AtomicBoolean, lineCount: Int, structured: Boolean,
        prependBos: Boolean, modelReady: Runnable, budgetMs: Long, telemetry: LongArray, coverageMask: Int, titleOnly: Boolean,
    ): ByteArray?
}

@Composable
internal fun LocalSummaryPanel(row: Capture, model: CaptureModel, allowSource: Boolean = true) {
    val capabilities = LocalReleaseCapabilities.current
    val canGenerate = allowSource && capabilities.mayGenerate(row)
    val worker = model.automaticOrganizer
    val memory by model.organizerMemory.collectAsState()
    var sessionOptOut by androidx.compose.runtime.saveable.rememberSaveable(row.id) { mutableStateOf(false) }
    val resultState by produceState<OrganizationJob?>(OrganizationJob(row.id, status = "loading"), row.id, worker) {
        value = OrganizationJob(row.id, status = "loading")
        worker.updates.collect { value = worker.snapshot(row.id) }
    }
    val job = resultState?.takeIf { it.id == row.id }
    val result = job?.draft
    val document = job?.edited ?: result?.document
    val savedText by rememberOrganizerText(row, model)
    if (!canGenerate && document == null && result == null && savedText?.getOrNull() == null) return
    val sectionLabels = OrganizedHeading.entries.associate { it.token to stringResource(it.label) }
    val machineText = organizedTransferText(job, sectionLabels)
    val context = androidx.compose.ui.platform.LocalContext.current
    val exportScope = rememberCoroutineScope()
    var pendingMarkdown by remember(row.id) { mutableStateOf<String?>(null) }
    var replaceDocument by rememberSaveable(row.id) { mutableStateOf(false) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val markdown = pendingMarkdown.also { pendingMarkdown = null }
        if (uri != null && markdown != null) exportScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(markdown.encodeToByteArray()) }
                }.isSuccess
            }
            if (!saved) model.platformFailure(R.string.operation_error)
        }
    }
    val isWorking = canGenerate && job?.status in setOf("loading", "queued", "running", "transcribing")
    val notice = if (canGenerate) when (job?.status) {
        "loading", "queued" -> if (row.ocrState == "queued") R.string.organizer_waiting_ocr else R.string.organizer_queued
        "running" -> job.phase?.label ?: R.string.organizer_auto_running
        "transcribing" -> R.string.organizer_auto_transcribing
        "text_model" -> R.string.local_ai_not_packaged
        "speech_model" -> R.string.organizer_speech_model
        "device" -> R.string.local_ai_device
        "cpu" -> R.string.local_ai_cpu_unsupported
        "ocr_failed" -> R.string.organizer_waiting_ocr_failed
        "empty" -> R.string.organizer_no_text
        "unsupported" -> R.string.organizer_unsupported_file
        "abstained" -> R.string.organizer_nothing_worth
        "memory" -> R.string.organizer_memory
        "timeout" -> R.string.organizer_timeout
        "model_read_failed" -> R.string.organizer_model_read_failed
        "engine_failed" -> R.string.organizer_engine_failed
        "output_failed" -> R.string.organizer_output_failed
        "source_incomplete" -> R.string.organizer_coverage_incomplete
        "failed" -> R.string.local_ai_error
        else -> null
    }
    else null
    fun organize() {
        if (canGenerate) worker.request(row.id, sessionOptOut, force = job?.status == "abstained")
    }
    val colors = MaterialTheme.colorScheme
    if (canGenerate && !isWorking && memory?.enabled == true) {
        ToggleLine(R.string.memory_skip_once, sessionOptOut) { sessionOptOut = it }
    }
    if (!isWorking) {
        job?.coverage?.let { status ->
            Text(stringResource(R.string.organizer_coverage_result, status.completed, status.chunks, status.lines),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (result != null && job?.status != "done") {
            Text(stringResource(R.string.organizer_coverage_previous), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
        }
    }
    if (document == null && capabilities.showOrganizationExperiment) OrganizerImmediateFacts(row, worker)
    OrganizerTextPanel(row, model, machineText, savedText, showEdit = !isWorking)
    when {
        isWorking -> OrganizerSkeleton(notice ?: R.string.organizer_queued)
        document != null && job != null -> {
            val reference = java.time.Instant.ofEpochMilli(row.created)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            OrganizedCards(document, checked = job.checked, onChecked = { id, checked ->
                if (!isWorking) worker.checkDocumentItem(row.id, job.ticket, id, checked)
            }, onEdit = if (isWorking) null else ({ worker.editDocument(row.id, job.ticket, it) }),
                onExport = {
                    pendingMarkdown = savedText?.getOrNull()?.text ?: document.toMarkdown(sectionLabels)
                    exporter.launch("Enfold-organization.md")
                }, referenceDate = reference)
            if (job.partial) Text(stringResource(R.string.organizer_partial_input),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (notice != null) Text(stringResource(notice), style = MaterialTheme.typography.bodySmall)
            if (!isWorking) {
                if (job.edited != null && result?.document != null && result.document != job.edited) {
                    EnfoldButton(onClick = { replaceDocument = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.organized_draft_replace))
                    }
                }
                if (canGenerate) EnfoldOutlinedButton(onClick = ::organize, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.organizer_again))
                }
            }
            if (replaceDocument) ScrollDialog(stringResource(R.string.organized_draft_replace),
                { replaceDocument = false }) {
                Text(stringResource(R.string.organized_draft_replace_explanation))
                CenteredConfirmation(R.string.organized_draft_replace, !isWorking, { replaceDocument = false }) {
                    replaceDocument = false
                    worker.replaceEditedDocument(row.id, job.ticket)
                }
            }
        }
        result != null -> {
            Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card,
                color = colors.surface,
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
                    if (job != null && (job.preferences > 0 || job.references > 0)) Text(
                        stringResource(R.string.memory_used_summary, job.preferences, job.references),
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
                        GroupedEvidenceList(result.evidence) { excerpt, shape ->
                            EvidenceListRow(shape, icon = R.drawable.ic_editorial_document) {
                                val formatted = remember(excerpt) { GeneratedChineseText.organizerInput(excerpt) }
                                Text(formatted, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                    if (job?.partial == true) {
                        Text(stringResource(R.string.organizer_partial_input),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            if (notice != null) Text(stringResource(notice), style = MaterialTheme.typography.bodySmall)
            if (canGenerate) EnfoldOutlinedButton(onClick = ::organize,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.organizer_again), textAlign = TextAlign.Center)
            }
        }
        canGenerate -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            notice?.let {
                Text(stringResource(it), Modifier.fillMaxWidth(),
                    color = if (job?.status == "abstained") colors.onSurfaceVariant else colors.error, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall)
            }
            if (job?.status !in setOf("unsupported", "device", "cpu")) {
                EnfoldButton(onClick = ::organize, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(when {
                        job?.status == "abstained" -> R.string.organizer_force
                        notice == null -> R.string.recovery_organize
                        else -> R.string.organizer_retry
                    }),
                        textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private fun OrganizedDoc.toMarkdown(labels: Map<String, String>): String {
    fun plain(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\r", "").replace("\n", "\n  ")
    return buildString {
        append("# ").appendLine(plain(title))
        for (section in sections) {
            appendLine().append("## ").appendLine(plain(labels[section.heading] ?: section.heading))
            for (item in section.items) append("- ").appendLine(plain(item.text))
        }
    }
}

@Composable
private fun OrganizerImmediateFacts(row: Capture, worker: AutomaticOrganizer) {
    val evidence = row.evidence()
    val facts by produceState(emptyList<OrganizerFact>(), row.id, evidence, row.ocrCorrection) {
        value = if (evidence.isBlank()) emptyList() else worker.prepareSource(row, evidence).lines
            .flatMap(OrganizerLine::facts).distinct().take(6)
    }
    if (facts.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(vertical = EnfoldDesign.small),
        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
        Text(stringResource(R.string.organized_facts_heading), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall)
        GroupedEvidenceList(facts) { fact, shape ->
            EvidenceListRow(shape, icon = R.drawable.ic_editorial_document) {
                SelectionContainer(Modifier.weight(1f)) {
                    Text(fact.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
