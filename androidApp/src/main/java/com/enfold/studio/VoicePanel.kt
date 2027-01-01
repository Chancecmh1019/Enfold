package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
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
    if (!row.hasEditableTranscript()) return
    val data = remember(row.review) { reviewData(row.review) }
    val preferences = remember { context.getSharedPreferences("voice", 0) }
    val terms = remember(preferences) { preferences.getString("terms", "").orEmpty() }
    val drafts by model.voice.drafts.collectAsState()
    val original = data.opt("asr") as? String
    val corrected = drafts[row.id]?.text ?: (data.opt("transcript") as? String) ?: original.orEmpty()
    val status by model.state.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        if (!original.isNullOrBlank()) Surface(shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().enfoldReveal(row.id)) {
            Text(original, modifier = Modifier.padding(EnfoldDesign.large),
                style = MaterialTheme.typography.bodyLarge)
        }
        TextField(corrected, { model.voice.edit(row.id, it) },
            label = { Text(stringResource(R.string.transcript)) },
            shape = EnfoldDesign.input, modifier = Modifier.fillMaxWidth(),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ))
        if (terms.isNotBlank()) FlowRow {
            terms.split(',', '，').filter { it.isNotBlank() }.forEach { word ->
                EnfoldTextButton(onClick = { model.voice.edit(row.id, (corrected + word.trim()).take(MAX_TEXT)) }) { Text(word) }
            }
        }
        WallAction(R.string.save, { model.saveTranscript(row.id) }, !status.busy && row.id in drafts)
    }
}


@Composable
internal fun VoiceTermsSettings() {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("voice", 0) }
    var saved by remember(preferences) { mutableStateOf(preferences.getString("terms", "").orEmpty()) }
    var draft by rememberSaveable { mutableStateOf(saved) }
    var entered by rememberSaveable { mutableStateOf("") }
    val terms = remember(draft) { personalTerms(draft) }
    val canAdd = entered.isNotBlank() && entered.none { it == ',' || it == '，' } &&
        terms.none { it.text == entered.trim() } && draft.length + entered.length < 4096
    Text(stringResource(R.string.privacy_terms_help), style = MaterialTheme.typography.bodyMedium)
    if (terms.isEmpty()) Text(stringResource(R.string.privacy_terms_empty), style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        terms.forEach { term ->
            InputChip(selected = false, onClick = { draft = removePersonalTerm(draft, term) },
                label = { Text(term.text) },
                trailingIcon = {
                    Icon(painterResource(R.drawable.ic_wall_close),
                        contentDescription = stringResource(R.string.privacy_remove_term, term.text),
                        modifier = Modifier.size(16.dp))
                })
        }
    }
    EditLine(entered, R.string.privacy_new_term) { entered = it }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        EnfoldTextButton(enabled = canAdd, onClick = {
            draft = addPersonalTerm(draft, entered)
            entered = ""
        }) { Text(stringResource(R.string.privacy_add_term)) }
        EnfoldButton(enabled = draft != saved, onClick = {
            preferences.edit().putString("terms", draft).apply()
            saved = draft
        }) { Text(stringResource(R.string.save_terms)) }
    }
}
