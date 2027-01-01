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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
    columns: Int, short: Boolean, busy: Boolean, activeId: String?,
    kind: InboxKind, changeKind: (InboxKind) -> Unit,
    selecting: Boolean, checked: Set<String>, toggle: (String) -> Unit,
    open: (String) -> Unit, selectForExport: (String?) -> Unit, openSearch: () -> Unit,
    review: () -> Unit,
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
        val density = LocalDensity.current
        var headerPixels by remember { mutableIntStateOf(0) }
        val headerHeight = with(density) { headerPixels.toDp() }
        val headerOffset = if (short) EnfoldDesign.tiny else Editorial.inboxHeaderOffset
        val tier = glassTier(!short)
        val backdrop: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(count),
                    state = grid,
                    modifier = Modifier.widthIn(max = Editorial.homeMaxWidth).fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Editorial.edge, end = Editorial.edge,
                        top = headerOffset + headerHeight + EnfoldDesign.small,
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
        val header: @Composable () -> Unit = {
            val frame = Modifier.widthIn(max = Editorial.homeMaxWidth).fillMaxWidth()
                .onSizeChanged { headerPixels = it.height }
            val headerShape = Editorial.inboxHeaderShape
            val layer = if (tier == GlassTier.Flat) frame.background(colors.surfaceContainer, headerShape)
                else frame.enfoldGlass(colors.surfaceContainer, colors.outline, { 0f },
                    shape = headerShape, backdropBlur = 12.dp, fadeBackdropTowardBottom = true)
            Column(layer.pointerInput(Unit) {
                // Descendant buttons handle taps first. Blank header taps stop here.
                detectTapGestures(onTap = {})
            }.padding(start = Editorial.edge, end = Editorial.edge,
                top = EnfoldDesign.small, bottom = EnfoldDesign.small + Editorial.inboxHeaderSideDrop),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
                ) {
                    Text(stringResource(R.string.inbox), Modifier.weight(1f).semantics { heading() },
                        style = if (short) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall)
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
                if (!short) {
                    if (hasActions) {
                        Surface(onClick = review, enabled = !busy, shape = EnfoldDesign.pill,
                            color = colors.surfaceContainer, contentColor = colors.onSurface) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = EnfoldDesign.large),
                                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(stringResource(R.string.inbox_has_actions), Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium)
                                Icon(painterResource(R.drawable.ic_editorial_forward), null)
                            }
                        }
                    } else if (!busy) {
                        Text(stringResource(R.string.inbox_action_empty), style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant)
                    }
                }
                Row(Modifier.align(Alignment.CenterHorizontally)
                    .horizontalScroll(rememberScrollState()).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    InboxKind.entries.forEach { type ->
                        val selected = kind == type
                        Surface(selected = selected, onClick = { changeKind(type) }, shape = EnfoldDesign.pill,
                                        color = if (selected) colors.onSurface else colors.surfaceContainerHigh,
                            contentColor = if (selected) colors.surface else colors.onSurface) {
                            Box(Modifier.heightIn(min = 48.dp).padding(horizontal = EnfoldDesign.large,
                                vertical = EnfoldDesign.small), contentAlignment = Alignment.Center) {
                                Text(stringResource(type.label), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        val placedHeader: @Composable () -> Unit = {
            Box(
                Modifier.widthIn(max = Editorial.homeMaxWidth).fillMaxWidth()
                    .padding(top = headerOffset, start = EnfoldDesign.small, end = EnfoldDesign.small),
                contentAlignment = Alignment.TopCenter,
            ) { header() }
        }
        if (!showHeader) {
            backdrop()
        } else if (tier == GlassTier.Flat) {
            backdrop()
            placedHeader()
        } else {
            GlassScene(tier, backdrop = backdrop) {
                Box(Modifier.align(Alignment.TopCenter)) { placedHeader() }
            }
        }
    }
}
