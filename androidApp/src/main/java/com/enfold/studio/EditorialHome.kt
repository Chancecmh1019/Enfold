package com.enfold.studio

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import com.enfold.studio.design.*

internal val LocalInboxHeaderVisible = staticCompositionLocalOf { true }

internal fun chronologicalInbox(rows: List<Capture>): List<Capture> =
    rows.sortedWith(compareByDescending<Capture> { it.created }.thenByDescending { it.id })

internal enum class InboxKind(val label: Int) {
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
    columns: Int, busy: Boolean, activeId: String?,
    kind: InboxKind, changeKind: (InboxKind) -> Unit,
    selecting: Boolean, checked: Set<String>, toggle: (String) -> Unit,
    open: (String) -> Unit, selectForExport: (String?) -> Unit, openSearch: () -> Unit,
    review: () -> Unit, selectionActions: (@Composable () -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val captures = remember(rows, kind) { chronologicalInbox(rows).filter(kind::accepts) }
    val hasActions = remember(rows) { focusRows(rows, "All").isNotEmpty() }
    val floatingInset = LocalFloatingChromeInset.current
    val showHeader = LocalInboxHeaderVisible.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val count = when {
            maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.6f -> 1
            else -> columns.coerceIn(2, 4)
        }
        Column(Modifier.widthIn(max = Editorial.homeMaxWidth).fillMaxSize()) {
            if (showHeader) {
                if (selectionActions != null) {
                    selectionActions()
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = EnfoldDesign.medium),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            InboxKind.entries.forEach { type ->
                                val selected = kind == type
                                Surface(
                                    selected = selected, onClick = { changeKind(type) }, shape = EnfoldDesign.pill,
                                    color = if (selected) colors.primaryContainer else Color.Transparent,
                                    contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                ) {
                                    Box(
                                        Modifier.heightIn(min = 48.dp).padding(
                                            horizontal = EnfoldDesign.small, vertical = EnfoldDesign.tiny,
                                        ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(stringResource(type.label), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                    }
                                }
                            }
                        }
                        InboxUtilityAction(R.drawable.ic_wall_search, R.string.editorial_search, openSearch)
                        if (rows.isNotEmpty()) Box {
                            InboxUtilityAction(R.drawable.ic_wall_more, R.string.more, action = { menu = true })
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                if (hasActions) DropdownMenuItem(
                                    text = { Text(stringResource(R.string.inbox_has_actions)) },
                                    enabled = !busy,
                                    onClick = { menu = false; review() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.select_for_export)) },
                                    enabled = !busy,
                                    onClick = { menu = false; selectForExport(null) },
                                )
                            }
                        }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(count),
                state = grid,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = Editorial.edge, end = Editorial.edge,
                    top = EnfoldDesign.small,
                    bottom = Editorial.section + floatingInset,
                ),
                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                verticalItemSpacing = EnfoldDesign.medium,
            ) {
                if (captures.isEmpty() && !busy) item("empty", span = StaggeredGridItemSpan.FullLine) {
                    Box(Modifier.fillMaxWidth().padding(vertical = EnfoldDesign.section),
                        contentAlignment = Alignment.TopCenter) {
                        Text(
                            text = stringResource(if (rows.isEmpty()) R.string.quick_capture_empty else R.string.wall_no_filter_match),
                            modifier = Modifier.widthIn(max = 360.dp).padding(horizontal = EnfoldDesign.medium),
                            textAlign = TextAlign.Center,
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                items(captures, key = { "capture/" + it.id }, contentType = { it.kind }) { capture ->
                    CaptureCard(capture, model,
                        active = if (selecting) capture.id in checked else capture.id == activeId,
                        selecting = selecting, rich = true,
                        modifier = Modifier.animateItem(
                            fadeInSpec = ReferenceMotion.reveal(), placementSpec = null, fadeOutSpec = null,
                        ),
                        longPress = { if (selecting) toggle(capture.id) else selectForExport(capture.id) },
                        onClick = { if (selecting) toggle(capture.id) else open(capture.id) })
                }
            }
        }
    }
}
