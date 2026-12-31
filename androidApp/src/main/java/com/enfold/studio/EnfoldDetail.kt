package com.enfold.studio

import com.enfold.studio.design.EnfoldTextButton

import com.enfold.studio.design.WallIconAction
import com.enfold.studio.design.controlFinish
import com.enfold.studio.design.rememberConnectedControls
import androidx.compose.foundation.interaction.MutableInteractionSource

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.enfold.studio.design.DetailDesign
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.SettingsDestination
import androidx.activity.compose.BackHandler
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Detail(
    row: Capture, model: CaptureModel, state: InboxState, short: Boolean,
    back: () -> Unit, confirm: () -> Unit, share: (Capture) -> Unit, export: () -> Unit,
    removeFromCollection: (() -> Unit)?, copied: () -> Unit,
    sharedPreview: Modifier = Modifier,
    addToCollection: (() -> Unit)? = null,
    inSheet: Boolean = false,
) {
    var title by rememberSaveable(row.id) { mutableStateOf(row.title) }
    var note by rememberSaveable(row.id) { mutableStateOf(row.note) }
    var menu by remember { mutableStateOf(false) }
    var titleEditor by rememberSaveable(row.id) { mutableStateOf(false) }
    var toolsOpen by rememberSaveable(row.id) { mutableStateOf(false) }
    val detailScroll = rememberScrollState()
    val toolsState = rememberSaveableStateHolder()
    val attachment = row.asset?.let(model::asset)
    val media = attachment?.takeIf { row.canRecognize() }
    val seed = if (!row.excluded && media != null) EnfoldMediaColor(media, row.kind) else null
    val base = MaterialTheme.colorScheme
    val colors = remember(base, seed, inSheet) {
        if (inSheet) base.copy(background = base.surface) else seed?.let { DetailDesign.colors(base, it) } ?: base
    }
    val saveOriginal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) row.asset?.let { model.saveOriginal(uri, it) }
    }
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    val recognized = row.searchableOcr()?.takeIf { it.isNotBlank() }
    val copyable = recognized ?: row.text?.takeIf { it.isNotBlank() }
    val copyLabel = stringResource(if (recognized != null) R.string.ocr_heading else R.string.original)
    val copy: () -> Unit = {
        copyable?.let { text ->
            clipboard?.setPrimaryClip(ClipData.newPlainText(copyLabel, text))
            copied()
        }
    }
    fun edit(newTitle: String, newNote: String) {
        title = newTitle
        note = newNote
        model.edit(row.id, newTitle, newNote)
    }

    MaterialTheme(colorScheme = colors) {
        if (toolsOpen && !row.trashed) {
            BackHandler { toolsOpen = false }
            Surface(Modifier.fillMaxSize(), color = colors.background) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = DetailDesign.maxWidth).fillMaxSize()
                        .verticalScroll(rememberScrollState()).padding(EnfoldDesign.large),
                        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                            WallIconAction(R.drawable.ic_wall_back, R.string.back) { toolsOpen = false }
                            Text(stringResource(R.string.detail_tools), Modifier.semantics { heading() },
                                style = MaterialTheme.typography.headlineSmall)
                        }
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        toolsState.SaveableStateProvider("tools/" + row.id) {
                            ReviewPanel(row, model, state)
                            if (!row.excluded) {
                                ExtractPanel(row)
                                if (row.evidence().isNotBlank()) MapHandoff(row)
                            }
                        }
                    }
                }
            }
            return@MaterialTheme
        }
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                val split = !short && maxWidth >= DetailDesign.splitWidth && LocalDensity.current.fontScale < 1.55f
                val inset = if (short) EnfoldDesign.medium else EnfoldDesign.large
                Column(
                    Modifier.widthIn(max = DetailDesign.maxWidth).fillMaxSize(),
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = inset, vertical = EnfoldDesign.tiny),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        WallIconAction(
                            if (inSheet) R.drawable.ic_wall_close else R.drawable.ic_wall_back,
                            if (inSheet) R.string.close else R.string.back,
                            back,
                        )
                        Text(title.ifBlank { stringResource(R.string.untitled) }, Modifier.weight(1f).padding(horizontal = 12.dp)
                            .semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Box {
                            WallIconAction(R.drawable.ic_wall_more, R.string.more) { menu = true }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.detail_edit_title)) }, onClick = {
                                    menu = false; titleEditor = true
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.export_this_capture)) },
                                    enabled = !state.busy, onClick = { menu = false; export() })
                                if (!row.trashed) DropdownMenuItem(text = { Text(stringResource(R.string.detail_tools)) }, onClick = {
                                    menu = false
                                    toolsOpen = true
                                })
                                if (removeFromCollection != null) DropdownMenuItem(
                                    text = { Text(stringResource(R.string.remove_from_collection)) }, enabled = !state.busy,
                                    onClick = { menu = false; removeFromCollection() },
                                )
                                if (row.asset != null) DropdownMenuItem(
                                    text = { Text(stringResource(R.string.save_original)) }, enabled = !state.busy,
                                    onClick = { menu = false; saveOriginal.launch(row.name ?: "attachment") },
                                )
                                if (row.trashed) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.restore)) }, enabled = !state.busy,
                                        onClick = { menu = false; back(); model.restore(row.id) })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.delete_forever)) }, enabled = !state.busy,
                                        onClick = { menu = false; confirm() })
                                } else {
                                    if (!row.excluded && recognized != null && row.canRecognize() && row.ocrState != "queued") {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.ocr_retry)) }, enabled = !state.busy,
                                            onClick = { menu = false; model.queueOcr(row.id) })
                                    }
                                    DropdownMenuItem(text = { Text(stringResource(R.string.move_to_trash)) }, enabled = !state.busy,
                                        onClick = { menu = false; back(); model.trash(row.id) })
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(detailScroll)
                        .padding(bottom = EnfoldDesign.section),
                        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
                        val showPreview = media != null || row.kind == "text" || row.kind == "url"
                        val preview: @Composable (Modifier) -> Unit = { modifier ->
                            DetailPreview(row, media, short, modifier, sharedPreview)
                        }
                        val material: @Composable (Modifier) -> Unit = { modifier ->
                            Column(modifier.padding(horizontal = inset), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                                DetailMetadata(row)
                                if (row.asset != null && row.mime?.startsWith("audio/") == true) VoicePanel(row, model)
                                DetailActions(
                                    row, model, state.busy, copyable != null, copy, { share(row) },
                                    addToCollection.takeUnless { row.trashed },
                                )
                                if (row.kind == "url" || row.isTextAttachment()) {
                                    DetailSection {
                                        DetailLabel(stringResource(R.string.original))
                                        row.text?.let { value -> SelectionContainer { Text(value) } }
                                        if (row.isTextAttachment() && attachment != null) {
                                            key(row.id) { TextAttachment(attachment) }
                                        }
                                    }
                                }
                                if (row.canRecognize()) DetailSection {
                                    DetailOcr(row, model, state.busy)
                                }
                                OutlinedTextField(note, { if (it.length <= MAX_TEXT) edit(title, it) },
                                    modifier = Modifier.fillMaxWidth(), shape = EnfoldDesign.card,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface,
                                        unfocusedBorderColor = colors.surfaceVariant,
                                    ),
                                    label = { Text(stringResource(R.string.note)) },
                                    placeholder = { Text(stringResource(R.string.detail_note_hint)) }, minLines = 2)
                            }
                        }
                        if (split && showPreview) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.section)) {
                                preview(Modifier.weight(1.1f))
                                material(Modifier.weight(1f))
                            }
                        } else {
                            if (showPreview) preview(Modifier.fillMaxWidth())
                            material(Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
        if (titleEditor) ScrollDialog(stringResource(R.string.detail_edit_title), { titleEditor = false }) {
            OutlinedTextField(title, { if (it.length <= 255) edit(it, note) }, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.title)) })
            WallAction(R.string.close, onClick = { model.flushDetailEdit(row.id); titleEditor = false })
        }
    }
}

