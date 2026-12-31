package com.enfold.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.window.core.layout.WindowSizeClass
import androidx.window.core.layout.computeWindowSizeClass
import androidx.window.layout.FoldingFeature
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun EnfoldScreen(model: CaptureModel, fold: FoldingFeature?) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme) {
        val state by model.state.collectAsState()
        val paneState = rememberSaveableStateHolder()
        val listState = rememberLazyListState()
        var selected by rememberSaveable { mutableStateOf<String?>(null) }
        var adding by rememberSaveable { mutableStateOf(false) }
        var confirming by rememberSaveable { mutableStateOf(false) }
        var privacy by rememberSaveable { mutableStateOf(false) }
        var searchFocus by remember { mutableStateOf(false) }
        val selectedRow = state.rows.firstOrNull { it.id == selected && it.trashed == state.trash }
        fun select(id: String?) {
            if (id != selected) selected?.let { paneState.removeState("detail/$it") }
            selected = id
        }
        val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) {
            if (it.isNotEmpty()) model.files(it, "photo")
        }
        val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            if (it.isNotEmpty()) model.files(it, "file")
        }
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
            if (it != null) model.export(it)
        }
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            if (it != null) model.import(it)
        }
        BackHandler(selected != null || state.trash) {
            if (selected != null) select(null) else model.showTrash(false)
        }
        val inbox: @Composable () -> Unit = {
            val requester = remember { FocusRequester() }
            LaunchedEffect(searchFocus) {
                if (searchFocus) {
                    listState.scrollToItem(0)
                    // The first item can be absent until the next layout after a deep scroll.
                    withFrameNanos { }
                    runCatching { requester.requestFocus() }
                    searchFocus = false
                }
            }
            LazyColumn(state = listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxSize()) {
                item("header") {
                    Text(stringResource(if (state.trash) R.string.trash else R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 8.dp))
                    CaptureStatus(state)
                    OutlinedTextField(state.query, model::query, singleLine = true,
                        modifier = Modifier.fillMaxWidth().focusRequester(requester),
                        label = { Text(stringResource(R.string.search)) })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!state.trash) {
                            Button(onClick = { adding = true }, enabled = !state.busy) { Text(stringResource(R.string.capture)) }
                            TextButton(onClick = model::recognizeAll, enabled = !state.busy) {
                                Text(stringResource(R.string.ocr_all))
                            }
                        }
                        TextButton(onClick = { select(null); model.showTrash(!state.trash) }, enabled = !state.busy) {
                            Text(stringResource(if (state.trash) R.string.inbox else R.string.trash))
                        }
                        if (!state.trash) {
                            TextButton(onClick = { exporter.launch("Enfold-backup.zip") }, enabled = !state.busy) {
                                Text(stringResource(R.string.export_zip))
                            }
                            TextButton(onClick = { importer.launch(arrayOf("application/zip", "application/octet-stream")) },
                                enabled = !state.busy) { Text(stringResource(R.string.import_zip)) }
                        }
                        TextButton(onClick = { privacy = true }) { Text(stringResource(R.string.privacy_policy)) }
                    }
                    if (state.rows.isEmpty() && !state.busy) Text(stringResource(
                        if (state.query.isNotBlank()) R.string.no_matches
                        else if (state.trash) R.string.empty_trash else R.string.empty_inbox),
                        Modifier.padding(vertical = 18.dp))
                }
                items(state.rows.filter { it.trashed == state.trash }, key = { it.id }) { row ->
                    Surface(selected = row.id == selected, onClick = { select(row.id) }, modifier = Modifier.fillMaxWidth(),
                        color = if (row.id == selected) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surface) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
                            Text(row.title.ifBlank { stringResource(R.string.untitled) },
                                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            CaptureMetadata(row)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
        val detail: @Composable () -> Unit = {
            if (selectedRow != null) {
                paneState.SaveableStateProvider("detail/${selectedRow.id}") {
                    Detail(selectedRow, model, state, { select(null) }, { confirming = true })
                }
            } else {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.choose_capture))
                }
            }
        }
        Surface(Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed || adding || state.writing || privacy || confirming) {
                false
            } else when (event.key) {
                Key.F -> { searchFocus = true; if (selectedRow != null) select(null); true }
                Key.N -> if (!state.busy && !state.trash) { model.openDraft(); true } else false
                else -> false
            }
        }) {
            AdaptivePanes(fold, selectedRow != null, inbox, detail)
        }
        if (adding) {
            ScrollDialog(stringResource(R.string.capture), { adding = false }) {
                TextButton(onClick = { adding = false; model.openDraft() }) { Text(stringResource(R.string.add_text)) }
                TextButton(onClick = {
                    adding = false
                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text(stringResource(R.string.choose_photo)) }
                TextButton(onClick = { adding = false; files.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.choose_file)) }
                TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) }
            }
        }
        if (state.writing) {
            ScrollDialog(stringResource(R.string.add_text), model::closeDraft) {
                OutlinedTextField(state.draft, model::changeDraft, enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.text_or_link)) }, minLines = 2, maxLines = 5,
                    isError = state.error || state.draftWriteFailed, supportingText = {
                        if (state.draftWriteFailed) Text(stringResource(R.string.draft_write_failed))
                        else if (state.error) state.status?.let { Text(stringResource(it)) }
                    })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = state.draft.isNotBlank() && !state.busy, onClick = model::saveDraft) {
                        Text(stringResource(R.string.save))
                    }
                    TextButton(enabled = !state.busy, onClick = model::closeDraft) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
        if (confirming && selectedRow != null) {
            ScrollDialog(stringResource(R.string.delete_forever), { confirming = false }) {
                Text(stringResource(R.string.confirm_delete))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        confirming = false
                        select(null)
                        model.delete(selectedRow.id)
                    }) { Text(stringResource(R.string.delete_forever)) }
                    TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
        if (privacy) {
            val policy by produceState<String?>(null, context) {
                value = withContext(Dispatchers.IO) {
                    runCatching { context.assets.open("privacy.md").bufferedReader().use { it.readText() } }
                        .getOrElse { "" }
                }
            }
            ScrollDialog(stringResource(R.string.privacy_policy), { privacy = false }) {
                when (val content = policy) {
                    null -> CircularProgressIndicator()
                    "" -> Text(stringResource(R.string.operation_error))
                    else -> SelectionContainer {
                        Text(content.lineSequence().joinToString("\n") { it.trimStart('#').trimStart() })
                    }
                }
                TextButton(onClick = { privacy = false }) { Text(stringResource(R.string.close)) }
            }
        }
    }
}

