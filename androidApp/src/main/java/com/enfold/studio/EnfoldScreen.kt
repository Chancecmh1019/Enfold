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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun EnfoldScreen(model: CaptureModel) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme) {
        val state by model.state.collectAsState()
        var selected by rememberSaveable { mutableStateOf<String?>(null) }
        var adding by rememberSaveable { mutableStateOf(false) }
        var confirming by rememberSaveable { mutableStateOf(false) }
        val selectedRow = state.rows.firstOrNull { it.id == selected && it.trashed == state.trash }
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
            if (selected != null) selected = null else model.showTrash(false)
        }
        Scaffold(floatingActionButton = {
            if (selectedRow == null && !state.trash && !state.busy) {
                ExtendedFloatingActionButton(onClick = { adding = true }) { Text(stringResource(R.string.capture)) }
            }
        }) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp)) {
                Text(stringResource(if (selectedRow != null) R.string.detail else if (state.trash) R.string.trash else R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(vertical = 12.dp))
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.importResult?.let {
                    Text(stringResource(R.string.imported_counts, it.imported, it.skipped),
                        Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.primary)
                }
                state.status?.let {
                    Text(stringResource(it), Modifier.padding(vertical = 8.dp),
                        color = if (state.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                }
                if (selectedRow != null) {
                    Detail(selectedRow, model, state.busy, { selected = null }, { confirming = true })
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { model.showTrash(!state.trash) }, enabled = !state.busy) {
                            Text(stringResource(if (state.trash) R.string.inbox else R.string.trash))
                        }
                        if (!state.trash) {
                            TextButton(onClick = { exporter.launch("Enfold-backup.zip") }, enabled = !state.busy) {
                                Text(stringResource(R.string.export_zip))
                            }
                            TextButton(onClick = { importer.launch(arrayOf("application/zip", "application/octet-stream")) },
                                enabled = !state.busy) { Text(stringResource(R.string.import_zip)) }
                        }
                    }
                    OutlinedTextField(state.query, model::query, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.search)) })
                    val rows = state.rows.filter { it.trashed == state.trash }
                    if (rows.isEmpty() && !state.busy) Text(stringResource(
                        if (state.query.isNotBlank()) R.string.no_matches
                        else if (state.trash) R.string.empty_trash else R.string.empty_inbox),
                        Modifier.padding(vertical = 18.dp))
                    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 92.dp)) {
                        items(rows, key = { it.id }) { row ->
                            Column(Modifier.fillMaxWidth().clickable { selected = row.id }.padding(vertical = 12.dp)) {
                                Text(row.title.ifBlank { stringResource(R.string.untitled) },
                                    style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                CaptureMetadata(row)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
        if (adding) {
            AlertDialog(onDismissRequest = { adding = false }, title = { Text(stringResource(R.string.capture)) },
                text = { Column {
                    TextButton(onClick = { adding = false; model.openDraft() }) { Text(stringResource(R.string.add_text)) }
                    TextButton(onClick = { adding = false; photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text(stringResource(R.string.choose_photo))
                    }
                    TextButton(onClick = { adding = false; files.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.choose_file)) }
                } }, confirmButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } })
        }
        if (state.writing) {
            AlertDialog(onDismissRequest = model::closeDraft, title = { Text(stringResource(R.string.add_text)) },
                text = {
                    OutlinedTextField(state.draft, model::changeDraft, enabled = !state.busy,
                        label = { Text(stringResource(R.string.text_or_link)) }, minLines = 3, maxLines = 10,
                        isError = state.error, supportingText = {
                            if (state.error) state.status?.let { Text(stringResource(it)) }
                        })
                },
                confirmButton = { Button(enabled = state.draft.isNotBlank() && !state.busy,
                    onClick = model::saveDraft) { Text(stringResource(R.string.save)) } },
                dismissButton = { TextButton(enabled = !state.busy, onClick = model::closeDraft) {
                    Text(stringResource(R.string.cancel))
                } })
        }
        if (confirming && selectedRow != null) {
            AlertDialog(onDismissRequest = { confirming = false },
                title = { Text(stringResource(R.string.delete_forever)) },
                text = { Text(stringResource(R.string.confirm_delete)) },
                confirmButton = { Button(onClick = {
                    confirming = false; selected = null; model.delete(selectedRow.id)
                }) { Text(stringResource(R.string.delete_forever)) } },
                dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) } })
        }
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
private fun Detail(row: Capture, model: CaptureModel, busy: Boolean, back: () -> Unit, confirm: () -> Unit) {
    var title by rememberSaveable(row.id) { mutableStateOf(row.title) }
    var note by rememberSaveable(row.id) { mutableStateOf(row.note) }
    val saveOriginal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) row.asset?.let { model.saveOriginal(uri, it) }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = back) { Text(stringResource(R.string.back)) }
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
    if (result.pages > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            if (offset > 0 || page.second) Row {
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
    var editing by remember(row.id) { mutableStateOf(false) }
    var correction by remember(row.id) { mutableStateOf("") }
    Text(stringResource(R.string.ocr_heading), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(when (row.ocrState) {
        "queued" -> R.string.ocr_pending
        "cancelled" -> R.string.ocr_cancelled
        "failed" -> R.string.ocr_failed
        "done" -> if (row.searchableOcr().isNullOrEmpty()) R.string.ocr_empty else if (row.ocrCorrection != null)
            R.string.ocr_corrected else R.string.ocr_completed
        else -> R.string.ocr_idle
    }))
    if (editing) {
        OutlinedTextField(correction, { if (it.length <= MAX_OCR) correction = it },
            modifier = Modifier.fillMaxWidth(), minLines = 3, label = { Text(stringResource(R.string.ocr_edit)) })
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
