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
    short: Boolean, busy: Boolean, activeId: String?,
    open: (String) -> Unit, selectForExport: (String?) -> Unit, openSearch: () -> Unit, add: () -> Unit,
) {
    val config = LocalConfiguration.current
    val locale = config.locales[0]
    val today = LocalDate.now()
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
        val columns = ((maxWidth.value - 24) / if (fontScale >= 1.7f) 300 else 164)
            .toInt().coerceIn(if (fontScale >= 1.7f || maxWidth < 340.dp) 1 else 2, 6)
        Column(Modifier.widthIn(max = 1160.dp).fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                .animateContentSize(Editorial.settle())
                .padding(top = if (short) 4.dp else if (collapsed) 8.dp else 8.dp, bottom = 4.dp)) {
                androidx.compose.animation.AnimatedVisibility(!collapsed) { Text(shortDate, color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = if (collapsed) Alignment.CenterVertically else Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.inbox),
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = if (collapsed) MaterialTheme.typography.titleLarge
                        else MaterialTheme.typography.headlineLarge,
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
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp), verticalItemSpacing = 9.dp,
            ) {
                if (rows.isEmpty() && !busy) {
                    item("empty", span = StaggeredGridItemSpan.FullLine) { WallEmpty(R.string.wall_empty_title, add) }
                }
                items(rows, key = { it.id }, contentType = { it.kind }) { row ->
                    CaptureCard(row, model, row.id == activeId,
                        modifier = Modifier.animateItem(), shared = shared(row.id), longPress = { selectForExport(row.id) }) { open(row.id) }
                }
            }
        }
    }
}
