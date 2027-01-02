package com.enfold.studio

import com.enfold.studio.design.EnfoldFilledTonalButton

import com.enfold.studio.design.Editorial
import com.enfold.studio.design.ReferenceChrome
import com.enfold.studio.design.capturePageAnchor
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.enfoldPress
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

internal enum class CaptureFilter(val label: Int) {
    All(R.string.filter_all), Image(R.string.kind_image), Link(R.string.kind_link),
    Text(R.string.kind_text), Pdf(R.string.kind_pdf), File(R.string.kind_file);

    fun accepts(row: Capture): Boolean = when (this) {
        All -> true
        Image -> row.kind == "image"
        Link -> row.kind == "url"
        Text -> row.kind == "text" || row.isReadableTextDocument()
        Pdf -> row.kind == "pdf"
        File -> row.kind == "file" && !row.isReadableTextDocument()
    }
}

@Composable
internal fun SearchPill(value: String, change: (String) -> Unit, modifier: Modifier) {
    val label = stringResource(R.string.search_wall)
    val scheme = MaterialTheme.colorScheme
    Surface(shape = ReferenceChrome.control, color = scheme.surface, modifier = Modifier.fillMaxWidth()) {
        BasicTextField(value, change, modifier = modifier.semantics { contentDescription = label },
            singleLine = true, textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary), decorationBox = { input ->
                Row(Modifier.heightIn(min = 52.dp).padding(horizontal = EnfoldDesign.large, vertical = EnfoldDesign.medium),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    Icon(painterResource(R.drawable.ic_wall_search), contentDescription = null,
                        modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text(label, color = scheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        input()
                    }
                }
            })
    }
}

@Composable
internal fun WallFilters(selected: CaptureFilter, showFiles: Boolean, select: (CaptureFilter) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        CaptureFilter.entries.filter { showFiles || it != CaptureFilter.File }.forEach { filter ->
            val active = selected == filter
            Surface(selected = active, onClick = { select(filter) }, shape = EnfoldDesign.pill,
                color = if (active) scheme.primary else scheme.secondaryContainer,
                contentColor = if (active) scheme.onPrimary else scheme.onSecondaryContainer) {
                Box(Modifier.heightIn(min = 48.dp)
                    .padding(horizontal = EnfoldDesign.medium, vertical = EnfoldDesign.small), contentAlignment = Alignment.Center) {
                    Text(stringResource(filter.label), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun CaptureCard(row: Capture, model: CaptureModel, active: Boolean, selecting: Boolean = false,
    query: String = "", modifier: Modifier = Modifier, featured: Boolean = false, rich: Boolean = false, longPress: (() -> Unit)? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val file = row.asset?.let(model::asset)
    val linked = remember(row.text) {
        row.text?.let { runCatching { Uri.parse(it.trim()).host }.getOrNull() }
    }
    val progress = captureTitleProgress(row, model)
    val visibleTitle = shownCaptureTitle(row, progress)
    val attachmentPreview = if (row.isReadableTextDocument() && file != null) EnfoldTextPreview(file) else null
    val recognized = row.searchableOcr()?.takeIf(String::isNotBlank)
    val annotation = row.note.takeIf(String::isNotBlank)
    val preview = when {
        row.kind == "url" -> linked ?: row.text
        rich && annotation != null -> annotation
        recognized != null -> recognized
        row.isReadableTextDocument() -> attachmentPreview
        row.text != null -> row.text
        else -> row.note.takeIf(String::isNotBlank) ?: row.transcript()?.takeIf(String::isNotBlank)
    }
    val media = file != null && row.canRecognize()
    val shape = if (featured) Editorial.featureShape else EnfoldDesign.card
    Surface(shape = shape,
        modifier = modifier.fillMaxWidth().then(capturePageAnchor(row.id, Editorial.outer))
            .then(if (selecting) Modifier.semantics { selected = active } else Modifier)
            .enfoldPress(Editorial.outer, restShape = shape, keepsShape = true, onLongClick = longPress, onClick = onClick),
        color = if (featured) scheme.primaryContainer else if (rich) scheme.surfaceContainer else scheme.surface,
        contentColor = if (featured) scheme.onPrimaryContainer else scheme.onSurface,
        border = if (selecting && active) BorderStroke(1.dp, scheme.primary) else null) {
        Column {
            if (file != null && media) EnfoldMediaPreview(file, row.kind, row.name,
                Modifier.fillMaxWidth(),
                cropAspectRatio = if (featured) Editorial.featureMediaRatio else null)
            Column(Modifier.padding(if (featured) Editorial.edge else EnfoldDesign.medium),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                if (showCaptureTitlePlaceholder(visibleTitle, progress)) {
                    CaptureTitlePlaceholder(height = if (featured) 32.dp else 24.dp)
                } else if (visibleTitle != null) {
                    Text(visibleTitle,
                        style = if (featured) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                preview?.takeIf { it.isNotBlank() && it != visibleTitle && (rich || !media) }?.let {
                    Text(it.take(768), style = if (rich) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                        color = if (featured) scheme.onPrimaryContainer else
                            if (row.kind == "url") scheme.primary else scheme.onSurfaceVariant,
                        maxLines = if (row.kind == "url") 2 else 4, overflow = TextOverflow.Ellipsis)
                }
                if (query.isNotBlank()) Text(stringResource(R.string.matched_field,
                    stringResource(row.matchReason(com.enfold.studio.shared.SearchText.normalize(query.trim())))),
                    color = if (featured) scheme.onPrimaryContainer else scheme.primary,
                    style = MaterialTheme.typography.labelMedium)
                if (row.expired()) Text(stringResource(R.string.stale),
                    color = if (featured) scheme.onPrimaryContainer else scheme.error)
                Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    Text(stringResource(R.string.wall_meta, stringResource(kindLabel(row)), wallDate(row.created)),
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        color = if (featured) scheme.onPrimaryContainer else scheme.onSurfaceVariant, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    // Keep the metadata width and line count stable on entering selection.
                    Box(Modifier.size(20.dp)) {
                        if (selecting) Checkbox(checked = active, onCheckedChange = null, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

internal fun kindLabel(row: Capture): Int = when {
    row.mime?.startsWith("audio/") == true -> R.string.voice
    row.kind == "url" -> R.string.kind_link
    row.kind == "image" -> R.string.kind_image
    row.kind == "pdf" -> R.string.kind_pdf
    row.kind == "file" -> if (row.isReadableTextDocument()) R.string.kind_text else R.string.kind_file
    else -> R.string.kind_text
}

@Composable
internal fun wallDate(created: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val today = Calendar.getInstance()
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    val time = Calendar.getInstance().apply { timeInMillis = created }
    fun sameDay(other: Calendar) = time.get(Calendar.YEAR) == other.get(Calendar.YEAR) &&
        time.get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
    return when {
        sameDay(today) -> stringResource(R.string.wall_today)
        sameDay(yesterday) -> stringResource(R.string.wall_yesterday)
        else -> remember(created, locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(created)) }
    }
}

@Composable
internal fun WallAction(label: Int, onClick: () -> Unit, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    EnfoldFilledTonalButton(onClick = onClick, enabled = enabled, shape = ReferenceChrome.control,
        contentPadding = ReferenceChrome.buttonPadding,
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer)) { Text(stringResource(label)) }
}

@Composable
internal fun WallEmpty(title: Int, supporting: Int? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = EnfoldDesign.section, horizontal = EnfoldDesign.large),
        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (supporting != null) {
            Text(stringResource(supporting), color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
