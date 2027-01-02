package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.TrailingFormActions
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.EnfoldFilledTonalIconButton

import android.Manifest
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.pm.PackageManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTooltip
import com.enfold.studio.design.SettingsGlyph
import com.enfold.studio.design.SettingsListGroup
import com.enfold.studio.design.SettingsOverviewRow
import com.enfold.studio.design.SettingsOverviewRowSurface
import com.enfold.studio.design.enfoldReveal
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import com.enfold.studio.roadmap.transcripts.Revision
import com.enfold.studio.roadmap.transcripts.timedQuotes

@Composable
internal fun InlineRecording(model: CaptureModel, enabled: Boolean, error: String?) {
    val mic by model.mic.state.collectAsState()
    val phase by model.voiceCapture.collectAsState()
    val draft by model.voiceDraft.collectAsState()
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    var peaks by remember { mutableStateOf(emptyList<Float>()) }
    var previewAction by rememberSaveable { mutableStateOf<String?>(null) }
    var previewError by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        denied = !allowed
        if (allowed) {
            peaks = emptyList()
            model.record()
        }
    }
    val start: () -> Unit = {
        denied = false
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            peaks = emptyList()
            model.record()
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(phase) {
        when (phase) {
            VoiceCapturePhase.Saving, VoiceCapturePhase.Discarding -> previewAction = phase.name
            VoiceCapturePhase.Review -> if (previewAction != null) {
                previewAction = null
                previewError = true
            }
            VoiceCapturePhase.Idle -> previewAction = null
            else -> Unit
        }
    }
    LaunchedEffect(mic.ms) {
        if (mic.recording && mic.ms > 0) peaks = (peaks + mic.peak).takeLast(48)
    }
    val working = phase == VoiceCapturePhase.Preparing || phase == VoiceCapturePhase.Starting ||
        phase == VoiceCapturePhase.Saving || phase == VoiceCapturePhase.Discarding
    val review = draft?.takeIf {
        phase in setOf(VoiceCapturePhase.Review, VoiceCapturePhase.Failed, VoiceCapturePhase.Saving,
            VoiceCapturePhase.Saved, VoiceCapturePhase.Discarding)
    }
    val live = mic.recording
    val colors = MaterialTheme.colorScheme
    val heading = stringResource(when {
        phase == VoiceCapturePhase.Saving -> R.string.voice_saving
        phase == VoiceCapturePhase.Discarding -> R.string.voice_discarding
        phase == VoiceCapturePhase.Preparing -> R.string.voice_preparing
        phase == VoiceCapturePhase.Starting && !live -> R.string.voice_starting
        live -> R.string.voice_recording_now
        review != null -> R.string.voice_preview
        else -> R.string.voice
    })
    Column(
        Modifier.fillMaxWidth().padding(horizontal = EnfoldDesign.small, vertical = EnfoldDesign.tiny),
        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny),
    ) {
        val active = review
        if (active != null) {
            RecordingPreview(
                active,
                onDiscard = { previewError = false; model.discardVoiceDraft() },
                onSend = { previewError = false; model.sendVoiceDraft() },
                enabled = enabled && phase == VoiceCapturePhase.Review,
                inline = true,
            )
        } else {
            val actionLabel = stringResource(if (live) R.string.voice_finish_recording else R.string.start_audio)
            val ink = if (live) colors.error else colors.onSurface
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                EnfoldTooltip(actionLabel) {
                    EnfoldFilledTonalIconButton(
                        onClick = if (live) model::stopVoiceRecording else start,
                        modifier = Modifier.size(52.dp),
                        enabled = live || (enabled && !working),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (live) colors.error else colors.primaryContainer,
                            contentColor = if (live) colors.onError else colors.onPrimaryContainer,
                        ),
                    ) {
                        Icon(painterResource(if (live) R.drawable.ic_voice_stop else R.drawable.ic_mic), actionLabel)
                    }
                }
                if (live) {
                    RecordingWave(peaks, 1f, Modifier.weight(1f).height(34.dp), ink, alignEnd = true)
                    Text(recordingTime(mic.ms), style = MaterialTheme.typography.labelLarge)
                } else {
                    Text(if (working) heading else actionLabel, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (working && !live && review == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (denied) Text(stringResource(R.string.no_mic), color = colors.error, style = MaterialTheme.typography.bodySmall)
        if (previewError || phase == VoiceCapturePhase.Failed || (error != null && !working)) {
            Text(if (previewError || phase == VoiceCapturePhase.Failed) {
                stringResource(if (review != null) R.string.voice_review_failed else R.string.mic_failed)
            } else error.orEmpty(), color = colors.error, style = MaterialTheme.typography.bodySmall)
        }
        if (review == null && !working && !live) {
            Text(stringResource(R.string.voice_consent), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun RecordingPreview(
    file: File, onDiscard: () -> Unit, onSend: (() -> Unit)? = null,
    enabled: Boolean = true, inline: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var player by remember(file) { mutableStateOf<MediaPlayer?>(null) }
    var ready by remember(file) { mutableStateOf(false) }
    var playing by remember(file) { mutableStateOf(false) }
    var elapsed by remember(file) { mutableLongStateOf(0L) }
    var duration by remember(file) { mutableLongStateOf(0L) }
    var playbackFailed by remember(file) { mutableStateOf(false) }
    val envelope by produceState(RecordingEnvelope(), file) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { recordingEnvelope(file) }
    }
    fun release() {
        val releasing = player
        player = null
        ready = false
        playing = false
        elapsed = 0L
        releasing?.release()
    }
    DisposableEffect(file, context) {
        val lifecycle = generateSequence(context) { current ->
            (current as? android.content.ContextWrapper)?.baseContext?.takeUnless { it === current }
        }.filterIsInstance<androidx.lifecycle.LifecycleOwner>().firstOrNull()?.lifecycle
        val listener = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) release()
        }
        lifecycle?.addObserver(listener)
        onDispose {
            lifecycle?.removeObserver(listener)
            release()
        }
    }
    LaunchedEffect(player, playing) {
        val active = player ?: return@LaunchedEffect
        while (playing && active === player) {
            elapsed = try { active.currentPosition.toLong() } catch (_: IllegalStateException) { break }
            kotlinx.coroutines.delay(100)
        }
    }
    fun togglePlayback() {
        playbackFailed = false
        try {
            player?.let { active ->
                if (!ready) return
                if (playing) active.pause() else active.start()
                playing = !playing
                return
            }
            val next = MediaPlayer()
            player = next
            next.setAudioAttributes(android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            next.setDataSource(file.absolutePath)
            next.setOnPreparedListener {
                if (player === it) {
                    try {
                        duration = it.duration.toLong().coerceAtLeast(0L)
                        it.start()
                        ready = true
                        playing = true
                    } catch (_: Exception) {
                        release()
                        playbackFailed = true
                    }
                }
            }
            next.setOnCompletionListener {
                if (player === it) {
                    playing = false
                    elapsed = 0L
                    runCatching { it.seekTo(0) }
                }
            }
            next.setOnErrorListener { failed, _, _ ->
                if (player === failed) {
                    release()
                    playbackFailed = true
                }
                true
            }
            next.prepareAsync()
        } catch (_: Exception) {
            release()
            playbackFailed = true
        }
    }
    val total = maxOf(duration, envelope.duration)
    val progress = if (total > 0) (elapsed.toFloat() / total).coerceIn(0f, 1f) else 0f
    val play = stringResource(if (playing) R.string.voice_pause_preview else R.string.play_audio)
    val discard = stringResource(R.string.voice_discard)
    val send = stringResource(R.string.voice_send)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        EnfoldTooltip(discard) {
            EnfoldFilledTonalIconButton(
                onClick = { release(); onDiscard() },
                enabled = enabled,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colors.errorContainer, contentColor = colors.onErrorContainer),
            ) { Icon(painterResource(R.drawable.ic_nav_trash), discard) }
        }
        Surface(modifier = Modifier.weight(1f), shape = EnfoldDesign.pill,
            color = if (inline) androidx.compose.ui.graphics.Color.Transparent else colors.surfaceContainerHighest,
            contentColor = colors.onSurface) {
            Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = EnfoldDesign.small),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EnfoldTooltip(play) {
                    EnfoldFilledTonalIconButton(onClick = ::togglePlayback, enabled = enabled && (player == null || ready),
                        modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(if (playing) R.drawable.ic_voice_pause else R.drawable.ic_voice_play), play)
                    }
                }
                RecordingWave(envelope.peaks, progress, Modifier.weight(1f).height(30.dp), colors.primary)
                Text(recordingTime(if (playing || elapsed > 0) elapsed else total),
                    style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
        if (onSend != null) EnfoldTooltip(send) {
            EnfoldFilledTonalIconButton(
                onClick = { release(); onSend() },
                enabled = enabled,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colors.primary, contentColor = colors.onPrimary),
            ) { Icon(painterResource(R.drawable.ic_voice_send), send) }
        }
    }
    if (playbackFailed) Text(stringResource(R.string.voice_preview_failed), color = colors.error,
        style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun RecordingWave(peaks: List<Float>, progress: Float, modifier: Modifier,
    accent: androidx.compose.ui.graphics.Color, alignEnd: Boolean = false) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
    Canvas(modifier) {
        val slots = 48
        val amplitudes = peaks.takeLast(slots)
        val step = size.width / slots
        val midpoint = size.height / 2
        if (amplitudes.isEmpty()) {
            drawLine(muted, Offset(0f, midpoint), Offset(size.width, midpoint), 1.dp.toPx())
        } else {
            val offset = if (alignEnd) slots - amplitudes.size else 0
            amplitudes.forEachIndexed { i, amplitude ->
                val x = (offset + i + 0.5f) * step
                val h = (amplitude.coerceIn(0f, 1f) * 0.87f + 0.06f) * midpoint
                drawLine(if (i + 1 <= progress * amplitudes.size || alignEnd) accent else muted,
                    Offset(x, midpoint - h), Offset(x, midpoint + h), strokeWidth = step * 0.57f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
}

private fun recordingTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

internal data class RecordingEnvelope(val duration: Long = 0, val peaks: List<Float> = emptyList())

/** Our recorder writes a fixed 44-byte PCM16 mono WAV header at 16 kHz. Sample bounded windows. */
internal fun recordingEnvelope(file: File): RecordingEnvelope = try {
    java.io.RandomAccessFile(file, "r").use { input ->
        val bytes = (input.length() - 44L).coerceAtLeast(0L)
        val samples = bytes / 2
        val bins = minOf(48L, samples).toInt()
        val buffer = ByteArray(1024)
        val peaks = List(bins) { index ->
            val left = index * samples / bins
            val right = (index + 1) * samples / bins
            val window = minOf(right - left, (buffer.size / 2).toLong())
            val center = (left + right - window) / 2
            input.seek(44L + center * 2)
            val count = (window * 2).toInt()
            input.readFully(buffer, 0, count)
            pcm16Peak(buffer, count)
        }
        RecordingEnvelope(bytes / 32, peaks)
    }
} catch (_: java.io.IOException) {
    RecordingEnvelope()
}

@Composable
internal fun VoicePanel(row: Capture, model: CaptureModel) {
    val context = LocalContext.current
    val audio = model.asset(requireNotNull(row.voiceAsset ?: row.asset))
    var player by remember(row.id, audio) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(row.id, audio) { mutableStateOf(false) }
    var progress by remember(row.id, audio) { mutableFloatStateOf(0f) }
    LaunchedEffect(player, prepared) {
        progress = 0f
        val active = player ?: return@LaunchedEffect
        if (!prepared) return@LaunchedEffect
        while (true) {
            progress = runCatching {
                (active.currentPosition.toFloat() / active.duration.coerceAtLeast(1)).coerceIn(0f, 1f)
            }.getOrElse { return@LaunchedEffect }
            kotlinx.coroutines.delay(100)
        }
    }
    DisposableEffect(row.id, audio) {
        onDispose { player?.release(); player = null }
    }
    val playbackLabel = stringResource(if (player == null) R.string.play_audio else R.string.stop_audio)
    var startPosition by remember(row.id, audio) { mutableIntStateOf(0) }
    val togglePlayback: () -> Unit = {
        val current = player
        if (current != null) {
            current.release()
            player = null
        } else {
            val next = MediaPlayer()
            try {
                prepared = false
                player = next
                next.setDataSource(audio.absolutePath)
                next.setOnPreparedListener {
                    if (player === it) {
                        if (startPosition > 0) it.seekTo(startPosition.toLong(), MediaPlayer.SEEK_CLOSEST)
                        startPosition = 0
                        it.start()
                        prepared = true
                    }
                }
                next.setOnCompletionListener { it.release(); player = null }
                next.setOnErrorListener { p, _, _ ->
                    p.release()
                    player = null
                    model.platformFailure(R.string.operation_error)
                    true
                }
                next.prepareAsync()
            } catch (_: Exception) {
                next.release()
                player = null
                model.platformFailure(R.string.operation_error)
            }
        }
    }
    Surface(shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(EnfoldDesign.large), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Icon(painterResource(R.drawable.ic_mic), null)
            Text(stringResource(R.string.voice), modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium)
            EnfoldTooltip(playbackLabel) {
                EnfoldFilledTonalIconButton(onClick = togglePlayback) {
                    Icon(painterResource(if (player == null) R.drawable.ic_voice_play else R.drawable.ic_voice_stop),
                        contentDescription = playbackLabel)
                }
            }
        }
    }
    if (prepared && player != null) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
    }
    if (!row.allowsTranscription()) {
        LaunchedEffect(row.id, row.review, row.excluded, row.trashed) {
            model.voice.cancel(row.id)
            model.voice.discardDraft(row.id)
        }
        return
    }
    val working by model.voice.active.collectAsState()
    val partial by model.voice.partial.collectAsState()
    val capability = LocalReleaseCapabilities.current
    val editable = row.hasEditableTranscript()
    if (!editable && !capability.canTranscribe && row.id !in working) return
    val data = remember(row.review) { reviewData(row.review) }
    val preferences = remember { context.getSharedPreferences("voice", 0) }
    val terms = remember(preferences) { preferences.getString("terms", "").orEmpty() }
    val drafts by model.voice.drafts.collectAsState()
    val raw = data.optString("asr")
    val duration by produceState<Long?>(null, audio) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { voiceDurationMs(audio) }
    }
    val quotes = remember(raw, duration) { duration?.let { timedQuotes(raw, it) } }
    val corrected = drafts[row.id]?.text ?: if (data.has("transcript")) data.optString("transcript")
        else remember(raw, quotes) {
            GeneratedChineseText.mandarinTranscript(
                quotes?.joinToString("\n") { raw.substring(it.start, it.end) } ?: raw)
        }
    val status by model.state.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        if (row.id in working) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            partial[row.id]?.let { Text(GeneratedChineseText.mandarinTranscript(it), style = MaterialTheme.typography.bodyMedium) }
            WallAction(R.string.cancel, { model.voice.cancel(row.id) })
        } else if (raw.isBlank() && capability.canTranscribe) {
            WallAction(R.string.voice_transcribe, { model.startTranscript(row.id) }, !status.busy)
        }
        if (raw.isNotBlank()) {
            var page by rememberSaveable(row.id) { mutableIntStateOf(0) }
            Text(stringResource(R.string.voice_original_asr), style = MaterialTheme.typography.titleMedium)
            val timed = quotes
            if (timed == null) {
                Surface(shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().enfoldReveal(row.id)) {
                    Text(GeneratedChineseText.mandarinTranscript(raw), Modifier.padding(EnfoldDesign.large),
                        style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                val start = (page * 8).coerceIn(0, timed.lastIndex.coerceAtLeast(0))
                val visible = timed.drop(start).take(8)
                SettingsListGroup(visible.size) { index, shape ->
                    val quote = visible[index]
                    SettingsOverviewRow(
                        title = stringResource(R.string.voice_timed_quote, quote.fromMs, quote.untilMs,
                            GeneratedChineseText.mandarinTranscript(raw.substring(quote.start, quote.end))),
                        icon = R.drawable.ic_reminder_clock,
                        shape = shape,
                        modifier = Modifier.clickable(role = Role.Button) {
                            val existing = player
                            when {
                                existing == null -> { startPosition = quote.fromMs.toInt(); togglePlayback() }
                                prepared -> existing.seekTo(quote.fromMs, MediaPlayer.SEEK_CLOSEST)
                                else -> startPosition = quote.fromMs.toInt()
                            }
                        },
                    )
                }
                if (page > 0) WallAction(R.string.voice_previous_quotes, { page-- })
                if (start + 8 < timed.size) WallAction(R.string.voice_next_quotes, { page++ })
            }
        }
        if (!editable) return@Column
        TextField(corrected, { model.voice.edit(row, it) },
            label = { Text(stringResource(R.string.voice_corrected)) },
            shape = EnfoldDesign.input, modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ))
        if (terms.isNotBlank()) FlowRow {
            terms.split(',', '，').filter { it.isNotBlank() }.forEach { word ->
                EnfoldTextButton(onClick = { model.voice.edit(row, (corrected + word.trim()).take(MAX_TEXT)) }) { Text(word) }
            }
        }
        if (row.id in drafts) {
            TrailingFormActions {
                EnfoldTextButton(onClick = { model.voice.discardDraft(row.id) }, enabled = !status.busy) {
                    Text(stringResource(R.string.voice_discard_draft))
                }
                EnfoldButton(onClick = { model.saveTranscript(row.id) },
                    enabled = !status.busy && corrected.isNotBlank()) {
                    Text(stringResource(R.string.save))
                }
            }
        }
        var history by rememberSaveable(row.id) { mutableStateOf(false) }
        var offset by rememberSaveable(row.id) { mutableIntStateOf(0) }
        if (data.has("transcript")) WallAction(R.string.voice_correction_history, { history = !history })
        if (history) {
            val revisions by produceState(emptyList<Revision>(), row.review, offset) {
                value = model.transcriptCorrections(row.id, offset)
            }
            SettingsListGroup(revisions.size) { index, shape ->
                val revision = revisions[index]
                SettingsOverviewRowSurface(shape) {
                    Row(Modifier.fillMaxWidth().padding(EnfoldDesign.large),
                        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                        SettingsGlyph(R.drawable.ic_editorial_document)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                            revision.recordedAt?.let {
                                Text(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault())
                                    .toLocalDateTime().toString(), style = MaterialTheme.typography.labelMedium)
                            }
                            Text(revision.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (offset > 0) WallAction(R.string.voice_previous_quotes, { offset = (offset - 32).coerceAtLeast(0) })
            if (revisions.size == 32) WallAction(R.string.voice_next_quotes, { offset += 32 })
        }
    }
}
