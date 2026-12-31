package com.enfold.studio

import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun EditorialHome(
    rows: List<Capture>, model: CaptureModel, grid: LazyStaggeredGridState,
    short: Boolean, busy: Boolean, activeId: String?,
    open: (String) -> Unit, selectForExport: (String?) -> Unit, openSearch: () -> Unit, add: () -> Unit,
) {
    val config = LocalConfiguration.current
    val locale = config.locales[0]
    val today = LocalDate.now()
    val shortDate = remember(locale, today) {
        today.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMdEEEE"), locale))
    }
    val range = with(androidx.compose.ui.platform.LocalDensity.current) {
        (ReferenceChrome.openHeader - ReferenceChrome.compactHeader).roundToPx()
    }
    var collapsedFraction by rememberSaveable { mutableFloatStateOf(0f) }
    val scrollTracker = remember(grid, range) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (range > 0 && consumed.y != 0f) {
                    collapsedFraction = if (grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0) 0f
                    else (collapsedFraction - consumed.y / range).coerceIn(0f, 1f)
                }
                return Offset.Zero
            }
        }
    }
    val expansion = if (short) 0f else 1f - collapsedFraction
    val collapsed = expansion <= 0f
    val colors = MaterialTheme.colorScheme
    val fontScale = config.fontScale
    val floatingInset = LocalFloatingChromeInset.current
    var actions by remember { mutableStateOf(false) }
    val featured = rows.firstOrNull()
    val recent = remember(rows) { rows.drop(1).take(Editorial.recentCount) }
    val archive = remember(rows) { rows.drop(1 + Editorial.recentCount) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val columns = ((maxWidth.value - 24) / if (fontScale >= 1.7f) 300 else 164)
            .toInt().coerceIn(if (fontScale >= 1.7f || maxWidth < 340.dp) 1 else 2, 6)
        Column(Modifier.widthIn(max = Editorial.homeMaxWidth).fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Editorial.edge)
                .padding(top = if (short) EnfoldDesign.tiny else EnfoldDesign.small, bottom = EnfoldDesign.tiny)) {
                androidx.compose.animation.AnimatedVisibility(!collapsed) { Text(shortDate, color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                    val shrink = (ReferenceChrome.compactTitle.value + (ReferenceChrome.openTitle.value -
                        ReferenceChrome.compactTitle.value) * expansion) / ReferenceChrome.openTitle.value
                    Text(
                        stringResource(R.string.inbox),
                        modifier = Modifier.weight(1f).semantics { heading() }
                            .then(if (collapsed) Modifier else Modifier.layout { measurable, bounds ->
                                val glyphs = measurable.measure(bounds)
                                layout(glyphs.width, (glyphs.height * shrink).toInt()) { glyphs.placeRelative(0, 0) }
                            }.graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = shrink
                                scaleY = shrink
                            }),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = if (collapsed) ReferenceChrome.compactTitle else ReferenceChrome.openTitle,
                        ),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    WallIconAction(R.drawable.ic_wall_search, R.string.editorial_search, openSearch)
                    Box {
                        WallIconAction(R.drawable.ic_wall_more, R.string.more, { actions = true })
                        DropdownMenu(actions, onDismissRequest = { actions = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.select_for_export)) },
                                enabled = rows.isNotEmpty() && !busy,
                                onClick = { actions = false; selectForExport(null) },
                            )
                        }
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                state = grid, modifier = Modifier.weight(1f).nestedScroll(scrollTracker),
                contentPadding = PaddingValues(start = Editorial.edge, end = Editorial.edge,
                    top = EnfoldDesign.small, bottom = Editorial.section + floatingInset),
                horizontalArrangement = Arrangement.spacedBy(Editorial.gap), verticalItemSpacing = Editorial.gap,
            ) {
                if (rows.isEmpty() && !busy) {
                    item("empty", span = StaggeredGridItemSpan.FullLine) { WallEmpty(R.string.wall_empty_title, add) }
                }
                if (featured != null) {
                    item("latest-heading", span = StaggeredGridItemSpan.FullLine) { HomeSection(R.string.editorial_latest) }
                    item(featured.id, span = StaggeredGridItemSpan.FullLine, contentType = "featured") {
                        CaptureCard(featured, model, featured.id == activeId,
                            featured = true,
                            longPress = { selectForExport(featured.id) }) { open(featured.id) }
                    }
                }
                if (recent.isNotEmpty()) {
                    item("recent-heading", span = StaggeredGridItemSpan.FullLine) { HomeSection(R.string.editorial_recent) }
                    item("recent-group", span = StaggeredGridItemSpan.FullLine) {
                        Column {
                            recent.forEachIndexed { index, row ->
                                if (index > 0) Spacer(Modifier.height(Editorial.join))
                                key(row.id) {
                                    RecentCapture(row, row.id == activeId, index, recent.lastIndex,
                                        { selectForExport(row.id) }) { open(row.id) }
                                }
                            }
                        }
                    }
                }
                if (archive.isNotEmpty()) {
                    item("archive-heading", span = StaggeredGridItemSpan.FullLine) { HomeSection(R.string.editorial_earlier) }
                }
                items(archive, key = { it.id }, contentType = { it.kind }) { row ->
                    CaptureCard(row, model, row.id == activeId,
                        modifier = Modifier.animateItem(), longPress = { selectForExport(row.id) }) { open(row.id) }
                }
            }
        }
    }
}

@Composable
private fun HomeSection(label: Int) {
    Text(stringResource(label), Modifier.semantics { heading() }.padding(top = EnfoldDesign.tiny),
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground)
}

@Composable
private fun RecentCapture(
    row: Capture, active: Boolean, index: Int, last: Int,
    onLongClick: () -> Unit, open: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val icon = when (row.kind) {
        "image" -> R.drawable.ic_photo
        "url" -> R.drawable.ic_editorial_link
        "text" -> R.drawable.ic_widget_text
        else -> R.drawable.ic_editorial_document
    }
    val shape = Editorial.rowShape(index, last)
    Surface(
        modifier = Modifier.fillMaxWidth().then(capturePageAnchor(row.id, Editorial.outer))
            .enfoldPress(Editorial.outer, restShape = shape, keepsShape = true, onLongClick = onLongClick, onClick = open),
        shape = shape,
        color = if (active) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (active) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(Modifier.heightIn(min = ReferenceChrome.target).padding(horizontal = ReferenceChrome.rowHorizontal, vertical = ReferenceChrome.rowVertical),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReferenceChrome.rowIconGap)) {
            Surface(shape = EnfoldDesign.pill, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(10.dp).size(24.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                Text(row.title.ifBlank { stringResource(R.string.untitled) },
                    style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.wall_meta, stringResource(kindLabel(row)), wallDate(row.created)),
                    style = MaterialTheme.typography.bodySmall)
                if (row.expired()) Text(stringResource(R.string.stale), style = MaterialTheme.typography.labelMedium,
                    color = if (active) colors.onPrimaryContainer else colors.error)
            }
            Icon(painterResource(R.drawable.ic_editorial_forward), contentDescription = null, modifier = Modifier.size(ReferenceChrome.chevron))
        }
    }
}
