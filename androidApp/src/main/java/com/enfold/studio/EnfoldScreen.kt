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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

private enum class Destination(val label: Int, val icon: Int) {
    Inbox(R.string.inbox, R.drawable.ic_nav_inbox),
    Trash(R.string.trash, R.drawable.ic_nav_trash),
    Settings(R.string.settings, R.drawable.ic_nav_settings),
}

@Composable
internal fun EnfoldScreen(model: CaptureModel, fold: FoldingFeature?) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme, typography = enfoldTypography()) {
        val state by model.state.collectAsState()
        val paneState = rememberSaveableStateHolder()
        val inboxScroll = rememberLazyGridState()
        val trashScroll = rememberLazyGridState()
        var destination by rememberSaveable { mutableStateOf(Destination.Inbox) }
        var inboxId by rememberSaveable { mutableStateOf<String?>(null) }
        var trashId by rememberSaveable { mutableStateOf<String?>(null) }
        var inboxDetail by rememberSaveable { mutableStateOf(false) }
        var trashDetail by rememberSaveable { mutableStateOf(false) }
        var adding by rememberSaveable { mutableStateOf(false) }
        var confirming by rememberSaveable { mutableStateOf(false) }
        var privacy by rememberSaveable { mutableStateOf(false) }
        var searchFocus by remember { mutableStateOf(false) }
        val inTrash = destination == Destination.Trash
        val selected = if (inTrash) trashId else inboxId
        val detailOpen = if (inTrash) trashDetail else inboxDetail
        val visibleRows = if (state.trash == inTrash) state.rows.filter { it.trashed == inTrash } else emptyList()
        val selectedRow = visibleRows.firstOrNull { it.id == selected && detailOpen }

        fun closeDetail() {
            if (inTrash) trashDetail = false else inboxDetail = false
        }
        fun select(id: String) {
            if (id != selected) selected?.let { paneState.removeState("detail/$inTrash/$it") }
            if (inTrash) {
                trashId = id
                trashDetail = true
            } else {
                inboxId = id
                inboxDetail = true
            }
        }
        fun navigate(next: Destination) {
            confirming = false
            destination = next
            if (next != Destination.Settings) model.showTrash(next == Destination.Trash)
        }
        LaunchedEffect(destination) {
            if (destination != Destination.Settings && state.trash != inTrash) model.showTrash(inTrash)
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
        BackHandler(destination != Destination.Inbox || detailOpen) {
            if (destination != Destination.Settings && detailOpen) closeDetail() else navigate(Destination.Inbox)
        }
        val listing: @Composable (Int, Boolean) -> Unit = { columns, short ->
            val scrollState = if (inTrash) trashScroll else inboxScroll
            val requester = remember { FocusRequester() }
            LaunchedEffect(searchFocus) {
                if (searchFocus) {
                    scrollState.scrollToItem(0)
                    withFrameNanos { }
                    runCatching { requester.requestFocus() }
                    searchFocus = false
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = scrollState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (short) 6.dp else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item("header", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (short) 3.dp else 8.dp)) {
                        PaneTitle(destination.label, short)
                        CaptureStatus(state)
                        OutlinedTextField(state.query, model::query, singleLine = true,
                            modifier = Modifier.fillMaxWidth().focusRequester(requester),
                            label = { Text(stringResource(R.string.search_short)) })
                        if (!inTrash) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { adding = true }, enabled = !state.busy) { Text(stringResource(R.string.capture)) }
                            TextButton(onClick = model::recognizeAll, enabled = !state.busy) {
                                Text(stringResource(R.string.ocr_all))
                            }
                        }
                        if (visibleRows.isEmpty() && !state.busy) Text(stringResource(
                            if (state.query.isNotBlank()) R.string.no_matches
                            else if (inTrash) R.string.empty_trash else R.string.empty_inbox),
                            Modifier.padding(vertical = 12.dp))
                    }
                }
                items(visibleRows, key = { it.id }) { row ->
                    val active = selectedRow?.id == row.id
                    Surface(
                        selected = active, onClick = { select(row.id) },
                        modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                        color = if (active) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(row.title.ifBlank { stringResource(R.string.untitled) },
                                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            CaptureMetadata(row)
                        }
                    }
                }
            }
        }
        val detail: @Composable (Boolean) -> Unit = { short ->
            if (selectedRow != null) {
                paneState.SaveableStateProvider("detail/$inTrash/${selectedRow.id}") {
                    Detail(selectedRow, model, state, short, ::closeDetail, { confirming = true })
                }
            } else {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.choose_capture))
                }
            }
        }
        val settings: @Composable (Boolean) -> Unit = { short ->
            paneState.SaveableStateProvider("settings") {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = if (short) 8.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PaneTitle(R.string.settings, short)
                    CaptureStatus(state)
                    Surface(shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.backups), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.backup_summary), style = MaterialTheme.typography.bodyMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { exporter.launch("Enfold-backup.zip") }, enabled = !state.busy) {
                                    Text(stringResource(R.string.export_zip))
                                }
                                OutlinedButton(onClick = { importer.launch(arrayOf("application/zip", "application/octet-stream")) },
                                    enabled = !state.busy) { Text(stringResource(R.string.import_zip)) }
                            }
                        }
                    }
                    OutlinedButton(onClick = { privacy = true }) { Text(stringResource(R.string.privacy_policy)) }
                }
            }
        }
        Surface(Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed || adding || state.writing || privacy || confirming) {
                false
            } else when (event.key) {
                Key.F -> {
                    if (destination == Destination.Settings) { navigate(Destination.Inbox); inboxDetail = false }
                    else closeDetail()
                    searchFocus = true
                    true
                }
                Key.N -> if (!state.busy && destination == Destination.Inbox) { model.openDraft(); true } else false
                else -> false
            }
        }) {
            AdaptivePanes(fold, destination, ::navigate, selectedRow != null, listing, detail, settings)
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
                        closeDetail()
                        paneState.removeState("detail/$inTrash/${selectedRow.id}")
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
    fold: FoldingFeature?, destination: Destination, navigate: (Destination) -> Unit,
    hasSelection: Boolean, listing: @Composable (Int, Boolean) -> Unit,
    detail: @Composable (Boolean) -> Unit, settings: @Composable (Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
        .onGloballyPositioned { origin = it.positionInWindow() }) {
        val width = maxWidth
        val height = maxHeight
        val windowWidth = if (window.width > 0) with(density) { window.width.toDp() } else width
        val windowHeight = if (window.height > 0) with(density) { window.height.toDp() } else height
        val classes = WindowSizeClass.BREAKPOINTS_V2.computeWindowSizeClass(windowWidth.value, windowHeight.value)
        val rail = classes.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
        val expanded = classes.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
        val short = !classes.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
        val railWidth = if (short) 68.dp else 88.dp
        val bounds = fold?.bounds
        val vertical = fold?.orientation == FoldingFeature.Orientation.VERTICAL && bounds != null
        val horizontal = fold?.orientation == FoldingFeature.Orientation.HORIZONTAL && bounds != null
        val splitStart = if (vertical) with(density) { (bounds.left - origin.x).toDp() }.coerceIn(0.dp, width) else 0.dp
        val splitEnd = if (vertical) with(density) { (bounds.right - origin.x).toDp() }.coerceIn(splitStart, width) else 0.dp
        val upper = if (horizontal) with(density) { (bounds.top - origin.y).toDp() }.coerceIn(0.dp, height) else height
        val lowerStart = if (horizontal) with(density) { (bounds.bottom - origin.y).toDp() }.coerceIn(upper, height) else 0.dp
        val lower = height - lowerStart
        val contentTop = if (horizontal && lower > upper) lowerStart else 0.dp
        val contentHeight = if (horizontal) maxOf(upper, lower) else height
        val splitPanes = vertical && rail && destination != Destination.Settings &&
            splitStart >= railWidth + 224.dp && width - splitEnd >= 270.dp

        if (splitPanes) {
            Row(Modifier.offset(y = contentTop).height(contentHeight).fillMaxWidth()) {
                DestinationRail(destination, short, railWidth, navigate)
                Box(Modifier.width(splitStart - railWidth).fillMaxHeight(), contentAlignment = Alignment.TopEnd) {
                    Box(Modifier.widthIn(max = 380.dp).fillMaxSize()) { listing(1, short) }
                }
                if (splitEnd > splitStart) Spacer(Modifier.width(splitEnd - splitStart)) else VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { detail(short) }
                }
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
                val useRail = rail && contentWidth >= railWidth + 240.dp
                val usableWidth = contentWidth - if (useRail) railWidth else 0.dp
                val listDetail = expanded && usableWidth >= 640.dp && destination != Destination.Settings
                val gridColumns = if (rail && usableWidth >= 470.dp && !short) 2 else if (rail && usableWidth >= 500.dp) 2 else 1
                val body: @Composable () -> Unit = {
                    when {
                        destination == Destination.Settings ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                Box(Modifier.widthIn(max = 700.dp).fillMaxSize()) { settings(short) }
                            }
                        listDetail -> {
                            Row(Modifier.widthIn(max = 1180.dp).fillMaxSize()) {
                                Box(Modifier.width((usableWidth * 0.37f).coerceIn(255.dp, 370.dp)).fillMaxHeight()) {
                                    listing(1, short)
                                }
                                VerticalDivider()
                                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                                    Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { detail(short) }
                                }
                            }
                        }
                        hasSelection -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { detail(short) }
                        }
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = 880.dp).fillMaxSize()) { listing(gridColumns, short) }
                        }
                    }
                }
                if (useRail) {
                    Row(Modifier.fillMaxSize()) {
                        DestinationRail(destination, short, railWidth, navigate)
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) { body() }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { body() }
                        DestinationBar(destination, short, navigate)
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneTitle(label: Int, short: Boolean) {
    Text(stringResource(label), style = if (short) MaterialTheme.typography.titleLarge
        else MaterialTheme.typography.headlineMedium)
}

@Composable
private fun DestinationBar(selected: Destination, short: Boolean, navigate: (Destination) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().selectableGroup().padding(vertical = if (short) 1.dp else 4.dp)) {
            Destination.entries.forEach { destination ->
                DestinationItem(destination, destination == selected, short, { navigate(destination) },
                    Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DestinationRail(
    selected: Destination, short: Boolean, width: Dp, navigate: (Destination) -> Unit,
) {
    Surface(Modifier.width(width).fillMaxHeight(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxSize().selectableGroup().verticalScroll(rememberScrollState())
            .padding(vertical = if (short) 2.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (short) 1.dp else 8.dp)) {
            Destination.entries.forEach { destination ->
                DestinationItem(destination, destination == selected, short, { navigate(destination) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun DestinationItem(destination: Destination, selected: Boolean, short: Boolean,
    onClick: () -> Unit, modifier: Modifier) {
    Column(modifier.heightIn(min = 48.dp).selectable(selected, role = Role.Tab, onClick = onClick)
        .padding(horizontal = 2.dp, vertical = if (short) 2.dp else 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Surface(shape = MaterialTheme.shapes.extraLarge,
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
            Icon(painterResource(destination.icon), contentDescription = null,
                modifier = Modifier.padding(horizontal = if (short) 9.dp else 14.dp, vertical = 3.dp)
                    .size(if (short) 19.dp else 22.dp),
                tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(stringResource(destination.label), style = if (short) MaterialTheme.typography.labelSmall
            else MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
private fun Detail(row: Capture, model: CaptureModel, state: InboxState, short: Boolean, back: () -> Unit, confirm: () -> Unit) {
    val busy = state.busy
    var title by rememberSaveable(row.id) { mutableStateOf(row.title) }
    var note by rememberSaveable(row.id) { mutableStateOf(row.note) }
    val saveOriginal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) row.asset?.let { model.saveOriginal(uri, it) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = if (short) 4.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (short) 5.dp else 10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.Center) {
            TextButton(onClick = back) { Text(stringResource(R.string.back)) }
            Box(Modifier.padding(top = if (short) 10.dp else 7.dp)) { PaneTitle(R.string.detail, short) }
        }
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
