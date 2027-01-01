package com.enfold.studio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.WallIconAction
import java.util.UUID

@Composable
internal fun MemoryPersonalization(model: CaptureModel, busy: Boolean, openItemAccess: () -> Unit) {
    val memory by model.organizerMemory.collectAsState()
    val readFailed by model.organizerMemoryReadFailed.collectAsState()
    val settings = memory
    if (settings == null) {
        if (readFailed) {
            Text(stringResource(R.string.memory_read_failed), color = MaterialTheme.colorScheme.error)
            EnfoldOutlinedButton(onClick = { model.loadOrganizerMemory() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.organizer_retry))
            }
        } else LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Text(stringResource(R.string.memory_personalization_intro), style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant)
    Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = colors.surfaceContainer) {
        Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            ToggleLine(R.string.memory_use, settings.enabled, !busy) { enabled ->
                model.changeOrganizerMemory { it.copy(enabled = enabled) }
            }
            HorizontalDivider()
            ToggleLine(R.string.memory_deadlines_first, settings.deadlinesFirst, settings.enabled && !busy) { enabled ->
                model.changeOrganizerMemory { it.copy(deadlinesFirst = enabled) }
            }
            HorizontalDivider()
            ToggleLine(R.string.memory_pinned_reference, settings.referencePinned,
                settings.enabled && !busy) { enabled ->
                model.changeOrganizerMemory { it.copy(referencePinned = enabled) }
            }
            Text(stringResource(R.string.memory_pinned_explainer), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
            if (settings.referencePinned) {
                Text(stringResource(R.string.memory_source_heading), style = MaterialTheme.typography.titleSmall)
                for ((source, label) in listOf(
                    MemorySource.Entered to R.string.memory_source_entered,
                    MemorySource.Shared to R.string.memory_source_shared,
                    MemorySource.Photos to R.string.memory_source_photos,
                    MemorySource.Files to R.string.memory_source_files,
                )) {
                    ToggleLine(label, source in settings.referenceSources, settings.enabled && !busy) { allowed ->
                        model.changeOrganizerMemory {
                            it.copy(referenceSources = if (allowed) it.referenceSources + source else it.referenceSources - source)
                        }
                    }
                }
            }
            EnfoldTextButton(onClick = openItemAccess, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.memory_item_scope), textAlign = TextAlign.Center)
            }
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = colors.surfaceContainer) {
        Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Text(stringResource(R.string.memory_saved_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium)
            if (settings.saved.isEmpty()) {
                Text(stringResource(R.string.memory_saved_empty), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
            } else {
                StagedPhraseChips(settings.saved, SavedMemory::id, SavedMemory::text,
                    R.string.memory_remove_preference, enabled = false, remove = null)
            }
            EnfoldOutlinedButton(onClick = { editing = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.memory_manage_preferences))
            }
        }
    }
    if (editing) SavedPreferenceEditor(model, settings.saved, busy) { editing = false }
}

internal fun canStageMemory(draft: List<SavedMemory>, entered: String): Boolean {
    val text = entered.trim()
    return draft.size < MAX_SAVED_MEMORIES && text.length in 1..MAX_MEMORY_CHARS &&
        entered.none(Char::isISOControl) && text.encodeToByteArray().decodeToString() == text &&
        draft.none { it.text.equals(text, ignoreCase = true) }
}

internal fun stageMemory(draft: List<SavedMemory>, entered: String, id: String): List<SavedMemory> =
    if (canStageMemory(draft, entered) && id.length in 1..64 && draft.none { it.id == id }) {
        draft + SavedMemory(id, entered.trim())
    } else draft

private val stagedMemorySaver = listSaver<List<SavedMemory>, String>(
    save = { list -> list.flatMap { listOf(it.id, it.text) } },
    restore = { values -> values.chunked(2).map { SavedMemory(it[0], it[1]) } },
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SavedPreferenceEditor(model: CaptureModel, current: List<SavedMemory>, busy: Boolean, close: () -> Unit) {
    var baseline by rememberSaveable(stateSaver = stagedMemorySaver) { mutableStateOf(current) }
    var draft by rememberSaveable(stateSaver = stagedMemorySaver) { mutableStateOf(current) }
    var entered by rememberSaveable { mutableStateOf("") }
    var warn by rememberSaveable { mutableStateOf(false) }
    val dirty = baseline != draft || entered.isNotBlank()
    val latestDirty by rememberUpdatedState(dirty)
    val latestBusy by rememberUpdatedState(busy)
    val conflict = current != baseline && current != draft
    val canAdd = canStageMemory(draft, entered)

    // Also picks up a save whose view was recreated while the ViewModel was writing.
    LaunchedEffect(current) { if (current == draft) baseline = current }

    fun add() {
        if (busy || !canAdd) return
        draft = stageMemory(draft, entered, UUID.randomUUID().toString())
        entered = ""
        warn = false
    }
    fun requestClose() {
        if (!busy) {
            if (dirty) warn = true else close()
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { next ->
        if (next == SheetValue.Hidden && (latestBusy || latestDirty)) {
            if (!latestBusy) warn = true
            false
        } else true
    })
    ModalBottomSheet(onDismissRequest = ::requestClose, sheetState = sheet, shape = EnfoldDesign.sheet) {
        val colors = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = EnfoldDesign.large)
            .padding(bottom = EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                WallIconAction(R.drawable.ic_wall_close, R.string.close, ::requestClose)
                Text(stringResource(R.string.memory_saved_title), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
                if (draft != baseline) EnfoldTextButton(enabled = !busy && !conflict, onClick = {
                    val target = draft
                    val previous = baseline
                    model.changeOrganizerMemory(onSaved = { baseline = target; warn = false }) { settings ->
                        require(settings.saved == previous)
                        settings.copy(saved = target)
                    }
                }) { Text(stringResource(R.string.save)) }
            }
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                if (warn) {
                    Text(stringResource(R.string.memory_discard_warning), color = colors.error)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        EnfoldTextButton(onClick = { warn = false }) { Text(stringResource(R.string.terms_keep_editing)) }
                        EnfoldTextButton(onClick = close, enabled = !busy,
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
                            Text(stringResource(R.string.terms_discard_changes))
                        }
                    }
                }
                if (conflict) Text(stringResource(R.string.memory_editor_conflict), color = colors.error)
                Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = colors.surfaceContainer) {
                    Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                        Text(stringResource(R.string.memory_editor_help), style = MaterialTheme.typography.bodyMedium)
                        StagedPhraseInput(entered, { if (it.length <= MAX_MEMORY_CHARS) entered = it },
                            R.string.memory_field, R.string.memory_add, !busy, canAdd, ::add)
                        if (entered.isNotBlank() && !canAdd) {
                            Text(stringResource(if (draft.size >= MAX_SAVED_MEMORIES) R.string.memory_editor_limit
                                else R.string.memory_editor_invalid), color = colors.error,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (draft.isEmpty()) Text(stringResource(R.string.memory_saved_empty),
                            color = colors.onSurfaceVariant)
                        StagedPhraseChips(draft, SavedMemory::id, SavedMemory::text,
                            R.string.memory_remove_preference, !busy) { item ->
                            draft = draft.filterNot { it.id == item.id }
                            warn = false
                        }
                    }
                }
            }
        }
    }
}
