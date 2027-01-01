package com.enfold.studio

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ModelPanel() {
    val context = LocalContext.current
    val sideload = BuildConfig.SIDELOAD_AI_DELIVERY
    val linkHandler = LocalUriHandler.current
    val requestProblem = if (sideload) R.string.smart_model_sideload_error else R.string.smart_model_problem_request
    val capabilities = LocalReleaseCapabilities.current
    val runtime = remember(context.applicationContext) { SmartModelRuntime.get(context) }
    val packs by runtime.play.states.collectAsState()
    val selected by runtime.selection.collectAsState()
    val verified by runtime.verified.collectAsState()
    val busy by runtime.busy.collectAsState()
    val problem by runtime.problem.collectAsState()
    val supported by produceState<Boolean?>(null, context, runtime.play.available) {
        value = if (runtime.play.available) withContext(Dispatchers.IO) { LocalSummary.supportsSmartModel(context) } else null
    }
    val filteredLoading = runtime.play.available && supported == null
    val canInstall = runtime.play.available && supported == true
    var pendingDownload by rememberSaveable { mutableStateOf<SmartOrganizerModel?>(null) }
    var pendingRemoval by rememberSaveable { mutableStateOf<SmartOrganizerModel?>(null) }
    var consentFailed by rememberSaveable { mutableStateOf(false) }
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        consentFailed = it.resultCode != android.app.Activity.RESULT_OK
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
        SettingsSection(R.string.smart_model_defaults) {
            Text(stringResource(R.string.smart_model_defaults_note), style = MaterialTheme.typography.bodyMedium)
            SmartModelLine(R.string.smart_model_ocr_name, R.string.smart_model_ocr_status)
            SmartModelLine(R.string.smart_model_speech_name, if (capabilities.canTranscribe)
                R.string.smart_model_speech_ready else R.string.smart_model_speech_unavailable)
        }
        HorizontalDivider()
        SettingsSection(R.string.smart_model_downloads) {
            Text(stringResource(R.string.smart_model_one), style = MaterialTheme.typography.bodyMedium)
            if (sideload) Text(stringResource(R.string.smart_model_sideload_note), style = MaterialTheme.typography.bodySmall)
            if (!runtime.play.available) Text(stringResource(R.string.smart_model_nonplay), style = MaterialTheme.typography.bodySmall)
            else if (filteredLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (!canInstall) Text(stringResource(R.string.smart_model_device), style = MaterialTheme.typography.bodySmall)
            if (verified == null && selected == null && runtime.play.available) {
                Text(stringResource(R.string.smart_model_not_selected), style = MaterialTheme.typography.bodySmall)
            }
            for (model in SmartOrganizerModel.entries) {
                val pack = packs[model.packId()]
                val active = verified?.model == model
                val selectedHere = selected == model
                val installing = busy && selectedHere || pack?.phase in runningSmartDownload
                Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card,
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(EnfoldDesign.medium),
                        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        Text(model.label, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.smart_model_size_format, Formatter.formatFileSize(context, model.bytes)),
                            style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(model.detail), style = MaterialTheme.typography.bodyMedium)
                        Text(model.license, style = MaterialTheme.typography.bodySmall)
                        if (active) Text(stringResource(R.string.smart_model_active), style = MaterialTheme.typography.labelLarge)
                        if (installing) {
                            val progress = pack?.takeIf { it.totalBytes > 0 && it.phase == PlayPackPhase.Downloading }
                            if (progress != null) LinearProgressIndicator(progress = {
                                (progress.downloadedBytes.toDouble() / progress.totalBytes).coerceIn(0.0, 1.0).toFloat()
                            }, modifier = Modifier.fillMaxWidth())
                            else if (pack?.phase !in setOf(PlayPackPhase.WaitingForWifi, PlayPackPhase.RequiresConfirmation)) {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                            }
                            Text(stringResource(if (pack?.phase in setOf(PlayPackPhase.WaitingForWifi, PlayPackPhase.RequiresConfirmation))
                                R.string.smart_model_consent_needed else R.string.smart_model_downloading))
                            if (pack?.phase in setOf(PlayPackPhase.WaitingForWifi, PlayPackPhase.RequiresConfirmation)) {
                                EnfoldOutlinedButton(onClick = {
                                    consentFailed = !runtime.play.confirm(confirm)
                                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.smart_model_open_consent)) }
                            }
                            EnfoldTextButton(enabled = !busy, onClick = { runtime.cancel(model) }) {
                                Text(stringResource(R.string.cancel))
                            }
                        } else if (canInstall) {
                            if (active) EnfoldTextButton(enabled = !busy, onClick = { pendingRemoval = model }) {
                                Text(stringResource(R.string.smart_model_remove))
                            } else EnfoldOutlinedButton(enabled = !busy, onClick = { pendingDownload = model },
                                modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(if (pack?.phase == PlayPackPhase.Failed) R.string.smart_model_retry
                                    else if (selected != null && !selectedHere) R.string.smart_model_replace
                                    else R.string.smart_model_download))
                            }
                        }
                        if (selectedHere && !active && pack?.phase == PlayPackPhase.Completed) {
                            if (problem == null) Text(stringResource(R.string.smart_model_checking),
                                style = MaterialTheme.typography.bodySmall)
                            else if (sideload) EnfoldTextButton(enabled = !busy, onClick = { pendingRemoval = model }) {
                                Text(stringResource(R.string.smart_model_remove))
                            }
                        }
                        if (selectedHere && pack?.phase == PlayPackPhase.Failed) {
                            Text(stringResource(requestProblem), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            problem?.let {
                Text(stringResource(when (it) {
                    SmartModelProblem.Device -> R.string.smart_model_device
                    SmartModelProblem.Space -> R.string.smart_model_space
                    SmartModelProblem.Remove -> R.string.smart_model_problem_remove
                    SmartModelProblem.Request -> requestProblem
                    SmartModelProblem.Integrity -> R.string.smart_model_problem_integrity
                    SmartModelProblem.Inference -> R.string.smart_model_problem_inference
                }), color = MaterialTheme.colorScheme.error)
            }
            if (consentFailed) Text(stringResource(R.string.smart_model_consent_needed), style = MaterialTheme.typography.bodySmall)
        }
    }
    pendingDownload?.let { model ->
        val replacement = selected != null && selected != model || packs.any { (id, progress) ->
            id != model.packId() && (progress.phase == PlayPackPhase.Completed || progress.phase in runningSmartDownload)
        }
        ScrollDialog(stringResource(R.string.smart_model_confirm_title, model.label), { pendingDownload = null }) {
            val message = when {
                replacement -> R.string.smart_model_replace_confirm
                sideload -> R.string.smart_model_sideload_confirm
                else -> R.string.smart_model_download_confirm
            }
            Text(stringResource(message, Formatter.formatFileSize(context, model.bytes)))
            if (sideload) {
                if (replacement) Text(stringResource(R.string.smart_model_sideload_note))
                EnfoldTextButton(onClick = { runCatching { linkHandler.openUri(model.publisherPage) } }) {
                    Text(stringResource(R.string.smart_model_sideload_license))
                }
            }
            CenteredConfirmation(R.string.smart_model_download, !busy, { pendingDownload = null }) {
                pendingDownload = null
                runtime.select(model, replaceConfirmed = replacement)
            }
        }
    }
    pendingRemoval?.let { model ->
        ScrollDialog(stringResource(R.string.smart_model_remove), { pendingRemoval = null }) {
            Text(stringResource(R.string.smart_model_remove_confirm, model.label))
            CenteredConfirmation(R.string.smart_model_remove, !busy, { pendingRemoval = null }) {
                pendingRemoval = null
                runtime.remove(model)
            }
        }
    }
}

@Composable
private fun SmartModelLine(title: Int, detail: Int) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(detail), style = MaterialTheme.typography.bodySmall)
    }
}

private val runningSmartDownload = setOf(PlayPackPhase.Pending, PlayPackPhase.Downloading, PlayPackPhase.Transferring,
    PlayPackPhase.WaitingForWifi, PlayPackPhase.RequiresConfirmation)
