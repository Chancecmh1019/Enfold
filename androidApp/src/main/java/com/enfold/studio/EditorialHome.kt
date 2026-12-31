package com.enfold.studio

import android.text.format.DateFormat
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

internal val LocalCaptureShared = compositionLocalOf<@Composable (String) -> Modifier> { { Modifier } }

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
    val collapseThresholdPx = with(androidx.compose.ui.platform.LocalDensity.current) { Editorial.collapseOffset.roundToPx() }
    val collapsed by remember(grid, short, collapseThresholdPx) {
        derivedStateOf { short || grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > collapseThresholdPx }
    }
    val colors = MaterialTheme.colorScheme
    val fontScale = config.fontScale
    val shared = LocalCaptureShared.current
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
                .animateContentSize(Editorial.settle())
                .padding(top = if (short) EnfoldDesign.tiny else EnfoldDesign.small, bottom = EnfoldDesign.tiny)) {
                androidx.compose.animation.AnimatedVisibility(!collapsed) { Text(shortDate, color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = if (collapsed) Alignment.CenterVertically else Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                    Text(
                        stringResource(R.string.inbox),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = if (collapsed) MaterialTheme.typography.titleLarge
                        else MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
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
                state = grid, modifier = Modifier.weight(1f),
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
                            featured = true, shared = shared(featured.id),
                            longPress = { selectForExport(featured.id) }) { open(featured.id) }
                    }
                }
                if (recent.isNotEmpty()) {
                    item("recent-heading", span = StaggeredGridItemSpan.FullLine) { HomeSection(R.string.editorial_recent) }
                    item("recent-group", span = StaggeredGridItemSpan.FullLine) {
                        Column(verticalArrangement = Arrangement.spacedBy(Editorial.join)) {
                            recent.forEachIndexed { index, row ->
                                key(row.id) {
                                    RecentCapture(row, row.id == activeId, index, recent.lastIndex,
                                        shared(row.id), { selectForExport(row.id) }) { open(row.id) }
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
                        modifier = Modifier.animateItem(), shared = shared(row.id), longPress = { selectForExport(row.id) }) { open(row.id) }
                }
            }
        }
    }
}

@Composable
private fun HomeSection(label: Int) {
    Text(stringResource(label), Modifier.semantics { heading() }.padding(top = EnfoldDesign.tiny),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun RecentCapture(
    row: Capture, active: Boolean, index: Int, last: Int, shared: Modifier,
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
        modifier = Modifier.fillMaxWidth().then(if (row.canRecognize()) Modifier else shared)
            .enfoldPress(Editorial.outer, restShape = shape, onLongClick = onLongClick, onClick = open),
        shape = shape,
        color = if (active) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (active) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(Modifier.heightIn(min = Editorial.rowMinHeight).padding(EnfoldDesign.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Icon(painterResource(icon), contentDescription = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                Text(row.title.ifBlank { stringResource(R.string.untitled) },
                    style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.wall_meta, stringResource(kindLabel(row)), wallDate(row.created)),
                    style = MaterialTheme.typography.bodySmall)
                if (row.expired()) Text(stringResource(R.string.stale), style = MaterialTheme.typography.labelMedium,
                    color = if (active) colors.onPrimaryContainer else colors.error)
            }
            Icon(painterResource(R.drawable.ic_editorial_forward), contentDescription = null)
        }
    }
}
