package com.enfold.studio

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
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
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }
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
    Text(stringResource(R.string.memory_saved_title), style = MaterialTheme.typography.titleMedium)
    if (settings.saved.isEmpty()) {
        Text(stringResource(R.string.memory_saved_empty), style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant)
    }
    settings.saved.forEachIndexed { index, memoryItem ->
        Surface(Modifier.fillMaxWidth(), shape = Editorial.rowShape(index, settings.saved.lastIndex),
            color = colors.surfaceContainer) {
            Column(Modifier.padding(EnfoldDesign.medium),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                Text(memoryItem.text, style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                    EnfoldTextButton(enabled = !busy, onClick = {
                        editing = memoryItem.id
                        draft = memoryItem.text
                    }) { Text(stringResource(R.string.memory_edit)) }
                    EnfoldTextButton(enabled = !busy, onClick = { pendingDelete = memoryItem.id },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
                        Text(stringResource(R.string.memory_forget))
                    }
                }
            }
        }
    }
    if (editing == null && settings.saved.size < MAX_SAVED_MEMORIES) {
        EnfoldOutlinedButton(onClick = { draft = ""; editing = "" }, enabled = !busy,
            modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.memory_add), textAlign = TextAlign.Center)
        }
    }
    val selection = editing
    if (selection != null) {
        OutlinedTextField(value = draft, onValueChange = { if (it.length <= MAX_MEMORY_CHARS) draft = it },
            modifier = Modifier.fillMaxWidth(), enabled = !busy, shape = EnfoldDesign.input,
            label = { Text(stringResource(R.string.memory_field)) },
            placeholder = { Text(stringResource(R.string.memory_example)) },
            supportingText = { Text(stringResource(R.string.memory_local_only)) },
            maxLines = 3)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            EnfoldTextButton(enabled = !busy, onClick = { editing = null; draft = "" }) {
                Text(stringResource(R.string.cancel))
            }
            EnfoldButton(enabled = !busy && draft.isNotBlank(), onClick = {
                val text = draft.trim()
                model.changeOrganizerMemory(onSaved = { editing = null; draft = "" }) { memory ->
                    require(memory.saved.none { it.id != selection && it.text.equals(text, ignoreCase = true) })
                    val memories = if (selection.isEmpty()) memory.saved + SavedMemory(UUID.randomUUID().toString(), text)
                        else memory.saved.map { if (it.id == selection) it.copy(text = text) else it }
                    memory.copy(saved = memories)
                }
            }) { Text(stringResource(R.string.save)) }
        }
    }
    if (settings.saved.isNotEmpty() && editing == null) {
        EnfoldTextButton(onClick = { pendingDelete = "" }, enabled = !busy,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
            Text(stringResource(R.string.memory_forget_all))
        }
    }
    pendingDelete?.let { id ->
        val all = id.isEmpty()
        ScrollDialog(stringResource(if (all) R.string.memory_forget_all else R.string.memory_forget),
            { pendingDelete = null }, allowDismiss = { !busy }) {
            Text(stringResource(if (all) R.string.memory_confirm_all else R.string.memory_confirm_one))
            CenteredConfirmation(if (all) R.string.memory_forget_all else R.string.memory_forget,
                !busy, { pendingDelete = null }) {
                model.changeOrganizerMemory(onSaved = { pendingDelete = null }) { memory ->
                    memory.copy(saved = if (all) emptyList() else memory.saved.filterNot { it.id == id })
                }
            }
        }
    }
}
