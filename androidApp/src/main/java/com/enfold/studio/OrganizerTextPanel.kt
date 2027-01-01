package com.enfold.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.SettingsDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun rememberOrganizerText(row: Capture, model: CaptureModel): State<Result<OrganizerTextRevision?>?> {
    val store = model.organizerTextHistory
    val allowed = row.allowsOrganization()
    return produceState<Result<OrganizerTextRevision?>?>(null, row.id, allowed, store) {
        value = null
        if (allowed) store.updates.collect {
            value = withContext(Dispatchers.IO) { readOrganizerHistory { store.latest(row.id) } }
        }
    }
}

private inline fun <T> readOrganizerHistory(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Result.failure(failure)
}

@Composable
internal fun OrganizerTextPanel(
    row: Capture, model: CaptureModel, machine: String, snapshot: Result<OrganizerTextRevision?>?,
    showEdit: Boolean,
) {
    if (snapshot == null) return
    val colors = MaterialTheme.colorScheme
    if (snapshot.isFailure) {
        Text(stringResource(R.string.organized_text_history_error), style = MaterialTheme.typography.bodySmall,
            color = colors.error)
        return
    }
    val saved = snapshot.getOrNull()
    var draft by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
    var original by rememberSaveable(row.id) { mutableStateOf("") }
    var expected by rememberSaveable(row.id) { mutableStateOf<Long?>(null) }
    var startingText by rememberSaveable(row.id) { mutableStateOf("") }
    var history by rememberSaveable(row.id) { mutableStateOf(false) }
    val busy = model.state.collectAsState().value.busy
    val edited = draft
    if (saved == null && machine.isBlank() && edited == null) return
    val canEdit = showEdit && (saved != null || machine.isNotBlank())
    if (saved != null || edited != null || canEdit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
        ) {
            Box(Modifier.weight(1f)) {
                Text(stringResource(R.string.organized_text_heading), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleSmall)
            }
            if (edited != null) {
                if (edited.isNotBlank() && edited != startingText) {
                    EnfoldTextButton(enabled = !busy, onClick = {
                        model.saveOrganizedText(row.id, expected, original, edited) { draft = null }
                    }) { Text(stringResource(R.string.save)) }
                }
            } else if (canEdit) {
                EnfoldTextButton(enabled = !busy, onClick = {
                    original = machine
                    expected = saved?.number
                    startingText = saved?.text ?: machine
                    draft = startingText
                }) { Text(stringResource(R.string.organized_text_edit)) }
            }
        }
    }
    if (edited != null) {
        TextField(
            value = edited, onValueChange = {
                if (it.length <= maxOf(OrganizerTextHistory.MAX_EDIT, startingText.length)) draft = it
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8, shape = EnfoldDesign.input,
            label = { Text(stringResource(R.string.organized_text_edit)) },
            colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            EnfoldTextButton(onClick = { draft = null }, enabled = !busy) { Text(stringResource(R.string.cancel)) }
        }
    } else if (saved != null) {
        Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = colors.surfaceContainerHigh) {
            SelectionContainer {
                Text(saved.text, Modifier.padding(EnfoldDesign.large), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    if (saved != null && edited == null) {
        SettingsDestination(R.string.history, summary = R.string.ocr_history_hint, icon = R.drawable.ic_restore) {
            history = true
        }
    }
    if (history && saved != null) {
        OrganizerHistoryDialog(row.id, saved, model.organizerTextHistory) { history = false }
    }
}

@Composable
private fun OrganizerHistoryDialog(
    id: String, saved: OrganizerTextRevision, store: OrganizerTextHistory, dismiss: () -> Unit,
) {
    var offset by rememberSaveable(id) { mutableIntStateOf(0) }
    val page by produceState<Result<OrganizerTextPage>?>(null, id, saved.number, offset) {
        value = null
        value = withContext(Dispatchers.IO) {
            readOrganizerHistory { store.page(id, offset + 1, detailHistoryPageSize + 1) }
        }
    }
    val result = page?.getOrNull()
    if (page?.isFailure == true) {
        ScrollDialog(stringResource(R.string.history), dismiss) {
            Text(stringResource(R.string.organized_text_history_error), color = MaterialTheme.colorScheme.error)
            EnfoldTextButton(onClick = dismiss) { Text(stringResource(R.string.close)) }
        }
    } else {
        DetailTextHistory(
            key = "organized:$id", first = result?.original.orEmpty(), current = result?.current?.text ?: saved.text,
            page = result?.versions?.map { TextHistoryVersion(it.number.toString(), it.text, it.recordedAt) },
            offset = offset, onPage = { offset = it }, dismiss = dismiss,
            firstLabel = R.string.organized_text_original, emptyLabel = R.string.organized_text_empty,
        )
    }
}

@Composable
internal fun OrganizerSkeleton(status: Int) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = colors.surfaceContainer) {
        Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Text(stringResource(status), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleSmall)
            Column(
                Modifier.fillMaxWidth().clearAndSetSemantics {}.blur(3.dp),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
            ) {
                Box(Modifier.fillMaxWidth(.64f).height(22.dp).background(colors.outlineVariant, EnfoldDesign.pill))
                repeat(2) { index ->
                    Column(
                        Modifier.fillMaxWidth().background(colors.surfaceContainerHigh, EnfoldDesign.card)
                            .padding(EnfoldDesign.medium),
                        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
                    ) {
                        Box(Modifier.fillMaxWidth(if (index == 0) .34f else .43f).height(12.dp)
                            .background(colors.outlineVariant, EnfoldDesign.pill))
                        Box(Modifier.fillMaxWidth(.92f).height(10.dp).background(colors.outlineVariant, EnfoldDesign.pill))
                        Box(Modifier.fillMaxWidth(.69f).height(10.dp).background(colors.outlineVariant, EnfoldDesign.pill))
                    }
                }
            }
        }
    }
}
