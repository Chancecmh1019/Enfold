package com.enfold.studio

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.*

internal fun chronologicalInbox(rows: List<Capture>): List<Capture> =
    rows.sortedWith(compareByDescending<Capture> { it.created }.thenByDescending { it.id })

private enum class InboxKind(val label: Int) {
    All(R.string.filter_all), Image(R.string.kind_image), Voice(R.string.voice), Note(R.string.inbox_filter_notes);

    fun accepts(capture: Capture): Boolean = when (this) {
        All -> true
        Image -> capture.kind == "image"
        Voice -> capture.mime?.startsWith("audio/") == true
        Note -> CaptureFilter.Text.accepts(capture)
    }
}

@Composable
internal fun EditorialHome(
    rows: List<Capture>, model: CaptureModel, grid: LazyStaggeredGridState,
    columns: Int, short: Boolean, busy: Boolean, activeId: String?,
    open: (String) -> Unit, selectForExport: (String?) -> Unit, openSearch: () -> Unit,
    add: () -> Unit, note: () -> Unit, review: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var kind by rememberSaveable { mutableStateOf(InboxKind.All) }
    var menu by remember { mutableStateOf(false) }
    val captures = remember(rows, kind) { chronologicalInbox(rows).filter(kind::accepts) }
    val hasActions = remember(rows) { focusRows(rows, "All").isNotEmpty() }
    val floatingInset = LocalFloatingChromeInset.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val count = when {
            maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.6f -> 1
            else -> columns.coerceIn(2, 4)
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(count),
            state = grid,
            modifier = Modifier.widthIn(max = Editorial.homeMaxWidth).fillMaxSize(),
            contentPadding = PaddingValues(
                start = Editorial.edge, end = Editorial.edge,
                top = if (short) EnfoldDesign.tiny else EnfoldDesign.large,
                bottom = Editorial.section + floatingInset,
            ),
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
            verticalItemSpacing = EnfoldDesign.medium,
        ) {
            item("home-heading", span = StaggeredGridItemSpan.FullLine) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                    Text(stringResource(when {
                        short -> R.string.inbox
                        hasActions -> R.string.inbox_has_actions
                        else -> R.string.inbox_no_actions
                    }), Modifier.weight(1f).semantics { heading() },
                        style = if (short) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall)
                    if (!busy) WallIconAction(R.drawable.ic_wall_add, R.string.inbox_add_short, add)
                }
            }
            if (!short) item("review-summary", span = StaggeredGridItemSpan.FullLine) {
                Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    Text(
                        stringResource(R.string.inbox_review_heading),
                        style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant,
                    )
                    Surface(onClick = review, enabled = hasActions && !busy, shape = EnfoldDesign.card,
                        color = colors.surfaceContainer, contentColor = colors.onSurface) {
                        Row(Modifier.fillMaxWidth().padding(EnfoldDesign.large),
                            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(if (hasActions) R.string.inbox_action_ready else R.string.inbox_action_empty),
                                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            if (hasActions) Icon(painterResource(R.drawable.ic_editorial_forward), null)
                        }
                    }
                }
            }
            item("capture-heading", span = StaggeredGridItemSpan.FullLine) {
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
                ) {
                    Text(stringResource(R.string.inbox), Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge)
                    WallIconAction(R.drawable.ic_wall_search, R.string.editorial_search, openSearch)
                    Box {
                        WallIconAction(R.drawable.ic_wall_more, R.string.more) { menu = true }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.select_for_export)) },
                                enabled = rows.isNotEmpty() && !busy, onClick = {
                                    menu = false
                                    selectForExport(null)
                                })
                        }
                    }
                }
            }
            item("inbox-filters", span = StaggeredGridItemSpan.FullLine) {
                Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    InboxKind.entries.forEach { type ->
                        val selected = kind == type
                        Surface(selected = selected, onClick = { kind = type }, shape = EnfoldDesign.pill,
                            modifier = Modifier.controlFinish(EnfoldDesign.pill),
                            color = if (selected) colors.onSurface else colors.surfaceContainerHigh,
                            contentColor = if (selected) colors.surface else colors.onSurface) {
                            Box(Modifier.heightIn(min = 48.dp).padding(horizontal = EnfoldDesign.large,
                                vertical = EnfoldDesign.small), contentAlignment = Alignment.Center) {
                                Text(stringResource(type.label), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
            if (busy) item("progress", span = StaggeredGridItemSpan.FullLine) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (captures.isEmpty() && !busy) item("empty", span = StaggeredGridItemSpan.FullLine) {
                Column(Modifier.fillMaxWidth().padding(vertical = EnfoldDesign.section),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    Text(stringResource(if (rows.isEmpty()) R.string.wall_empty_title else R.string.wall_no_filter_match),
                        style = MaterialTheme.typography.titleLarge)
                    if (rows.isEmpty()) {
                        Text(stringResource(R.string.quick_capture_empty), color = colors.onSurfaceVariant)
                        EnfoldButton(onClick = note, shape = EnfoldDesign.pill) {
                            Text(stringResource(R.string.quick_capture_note))
                        }
                        EnfoldTextButton(onClick = add) { Text(stringResource(R.string.capture_wall)) }
                    }
                }
            }
            items(captures, key = { "capture/" + it.id }, contentType = { it.kind }) { capture ->
                CaptureCard(capture, model, active = capture.id == activeId, rich = true,
                    modifier = Modifier.animateItem(
                        fadeInSpec = ReferenceMotion.reveal(), placementSpec = null, fadeOutSpec = null,
                    ),
                    longPress = { selectForExport(capture.id) }, onClick = { open(capture.id) })
            }
        }
    }
}