@Composable
private fun AdaptivePanes(
    fold: FoldingFeature?, hasSelection: Boolean,
    inbox: @Composable () -> Unit, detail: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
        .onGloballyPositioned { origin = it.positionInWindow() }) {
        val width = maxWidth
        val height = maxHeight
        val sizeClass = WindowSizeClass.BREAKPOINTS_V2.computeWindowSizeClass(width.value, height.value)
        val expanded = sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
        val bounds = fold?.bounds
        val vertical = fold?.orientation == FoldingFeature.Orientation.VERTICAL && bounds != null
        val horizontal = fold?.orientation == FoldingFeature.Orientation.HORIZONTAL && bounds != null
        val splitStart = if (vertical) with(density) { (bounds!!.left - origin.x).toDp() }.coerceIn(0.dp, width) else 0.dp
        val splitEnd = if (vertical) with(density) { (bounds!!.right - origin.x).toDp() }.coerceIn(splitStart, width) else 0.dp
        val upper = if (horizontal) with(density) { (bounds!!.top - origin.y).toDp() }.coerceIn(0.dp, height) else height
        val lowerStart = if (horizontal) with(density) { (bounds!!.bottom - origin.y).toDp() }.coerceIn(upper, height) else 0.dp
        val lower = height - lowerStart
        val contentTop = if (horizontal && lower > upper) lowerStart else 0.dp
        val contentHeight = if (horizontal) maxOf(upper, lower) else height
        val twoPanes = expanded && (!vertical || (splitStart >= 280.dp && width - splitEnd >= 280.dp))
        if (twoPanes) {
            Row(Modifier.offset(y = contentTop).height(contentHeight).fillMaxWidth()) {
                Box(if (vertical) Modifier.width(splitStart).fillMaxHeight() else Modifier.weight(0.40f).fillMaxHeight()) { inbox() }
                if (vertical && splitEnd > splitStart) Spacer(Modifier.width(splitEnd - splitStart))
                else VerticalDivider()
                Box(Modifier.weight(1f - 0.40f).fillMaxHeight()) { detail() }
            }
        } else {
            val onRight = vertical && width - splitEnd > splitStart
            val contentWidth = when {
                !vertical -> width
                onRight -> width - splitEnd
                else -> splitStart
            }
            Box(Modifier.offset(x = if (onRight) splitEnd else 0.dp, y = contentTop)
                .size(contentWidth, contentHeight)) {
                if (hasSelection) detail() else inbox()
            }
        }
    }
}

