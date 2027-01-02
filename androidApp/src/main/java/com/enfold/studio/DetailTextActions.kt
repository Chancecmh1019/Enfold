package com.enfold.studio

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.SettingsDetailRow
import com.enfold.studio.design.SettingsListGroup
import com.enfold.studio.design.EnfoldTextButton

internal enum class DetailTextKind(val label: Int) {
    Organized(R.string.detail_text_organized),
    Recognized(R.string.ocr_heading),
}

internal data class DetailTextChoice(val kind: DetailTextKind, val text: String)

internal fun organizedTransferText(job: OrganizationJob?, headings: Map<String, String>): String {
    val draft = job?.takeIf { it.status == "done" }?.draft
    val document = job?.edited ?: draft?.document
    return if (document != null) {
        buildList {
            if (document.title.isNotBlank()) add(document.title)
            document.sections.forEach { section ->
                if (section.items.isEmpty()) return@forEach
                add(listOf(headings[section.heading] ?: section.heading,
                    section.items.joinToString("\n") { "– ${it.text}" }).joinToString("\n"))
            }
        }.joinToString("\n\n")
    } else if (draft != null) {
        listOf(draft.title, draft.evidence.filter(String::isNotBlank).joinToString("\n"))
            .filter(String::isNotBlank).joinToString("\n\n")
    } else ""
}

internal fun detailTextChoices(
    row: Capture, job: OrganizationJob?, headings: Map<String, String>, savedText: String? = null,
): List<DetailTextChoice> = buildList {
    if (row.allowsOrganization()) {
        val organized = savedText ?: organizedTransferText(job?.takeIf { it.id == row.id }, headings)
        if (organized.isNotBlank()) add(DetailTextChoice(DetailTextKind.Organized, organized))
    }
    row.searchableOcr()?.takeIf(String::isNotBlank)?.let { add(DetailTextChoice(DetailTextKind.Recognized, it)) }
}

internal class DetailTextActions(
    val hasCopy: Boolean,
    val ready: Boolean,
    val copy: () -> Unit,
    val share: () -> Unit,
)

private enum class TransferAction(val title: Int) {
    Copy(R.string.detail_text_copy_title),
    Share(R.string.detail_text_share_title),
}

@Composable
internal fun rememberDetailTextActions(
    row: Capture, model: CaptureModel, shareOriginal: () -> Unit, copied: () -> Unit,
): DetailTextActions {
    val context = LocalContext.current
    val worker = model.automaticOrganizer
    val canShowOrganized = row.allowsOrganization()
    val snapshot by produceState<Pair<String, OrganizationJob?>?>(null, row.id, canShowOrganized, worker) {
        value = null
        if (canShowOrganized) worker.updates.collect {
            value = row.id to try { worker.snapshot(row.id) }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { null }
        }
    }
    val current = snapshot?.takeIf { it.first == row.id }
    val edited by rememberOrganizerText(row, model)
    val ready = !canShowOrganized || (current != null && edited != null)
    val headings = OrganizedHeading.entries.associate { it.token to stringResource(it.label) }
    val choices = detailTextChoices(row, current?.second.takeIf { edited?.isSuccess == true },
        headings, edited?.getOrNull()?.text)
    val original = row.text?.takeIf(String::isNotBlank)
    val originalLabel = stringResource(R.string.original)
    val chooserTitle = stringResource(R.string.share_capture)
    var transfer by rememberSaveable(row.id) { mutableStateOf<TransferAction?>(null) }

    fun copyText(label: String, text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            model.platformFailure(R.string.operation_error)
            return
        }
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            copied()
        } catch (_: SecurityException) {
            model.platformFailure(R.string.operation_error)
        }
    }

    fun shareText(text: String) {
        val request = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            context.startActivity(Intent.createChooser(request, chooserTitle))
        } catch (_: ActivityNotFoundException) {
            model.platformFailure(R.string.share_unavailable)
        } catch (_: SecurityException) {
            model.platformFailure(R.string.share_unavailable)
        }
    }

    transfer?.takeIf { !row.trashed }?.let { action ->
        ScrollDialog(stringResource(action.title), { transfer = null }) {
            if (choices.isEmpty()) {
                Text(stringResource(R.string.detail_text_no_content), style = MaterialTheme.typography.bodyMedium)
            }
            SettingsListGroup(choices.size) { index, shape ->
                val choice = choices[index]
                val label = stringResource(choice.kind.label)
                val icon = if (choice.kind == DetailTextKind.Organized) R.drawable.ic_settings_chip
                    else R.drawable.ic_settings_scan
                SettingsDetailRow(label, icon, shape = shape, onClick = {
                    transfer = null
                    when (action) {
                        TransferAction.Copy -> copyText(label, choice.text)
                        TransferAction.Share -> shareText(choice.text)
                    }
                })
            }
            EnfoldTextButton(modifier = Modifier.fillMaxWidth(), onClick = { transfer = null }) {
                Text(stringResource(R.string.cancel))
            }
        }
    }

    return DetailTextActions(
        hasCopy = choices.isNotEmpty() || original != null,
        ready = ready,
        copy = {
            if (ready) {
                if (choices.isNotEmpty()) transfer = TransferAction.Copy
                else original?.let { copyText(originalLabel, it) }
            }
        },
        share = {
            if (ready) {
                if (choices.isNotEmpty()) transfer = TransferAction.Share
                else if (original != null && row.asset == null && row.voiceAsset == null) shareText(original)
                else shareOriginal()
            }
        },
    )
}
