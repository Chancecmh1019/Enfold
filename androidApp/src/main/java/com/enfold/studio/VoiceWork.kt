package com.enfold.studio

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class VoiceIssue { Unavailable, Failed }

internal class TranscriptDraft(val text: String)

internal fun Capture.allowsTranscription(): Boolean =
    voiceSource() != null && !trashed && !excluded &&
        reviewData(review).optString("zone") != "private"

/** The activity ViewModel owns these jobs and drafts across detail navigation and recreation. */
internal class VoiceWork(
    private val scope: CoroutineScope,
    private val store: CaptureStore,
    private val recognize: suspend (File, File) -> String,
    private val report: (VoiceIssue) -> Unit,
) {
    private val jobs = mutableMapOf<String, Job>()
    private val activeJobs = MutableStateFlow(emptySet<String>())
    val active = activeJobs.asStateFlow()

    private val edits = MutableStateFlow(emptyMap<String, TranscriptDraft>())
    val drafts = edits.asStateFlow()

    fun edit(id: String, text: String) {
        if (text.length <= MAX_TEXT) edits.value = edits.value + (id to TranscriptDraft(text))
    }

    fun clearSavedDraft(id: String, saved: TranscriptDraft) {
        if (edits.value[id] === saved) edits.value = edits.value - id
    }

    fun start(id: String, model: File) = start(id) { model }

    fun start(id: String, prepareModel: suspend () -> File) {
        if (id in jobs) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val hash = withContext(Dispatchers.IO) { store.transcriptionSource(id) }
                if (hash == null) {
                    report(VoiceIssue.Unavailable)
                    return@launch
                }
                val model = prepareModel()
                ensureActive()
                val raw = recognize(store.asset(hash), model)
                ensureActive()
                if (!withContext(Dispatchers.IO) { store.saveRecognition(id, hash, raw, model.name) }) {
                    report(VoiceIssue.Unavailable)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                report(VoiceIssue.Failed)
            } catch (_: OutOfMemoryError) {
                report(VoiceIssue.Failed)
            }
        }
        jobs[id] = job
        activeJobs.value = jobs.keys.toSet()
        job.invokeOnCompletion {
            scope.launch {
                if (jobs[id] === job) {
                    jobs.remove(id)
                    activeJobs.value = jobs.keys.toSet()
                }
            }
        }
        job.start()
    }

    fun cancel(id: String) {
        jobs[id]?.cancel()
    }
}
