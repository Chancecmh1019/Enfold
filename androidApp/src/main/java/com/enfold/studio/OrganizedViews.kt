package com.enfold.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.WallIconAction
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.min

private enum class OrganizerView(val label: Int) {
    Cards(R.string.organized_view_cards), Checklist(R.string.organized_view_checklist),
    Timeline(R.string.organized_view_timeline), Table(R.string.organized_view_table),
    Map(R.string.organized_view_map),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OrganizedCards(
    document: OrganizedDoc,
    checked: Set<Int> = emptySet(),
    onChecked: (Int, Boolean) -> Unit = { _, _ -> },
    onEdit: ((OrganizedDoc) -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    referenceDate: LocalDate? = null,
) {
    val colors = MaterialTheme.colorScheme
    val sections = document.sections.filter { it.items.isNotEmpty() }
    val items = sections.flatMap(OrganizedSection::items)
    val todo = sections.filter { it.heading == OrganizedHeading.Todo.token }.flatMap(OrganizedSection::items)
    val dated = items.filter { item -> item.facts.any { it.kind == OrganizerFactKind.Date } }
    val amounts = items.filter { item -> item.facts.any { it.kind == OrganizerFactKind.Amount } }
    val available = buildList {
        add(OrganizerView.Cards)
        if (todo.isNotEmpty()) add(OrganizerView.Checklist)
        if (dated.size >= 2) add(OrganizerView.Timeline)
        if ((document.type == OrganizedType.Receipt && amounts.isNotEmpty()) || amounts.size >= 2) {
            add(OrganizerView.Table)
        }
        if (sections.size >= 2 && items.size >= 4) add(OrganizerView.Map)
    }
    var selected by rememberSaveable { mutableStateOf(OrganizerView.Cards.name) }
    val current = available.firstOrNull { it.name == selected } ?: OrganizerView.Cards
    var edit by rememberSaveable { mutableStateOf(false) }
    var selectedSource by rememberSaveable { mutableStateOf<Int?>(null) }
    val showSource: (OrganizedItem) -> Unit = { selectedSource = it.sourceLineId }

    Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = colors.surfaceContainer) {
        Column(
            Modifier.padding(EnfoldDesign.large),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
        ) {
            Text(document.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(document.type.label), color = colors.primary, style = MaterialTheme.typography.labelLarge)
            if (available.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    available.forEach { view ->
                        FilterChip(
                            selected = current == view, onClick = { selected = view.name },
                            label = { Text(stringResource(view.label)) },
                        )
                    }
                }
            }
            when (current) {
                OrganizerView.Cards -> SectionCards(sections, showSource)
                OrganizerView.Checklist -> Checklist(todo, checked, onChecked)
                OrganizerView.Timeline -> Timeline(dated, referenceDate, showSource)
                OrganizerView.Table -> AmountTable(amounts, showSource)
                OrganizerView.Map -> MindMap(document.title, sections, showSource)
            }
            if (onEdit != null || onExport != null) {
                HorizontalDivider(color = colors.outlineVariant)
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                    verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny),
                ) {
                    if (onExport != null) {
                        EnfoldTextButton(onClick = onExport) { Text(stringResource(R.string.organized_view_export)) }
                    }
                    if (onEdit != null) {
                        EnfoldTextButton(onClick = { edit = true }) { Text(stringResource(R.string.organized_view_edit)) }
                    }
                }
            }
        }
    }
    items.firstOrNull { it.sourceLineId == selectedSource }?.let { item ->
        ScrollDialog(
            stringResource(R.string.organized_view_source_line,
                item.sourceIds.ifEmpty { listOf(item.sourceLineId) }.joinToString(", ")),
            { selectedSource = null },
        ) {
            SelectionContainer { Text(item.text) }
            EnfoldTextButton(onClick = { selectedSource = null }) { Text(stringResource(R.string.close)) }
        }
    }
    if (edit && onEdit != null) {
        EditOrganizedDocument(document, { edit = false }) {
            onEdit(it)
            edit = false
        }
    }
}

@Composable
private fun headingLabel(token: String): String =
    OrganizedHeading.entries.firstOrNull { it.token == token }?.let { stringResource(it.label) } ?: token

@Composable
private fun SectionCards(sections: List<OrganizedSection>, showSource: (OrganizedItem) -> Unit) {
    if (sections.isEmpty()) {
        Text(stringResource(R.string.organized_view_empty), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    sections.forEach { section ->
        Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                Text(headingLabel(section.heading), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                section.items.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SourceItem(item, showSource)
                }
            }
        }
    }
}

