package com.enfold.studio

import android.os.Build
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.ui.text.style.TextOverflow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Destination(val label: Int, val icon: Int) {
    Inbox(R.string.inbox, R.drawable.ic_nav_inbox),
    Collections(R.string.collections, R.drawable.ic_nav_collections),
    Trash(R.string.trash, R.drawable.ic_nav_trash),
    Settings(R.string.settings, R.drawable.ic_nav_settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EnfoldScreen(
    model: CaptureModel, fold: FoldingFeature?, onTakePhoto: () -> Unit, onShare: (Capture) -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember(context) { appearancePreferences(context) }
    var dynamic by remember { mutableStateOf(preferences.getBoolean(DYNAMIC_COLOR, false)) }
    EnfoldTheme(dynamic) {
        val state by model.state.collectAsState()
        val snackbar = remember { SnackbarHostState() }
        val copiedMessage = stringResource(R.string.copied_text)
        val scope = rememberCoroutineScope()
        val statusText = when {
            (state.writing || state.encryptedImport != null) && state.error -> null
            state.status != null -> stringResource(state.status!!)
            state.importResult != null -> state.importResult!!.let { stringResource(R.string.imported_counts, it.imported, it.skipped) }
            state.ocrQueuedCount != null -> stringResource(R.string.ocr_queue_count, state.ocrQueuedCount!!)
            else -> null
        }
        LaunchedEffect(statusText) {
            if (statusText != null) {
                snackbar.showSnackbar(statusText, duration = if (state.error) SnackbarDuration.Long else SnackbarDuration.Short)
                model.dismissNotice(state)
            }
        }
        val paneState = rememberSaveableStateHolder()
        val inboxScroll = rememberLazyStaggeredGridState()
        val trashScroll = rememberLazyStaggeredGridState()
        val timelineScroll = rememberLazyStaggeredGridState()
        val collectionScroll = rememberLazyStaggeredGridState()
        val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
        val dayStyle = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale) }
        val zone = ZoneId.systemDefault()
        var timeline by rememberSaveable { mutableStateOf(false) }
        var collectionId by rememberSaveable { mutableStateOf<String?>(null) }
        var collectionCaptureId by rememberSaveable { mutableStateOf<String?>(null) }
        var collectionDetail by rememberSaveable { mutableStateOf(false) }
        var collectionEditor by rememberSaveable { mutableStateOf<String?>(null) }
        var deletingCollection by rememberSaveable { mutableStateOf(false) }
        var pickingMembers by rememberSaveable { mutableStateOf(false) }
        var exportChoice by remember { mutableStateOf<BackupScope?>(null) }
        var encryptedScope by remember { mutableStateOf<BackupScope?>(null) }
        var selectingExport by rememberSaveable { mutableStateOf(false) }
        var exportIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
        fun endSelection() {
            selectingExport = false
            exportIds = arrayListOf()
        }
        fun toggleExport(id: String) {
            exportIds = ArrayList(exportIds).apply { if (!remove(id)) add(id) }
        }
        var inboxFilter by rememberSaveable { mutableStateOf(CaptureFilter.All) }
        var trashFilter by rememberSaveable { mutableStateOf(CaptureFilter.All) }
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
        val inCollections = destination == Destination.Collections
        val collection = state.library.collections.firstOrNull { it.id == collectionId }
        val members = remember(state.library.items, collectionId) {
            state.library.items.filter { it.collectionId == collectionId }.mapTo(hashSetOf()) { it.captureId }
        }
        val selected = when {
            inTrash -> trashId
            inCollections -> collectionCaptureId
            destination == Destination.Inbox -> inboxId
            else -> null
        }
        val detailOpen = when {
            inTrash -> trashDetail
            inCollections -> collectionDetail
            destination == Destination.Inbox -> inboxDetail
            else -> false
        }
        val visibleRows = remember(state.rows, state.trash, inTrash) {
            if (state.trash == inTrash) state.rows.filter { it.trashed == inTrash } else emptyList()
        }
        val filter = if (inTrash) trashFilter else inboxFilter
        val matching = remember(visibleRows, filter, inCollections, members) {
            if (inCollections) visibleRows.filter { it.id in members } else visibleRows.filter(filter::accepts)
        }
        val grouped = remember(matching, zone, timeline, destination) {
            if (!timeline || destination != Destination.Inbox) emptyMap() else matching.groupBy { Instant.ofEpochMilli(it.created).atZone(zone).toLocalDate() }
        }
        var lastSelectedRow by remember(selected, destination) { mutableStateOf<Capture?>(null) }
        val currentRow = visibleRows.firstOrNull { it.id == selected }
        SideEffect { if (currentRow != null) lastSelectedRow = currentRow }
        val selectedRow = if (detailOpen) currentRow ?: lastSelectedRow else null

        fun closeDetail() {
            selected?.let(model::flushDetailEdit)
            when {
                inTrash -> trashDetail = false
                inCollections -> collectionDetail = false
                else -> inboxDetail = false
            }
        }
        fun select(id: String) {
            if (id != selected) selected?.let { model.flushDetailEdit(it) }
            if (inTrash) {
                trashId = id
                trashDetail = true
            } else if (inCollections) {
                collectionCaptureId = id
                collectionDetail = true
            } else {
                inboxId = id
                inboxDetail = true
            }
        }
        fun closeCollection() {
            closeDetail()
            collectionId = null
            collectionCaptureId = null
        }
        fun navigate(next: Destination) {
            selected?.let(model::flushDetailEdit)
            confirming = false
            if (next != destination) endSelection()
            if (next != destination && (inCollections || next == Destination.Collections)) model.query("")
            destination = next
            if (next != Destination.Settings) model.showTrash(next == Destination.Trash)
        }
        LaunchedEffect(destination) {
            if (destination != Destination.Settings && state.trash != inTrash) model.showTrash(inTrash)
            if (inCollections && state.query.isNotEmpty()) model.query("")
        }
        val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) {
            if (it.isNotEmpty()) model.files(it, "photo")
        }
        val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
            if (it.isNotEmpty()) model.files(it, "file")
        }
        val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
            model.finishExport(it, encrypted = false)
        }
        val encryptedExporter = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream"),
        ) { model.finishExport(it, encrypted = true) }
        fun exportPlain(scope: BackupScope) {
            model.flushDetailEdits()
            model.prepareExport(scope)
            exporter.launch("Enfold-backup.zip")
        }
        val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            if (it != null) model.inspectBackup(it)
        }
        BackHandler(selectingExport || destination != Destination.Inbox || detailOpen) {
            when {
                selectingExport -> endSelection()
                detailOpen -> closeDetail()
                inCollections && collection != null -> closeCollection()
                else -> navigate(Destination.Inbox)
            }
        }
        val listing: @Composable (Int, Boolean, Boolean) -> Unit = { columns, short, showBrand ->
            val groupedMode = destination == Destination.Inbox && timeline
            val scrollState = when {
                inTrash -> trashScroll
                inCollections -> collectionScroll
                groupedMode -> timelineScroll
                else -> inboxScroll
            }
            val requester = remember { FocusRequester() }
            LaunchedEffect(searchFocus, filter) {
                if (searchFocus) {
                    scrollState.scrollToItem(0)
                    withFrameNanos { }
                    runCatching { requester.requestFocus() }
                    searchFocus = false
                }
            }
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(if (groupedMode) 1 else columns),
                state = scrollState,
                contentPadding = PaddingValues(horizontal = EnfoldDesign.large, vertical = if (short) 4.dp else EnfoldDesign.section),
                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                verticalItemSpacing = EnfoldDesign.medium,
                modifier = Modifier.fillMaxSize(),
            ) {
                item("header", span = StaggeredGridItemSpan.FullLine) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (short) 4.dp else EnfoldDesign.medium)) {
                        if (inCollections) {
                            if (collection == null) {
                                PaneTitle(R.string.collections, short)
                                OutlinedButton(onClick = { collectionEditor = "" }, enabled = !state.busy) {
                                    Text(stringResource(R.string.new_collection))
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    WallIconAction(R.drawable.ic_wall_back, R.string.back, ::closeCollection)
                                    Text(collection.name, Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { pickingMembers = true }, enabled = !state.busy) {
                                        Text(stringResource(R.string.add_captures))
                                    }
                                    TextButton(onClick = { collectionEditor = collection.id }, enabled = !state.busy) {
                                        Text(stringResource(R.string.rename))
                                    }
                                    TextButton(onClick = { exportChoice = BackupScope.Collection(collection.id) }, enabled = !state.busy) {
                                        Text(stringResource(R.string.export_collection))
                                    }
                                    TextButton(onClick = { deletingCollection = true }, enabled = !state.busy) {
                                        Text(stringResource(R.string.delete_collection))
                                    }
                                }
                            }
                        } else {
                            if ((showBrand && !short) || inTrash) PaneTitle(if (inTrash) R.string.trash else R.string.app_name, short)
                            SearchPill(state.query, model::query, Modifier.focusRequester(requester))
                            WallFilters(filter, filter == CaptureFilter.File || visibleRows.any(CaptureFilter.File::accepts)) {
                                if (inTrash) trashFilter = it else inboxFilter = it
                            }
                            if (!inTrash) {
                                if (selectingExport) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = exportIds.isNotEmpty() && !state.busy, onClick = {
                                        exportChoice = BackupScope.Items(exportIds.toSet())
                                    }) { Text(stringResource(R.string.export_selected_count, exportIds.size)) }
                                    TextButton(onClick = ::endSelection) { Text(stringResource(R.string.cancel)) }
                                } else FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = !timeline, onClick = { timeline = false }, label = { Text(stringResource(R.string.cards)) })
                                    FilterChip(selected = timeline, onClick = { timeline = true }, label = { Text(stringResource(R.string.timeline)) })
                                    TextButton(enabled = matching.isNotEmpty() && !state.busy, onClick = {
                                        closeDetail()
                                        selectingExport = true
                                    }) { Text(stringResource(R.string.select_for_export)) }
                                }
                            }
                        }
                        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                if (inCollections && collection == null) {
                    if (state.library.collections.isEmpty() && !state.busy) {
                        item("empty", span = StaggeredGridItemSpan.FullLine) { WallEmpty(R.string.no_collections, null) }
                    }
                    items(state.library.collections, key = { "collection/" + it.id }) { entry ->
                        Surface(onClick = { collectionId = entry.id; collectionDetail = false; collectionCaptureId = null },
                            shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                                Icon(painterResource(R.drawable.ic_nav_collections), contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary)
                                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                } else {
                    if (matching.isEmpty() && !state.busy) {
                        item("empty", span = StaggeredGridItemSpan.FullLine) {
                            WallEmpty(
                                title = when {
                                    inCollections -> R.string.empty_collection
                                    filter != CaptureFilter.All && visibleRows.isNotEmpty() -> R.string.wall_no_filter_match
                                    state.query.isNotBlank() -> R.string.no_matches
                                    inTrash -> R.string.empty_trash
                                    else -> R.string.wall_empty_title
                                },
                                capture = if (!inTrash && !inCollections && visibleRows.isEmpty() && state.query.isBlank())
                                    ({ adding = true }) else null,
                            )
                        }
                    }
                    if (groupedMode) grouped.forEach { (day, rows) ->
                        item("day/$day", span = StaggeredGridItemSpan.FullLine) {
                            Text(dayStyle.format(day), style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 4.dp)
                                    .semantics { heading() })
                        }
                        items(rows, key = { it.id }, contentType = { it.kind }) { row ->
                            CaptureCard(row, model,
                                if (selectingExport) row.id in exportIds else selectedRow?.id == row.id,
                                selecting = selectingExport, onClick = {
                                    if (selectingExport) toggleExport(row.id) else select(row.id)
                                })
                        }
                    } else items(matching, key = { it.id }, contentType = { it.kind }) { row ->
                        CaptureCard(row, model,
                                if (selectingExport) row.id in exportIds else selectedRow?.id == row.id,
                                selecting = selectingExport, onClick = {
                                    if (selectingExport) toggleExport(row.id) else select(row.id)
                                })
                    }
                }
            }
        }
        val detail: @Composable (Boolean) -> Unit = { short ->
            if (selectedRow != null) {
                paneState.SaveableStateProvider("detail/$inTrash/${selectedRow.id}") {
                    Detail(selectedRow, model, state, short, ::closeDetail, { confirming = true }, onShare,
                        export = { exportChoice = BackupScope.Items(setOf(selectedRow.id)) },
                        removeFromCollection = collection?.takeIf { inCollections }?.let { current ->
                            {
                                closeDetail()
                                model.setCollectionItem(current.id, selectedRow.id, false)
                            }
                        }) {
                        if (Build.VERSION.SDK_INT < 33) scope.launch {
                            snackbar.showSnackbar(copiedMessage, duration = SnackbarDuration.Short)
                        }
                    }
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
                    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Surface(shape = EnfoldDesign.card,
                        color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.backups), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.backup_summary), style = MaterialTheme.typography.bodyMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { exportPlain(BackupScope.All) }, enabled = !state.busy) {
                                    Text(stringResource(R.string.export_zip))
                                }
                                OutlinedButton(onClick = { encryptedScope = BackupScope.All }, enabled = !state.busy) {
                                    Text(stringResource(R.string.export_encrypted))
                                }
                                OutlinedButton(onClick = { importer.launch(arrayOf("application/zip", "application/octet-stream")) },
                                    enabled = !state.busy) { Text(stringResource(R.string.import_zip)) }
                            }
                        }
                    }
                    Surface(shape = EnfoldDesign.card, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(EnfoldDesign.large)) {
                            Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleMedium)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).padding(end = EnfoldDesign.small)) {
                                    Text(stringResource(R.string.dynamic_color))
                                    Text(stringResource(if (Build.VERSION.SDK_INT >= 31)
                                        R.string.dynamic_color_desc else R.string.dynamic_color_unavailable),
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                Switch(checked = dynamic, enabled = Build.VERSION.SDK_INT >= 31,
                                    onCheckedChange = { dynamic = it; preferences.edit().putBoolean(DYNAMIC_COLOR, it).apply() })
                            }
                        }
                    }
                    StoragePanel(model, state.rows, state.busy)
                    if (captureWidgetPinSupported(context)) OutlinedButton(onClick = {
                        if (!requestCaptureWidgetPin(context)) model.platformFailure(R.string.widget_pin_unavailable)
                    }) { Text(stringResource(R.string.add_capture_widget)) }
                    OutlinedButton(enabled = !state.busy, onClick = model::recognizeAll) {
                        Text(stringResource(R.string.ocr_all))
                    }
                    OutlinedButton(onClick = { privacy = true }) { Text(stringResource(R.string.privacy_policy)) }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed || adding || state.writing || privacy || confirming) {
                false
            } else when (event.key) {
                Key.F -> {
                    if (destination == Destination.Settings || inCollections) { navigate(Destination.Inbox); inboxDetail = false }
                    else closeDetail()
                    searchFocus = true
                    true
                }
                Key.N -> if (!state.busy && destination == Destination.Inbox) { model.openDraft(); true } else false
                else -> false
            }
        }) {
            AdaptivePanes(fold, destination, ::navigate, selectedRow != null, listing, detail, settings,
                add = { adding = true }, addEnabled = !state.busy, snackbar = snackbar)
        }
        if (adding) {
            ModalBottomSheet(onDismissRequest = { adding = false }, shape = EnfoldDesign.sheet,
                containerColor = MaterialTheme.colorScheme.background, sheetMaxWidth = 540.dp) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(start = EnfoldDesign.large, end = EnfoldDesign.large, bottom = EnfoldDesign.section),
                    verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                    Text(stringResource(R.string.capture_wall), style = MaterialTheme.typography.titleLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                        AddTile(R.string.text_or_link, R.string.capture_text_desc, Modifier.weight(1f)) {
                            adding = false; model.openDraft()
                        }
                        AddTile(R.string.capture_photo, R.string.capture_photo_desc, Modifier.weight(1f)) {
                            adding = false
                            photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                        AddTile(R.string.capture_file, R.string.capture_file_desc, Modifier.weight(1f)) {
                            adding = false; files.launch(arrayOf("*/*"))
                        }
                        AddTile(R.string.take_photo, R.string.take_photo_desc, Modifier.weight(1f)) {
                            adding = false; onTakePhoto()
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                        AddTile(R.string.capture_import, R.string.capture_import_desc, Modifier.weight(1f)) {
                            adding = false; importer.launch(arrayOf("application/zip", "application/octet-stream"))
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        val editingCollection = collectionEditor
        if (editingCollection != null) {
            val editing = state.library.collections.firstOrNull { it.id == editingCollection }
            val isNew = editingCollection.isEmpty()
            var name by rememberSaveable(editingCollection) { mutableStateOf(editing?.name.orEmpty()) }
            ScrollDialog(stringResource(if (isNew) R.string.new_collection else R.string.rename), { collectionEditor = null }) {
                OutlinedTextField(name, { if (it.length <= MAX_COLLECTION_NAME) name = it },
                    label = { Text(stringResource(R.string.collection_name)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = name.isNotBlank() && (isNew || editing != null), onClick = {
                        if (isNew) model.createCollection(name) else model.renameCollection(editingCollection, name)
                        collectionEditor = null
                    }) { Text(stringResource(if (isNew) R.string.create else R.string.rename)) }
                    TextButton(onClick = { collectionEditor = null }) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
        if (deletingCollection && collection != null) {
            ScrollDialog(stringResource(R.string.delete_collection), { deletingCollection = false }) {
                Text(stringResource(R.string.delete_collection_note))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        deletingCollection = false
                        closeCollection()
                        model.deleteCollection(collection.id)
                    }) { Text(stringResource(R.string.delete_collection)) }
                    TextButton(onClick = { deletingCollection = false }) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
        if (pickingMembers && collection != null) {
            CollectionPicker(model, members, state.busy, { pickingMembers = false }) { row, checked ->
                model.setCollectionItem(collection.id, row.id, checked)
            }
        }
        exportChoice?.let { selection ->
            ScrollDialog(stringResource(R.string.export_scope), { exportChoice = null }) {
                Text(stringResource(when (selection) {
                    is BackupScope.Collection -> R.string.export_collection_summary
                    else -> R.string.export_items_summary
                }))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !state.busy, onClick = {
                        exportChoice = null
                        exportPlain(selection)
                        endSelection()
                    }) { Text(stringResource(R.string.export_zip)) }
                    OutlinedButton(enabled = !state.busy, onClick = {
                        exportChoice = null
                        encryptedScope = selection
                    }) { Text(stringResource(R.string.export_encrypted)) }
                    TextButton(onClick = { exportChoice = null }) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
        encryptedScope?.let { selection ->
            BackupPasswordDialog(exporting = true, busy = state.busy, failure = null,
                dismiss = { encryptedScope = null }) { password ->
                model.flushDetailEdits()
                model.prepareExport(selection, password)
                encryptedScope = null
                endSelection()
                encryptedExporter.launch("Enfold-backup.enfold")
            }
        }
        state.encryptedImport?.let { uri ->
            BackupPasswordDialog(exporting = false, busy = state.busy,
                failure = state.status?.takeIf { state.error }, dismiss = model::cancelEncryptedImport) {
                model.inspectBackup(uri, it)
            }
        }
        state.restorePreview?.let {
            RestorePreviewDialog(it, state.busy, model::cancelRestore, model::confirmRestore)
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
    hasSelection: Boolean, listing: @Composable (Int, Boolean, Boolean) -> Unit,
    detail: @Composable (Boolean) -> Unit, settings: @Composable (Boolean) -> Unit,
    add: () -> Unit, addEnabled: Boolean, snackbar: SnackbarHostState,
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
        val railWidth = if (short) 72.dp else 96.dp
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

        if (splitPanes && hasSelection) {
            Row(Modifier.offset(y = contentTop).height(contentHeight).fillMaxWidth()) {
                DestinationRail(destination, short, railWidth, navigate, add, addEnabled)
                Box(Modifier.width(splitStart - railWidth).fillMaxHeight(), contentAlignment = Alignment.TopEnd) {
                    Box(Modifier.widthIn(max = 740.dp).fillMaxSize()) {
                        listing(if (splitStart - railWidth >= 300.dp) 2 else 1, short, false)
                    }
                }
                if (splitEnd > splitStart) Spacer(Modifier.width(splitEnd - splitStart)) else VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                        detail(short)
                        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(EnfoldDesign.large))
                    }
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
                val useRail = (rail || short) && contentWidth >= railWidth + 240.dp
                val usableWidth = contentWidth - if (useRail) railWidth else 0.dp
                val listDetail = expanded && usableWidth >= 640.dp && destination != Destination.Settings
                val gridColumns = (usableWidth.value.toInt() / 185).coerceIn(2, 4)
                val body: @Composable () -> Unit = {
                    when {
                        destination == Destination.Settings ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                Box(Modifier.widthIn(max = 700.dp).fillMaxSize()) { settings(short) }
                            }
                        listDetail && hasSelection -> {
                            Row(Modifier.widthIn(max = 1440.dp).fillMaxSize()) {
                                val detailWidth = (usableWidth * 0.36f).coerceIn(300.dp, 440.dp)
                                val wallWidth = usableWidth - detailWidth
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    listing((wallWidth.value.toInt() / 200).coerceIn(2, 4), short, false)
                                }
                                Surface(Modifier.width(detailWidth).fillMaxHeight(),
                                    color = MaterialTheme.colorScheme.surfaceContainer) { detail(short) }
                            }
                        }
                        hasSelection -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { detail(short) }
                        }
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.fillMaxSize()) { listing(gridColumns, short, !useRail) }
                        }
                    }
                }
                if (useRail) {
                    Row(Modifier.fillMaxSize()) {
                        DestinationRail(destination, short, railWidth, navigate, add, addEnabled)
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                            body()
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(EnfoldDesign.large))
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            body()
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(horizontal = EnfoldDesign.large))
                        }
                        if (!hasSelection || destination == Destination.Settings) {
                            DestinationBar(destination, navigate, add, addEnabled)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneTitle(label: Int, short: Boolean) {
    Text(stringResource(label), Modifier.padding(start = 4.dp),
        style = if (short) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold)
}

@Composable
private fun DestinationBar(selected: Destination, navigate: (Destination) -> Unit, add: () -> Unit, enabled: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = EnfoldDesign.large, vertical = EnfoldDesign.small),
        horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        if (selected == Destination.Inbox) AddButton(60.dp, add, enabled)
        Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.pill,
            color = MaterialTheme.colorScheme.surface, shadowElevation = 5.dp) {
            Row(Modifier.selectableGroup().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Destination.entries.forEach { destination ->
                    DestinationItem(destination, destination == selected, { navigate(destination) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DestinationRail(
    selected: Destination, short: Boolean, width: Dp, navigate: (Destination) -> Unit,
    add: () -> Unit, enabled: Boolean,
) {
    Column(Modifier.width(width).fillMaxHeight().selectableGroup().verticalScroll(rememberScrollState())
        .padding(horizontal = 4.dp, vertical = if (short) EnfoldDesign.small else EnfoldDesign.section),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        if (selected == Destination.Inbox) AddButton(if (short) 48.dp else 56.dp, add, enabled)
        Destination.entries.forEach { destination ->
            DestinationItem(destination, destination == selected, { navigate(destination) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DestinationItem(destination: Destination, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier.clip(EnfoldDesign.pill).selectable(selected, role = Role.Tab, onClick = onClick),
        shape = EnfoldDesign.pill, color = if (selected) scheme.primary else scheme.secondaryContainer,
        contentColor = if (selected) scheme.onPrimary else scheme.onSecondaryContainer) {
        Column(Modifier.heightIn(min = 48.dp).padding(horizontal = 2.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(destination.icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(destination.label), style = MaterialTheme.typography.labelSmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun AddButton(size: Dp, add: () -> Unit, enabled: Boolean) {
    val label = stringResource(R.string.capture_wall)
    Surface(onClick = add, enabled = enabled, modifier = Modifier.size(size).semantics { contentDescription = label },
        shape = EnfoldDesign.card, color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary, shadowElevation = 5.dp) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_wall_add), contentDescription = null, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun AddTile(title: Int, desc: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = EnfoldDesign.card) {
        Column(Modifier.heightIn(min = 96.dp).padding(EnfoldDesign.large),
            verticalArrangement = Arrangement.Center) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(desc), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ScrollDialog(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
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
private fun CaptureMetadata(row: Capture) {
    val kind = stringResource(kindLabel(row))
    val source = stringResource(when (row.source) {
        "share" -> R.string.source_share
        "photo" -> R.string.choose_photo
        "camera" -> R.string.source_camera
        "file" -> R.string.choose_file
        else -> R.string.add_text
    })
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val date = remember(row.created, locale) { DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(row.created)) }
    Text(stringResource(R.string.metadata, kind, source, date), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Detail(
    row: Capture, model: CaptureModel, state: InboxState, short: Boolean,
    back: () -> Unit, confirm: () -> Unit, share: (Capture) -> Unit, export: () -> Unit,
    removeFromCollection: (() -> Unit)?, copied: () -> Unit,
) {
    val busy = state.busy
    var title by rememberSaveable(row.id) { mutableStateOf(row.title) }
    var note by rememberSaveable(row.id) { mutableStateOf(row.note) }
    var menu by remember { mutableStateOf(false) }
    var titleEditor by rememberSaveable(row.id) { mutableStateOf(false) }
    val attachment = row.asset?.let(model::asset)
    val previewable = attachment != null && row.canRecognize()
    val enter = remember(row.id) { Animatable(0f) }
    LaunchedEffect(row.id) { enter.animateTo(1f, tween(180)) }
    val saveOriginal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) row.asset?.let { model.saveOriginal(uri, it) }
    }
    fun edit(newTitle: String, newNote: String) {
        title = newTitle
        note = newNote
        model.edit(row.id, newTitle, newNote)
    }
    Column(Modifier.fillMaxSize().graphicsLayer {
        alpha = 0.83f + (enter.value * 0.17f)
        translationY = (1f - enter.value) * 8.dp.toPx()
    }.verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth()) {
            if (previewable && attachment != null) {
                EnfoldMediaPreview(attachment, row.kind, row.name, Modifier.fillMaxWidth().height(if (short) 208.dp else 330.dp),
                    large = true, contentScale = ContentScale.Fit)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = EnfoldDesign.large, vertical = EnfoldDesign.small),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                WallIconAction(R.drawable.ic_wall_back, R.string.back, back)
                Box {
                    WallIconAction(R.drawable.ic_wall_more, R.string.more, { menu = true })
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.detail_edit_title)) }, onClick = {
                            menu = false; titleEditor = true
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.share_capture)) }, enabled = !busy,
                            onClick = { menu = false; share(row) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.export_this_capture)) }, enabled = !busy,
                            onClick = { menu = false; export() })
                        if (removeFromCollection != null) DropdownMenuItem(
                            text = { Text(stringResource(R.string.remove_from_collection)) }, enabled = !busy,
                            onClick = { menu = false; removeFromCollection() },
                        )
                        if (row.asset != null) DropdownMenuItem(text = { Text(stringResource(R.string.save_original)) },
                            enabled = !busy, onClick = { menu = false; saveOriginal.launch(row.name ?: "attachment") })
                        if (row.trashed) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.restore)) }, enabled = !busy,
                                onClick = { menu = false; back(); model.restore(row.id) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.delete_forever)) }, enabled = !busy,
                                onClick = { menu = false; confirm() })
                        } else DropdownMenuItem(text = { Text(stringResource(R.string.move_to_trash)) }, enabled = !busy,
                            onClick = { menu = false; back(); model.trash(row.id) })
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = EnfoldDesign.large,
            vertical = if (short) EnfoldDesign.small else EnfoldDesign.section),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Text(title.ifBlank { stringResource(R.string.untitled) }, style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold)
            CaptureMetadata(row)
            if (row.text != null || (row.name != null && !previewable) || row.isTextAttachment()) {
                Surface(shape = EnfoldDesign.card, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        Text(stringResource(R.string.original), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                        row.text?.let { SelectionContainer { Text(it) } }
                        if (!row.isTextAttachment()) row.name?.let { Text(it) }
                        if (row.isTextAttachment() && attachment != null) TextAttachment(attachment)
                    }
                }
            }
            if (row.canRecognize()) Surface(shape = EnfoldDesign.card, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    OcrPanel(row, model, busy, copied)
                }
            }
            Surface(shape = EnfoldDesign.card, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(note, { if (it.length <= MAX_TEXT) edit(title, it) },
                    modifier = Modifier.fillMaxWidth(), shape = EnfoldDesign.card,
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.surface),
                    label = { Text(stringResource(R.string.note)) },
                    placeholder = { Text(stringResource(R.string.detail_note_hint)) }, minLines = 2)
            }
        }
    }
    if (titleEditor) ScrollDialog(stringResource(R.string.detail_edit_title), { titleEditor = false }) {
        OutlinedTextField(title, { if (it.length <= 255) edit(it, note) }, modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.title)) })
        WallAction(R.string.close, { model.flushDetailEdit(row.id); titleEditor = false })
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
private fun OcrPanel(row: Capture, model: CaptureModel, busy: Boolean, copied: () -> Unit) {
    var editing by rememberSaveable(row.id) { mutableStateOf(false) }
    var correction by rememberSaveable(row.id) { mutableStateOf("") }
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    Text(stringResource(R.string.ocr_heading), style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary)
    if (row.searchableOcr().isNullOrBlank() || row.ocrState != "done" || row.ocrCorrection != null) Text(stringResource(when (row.ocrState) {
        "queued" -> R.string.ocr_pending
        "cancelled" -> R.string.ocr_cancelled
        "failed" -> R.string.ocr_failed
        "done" -> if (row.searchableOcr().isNullOrEmpty()) R.string.ocr_empty else if (row.ocrCorrection != null)
            R.string.ocr_corrected else R.string.ocr_completed
        else -> R.string.ocr_idle
    }))
    if (row.ocrPartial) Text(stringResource(R.string.ocr_partial))
    if (editing) {
        OutlinedTextField(correction, {
            if (it.length <= MAX_OCR) {
                correction = it
                model.correctOcr(row.id, it)
            }
        }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
            label = { Text(stringResource(R.string.ocr_edit)) })
        WallAction(R.string.close, onClick = {
            model.flushDetailEdit(row.id)
            editing = false
        })
    } else {
        row.searchableOcr()?.takeIf(String::isNotEmpty)?.let { text ->
            androidx.compose.foundation.text.selection.SelectionContainer { Text(text) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.searchableOcr()?.takeIf { it.isNotBlank() }?.let { text ->
                val label = stringResource(R.string.ocr_heading)
                WallAction(R.string.copy_text, { clipboard.setPrimaryClip(ClipData.newPlainText(label, text)); copied() })
            }
            if (row.trashed) return@FlowRow
            if (row.ocrState == "queued") {
                TextButton(enabled = !busy, onClick = { model.cancelOcr(row.id) }) {
                    Text(stringResource(R.string.ocr_cancel))
                }
            } else {
                TextButton(enabled = !busy, onClick = { model.queueOcr(row.id) }) {
                    Text(stringResource(if (row.ocrState == "idle") R.string.ocr_run else R.string.ocr_retry))
                }
            }
            WallAction(R.string.ocr_edit, enabled = !busy, onClick = {
                correction = row.searchableOcr().orEmpty()
                editing = true
            })
        }
    }
}
