package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.EnfoldFilledTonalIconButton

import android.Manifest
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    val context = LocalContext.current
    var denial by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) model.record() else denial = true
    }
    ScrollDialog(stringResource(R.string.voice), { model.mic.stop(); dismiss() }) {
        if (mic.recording) {
            val colors = MaterialTheme.colorScheme
            val level by animateFloatAsState(mic.peak.coerceIn(0f, 1f),
                animationSpec = ReferenceMotion.meter(), label = "Recording input level")
            Surface(shape = EnfoldDesign.pill, color = colors.errorContainer,
                contentColor = colors.onErrorContainer,
                modifier = Modifier.fillMaxWidth().enfoldReveal(Unit)) {
                Column(Modifier.padding(horizontal = EnfoldDesign.section, vertical = EnfoldDesign.large),
                    verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    Text(stringResource(R.string.live_recording, mic.ms / 1000),
                        style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { level },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = colors.onErrorContainer, trackColor = colors.onErrorContainer.copy(alpha = 0.25f))
                }
            }
            Text(stringResource(R.string.mic_notice), color = colors.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                EnfoldButton(onClick = { model.mic.stop(); dismiss() }, shape = EnfoldDesign.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)) {
                    Text(stringResource(R.string.finish_audio))
                }
            }
        } else {
            Text(stringResource(R.string.mic_notice))
            if (denial) Text(stringResource(R.string.no_mic))
            WallAction(R.string.start_audio, { permission.launch(Manifest.permission.RECORD_AUDIO) })
            val state by model.state.collectAsState()
            val drafts = remember(state.busy, mic.recording) {
                context.filesDir.listFiles().orEmpty().filter { it.name.startsWith("voice-") && it.extension == "wav" && it.length() > 44 }
            }
            drafts.forEach { draft ->
                Text(draft.name)
                WallAction(R.string.recover_audio, { model.saveVoice(draft) }, !state.busy)
            }
            WallAction(R.string.close, { dismiss() })
        }
    }
}

@Composable
internal fun VoicePanel(row: Capture, model: CaptureModel) {
    val context = LocalContext.current
    val audio = model.asset(requireNotNull(row.asset))
    var player by remember(row.id) { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(row.id) {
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
                player = next
                next.setDataSource(audio.absolutePath)
                next.setOnPreparedListener { it.start() }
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
    if (!row.allowsTranscription()) return
    val data = remember(row.review) { reviewData(row.review) }
    val files = remember { ModelFiles(File(context.filesDir, "models")).packages() }
    val preferences = remember { context.getSharedPreferences("voice", 0) }
    var terms by remember { mutableStateOf(preferences.getString("terms", "").orEmpty()) }
    val drafts by model.voice.drafts.collectAsState()
    val active by model.voice.active.collectAsState()
    val corrected = drafts[row.id]?.text ?: data.optString("transcript", data.optString("asr"))
    val status by model.state.collectAsState()
    Text(stringResource(R.string.asr_hint))
    if (row.id in active) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        WallAction(R.string.cancel, { model.voice.cancel(row.id) })
    } else if (!data.has("asr")) files.forEach { file ->
        WallActionWithHash(file.name, !status.busy) { model.voice.start(row.id, file) }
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