@Composable
private fun ScrollDialog(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(12.dp),
            contentAlignment = Alignment.Center) {
            Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(vertical = 4.dp),
                shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    content()
                }
            }
        }
    }
}

@Composable
private fun CaptureStatus(state: InboxState) {
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    state.ocrQueuedCount?.let {
        Text(stringResource(R.string.ocr_queue_count, it), Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.primary)
    }
    state.importResult?.let {
        Text(stringResource(R.string.imported_counts, it.imported, it.skipped),
            Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.primary)
    }
    state.status?.let {
        Text(stringResource(it), Modifier.padding(vertical = 8.dp),
            color = if (state.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun CaptureMetadata(row: Capture) {
    val kind = stringResource(when (row.kind) {
        "url" -> R.string.kind_link
        "image" -> R.string.kind_image
        "pdf" -> R.string.kind_pdf
        "file" -> R.string.kind_file
        else -> R.string.kind_text
    })
    val source = stringResource(when (row.source) {
        "share" -> R.string.source_share
        "photo" -> R.string.choose_photo
        "file" -> R.string.choose_file
        else -> R.string.add_text
    })
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val date = remember(row.created, locale) { DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(row.created)) }
    Text(stringResource(R.string.metadata, kind, source, date), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Detail(row: Capture, model: CaptureModel, state: InboxState, back: () -> Unit, confirm: () -> Unit) {
    val busy = state.busy
    var title by rememberSaveable(row.id) { mutableStateOf(row.title) }
    var note by rememberSaveable(row.id) { mutableStateOf(row.note) }
    val saveOriginal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) row.asset?.let { model.saveOriginal(uri, it) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = back) { Text(stringResource(R.string.back)) }
        CaptureStatus(state)
        CaptureMetadata(row)
        Text(stringResource(R.string.original), style = MaterialTheme.typography.titleMedium)
        row.text?.let { androidx.compose.foundation.text.selection.SelectionContainer { Text(it) } }
        row.name?.let { Text(it) }
        row.asset?.let { hash ->
            if (row.kind == "image" || row.kind == "pdf") Attachment(model.asset(hash), row.kind, row.name)
            if (row.isTextAttachment()) TextAttachment(model.asset(hash))
            TextButton(enabled = !busy, onClick = { saveOriginal.launch(row.name ?: "attachment") }) {
                Text(stringResource(R.string.save_original))
            }
        }
        if (row.canRecognize()) OcrPanel(row, model, busy)
        OutlinedTextField(title, { if (it.length <= 255) title = it }, label = { Text(stringResource(R.string.title)) },
            modifier = Modifier.fillMaxWidth())
        OutlinedTextField(note, { if (it.length <= MAX_TEXT) note = it }, label = { Text(stringResource(R.string.note)) },
            modifier = Modifier.fillMaxWidth(), minLines = 3)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { model.edit(row.id, title, note) }, enabled = !busy && (row.title != title || row.note != note)) {
                Text(stringResource(R.string.save))
            }
            if (row.trashed) {
                OutlinedButton(onClick = { back(); model.restore(row.id) }, enabled = !busy) { Text(stringResource(R.string.restore)) }
                TextButton(onClick = confirm, enabled = !busy) { Text(stringResource(R.string.delete_forever)) }
            } else {
                TextButton(onClick = { back(); model.trash(row.id) }, enabled = !busy) { Text(stringResource(R.string.move_to_trash)) }
            }
        }
    }
}

private data class PageImage(val bitmap: Bitmap?, val pages: Int = 0, val loading: Boolean = false)

@Composable
private fun Attachment(file: File, kind: String, description: String?) {
    var page by rememberSaveable(file.name) { mutableIntStateOf(0) }
    val result by produceState(PageImage(null, loading = true), file, page, kind) {
        value = PageImage(null, loading = true)
        value = withContext(Dispatchers.IO) {
            try {
                if (kind == "pdf") {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                        PdfRenderer(fd).use { renderer ->
                            renderer.openPage(page).use { p ->
                                val scale = minOf(1.0, 1200.0 / maxOf(p.width, p.height))
                                val bitmap = Bitmap.createBitmap((p.width * scale).toInt().coerceAtLeast(1),
                                    (p.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(android.graphics.Color.WHITE)
                                p.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                PageImage(bitmap, renderer.pageCount)
                            }
                        }
                    }
                } else {
                    val bounds = BitmapFactory.Options().also { it.inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, bounds)
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
                    PageImage(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().also { it.inSampleSize = sample }))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                PageImage(null)
            }
        }
    }
    if (result.loading) CircularProgressIndicator(Modifier.size(28.dp))
    else result.bitmap?.let {
        Image(it.asImageBitmap(), contentDescription = description ?: stringResource(R.string.original),
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp))
    } ?: Text(stringResource(R.string.preview_error))
    if (result.pages > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(enabled = page > 0, onClick = { page-- }) { Text(stringResource(R.string.previous_page)) }
        Text(stringResource(R.string.page_number, page + 1, result.pages), Modifier.padding(top = 12.dp))
        TextButton(enabled = page + 1 < result.pages, onClick = { page++ }) { Text(stringResource(R.string.next_page)) }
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
                TextButton(enabled = offset > 0, onClick = { offset -= chunkSize }) {
                    Text(stringResource(R.string.previous_page))
                }
                TextButton(enabled = page.second, onClick = { offset += chunkSize }) {
                    Text(stringResource(R.string.next_page))
                }
            }
        }
    }
}

