package com.enfold.studio

import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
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
    cols: Int, short: Boolean, busy: Boolean, activeId: String?,
    open: (String) -> Unit, selectForExport: (String?) -> Unit, openSearch: () -> Unit, add: () -> Unit,
) {
    val config = LocalConfiguration.current
    val locale = config.locales[0]
    val today = LocalDate.now()
    val todayCount = remember(rows, today) {
        val start = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        rows.count { it.created >= start }
    }
    val shortDate = remember(locale, today) {
        today.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMdEEEE"), locale))
    }
    val collapsed by remember(grid) {
        derivedStateOf { short || grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 56 }
    }
    val colors = MaterialTheme.colorScheme
    val fontScale = config.fontScale
    val shared = LocalCaptureShared.current
    var actions by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 660.dp && fontScale < 1.45f
        val columns = if (fontScale >= 1.7f || maxWidth < 340.dp) 1 else cols
        Column(Modifier.widthIn(max = 1160.dp).fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Editorial.edge)
                .animateContentSize(Editorial.settle())
                .padding(top = if (short) 4.dp else if (collapsed) 8.dp else 16.dp, bottom = 8.dp)) {
                if (!collapsed) Text(shortDate, color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), verticalAlignment = if (collapsed) Alignment.CenterVertically else Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (collapsed || todayCount == 0) stringResource(R.string.inbox)
                        else pluralStringResource(
                            if (fontScale >= 1.6f) R.plurals.editorial_today_large else R.plurals.editorial_today,
                            todayCount, todayCount,
                        ),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = if (collapsed) MaterialTheme.typography.titleLarge
                        else MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (collapsed || fontScale >= 1.6f) {
                        WallIconAction(R.drawable.ic_wall_search, R.string.editorial_search, openSearch)
                    } else {
                        FilledTonalButton(onClick = openSearch, shape = EnfoldDesign.pill,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.surface, contentColor = colors.onSurface,
                            ), contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)) {
                            Text(stringResource(R.string.editorial_search))
                        }
                    }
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
                contentPadding = PaddingValues(start = Editorial.edge, end = Editorial.edge, top = 8.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(Editorial.gap), verticalItemSpacing = Editorial.gap,
            ) {
                if (rows.isEmpty() && !busy) {
                    item("empty", span = StaggeredGridItemSpan.FullLine) { WallEmpty(R.string.wall_empty_title, add) }
                }
                val newest = rows.firstOrNull()
                val recent = rows.drop(1).take(3)
                if (newest != null) item("editorial-lead", span = StaggeredGridItemSpan.FullLine) {
                    if (wide && recent.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(Editorial.section)) {
                        Column(Modifier.weight(1.16f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EditorialSection(R.string.editorial_newest)
                            EditorialTile(newest, model, true, newest.id == activeId, shared(newest.id),
                                { open(newest.id) }, { selectForExport(newest.id) })
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EditorialSection(R.string.editorial_recent)
                            RecentGroup(recent, model, activeId, open, selectForExport)
                        }
                    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorialSection(R.string.editorial_newest)
                        EditorialTile(newest, model, true, newest.id == activeId, shared(newest.id),
                            { open(newest.id) }, { selectForExport(newest.id) })
                    }
                }
                if (!wide && recent.isNotEmpty()) item("editorial-recent", span = StaggeredGridItemSpan.FullLine) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorialSection(R.string.editorial_recent)
                        RecentGroup(recent, model, activeId, open, selectForExport)
                    }
                }
                val mosaic = rows.drop(4)
                if (mosaic.isNotEmpty()) item("editorial-mosaic", span = StaggeredGridItemSpan.FullLine) {
                    EditorialSection(R.string.editorial_more)
                }
                items(mosaic, key = { it.id }, contentType = { it.kind }) { item ->
                    EditorialTile(item, model, false, item.id == activeId, shared(item.id),
                        { open(item.id) }, { selectForExport(item.id) })
                }
            }
        }
    }
}

