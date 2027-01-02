package com.enfold.studio

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.SettingsDetailRow
import com.enfold.studio.design.SettingsListGroup
import com.enfold.studio.design.SettingsGlyph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ModelPanel(inOnboarding: Boolean = false) {
    val context = LocalContext.current
    val sideload = BuildConfig.SIDELOAD_AI_DELIVERY
    val linkHandler = LocalUriHandler.current
    val requestProblem = if (sideload) R.string.smart_model_sideload_error else R.string.smart_model_problem_request
    val capabilities = LocalReleaseCapabilities.current
    val runtime = remember(context.applicationContext) { SmartModelRuntime.get(context) }
    val packs by runtime.play.states.collectAsState()
    val selected by runtime.selection.collectAsState()
    val requested by runtime.downloadSelection.collectAsState()
    val gemmaTermsAccepted by runtime.gemmaTermsAccepted.collectAsState()
    val verified by runtime.verified.collectAsState()
    val busy by runtime.busy.collectAsState()
    val problem by runtime.problem.collectAsState()
    val checking by runtime.checkingModel.collectAsState()
    val supported by produceState<Boolean?>(null, context, runtime.play.available) {
        value = if (runtime.play.available) withContext(Dispatchers.IO) { LocalSummary.supportsSmartModel(context) } else null
    }
    val filteredLoading = runtime.play.available && supported == null
    val canInstall = runtime.play.available && supported == true
    var pendingDownload by rememberSaveable { mutableStateOf<SmartOrganizerModel?>(null) }
    var pendingRemoval by rememberSaveable { mutableStateOf<PlayOrganizerPack?>(null) }
    var acceptGemma by rememberSaveable(pendingDownload) { mutableStateOf(false) }
    var showGemmaTerms by rememberSaveable(pendingDownload) { mutableStateOf(false) }
    var consentFailed by rememberSaveable { mutableStateOf(false) }
    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        consentFailed = it.resultCode != android.app.Activity.RESULT_OK
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
        SettingsSection(R.string.smart_model_defaults, R.drawable.ic_settings_chip) {
            SettingsListGroup(2) { index, shape ->
                if (index == 0) SettingsDetailRow(stringResource(R.string.smart_model_ocr_name),
                    R.drawable.ic_settings_scan, detail = stringResource(R.string.smart_model_ocr_status), shape = shape)
                else SettingsDetailRow(stringResource(R.string.smart_model_speech_name), R.drawable.ic_mic,
                    detail = stringResource(if (capabilities.canTranscribe) R.string.smart_model_speech_ready
                        else R.string.smart_model_speech_unavailable), shape = shape)
            }
        }
        SettingsSection(R.string.smart_model_downloads, R.drawable.ic_settings_download) {
            Text(stringResource(R.string.settings_one_model), style = MaterialTheme.typography.bodySmall)
            if (inOnboarding && runtime.play.available) {
                Text(stringResource(R.string.smart_model_intro_background), style = MaterialTheme.typography.bodySmall)
            }
            if (sideload) Text(stringResource(R.string.smart_model_sideload_note), style = MaterialTheme.typography.bodySmall)
            if (!runtime.play.available) Text(stringResource(R.string.smart_model_nonplay), style = MaterialTheme.typography.bodySmall)
            else if (filteredLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (!canInstall) Text(stringResource(R.string.smart_model_device), style = MaterialTheme.typography.bodySmall)
            if (verified == null && selected == null && requested == null && runtime.play.available) {
                Text(stringResource(R.string.smart_model_not_selected), style = MaterialTheme.typography.bodySmall)
            }
            val models = SmartOrganizerModel.entries
            SettingsListGroup(models.size) { index, shape ->
                val model = models[index]
                val pack = packs[model.packId()]
                val active = verified?.model == model
                val selectedHere = selected == model || requested == model
                val downloaded = pack?.phase == PlayPackPhase.Completed
                val installing = busy && selectedHere || pack?.phase in runningSmartDownload
                val awaitingCheck = selectedHere && !active && pack?.phase == PlayPackPhase.Completed
                val colors = MaterialTheme.colorScheme
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = shape,
                    color = colors.surfaceContainer,
                    contentColor = colors.onSurface,
                ) {
                    Column(
                        Modifier.padding(EnfoldDesign.large),
                        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                        ) {
                            SettingsGlyph(if (active) R.drawable.ic_ocr_confirm else R.drawable.ic_settings_chip)
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny),
                            ) {
                                Text(model.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    Formatter.formatFileSize(context, model.bytes) + " · " + model.license,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                                if (active || model.recommended) Text(
                                    stringResource(if (active) R.string.smart_model_active else R.string.smart_model_recommended),
                                    color = colors.primary,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        Text(
                            stringResource(model.detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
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
                        } else if (awaitingCheck) {
                            if (problem == null || checking == model) {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                                Text(stringResource(R.string.smart_model_checking),
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            } else if (problem in setOf(SmartModelProblem.Memory, SmartModelProblem.Inference)) {
                                EnfoldOutlinedButton(enabled = !busy, onClick = { runtime.recheckInstalled(model) },
                                    modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.smart_model_recheck))
                                }
                            } else if (problem == SmartModelProblem.Integrity || problem == SmartModelProblem.Terms) {
                                EnfoldOutlinedButton(enabled = !busy, onClick = { pendingDownload = model },
                                    modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(if (problem == SmartModelProblem.Terms) R.string.smart_model_activate else R.string.smart_model_retry))
                                }
                            }
                            if (problem in setOf(SmartModelProblem.Memory, SmartModelProblem.Inference, SmartModelProblem.Integrity,
                                    SmartModelProblem.Terms)) {
                                EnfoldTextButton(enabled = !busy && checking == null,
                                    onClick = { pendingRemoval = model.packId() }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.smart_model_remove))
                                }
                            }
                        } else if (canInstall) {
                            if (active) EnfoldOutlinedButton(
                                enabled = !busy,
                                onClick = { pendingRemoval = model.packId() },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.smart_model_remove))
                            } else EnfoldOutlinedButton(enabled = !busy, onClick = { pendingDownload = model },
                                modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(if (pack?.phase == PlayPackPhase.Failed) R.string.smart_model_retry
                                    else if (downloaded) R.string.smart_model_activate
                                    else if (selected != null && !selectedHere) R.string.smart_model_replace
                                    else R.string.smart_model_download))
                            }
                        }
                        if (downloaded && !active && !selectedHere && runtime.play.available) {
                            EnfoldTextButton(enabled = !busy, onClick = { pendingRemoval = model.packId() },
                                modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.smart_model_remove))
                            }
                        }
                        if (selectedHere && pack?.phase == PlayPackPhase.Failed) {
                            Text(stringResource(requestProblem), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            val legacy = packs.keys.filter { it.model == null && packs[it]?.phase == PlayPackPhase.Completed }
            if (legacy.isNotEmpty()) {
                Text(stringResource(R.string.smart_model_legacy_note), style = MaterialTheme.typography.bodySmall)
                for (pack in legacy) {
                    EnfoldTextButton(enabled = !busy, onClick = { pendingRemoval = pack },
                        modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.smart_model_remove_legacy, pack.filename))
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
                    SmartModelProblem.Memory -> R.string.smart_model_problem_memory
                    SmartModelProblem.Inference -> R.string.smart_model_problem_inference
                    SmartModelProblem.Terms -> R.string.smart_model_terms_required
                }), color = MaterialTheme.colorScheme.error)
            }
            if (consentFailed) Text(stringResource(R.string.smart_model_consent_needed), style = MaterialTheme.typography.bodySmall)
        }
    }
    pendingDownload?.let { model ->
        val replacement = listOfNotNull(selected, requested).any { it != model } || packs.any { (id, progress) ->
            id != model.packId() && progress.phase in runningSmartDownload
        }
        val alreadyInstalled = packs[model.packId()]?.phase == PlayPackPhase.Completed &&
            !(selected == model || requested == model) && problem != SmartModelProblem.Integrity
        val needsGemmaTerms = model.requiresGemmaTerms && !gemmaTermsAccepted
        val action = if (alreadyInstalled) R.string.smart_model_activate else R.string.smart_model_download
        ScrollDialog(stringResource(if (alreadyInstalled) R.string.smart_model_activate_title
            else R.string.smart_model_confirm_title, model.label), { pendingDownload = null }) {
            if (!alreadyInstalled) {
                val message = if (sideload) R.string.smart_model_sideload_confirm else R.string.smart_model_download_confirm
                Text(stringResource(message, Formatter.formatFileSize(context, model.bytes)))
            }
            if (replacement) Text(stringResource(R.string.smart_model_replace_confirm))
            if (sideload) {
                EnfoldTextButton(onClick = { runCatching { linkHandler.openUri(model.publisherPage) } }) {
                    Text(stringResource(R.string.smart_model_sideload_license))
                }
            }
            if (needsGemmaTerms) {
                EnfoldTextButton(onClick = { showGemmaTerms = !showGemmaTerms }) {
                    Text(stringResource(R.string.smart_model_gemma_terms))
                }
                if (showGemmaTerms) {
                    val terms = remember(context) {
                        runCatching { context.assets.open("licenses/Gemma-3-TERMS.md").bufferedReader().use { it.readText() } }
                            .getOrDefault("")
                    }
                    if (terms.isNotEmpty()) Text(terms, style = MaterialTheme.typography.bodySmall)
                    EnfoldTextButton(onClick = { runCatching { linkHandler.openUri("https://gemma.ai/resources/terms") } }) {
                        Text(stringResource(R.string.smart_model_gemma_terms_web))
                    }
                }
                EnfoldTextButton(onClick = {
                    runCatching { linkHandler.openUri("https://gemma.ai/resources/prohibited_use_policy") }
                }) {
                    Text(stringResource(R.string.smart_model_gemma_policy))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = acceptGemma, onCheckedChange = { acceptGemma = it })
                    Text(stringResource(R.string.smart_model_gemma_accept))
                }
            }
            CenteredConfirmation(action, !busy && (!needsGemmaTerms || acceptGemma), { pendingDownload = null }) {
                runtime.select(model, replaceConfirmed = replacement, acceptGemmaTerms = acceptGemma)
                pendingDownload = null
            }
        }
    }
    pendingRemoval?.let { pack ->
        ScrollDialog(stringResource(R.string.smart_model_remove), { pendingRemoval = null }) {
            Text(stringResource(R.string.smart_model_remove_confirm, pack.model?.label ?: pack.filename))
            CenteredConfirmation(R.string.smart_model_remove, !busy, { pendingRemoval = null }) {
                pendingRemoval = null
                runtime.remove(pack)
            }
        }
    }
}

private val runningSmartDownload = setOf(PlayPackPhase.Pending, PlayPackPhase.Downloading, PlayPackPhase.Transferring,
    PlayPackPhase.WaitingForWifi, PlayPackPhase.RequiresConfirmation)