@Composable
private fun OcrPanel(row: Capture, model: CaptureModel, busy: Boolean) {
    var editing by rememberSaveable(row.id) { mutableStateOf(false) }
    var correction by rememberSaveable(row.id) { mutableStateOf("") }
    Text(stringResource(R.string.ocr_heading), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(when (row.ocrState) {
        "queued" -> R.string.ocr_pending
        "cancelled" -> R.string.ocr_cancelled
        "failed" -> R.string.ocr_failed
        "done" -> if (row.searchableOcr().isNullOrEmpty()) R.string.ocr_empty else if (row.ocrCorrection != null)
            R.string.ocr_corrected else R.string.ocr_completed
        else -> R.string.ocr_idle
    }))
    if (row.ocrPartial) Text(stringResource(R.string.ocr_partial))
    if (editing) {
        OutlinedTextField(correction, { if (it.length <= MAX_OCR) correction = it },
            modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8, label = { Text(stringResource(R.string.ocr_edit)) })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = { model.correctOcr(row.id, correction); editing = false }) {
                Text(stringResource(R.string.save))
            }
            TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) }
        }
    } else {
        row.searchableOcr()?.takeIf(String::isNotEmpty)?.let { text ->
            androidx.compose.foundation.text.selection.SelectionContainer { Text(text) }
        }
        if (!row.trashed) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (row.ocrState == "queued") {
                TextButton(enabled = !busy, onClick = { model.cancelOcr(row.id) }) {
                    Text(stringResource(R.string.ocr_cancel))
                }
            } else {
                TextButton(enabled = !busy, onClick = { model.queueOcr(row.id) }) {
                    Text(stringResource(if (row.ocrState == "idle") R.string.ocr_run else R.string.ocr_retry))
                }
            }
            TextButton(enabled = !busy, onClick = {
                correction = row.searchableOcr().orEmpty()
                editing = true
            }) { Text(stringResource(R.string.ocr_edit)) }
        }
    }
}