@Composable
private fun EditorialSection(label: Int) {
    Text(stringResource(label), Modifier.padding(start = 3.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun RecentGroup(
    rows: List<Capture>, model: CaptureModel, activeId: String?,
    open: (String) -> Unit, longPress: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shared = LocalCaptureShared.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { index, item ->
            val shape = when {
                rows.size == 1 -> RoundedCornerShape(Editorial.outer)
                index == 0 -> Editorial.RowTop
                index == rows.lastIndex -> Editorial.RowBottom
                else -> Editorial.RowMiddle
            }
            Surface(color = if (item.id == activeId) colors.primaryContainer else colors.surface,
                shape = shape, modifier = Modifier.fillMaxWidth().then(shared(item.id))) {
                Row(Modifier.fillMaxWidth().enfoldPress(0.dp, onLongClick = { longPress(item.id) }) { open(item.id) }
                    .heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    KindMark(item, model)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        CaptureTitle(item, false)
                        Text(stringResource(kindLabel(item)), style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(painterResource(R.drawable.ic_editorial_forward), contentDescription = null,
                        tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun KindMark(row: Capture, model: CaptureModel) {
    val asset = row.asset?.let(model::asset)
    Surface(Modifier.size(42.dp), color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(13.dp)) {
        if (asset != null && row.canRecognize()) {
            EnfoldMediaPreview(asset, row.kind, row.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(if (row.kind == "url") R.drawable.ic_editorial_link else R.drawable.ic_editorial_document),
                contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun EditorialTile(
    row: Capture, model: CaptureModel, hero: Boolean, active: Boolean, shared: Modifier,
    open: () -> Unit, longPress: () -> Unit,
) {
    val asset = row.asset?.let(model::asset)
    val colors = MaterialTheme.colorScheme
    val host = remember(row.text) { row.text?.let { runCatching { Uri.parse(it.trim()).host }.getOrNull() } }
    val attachment = if (row.isTextAttachment() && asset != null) EnfoldTextPreview(asset) else null
    val excerpt = when {
        row.kind == "url" -> host ?: row.text
        else -> row.searchableOcr()?.takeIf(String::isNotBlank) ?: row.text ?: attachment ?: row.note
    }
    val info: @Composable () -> Unit = {
        Text(stringResource(kindLabel(row)), color = if (hero) colors.onPrimaryContainer else colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium)
        CaptureTitle(row, hero)
        excerpt?.takeIf(String::isNotBlank)?.let { value ->
            Text(value.take(384), style = MaterialTheme.typography.bodyMedium,
                color = if (hero) colors.onPrimaryContainer else colors.onSurfaceVariant,
                maxLines = if (hero) 2 else 3, overflow = TextOverflow.Ellipsis)
        }
    }
    Surface(Modifier.fillMaxWidth().then(shared)
        .enfoldPress(Editorial.outer, onLongClick = longPress, onClick = open),
        color = if (hero || active) colors.primaryContainer else colors.surface,
        contentColor = if (hero || active) colors.onPrimaryContainer else colors.onSurface,
        shape = RoundedCornerShape(Editorial.outer)) {
        Column {
            if (asset != null && row.canRecognize()) {
                val media = if (hero) Modifier.fillMaxWidth().height(148.dp) else
                    Modifier.fillMaxWidth().aspectRatio(if (row.kind == "pdf") 1.35f else 1.58f)
                EnfoldMediaPreview(asset, row.kind, row.name, media, contentScale =
                    if (hero || row.kind == "pdf") ContentScale.Fit else ContentScale.Crop)
            }
            Column(Modifier.padding(if (hero) 20.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) { info() }
        }
    }
}

@Composable
private fun CaptureTitle(row: Capture, hero: Boolean) {
    Text(row.title.ifBlank { stringResource(R.string.untitled) },
        style = if (hero) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
