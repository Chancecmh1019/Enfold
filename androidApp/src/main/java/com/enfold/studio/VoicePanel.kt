package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.EnfoldFilledTonalIconButton

import android.Manifest
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.pm.PackageManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTooltip
import com.enfold.studio.design.ReferenceMotion
import com.enfold.studio.design.enfoldReveal
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
internal fun Recording(model: CaptureModel, dismiss: () -> Unit) {
    val mic by model.mic.state.collectAsState()
    val phase by model.voiceCapture.collectAsState()
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    var peaks by remember { mutableStateOf(emptyList<Float>()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        denied = !allowed
    }
    val start = rememberUpdatedState {
        denied = false
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            peaks = emptyList()
            model.record()
        } else {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(phase) { if (phase == VoiceCapturePhase.Saved) dismiss() }
    LaunchedEffect(mic.ms) {
        if (mic.recording && mic.ms > 0) peaks = (peaks + mic.peak).takeLast(40)
    }
    val working = mic.recording || phase == VoiceCapturePhase.Starting || phase == VoiceCapturePhase.Saving
    val canStart = !working && phase != VoiceCapturePhase.Saved
    val available by rememberUpdatedState(canStart)
    val label = stringResource(R.string.hold_to_record)
    val accessibilityLabel = stringResource(if (canStart) R.string.start_audio else R.string.stop_audio)
    ScrollDialog(stringResource(R.string.voice), dismiss, allowDismiss = { !working }) {
        val colors = MaterialTheme.colorScheme
        if (mic.recording) {
            Text(stringResource(R.string.live_recording, mic.ms / 1000), style = MaterialTheme.typography.titleMedium)
            Canvas(Modifier.fillMaxWidth().height(50.dp)) {
                val step = size.width / 40f
                peaks.forEachIndexed { index, amplitude ->
                    val h = (amplitude.coerceIn(0f, 1f) * 0.9f + 0.04f) * size.height / 2f
                    val x = (40 - peaks.size + index + 0.5f) * step
                    drawLine(colors.error, Offset(x, size.height / 2 - h), Offset(x, size.height / 2 + h),
                        strokeWidth = step * 0.48f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
        if (phase == VoiceCapturePhase.Starting || phase == VoiceCapturePhase.Saving) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(if (phase == VoiceCapturePhase.Saving) R.string.voice_saving else R.string.voice_starting))
        }
        if (denied) Text(stringResource(R.string.no_mic))
        if (phase == VoiceCapturePhase.Failed) Text(stringResource(R.string.mic_failed))
        Text(stringResource(R.string.mic_notice), color = colors.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(EnfoldDesign.pill)
            .background(colors.errorContainer)
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick(label = accessibilityLabel) {
                    if (canStart) { start.value(); true }
                    else if (model.mic.busy) { model.mic.stop(); true } else false
                }
            }
            .pointerInput(model) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (!available) return@awaitEachGesture
                    down.consume()
                    try {
                        start.value()
                        waitForUpOrCancellation()?.consume()
                    } finally {
                        if (model.mic.busy) model.mic.stop()
                    }
                }
            }.padding(EnfoldDesign.medium), contentAlignment = Alignment.Center) {
            Text(label, color = colors.onErrorContainer, style = MaterialTheme.typography.titleMedium)
        }
        if (!working && phase != VoiceCapturePhase.Saved) {
            val drafts by produceState(emptyList<File>(), phase) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.filesDir.listFiles().orEmpty().filter {
                        it.name.startsWith("voice-") && it.extension == "wav" && it.length() > 44
                    }
                }
            }
            drafts.forEach { draft -> WallAction(R.string.recover_audio, { model.saveVoice(draft) }) }
        }
    }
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
                next.setOnPreparedListener { if (player === it) { it.start(); prepared = true } }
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
    if (!row.allowsTranscription()) return
    val data = remember(row.review) { reviewData(row.review) }
    val files = remember { ModelFiles(File(context.filesDir, "models")).packages() }
    val preferences = remember { context.getSharedPreferences("voice", 0) }
    var terms by remember { mutableStateOf(preferences.getString("terms", "").orEmpty()) }
    val drafts by model.voice.drafts.collectAsState()
    val active by model.voice.active.collectAsState()
    val corrected = drafts[row.id]?.text ?: data.optString("transcript", data.optString("asr"))
    val status by model.state.collectAsState()
    val bundled by produceState(false, context) {
        value = BundledVoicePreview.available(context.applicationContext)
    }
    Text(stringResource(R.string.asr_hint))
    if (row.id in active) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        WallAction(R.string.cancel, { model.voice.cancel(row.id) })
    } else if (!data.has("asr")) {
        if (bundled) WallAction(R.string.transcribe_offline_mandarin,
            { model.voice.start(row.id) { BundledVoicePreview.prepare(context.applicationContext) } },
            !status.busy)
        files.filterNot { bundled && it.name == BundledVoicePreview.sha }.forEach { file ->
            WallActionWithHash(file.name, !status.busy) { model.voice.start(row.id, file) }
        }
    }
    if (data.has("asr")) {
        Surface(shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().enfoldReveal(row.id)) {
            Text(data.optString("asr"), modifier = Modifier.padding(EnfoldDesign.large),
                style = MaterialTheme.typography.bodyLarge)
        }
        TextField(corrected, { model.voice.edit(row.id, it) },
            label = { Text(stringResource(R.string.transcript)) },
            shape = EnfoldDesign.input, modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ))
        EditLine(terms, R.string.dictionary) { terms = it }
        FlowRow {
            EnfoldTextButton(onClick = { preferences.edit().putString("terms", terms).apply() }) {
                Text(stringResource(R.string.save_terms))
            }
            terms.split(',', '，').filter { it.isNotBlank() }.forEach { word ->
                EnfoldTextButton(onClick = { model.voice.edit(row.id, (corrected + word.trim()).take(MAX_TEXT)) }) { Text(word) }
            }
        }
        WallAction(R.string.save, { model.saveTranscript(row.id) }, !status.busy && row.id in drafts)
    }
}

@Composable
private fun WallActionWithHash(hash: String, enabled: Boolean, onClick: () -> Unit) {
    EnfoldOutlinedButton(onClick = onClick, enabled = enabled) {
        Text(stringResource(R.string.transcribe_with, hash.take(12)))
    }
}
