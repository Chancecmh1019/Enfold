package com.enfold.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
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
    val badges = remember(rows) {
        InboxKind.entries.associateWith { filter -> if (filter == InboxKind.All) 0 else rows.count(filter::accepts) }
    }
    val hasActions = remember(rows) { focusRows(rows, "All").isNotEmpty() }
    val floatingInset = LocalFloatingChromeInset.current
    val showHeader = LocalInboxHeaderVisible.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val count = when {
            maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.6f -> 1
            else -> columns.coerceIn(2, 4)
        }
        val pillInset = if (maxWidth < 440.dp) EnfoldDesign.small else EnfoldDesign.medium
        val density = LocalDensity.current
        var barHeightPx by remember { mutableIntStateOf(0) }
        val barHeight = if (barHeightPx == 0) Editorial.filterBarTouch else with(density) { barHeightPx.toDp() }
        val fade = Editorial.filterEdge
        val overlap = Editorial.filterOverlap
        val tier = glassTier(showHeader)
        val toolbar: @Composable () -> Unit = {
            Column(
                Modifier.fillMaxWidth()
                    .inboxScrollEdge(colors.background, fade)
                    .pointerInput(Unit) {
                        // Only unused taps end here; chips, actions, and horizontal scrolling stay interactive.
                        detectTapGestures(onTap = {})
                    },
            ) {
                Column(Modifier.fillMaxWidth().onSizeChanged { barHeightPx = it.height }) {
                    if (selectionActions != null) {
                        selectionActions()
                    } else {
                        Row(
                            Modifier.fillMaxWidth().padding(start = Editorial.edge, end = EnfoldDesign.medium),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                InboxKind.entries.forEach { type ->
                                    InboxFilterPill(stringResource(type.label), badges.getValue(type), kind == type, pillInset) {
                                        changeKind(type)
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
                Spacer(Modifier.height(fade - overlap))
            }
        }
        val backdrop: @Composable () -> Unit = {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(count),
                state = grid,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Editorial.edge, end = Editorial.edge,
                    top = if (showHeader) (barHeight - overlap).coerceAtLeast(0.dp) else EnfoldDesign.small,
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
        Box(Modifier.widthIn(max = Editorial.homeMaxWidth).fillMaxSize()) {
            when {
                !showHeader -> backdrop()
                tier == GlassTier.Flat -> {
                    backdrop()
                    toolbar()
                }
                else -> GlassScene(GlassTier.Frosted, backdrop = backdrop) { toolbar() }
            }
        }
    }
}

@Composable
private fun InboxFilterPill(
    label: String, count: Int, selected: Boolean, horizontalInset: Dp, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography.labelLarge
    val countLabel = if (count > 0) stringResource(R.string.members_count, count) else ""
    val face = if (selected) colors.onSurface else colors.surfaceContainerHigh
    val ink = if (selected) colors.surface else colors.onSurfaceVariant
    Surface(
        selected = selected, onClick = onClick, shape = EnfoldDesign.pill,
        color = Color.Transparent, contentColor = ink,
        modifier = Modifier.semantics { if (countLabel.isNotEmpty()) stateDescription = countLabel },
    ) {
        Box(Modifier.heightIn(min = Editorial.filterBarTouch), contentAlignment = Alignment.Center) {
            Row(
                Modifier.clip(EnfoldDesign.pill).background(face)
                    .heightIn(min = Editorial.filterFace).padding(
                        horizontal = horizontalInset, vertical = EnfoldDesign.tiny,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny),
            ) {
                Text(label, style = type, maxLines = 1)
                if (count > 0) Text(
                    count.toString(), Modifier.clearAndSetSemantics {},
                    style = type.merge(TextStyle(fontSize = type.fontSize * 0.72f, baselineShift = BaselineShift.Superscript)),
                    maxLines = 1,
                )
            }
        }
    }
}