@Composable
private fun DetailPreview(row: Capture, media: File?, short: Boolean, modifier: Modifier, sharedPreview: Modifier) {
    val shape = RoundedCornerShape(DetailDesign.previewRadius)
    Column(modifier) {
        if (media != null) {
            EnfoldMediaPreview(media, row.kind, row.name, Modifier.fillMaxWidth().then(sharedPreview),
                large = true, contentScale = ContentScale.Fit,
                previewHeightLimit = if (short) DetailDesign.shortPreviewHeight else DetailDesign.maxPreviewHeight)
        } else if (row.kind == "text" || row.kind == "url") {
            Surface(
                modifier = Modifier.fillMaxWidth().then(sharedPreview),
                shape = shape, color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Column(Modifier.padding(EnfoldDesign.section), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    DetailLabel(stringResource(kindLabel(row)))
                    val text = when (row.kind) {
                        "url" -> row.text?.let { Uri.parse(it).host } ?: row.title
                        else -> row.text ?: row.name ?: row.title
                    }
                    SelectionContainer {
                        Text(text.ifBlank { stringResource(R.string.untitled) },
                            style = if (text.length < 120) MaterialTheme.typography.headlineSmall
                            else MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailMetadata(row: Capture) {
    val kind = stringResource(kindLabel(row))
    val source = stringResource(when (row.source) {
        "share" -> R.string.source_share
        "photo" -> R.string.choose_photo
        "camera" -> R.string.source_camera
        "file" -> R.string.choose_file
        else -> R.string.add_text
    })
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(row.created, locale) { DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM, DateFormat.SHORT, locale,
    ).format(Date(row.created)) }
    Text(stringResource(R.string.metadata, kind, source, date), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onBackground)
}

private data class DetailAction(val label: Int, val dominant: Boolean = false, val click: () -> Unit)

@Composable
private fun DetailActions(
    row: Capture, model: CaptureModel, busy: Boolean, hasText: Boolean,
    copy: () -> Unit, share: () -> Unit, collect: (() -> Unit)?,
) {
    val queued = row.canRecognize() && row.ocrState == "queued" && !row.trashed
    val recognizable = !row.excluded && row.canRecognize() && !row.trashed
    val primary = when {
        hasText -> DetailAction(R.string.m4a_detail_copy, true, copy)
        queued -> DetailAction(R.string.ocr_cancel, true) { model.cancelOcr(row.id) }
        recognizable -> DetailAction(if (row.ocrState == "idle") R.string.ocr_run else R.string.ocr_retry, true) {
            model.queueOcr(row.id)
        }
        else -> DetailAction(R.string.m4a_detail_share, true, share)
    }
    val side = if (primary.label != R.string.m4a_detail_share) DetailAction(R.string.m4a_detail_share, click = share) else null
    val trailing = collect?.let { DetailAction(R.string.m4a_detail_collection, click = it) }
    val actions = listOfNotNull(primary, side, trailing)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = LocalDensity.current.fontScale >= 1.55f || maxWidth < 300.dp
        if (stack) {
            Column(verticalArrangement = Arrangement.spacedBy(DetailDesign.actionGap)) {
                actions.forEachIndexed { index, action ->
                    val top = if (index == 0) Editorial.outer else Editorial.inner
                    val bottom = if (index == actions.lastIndex) Editorial.outer else Editorial.inner
                    DetailActionButton(action, busy, Modifier.fillMaxWidth(),
                        RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
                }
            }
        } else {
            val (sources, weights) = rememberConnectedControls(actions.map { if (it.dominant) 1.4f else 1f })
            Row(horizontalArrangement = Arrangement.spacedBy(DetailDesign.actionGap), verticalAlignment = Alignment.CenterVertically) {
                actions.forEachIndexed { index, action ->
                    val start = if (index == 0) Editorial.outer else Editorial.inner
                    val end = if (index == actions.lastIndex) Editorial.outer else Editorial.inner
                    DetailActionButton(action, busy, Modifier.weight(weights[index]),
                        RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
                        interaction = sources[index])
                }
            }
        }
    }
}

@Composable
private fun DetailActionButton(
    action: DetailAction, busy: Boolean, modifier: Modifier, shape: RoundedCornerShape,
    interaction: MutableInteractionSource? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = action.click, enabled = !busy,
        interactionSource = interaction,
        modifier = modifier.heightIn(min = DetailDesign.actionHeight).controlFinish(shape, interaction, !busy),
        shape = shape,
        color = if (action.dominant) colors.primaryContainer else colors.secondaryContainer,
        contentColor = if (action.dominant) colors.onPrimaryContainer else colors.onSecondaryContainer,
    ) {
        Column(Modifier.padding(vertical = 10.dp, horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
            Icon(painterResource(when (action.label) {
                R.string.m4a_detail_copy -> R.drawable.ic_copy
                R.string.m4a_detail_share -> R.drawable.ic_share_capture
                R.string.m4a_detail_collection -> R.drawable.ic_nav_collections
                else -> R.drawable.ic_editorial_document
            }), null, Modifier.size(24.dp))
            Text(stringResource(action.label), style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun DetailSection(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small), content = content)
}

@Composable
private fun DetailLabel(label: String) {
    Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.semantics { heading() })
}

@Composable
private fun DetailOcr(row: Capture, model: CaptureModel, busy: Boolean) {
    var editing by rememberSaveable(row.id) { mutableStateOf(false) }
    var correction by rememberSaveable(row.id) { mutableStateOf("") }
    var session by rememberSaveable(row.id) { mutableStateOf("") }
    val recognized = row.searchableOcr()?.takeIf { it.isNotBlank() }
    DetailLabel(stringResource(R.string.ocr_heading))
    var history by rememberSaveable(row.id) { mutableStateOf(false) }
    var offset by rememberSaveable(row.id) { mutableStateOf(0) }
    val pageSize = 4
    val versions by produceState(emptyList<OcrVersion>(), row.id, history, offset, row.ocrCorrection, row.ocrText) {
        value = if (history) model.ocrVersions(row.id, offset, pageSize + 1) else emptyList()
    }

    val status = when (row.ocrState) {
        "queued" -> R.string.ocr_pending
        "cancelled" -> R.string.ocr_cancelled
        "failed" -> R.string.ocr_failed
        "done" -> if (recognized == null) R.string.ocr_empty
            else if (row.ocrCorrection != null) R.string.ocr_corrected else null
        else -> R.string.ocr_idle
    }
    status?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    if (row.ocrPartial) Text(stringResource(R.string.ocr_partial), style = MaterialTheme.typography.bodySmall)
    if (editing) {
        OutlinedTextField(correction, {
            if (it.length <= MAX_OCR) {
                correction = it
                model.correctOcr(row.id, it, session)
            }
        }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
            label = { Text(stringResource(R.string.ocr_edit)) })
        WallAction(R.string.close, onClick = {
            model.flushDetailEdit(row.id)
            editing = false
        })
    } else {
        recognized?.let { value -> SelectionContainer { Text(value) } }
        if (!row.trashed) FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            if (recognized != null && row.ocrState == "queued") {
                EnfoldTextButton(enabled = !busy, onClick = { model.cancelOcr(row.id) }) {
                    Text(stringResource(R.string.ocr_cancel))
                }
            }
            WallAction(R.string.ocr_edit, enabled = !busy, onClick = {
                correction = row.searchableOcr().orEmpty()
                session = java.util.UUID.randomUUID().toString()
                editing = true
            })
        }
    }
    if (!editing && (row.ocrText != null || row.ocrCorrection != null || history)) {
        EnfoldTextButton(onClick = { history = !history; offset = 0 }) { Text(stringResource(R.string.history)) }
    }
    if (history) {
        if (offset == 0) row.ocrText?.let { SelectionContainer { Text(it) } }
        for (version in versions.take(pageSize)) {
            val timestamp = runCatching {
                java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                    .withZone(java.time.ZoneId.systemDefault()).format(java.time.Instant.parse(version.recordedAt))
            }.getOrNull()
            val kind = stringResource(if (version.manual) R.string.ocr_edit else R.string.ocr_heading)
            Text(listOfNotNull(timestamp, kind).joinToString(" · "))
            SelectionContainer { Text(version.text) }
        }
        if (offset > 0 || versions.size > pageSize) Row {
            if (offset > 0) EnfoldTextButton(onClick = { offset -= pageSize }) { Text(stringResource(R.string.previous_page)) }
            if (versions.size > pageSize) EnfoldTextButton(onClick = { offset += pageSize }) { Text(stringResource(R.string.next_page)) }
        }
    }
}

@Composable
private fun TextAttachment(file: File) {
    val chunkSize = 8192
    var offset by rememberSaveable(file.name) { mutableIntStateOf(0) }
    val result by produceState<Result<Pair<String, Boolean>>?>(null, file, offset) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                file.bufferedReader().use { reader ->
                    check(reader.skip(offset.toLong()) == offset.toLong())
                    val text = CharArray(chunkSize)
                    var length = 0
                    while (length < text.size) {
                        val read = reader.read(text, length, text.size - length)
                        if (read < 0) break
                        length += read
                    }
                    val next = reader.read()
                    val start = if (offset > 0 && length > 0 && text[0].isLowSurrogate()) 1 else 0
                    val suffix = if (length > start && text[length - 1].isHighSurrogate() &&
                        next >= 0 && next.toChar().isLowSurrogate()) next.toChar().toString() else ""
                    (String(text, start, length - start) + suffix) to (next != -1)
                }
            }
        }
    }
    val page = result?.getOrNull()
    when {
        result == null -> CircularProgressIndicator(Modifier.size(28.dp))
        page == null -> Text(stringResource(R.string.preview_error))
        else -> {
            androidx.compose.foundation.text.selection.SelectionContainer { Text(page.first) }
            if (offset > 0 || page.second) FlowRow {
                EnfoldTextButton(enabled = offset > 0, onClick = { offset -= chunkSize }) {
                    Text(stringResource(R.string.previous_page))
                }
                EnfoldTextButton(enabled = page.second, onClick = { offset += chunkSize }) {
                    Text(stringResource(R.string.next_page))
                }
            }
        }
    }
}