@Composable
private fun SourceItem(item: OrganizedItem, showSource: (OrganizedItem) -> Unit) {
    Surface(onClick = { showSource(item) }, shape = EnfoldDesign.input, modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface) {
        Text(factText(item), Modifier.heightIn(min = 48.dp).padding(vertical = EnfoldDesign.small),
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun factText(item: OrganizedItem): AnnotatedString {
    val foreground = MaterialTheme.colorScheme.onSecondaryContainer
    val background = MaterialTheme.colorScheme.secondaryContainer
    val spans = remember(item.text, item.facts) {
        item.facts.mapNotNull { fact ->
            val start = item.text.indexOf(fact.text)
            if (start < 0 || fact.text.isBlank()) null else start until (start + fact.text.length)
        }.distinct().sortedWith(compareBy<IntRange> { it.first }.thenByDescending { it.last })
    }
    return buildAnnotatedString {
        var end = 0
        for (span in spans) {
            if (span.first < end) continue
            append(item.text.substring(end, span.first))
            withStyle(SpanStyle(color = foreground, background = background, fontWeight = FontWeight.SemiBold)) {
                append(item.text.substring(span.first, span.last + 1))
            }
            end = span.last + 1
        }
        append(item.text.substring(end))
    }
}

@Composable
private fun Checklist(items: List<OrganizedItem>, checked: Set<Int>, onChecked: (Int, Boolean) -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = EnfoldDesign.medium)) {
            items.forEachIndexed { index, item ->
                val selected = item.sourceLineId in checked
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(value = selected, role = Role.Checkbox,
                            onValueChange = { onChecked(item.sourceLineId, it) })
                        .padding(vertical = EnfoldDesign.small),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                ) {
                    Checkbox(checked = selected, onCheckedChange = null)
                    Text(factText(item), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

private fun orderedDates(items: List<OrganizedItem>, referenceDate: LocalDate?): List<OrganizedItem> {
    // If one date needs a decision, keep source order rather than presenting a guessed chronology.
    if (referenceDate == null) return items
    val dated = items.map { item ->
        val date = LocaleParser.parse(item.text, referenceDate)
        if (date.date == null || date.ambiguous || date.requiresYearConfirmation) return items
        Triple(item, date.date, date.time)
    }
    return dated.sortedWith(compareBy<Triple<OrganizedItem, LocalDate, LocalTime?>> { it.second }
        .thenBy { it.third }).map { it.first }
}

@Composable
private fun Timeline(items: List<OrganizedItem>, referenceDate: LocalDate?, showSource: (OrganizedItem) -> Unit) {
    val ordered = remember(items, referenceDate) { orderedDates(items, referenceDate) }
    ordered.forEach { item ->
        val dates = item.facts.filter { it.kind == OrganizerFactKind.Date || it.kind == OrganizerFactKind.Time }
            .filterNot { it.kind == OrganizerFactKind.Time && it.text == item.text }
        Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                Text(dates.map(OrganizerFact::text).distinct().joinToString(" / "), Modifier.semantics { heading() },
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                SourceItem(item, showSource)
            }
        }
    }
}

@Composable
private fun AmountTable(items: List<OrganizedItem>, showSource: (OrganizedItem) -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(EnfoldDesign.medium)) {
            Row(Modifier.fillMaxWidth().padding(vertical = EnfoldDesign.small).semantics { heading() },
                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                Text(stringResource(R.string.organized_view_item), Modifier.weight(2f),
                    style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.organized_view_amount), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge)
            }
            items.forEach { item ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(onClick = { showSource(item) }, color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = EnfoldDesign.small),
                        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        Text(item.text, Modifier.weight(2f), style = MaterialTheme.typography.bodyMedium)
                        Text(item.facts.filter { it.kind == OrganizerFactKind.Amount }
                            .map(OrganizerFact::text).distinct().joinToString(" / "), Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** Canvas draws the tree; ordinary Compose text nodes retain the shared font and touch targets. */
@Composable
private fun MindMap(title: String, sections: List<OrganizedSection>, showSource: (OrganizedItem) -> Unit) {
    var outline by rememberSaveable { mutableStateOf(false) }
    var collapsed by rememberSaveable { mutableStateOf(arrayListOf<Int>()) }
    val density = LocalDensity.current
    val fontScale = density.fontScale.coerceAtLeast(1f)
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    fun toggleSection(index: Int) {
        collapsed = ArrayList(collapsed).apply { if (!remove(index)) add(index) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        EnfoldTextButton(onClick = { outline = !outline }) {
            Text(stringResource(if (outline) R.string.organized_view_map else R.string.organized_view_outline))
        }
    }
    if (outline) {
        SectionCards(sections, showSource)
        return
    }
    Text(stringResource(R.string.organized_view_map_help), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    val nodeWidth = (152f * fontScale.coerceAtMost(1.4f)).dp
    val nodeHeight = (64f * fontScale).dp
    val inset = EnfoldDesign.medium
    val columnGap = EnfoldDesign.section
    val rowGap = EnfoldDesign.small
    val firstX = inset
    val secondX = firstX + nodeWidth + columnGap
    val thirdX = secondX + nodeWidth + columnGap
    var next = inset
    val tree = sections.mapIndexed { index, section ->
        val open = index !in collapsed
        val children = if (open) section.items.map { item ->
            (next to item).also { next += nodeHeight + rowGap }
        } else emptyList()
        val y = if (children.isEmpty()) next.also { next += nodeHeight + rowGap }
        else (children.first().first + children.last().first) / 2
        next += rowGap
        Triple(y, open, children)
    }
    val titleY = (tree.first().first + tree.last().first) / 2
    val width = thirdX + nodeWidth + inset
    val height = next + inset
    val link = MaterialTheme.colorScheme.outlineVariant
    Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(360.dp).clipToBounds()) {
            val viewWidth = with(density) { maxWidth.toPx() }
            val viewHeight = with(density) { maxHeight.toPx() }
            val treeWidth = with(density) { width.toPx() }
            val treeHeight = with(density) { height.toPx() }
            val fit = min(1f, min(viewWidth / treeWidth, viewHeight / treeHeight)).coerceAtLeast(0.15f)
            fun constrain(candidate: Offset, scale: Float) = Offset(
                candidate.x.coerceIn(min(0f, viewWidth - treeWidth * scale), 0f),
                candidate.y.coerceIn(min(0f, viewHeight - treeHeight * scale), 0f),
            )
            val renderedOffset = constrain(offset, zoom)
            Box(
                Modifier.fillMaxSize().pointerInput(viewWidth, viewHeight, treeWidth, treeHeight) {
                    detectTransformGestures { center, pan, scale, _ ->
                        val newZoom = (zoom * scale).coerceIn(fit, 2.5f)
                        val before = constrain(offset, zoom)
                        offset = constrain(center - (center - before) * (newZoom / zoom) + pan, newZoom)
                        zoom = newZoom
                    }
                },
            ) {
                Box(
                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(width, height)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = zoom
                            scaleY = zoom
                            translationX = renderedOffset.x
                            translationY = renderedOffset.y
                        },
                ) {
                    Canvas(Modifier.matchParentSize()) {
                        fun linkBranch(x: Dp, y: Dp, targetX: Dp, targetY: Dp) {
                            val first = Offset(x.toPx(), (y + nodeHeight / 2).toPx())
                            val last = Offset(targetX.toPx(), (targetY + nodeHeight / 2).toPx())
                            val elbow = (first.x + last.x) * 0.5f
                            val startElbow = Offset(elbow, first.y)
                            val endElbow = Offset(elbow, last.y)
                            val stroke = 1.dp.toPx()
                            drawLine(link, first, startElbow, stroke)
                            drawLine(link, startElbow, endElbow, stroke)
                            drawLine(link, endElbow, last, stroke)
                        }
                        tree.forEach { (y, _, children) ->
                            linkBranch(firstX + nodeWidth, titleY, secondX, y)
                            children.forEach { (yChild, _) ->
                                linkBranch(secondX + nodeWidth, y, thirdX, yChild)
                            }
                        }
                    }
                    MapNode(title, Modifier.absoluteOffset(firstX, titleY).size(nodeWidth, nodeHeight), emphasized = true)
                    tree.forEachIndexed { index, (y, open, children) ->
                        val branch = headingLabel(sections[index].heading)
                        MapNode(
                            stringResource(if (open) R.string.organized_view_map_open else R.string.organized_view_map_closed, branch),
                            Modifier.absoluteOffset(secondX, y).size(nodeWidth, nodeHeight), emphasized = true,
                        ) { toggleSection(index) }
                        children.forEach { (yChild, item) ->
                            MapNode(item.text, Modifier.absoluteOffset(thirdX, yChild).size(nodeWidth, nodeHeight)) { showSource(item) }
                        }
                    }
                }
            }
            EnfoldTextButton(
                onClick = { zoom = fit; offset = Offset.Zero }, modifier = Modifier.align(Alignment.BottomEnd),
            ) { Text(stringResource(R.string.organized_view_map_fit)) }
        }
    }
}

@Composable
private fun MapNode(text: String, modifier: Modifier, emphasized: Boolean = false, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val fill = if (emphasized) colors.secondaryContainer else colors.surfaceContainer
    val label: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().padding(EnfoldDesign.small), contentAlignment = Alignment.CenterStart) {
            Text(text, modifier = if (emphasized) Modifier.semantics { heading() } else Modifier,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = if (emphasized) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall)
        }
    }
    if (onClick == null) Surface(modifier = modifier, shape = Editorial.RowMiddle, color = fill, content = label)
    else Surface(onClick = onClick, modifier = modifier, shape = Editorial.RowMiddle, color = fill, content = label)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditOrganizedDocument(
    document: OrganizedDoc, dismiss: () -> Unit, save: (OrganizedDoc) -> Unit,
) {
    val initial = remember { document }
    var draft by remember { mutableStateOf(initial) }
    var title by rememberSaveable { mutableStateOf(initial.title) }
    val clean = title.trim()
    val validTitle = clean.codePointCount(0, clean.length) in 1..24 && clean.none(Char::isISOControl)
    val unchangedBase = initial == document

    ScrollDialog(stringResource(R.string.organized_view_edit), dismiss) {
        OutlinedTextField(
            value = title, onValueChange = { if (it.length <= 96) title = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true, isError = !validTitle,
            label = { Text(stringResource(R.string.organized_view_title)) },
            supportingText = { Text(stringResource(R.string.organized_view_title_limit)) },
        )
        Text(stringResource(R.string.organized_view_type), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            OrganizedType.entries.forEach { type ->
                FilterChip(
                    selected = draft.type == type, onClick = { draft = draft.copy(type = type) },
                    label = { Text(stringResource(type.label)) },
                )
            }
        }
        Text(stringResource(R.string.organized_view_edit_scope), style = MaterialTheme.typography.bodySmall)
        draft.sections.forEachIndexed { from, section ->
            key(from) {
                Text(headingLabel(section.heading), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleSmall)
                section.items.forEachIndexed { index, item ->
                    key(item.sourceLineId) {
                        var menu by remember { mutableStateOf(false) }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Box {
                                WallIconAction(R.drawable.ic_wall_more, R.string.organized_view_edit_item) { menu = true }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    if (index > 0) DropdownMenuItem(
                                        text = { Text(stringResource(R.string.organized_view_move_earlier)) },
                                        onClick = { menu = false; draft = draft.move(from, index, from, index - 1) },
                                    )
                                    if (index + 1 < section.items.size) DropdownMenuItem(
                                        text = { Text(stringResource(R.string.organized_view_move_later)) },
                                        onClick = { menu = false; draft = draft.move(from, index, from, index + 1) },
                                    )
                                    draft.sections.forEachIndexed { to, destination ->
                                        if (to != from && destination.items.size < 6) DropdownMenuItem(
                                            text = { Text(stringResource(R.string.organized_view_move_to, headingLabel(destination.heading))) },
                                            onClick = { menu = false; draft = draft.move(from, index, to, destination.items.size) },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.organized_view_delete_item),
                                            color = MaterialTheme.colorScheme.error) },
                                        onClick = { menu = false; draft = draft.remove(from, index) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!unchangedBase) Text(stringResource(R.string.organized_view_edit_conflict), color = MaterialTheme.colorScheme.error)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            EnfoldTextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) }
            EnfoldButton(onClick = {
                val sections = draft.sections.filter { it.items.isNotEmpty() }.map { section ->
                    if (draft.type.acceptsFreeHeading || OrganizedHeading.entries.any { it.token == section.heading }) section
                    else section.copy(heading = OrganizedHeading.Other.token)
                }
                save(draft.copy(title = clean, sections = sections))
            }, enabled = validTitle && unchangedBase && (draft != initial || clean != initial.title)) {
                Text(stringResource(R.string.save))
            }
        }
    }
}

private fun OrganizedDoc.move(from: Int, index: Int, to: Int, position: Int): OrganizedDoc {
    val item = sections[from].items[index]
    return copy(sections = sections.mapIndexed { sectionIndex, section ->
        val items = section.items.toMutableList()
        if (sectionIndex == from) items.removeAt(index)
        if (sectionIndex == to) items.add(position.coerceIn(0, items.size), item)
        section.copy(items = items)
    })
}

private fun OrganizedDoc.remove(from: Int, index: Int): OrganizedDoc = copy(sections = sections.mapIndexed { sectionIndex, section ->
    if (sectionIndex == from) section.copy(items = section.items.toMutableList().apply { removeAt(index) }) else section
})
