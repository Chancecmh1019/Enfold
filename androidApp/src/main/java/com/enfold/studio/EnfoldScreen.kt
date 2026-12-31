package com.enfold.studio

import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import com.enfold.studio.design.*
import android.os.Build
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.ui.text.style.TextOverflow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CancellationException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import androidx.window.core.layout.computeWindowSizeClass
import androidx.window.layout.FoldingFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

private enum class Destination(val label: Int, val icon: Int) {
    Inbox(R.string.inbox, R.drawable.ic_nav_inbox),
    Collections(R.string.collections, R.drawable.ic_nav_collections),
    Trash(R.string.trash, R.drawable.ic_nav_trash),
    Settings(R.string.settings, R.drawable.ic_nav_settings),
}

private val PrimaryDestinations = listOf(Destination.Inbox, Destination.Collections, Destination.Settings)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EnfoldScreen(
    model: CaptureModel, fold: FoldingFeature?, onTakePhoto: () -> Unit, onShare: (Capture) -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember(context) { appearancePreferences(context) }
    var dynamic by remember { mutableStateOf(preferences.getBoolean(DYNAMIC_COLOR, false)) }
    var glass by remember { mutableStateOf(preferences.getBoolean(ADAPTIVE_GLASS, false)) }
    EnfoldTheme(dynamic) {
        val state by model.state.collectAsState()
        val snackbar = remember { SnackbarHostState() }
        val copiedMessage = stringResource(R.string.copied_text)
        val scope = rememberCoroutineScope()
        FocusDigest(state, snackbar)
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
        val homeScroll = rememberLazyStaggeredGridState()
        val inboxScroll = rememberLazyStaggeredGridState()
        val trashScroll = rememberLazyStaggeredGridState()
        val timelineScroll = rememberLazyStaggeredGridState()
        val collectionScroll = rememberLazyStaggeredGridState()
        val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
        val dayStyle = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale) }
        val zone = ZoneId.systemDefault()
        var searching by rememberSaveable { mutableStateOf(false) }
        var addingMembership by rememberSaveable { mutableStateOf<String?>(null) }
        var timeline by rememberSaveable { mutableStateOf(false) }
        var collectionId by rememberSaveable { mutableStateOf<String?>(null) }
        var collectionCaptureId by rememberSaveable { mutableStateOf<String?>(null) }
        var collectionDetail by rememberSaveable { mutableStateOf(false) }
        var collectionEditor by rememberSaveable { mutableStateOf<String?>(null) }
        var deletingCollection by rememberSaveable { mutableStateOf(false) }
        var pickingMembers by rememberSaveable { mutableStateOf(false) }
        var exportChoice by remember { mutableStateOf<BackupScope?>(null) }
        var encryptedScope by remember { mutableStateOf<BackupScope?>(null) }
        var comparing by rememberSaveable { mutableStateOf(false) }
        var selectingExport by rememberSaveable { mutableStateOf(false) }
        var exportIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
        fun endSelection() {
            comparing = false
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
        var voice by rememberSaveable { mutableStateOf(false) }
        var adding by rememberSaveable { mutableStateOf(false) }
        var confirming by rememberSaveable { mutableStateOf(false) }
        var center by rememberSaveable { mutableStateOf(false) }
        var queue by rememberSaveable { mutableStateOf(false) }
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
        val detailRow = currentRow ?: lastSelectedRow
        val selectedRow = if (detailOpen) detailRow else null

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
        fun beginSearch() {
            closeDetail()
            searching = true
            searchFocus = true
        }
        fun closeSearch() {
            searching = false
            searchFocus = false
            timeline = false
            inboxFilter = CaptureFilter.All
            model.query("")
        }
        fun startSelection(id: String?) {
            closeDetail()
            selectingExport = true
            exportIds = if (id == null) arrayListOf() else arrayListOf(id)
        }
        fun navigate(next: Destination) {
            selected?.let(model::flushDetailEdit)
            confirming = false
            if (next != destination) {
                privacy = false
                endSelection()
                if (destination == Destination.Inbox) closeSearch()
                if (next == Destination.Trash || destination == Destination.Trash) model.query("")
            }
            if (next != destination && (inCollections || next == Destination.Collections)) model.query("")
            destination = next
            model.showTrash(next == Destination.Trash)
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
        BackHandler(selectingExport || destination != Destination.Inbox || detailOpen || searching) {
            when {
                privacy -> privacy = false
                selectingExport -> endSelection()
                detailOpen -> closeDetail()
                inCollections && collection != null -> closeCollection()
                inTrash -> navigate(Destination.Settings)
                searching && destination == Destination.Inbox -> closeSearch()
                else -> navigate(Destination.Inbox)
            }
        }
        val listing: @Composable (Int, Boolean, Boolean) -> Unit = listing@{ columns, short, showBrand ->
            if (destination == Destination.Inbox && !searching && !selectingExport) {
                EditorialHome(matching, model, homeScroll, short, state.busy,
                    selectedRow?.id, ::select, ::startSelection, ::beginSearch, { adding = true })
                return@listing
            }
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
                                Button(onClick = { collectionEditor = "" }, enabled = !state.busy) {
                                    Text(stringResource(R.string.new_collection))
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    WallIconAction(R.drawable.ic_wall_back, R.string.back, ::closeCollection)
                                    Text(collection.name, Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { pickingMembers = true }, enabled = !state.busy) {
                                        Text(stringResource(R.string.add_captures))
                                    }
                                    Box {
                                        var menu by remember { mutableStateOf(false) }
                                        WallIconAction(R.drawable.ic_wall_more, R.string.more, { menu = true })
                                        DropdownMenu(menu, { menu = false }) {
                                            DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, enabled = !state.busy,
                                                onClick = { menu = false; collectionEditor = collection.id })
                                            DropdownMenuItem(text = { Text(stringResource(R.string.export_collection)) }, enabled = !state.busy,
                                                onClick = { menu = false; exportChoice = BackupScope.Collection(collection.id) })
                                            DropdownMenuItem(text = { Text(stringResource(R.string.delete_collection), color = MaterialTheme.colorScheme.error) },
                                                enabled = !state.busy, onClick = { menu = false; deletingCollection = true })
                                        }
                                    }
                                }
                            }
                        } else {
                            if (inTrash || searching) Row(verticalAlignment = Alignment.CenterVertically) {
                                WallIconAction(R.drawable.ic_wall_back, R.string.back,
                                    { if (inTrash) navigate(Destination.Settings) else closeSearch() })
                                PaneTitle(if (inTrash) R.string.trash else R.string.editorial_search, short)
                            } else if (showBrand && !short) PaneTitle(R.string.inbox, short)
                            if (inTrash || searching) {
                                SearchPill(state.query, model::query, Modifier.focusRequester(requester))
                                WallFilters(filter, filter == CaptureFilter.File || visibleRows.any(CaptureFilter.File::accepts)) {
                                    if (inTrash) trashFilter = it else inboxFilter = it
                                }
                            }
                            if (!inTrash) {
                                if (selectingExport) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = exportIds.isNotEmpty() && !state.busy, onClick = {
                                        exportChoice = BackupScope.Items(exportIds.toSet())
                                    }) { Text(stringResource(R.string.export_selected_count, exportIds.size)) }
                                    WallAction(R.string.compare, { comparing = true },
                                        exportIds.size in 1..50 && !state.busy)
                                    TextButton(onClick = ::endSelection) { Text(stringResource(R.string.cancel)) }
                                } else FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = !timeline, onClick = { timeline = false }, label = { Text(stringResource(R.string.cards)) })
                                    FilterChip(selected = timeline, onClick = { timeline = true }, label = { Text(stringResource(R.string.timeline)) })
                                    Box {
                                        var searchMenu by remember { mutableStateOf(false) }
                                        WallIconAction(R.drawable.ic_wall_more, R.string.more, { searchMenu = true })
                                        DropdownMenu(searchMenu, { searchMenu = false }) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.select_for_export)) },
                                                enabled = matching.isNotEmpty() && !state.busy,
                                                onClick = { searchMenu = false; startSelection(null) },
                                            )
                                        }
                                    }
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
                                val tone = MaterialTheme.colorScheme.let { listOf(it.primaryContainer to it.onPrimaryContainer,
                                    it.tertiaryContainer to it.onTertiaryContainer,
                                    it.secondaryContainer to it.onSecondaryContainer)[Math.floorMod(entry.id.hashCode(), 3)] }
                                Surface(Modifier.fillMaxWidth().height(104.dp), shape = EnfoldDesign.card,
                                    color = tone.first, contentColor = tone.second) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(painterResource(R.drawable.ic_nav_collections), null, Modifier.size(40.dp))
                                    }
                                }
                                Text(entry.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(stringResource(R.string.members_count, state.library.items.count { link ->
                                        link.collectionId == entry.id && visibleRows.any { it.id == link.captureId }
                                    }), style = MaterialTheme.typography.bodyMedium)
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
                                selecting = selectingExport, query = state.query, onClick = {
                                    if (selectingExport) toggleExport(row.id) else select(row.id)
                                })
                        }
                    } else items(matching, key = { it.id }, contentType = { it.kind }) { row ->
                        CaptureCard(row, model,
                                if (selectingExport) row.id in exportIds else selectedRow?.id == row.id,
                                selecting = selectingExport, query = state.query, onClick = {
                                    if (selectingExport) toggleExport(row.id) else select(row.id)
                                })
                    }
                }
            }
        }
        val detail: @Composable (Boolean) -> Unit = { short ->
            if (detailRow != null) {
                paneState.SaveableStateProvider("detail/$inTrash/${detailRow.id}") {
                    Detail(detailRow, model, state, short, ::closeDetail, { confirming = true }, onShare,
                        export = { exportChoice = BackupScope.Items(setOf(detailRow.id)) },
                        removeFromCollection = collection?.takeIf { inCollections }?.let { current ->
                            {
                                closeDetail()
                                model.setCollectionItem(current.id, detailRow.id, false)
                            }
                        },
                        copied = {
                            if (Build.VERSION.SDK_INT < 33) scope.launch {
                                snackbar.showSnackbar(copiedMessage, duration = SnackbarDuration.Short)
                            }
                        },
                        addToCollection = if (!detailRow.trashed) ({ addingMembership = detailRow.id }) else null,
                    )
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
                            Row(Modifier.fillMaxWidth().toggleable(value = glass, enabled = Build.VERSION.SDK_INT >= 31,
                                role = Role.Switch, onValueChange = {
                                    glass = it
                                    preferences.edit().putBoolean(ADAPTIVE_GLASS, it).apply()
                                }).padding(vertical = EnfoldDesign.small), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).padding(end = EnfoldDesign.small)) {
                                    Text(stringResource(R.string.adaptive_glass))
                                    Text(stringResource(if (Build.VERSION.SDK_INT >= 31)
                                        R.string.adaptive_glass_desc else R.string.adaptive_glass_unavailable),
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                Switch(checked = glass, enabled = Build.VERSION.SDK_INT >= 31, onCheckedChange = null)
                            }
                        }
                    }
                    OutlinedButton(onClick = { navigate(Destination.Trash) }) {
                        Icon(painterResource(R.drawable.ic_nav_trash), contentDescription = null,
                            modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.trash))
                    }
                    SettingsGroup(R.string.settings_processing, R.string.settings_processing_summary, R.drawable.ic_editorial_document) {
                        WallAction(R.string.review_source, { center = true })
                        WallAction(R.string.queue, { queue = true })
                        WallAction(R.string.ocr_all, model::recognizeAll, !state.busy)
                        ModelPanel()
                    }
                    SettingsGroup(R.string.settings_library, R.string.settings_library_summary, R.drawable.ic_nav_collections) {
                        ReadablePanel(model, state.busy)
                        FocusRules(state.rows)
                        if (captureWidgetPinSupported(context)) WallAction(R.string.add_capture_widget, {
                            if (!requestCaptureWidgetPin(context)) model.platformFailure(R.string.widget_pin_unavailable)
                        })
                        StoragePanel(model, state.rows, state.busy)
                    }
                    SettingsGroup(R.string.settings_privacy_connections, R.string.settings_privacy_summary, R.drawable.ic_nav_settings) {
                        Connections(model)
                        TextButton(onClick = { privacy = !privacy }) { Text(stringResource(R.string.privacy_policy)) }
                        if (privacy) PolicyText()
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed || adding || state.writing || privacy || confirming) {
                false
            } else when (event.key) {
                Key.F -> {
                    if (destination == Destination.Trash) {
                        closeDetail()
                        searchFocus = true
                    } else {
                        if (destination != Destination.Inbox) { navigate(Destination.Inbox); inboxDetail = false }
                        beginSearch()
                    }
                    true
                }
                Key.N -> if (!state.busy && destination == Destination.Inbox) { model.openDraft(); true } else false
                else -> false
            }
        }) {
            val panes: @Composable () -> Unit = {
                AdaptivePanes(fold, destination, ::navigate, selectedRow != null, listing, detail, settings,
                    add = { adding = true }, addEnabled = !state.busy, snackbar = snackbar, captureId = selected,
                    closeDetail = ::closeDetail, sharedScene = !searching && !selectingExport,
                    glass = glass,
                    canPredict = !adding && !state.writing && !privacy && !confirming && addingMembership == null)
            }
            panes()
        }
        if (comparing) Comparison(visibleRows.filter { it.id in exportIds }, model, { comparing = false }) {
            endSelection()
            select(it)
        }
        if (center) ScrollDialog(stringResource(R.string.review_source), { center = false }) {
            val rows = state.rows.filter { !it.excluded && !it.trashed && it.review != "{}" }
                .sortedByDescending { reviewData(it.review).optBoolean("pin") }
            if (rows.isEmpty()) Text(stringResource(R.string.memory_empty))
            for (item in rows) {
                val data = reviewData(item.review)
                TextButton(onClick = {
                    center = false
                    navigate(Destination.Inbox)
                    select(item.id)
                }) {
                    Text(item.title.ifBlank { stringResource(R.string.untitled) } + " · " + data.optString("date"))
                }
                ReviewPanel(item, model, state)
            }
            WallAction(R.string.close, { center = false })
        }
        if (queue) ScrollDialog(stringResource(R.string.queue), { queue = false }) {
            val tasks = state.rows.filter { !it.trashed && !it.excluded && it.canRecognize() && it.ocrState != "done" }
            Text(stringResource(R.string.queue_hint, tasks.count { it.ocrState == "queued" }))
            tasks.forEach { task ->
                Text(task.title.ifBlank { stringResource(R.string.untitled) }, fontWeight = FontWeight.Bold)
                Text(stringResource(when (task.ocrState) {
                    "queued" -> R.string.ocr_pending
                    "cancelled" -> R.string.ocr_cancelled
                    "failed" -> R.string.ocr_failed
                    else -> R.string.ocr_idle
                }))
                if (task.ocrState == "queued") WallAction(R.string.ocr_cancel, { model.cancelOcr(task.id) }, !state.busy)
                else WallAction(R.string.ocr_retry, { model.queueOcr(task.id) }, !state.busy)
            }
            WallAction(R.string.close, { queue = false })
        }
        if (voice) Recording(model) { voice = false }
        if (adding) {
            key("capture") {
                ModalBottomSheet(
                    onDismissRequest = { adding = false }, shape = EnfoldDesign.sheet,
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MaterialTheme.colorScheme.background, sheetMaxWidth = ReferenceChrome.sheetWidth,
                ) {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Editorial.edge)) {
                        val single = maxWidth < 300.dp
                        Column(Modifier.fillMaxWidth().imePadding().padding(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.capture_wall), style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { heading() })
                            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val text: () -> Unit = { adding = false; model.openDraft() }
                                val photo: () -> Unit = {
                                    adding = false
                                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                val file: () -> Unit = { adding = false; files.launch(arrayOf("*/*")) }
                                val camera: () -> Unit = { adding = false; onTakePhoto() }
                                if (single) {
                                    AddTile(R.string.text_or_link, R.string.capture_text_desc, Modifier.fillMaxWidth(), text)
                                    AddTile(R.string.capture_photo, R.string.capture_photo_desc, Modifier.fillMaxWidth(), photo)
                                    AddTile(R.string.capture_file, R.string.capture_file_desc, Modifier.fillMaxWidth(), file)
                                    AddTile(R.string.take_photo, R.string.take_photo_desc, Modifier.fillMaxWidth(), camera)
                                } else {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AddTile(R.string.text_or_link, R.string.capture_text_desc, Modifier.weight(1f), text)
                                        AddTile(R.string.capture_photo, R.string.capture_photo_desc, Modifier.weight(1f), photo)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AddTile(R.string.capture_file, R.string.capture_file_desc, Modifier.weight(1f), file)
                                        AddTile(R.string.take_photo, R.string.take_photo_desc, Modifier.weight(1f), camera)
                                    }
                                }
                                AddTile(R.string.voice, R.string.voice_desc, Modifier.fillMaxWidth()) {
                                    adding = false
                                    voice = true
                                }
                            }
                        }
                    }
                }
            }
        }
        addingMembership?.let { captureId ->
            ScrollDialog(stringResource(R.string.collections), { addingMembership = null }) {
                if (state.library.collections.isEmpty()) Text(stringResource(R.string.no_collections))
                state.library.collections.forEach { entry ->
                    val included = state.library.items.any { it.collectionId == entry.id && it.captureId == captureId }
                    OutlinedButton(
                        enabled = !included && !state.busy,
                        onClick = { model.setCollectionItem(entry.id, captureId, true); addingMembership = null },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(entry.name) }
                }
                TextButton(onClick = { addingMembership = null }) { Text(stringResource(R.string.cancel)) }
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
                    Button(colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError), onClick = {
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
                    Button(colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError), onClick = {
                        confirming = false
                        closeDetail()
                        paneState.removeState("detail/$inTrash/${selectedRow.id}")
                        model.delete(selectedRow.id)
                    }) { Text(stringResource(R.string.delete_forever)) }
                    TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}

@Composable
private fun PolicyText() {
    val context = LocalContext.current
    val policy by produceState<String?>(null, context) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("privacy.md").bufferedReader().use { it.readText() } }.getOrElse { "" }
        }
    }
    when (val content = policy) {
        null -> CircularProgressIndicator()
        "" -> Text(stringResource(R.string.operation_error))
        else -> SelectionContainer { Text(content.lineSequence().joinToString("\n") { it.trimStart('#').trimStart() }) }
    }
}

@Composable
private fun AdaptivePanes(
    fold: FoldingFeature?, destination: Destination, navigate: (Destination) -> Unit,
    hasSelection: Boolean, rawListing: @Composable (Int, Boolean, Boolean) -> Unit,
    detail: @Composable (Boolean) -> Unit, rawSettings: @Composable (Boolean) -> Unit,
    add: () -> Unit, addEnabled: Boolean, snackbar: SnackbarHostState, captureId: String?,
    closeDetail: () -> Unit, sharedScene: Boolean, canPredict: Boolean, glass: Boolean,
) {
    val order = if (destination == Destination.Trash) PrimaryDestinations.size else PrimaryDestinations.indexOf(destination)
    var previous by remember { mutableStateOf(order) }
    val enter = remember { Animatable(0f) }
    LaunchedEffect(order) {
        if (order != previous) {
            val from = if (order > previous) 1f else -1f
            previous = order
            enter.snapTo(from)
            enter.animateTo(0f, spring(dampingRatio = .82f, stiffness = 380f))
        }
    }
    val move = Modifier.graphicsLayer {
        translationX = enter.value * size.width * .18f
        alpha = 1f - kotlin.math.abs(enter.value).coerceAtMost(1f) * .8f
    }
    val listing: @Composable (Int, Boolean, Boolean) -> Unit = { columns, short, brand ->
        Box(move, propagateMinConstraints = true) { rawListing(columns, short, brand) }
    }
    val settings: @Composable (Boolean) -> Unit = { short -> Box(move, propagateMinConstraints = true) { rawSettings(short) } }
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
                val gridColumns = (usableWidth.value.toInt() / if (density.fontScale > 1.6f) 300 else 170).coerceIn(if (density.fontScale > 1.6f) 1 else 2, 6)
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
                                    listing((wallWidth.value.toInt() / if (density.fontScale > 1.6f) 300 else 170).coerceIn(1, 6), short, false)
                                }
                                Surface(Modifier.width(detailWidth).fillMaxHeight(),
                                    color = MaterialTheme.colorScheme.surfaceContainer) { detail(short) }
                            }
                        }
                        destination == Destination.Inbox && sharedScene && !listDetail -> {
                            CapturePageScene(hasSelection, captureId, canPredict, closeDetail,
                                home = { listing(gridColumns, short, !useRail) }, detail = { detail(short) })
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
                    val tier = glassTier(glass && destination == Destination.Inbox && sharedScene &&
                        !vertical && !horizontal)
                    if (tier != GlassTier.Flat) {
                        var barHeight by remember { mutableIntStateOf(0) }
                        val bottom = if (hasSelection) 0.dp else with(density) { barHeight.toDp() }
                        val background = MaterialTheme.colorScheme.background
                        GlassScene(tier, backdrop = {
                            Box(Modifier.fillMaxSize().background(background)) {
                                CompositionLocalProvider(LocalFloatingChromeInset provides bottom) { body() }
                            }
                        }) {
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)
                                .padding(start = EnfoldDesign.large, end = EnfoldDesign.large, bottom = bottom))
                            if (!hasSelection) DestinationBar(destination, navigate, add, addEnabled,
                                modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { barHeight = it.height },
                                glass = true)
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
}

@Composable
private fun PaneTitle(label: Int, short: Boolean) {
    Text(stringResource(label), Modifier.padding(start = 4.dp),
        style = if (short) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold)
}

@Composable
private fun DestinationBar(selected: Destination, navigate: (Destination) -> Unit, add: () -> Unit, enabled: Boolean,
    modifier: Modifier = Modifier, glass: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val movement by animateFloatAsState(if (glass && pressed) 1f else 0f, ReferenceMotion.glass(), label = "Chrome press")
    var point by remember { mutableStateOf(Offset.Unspecified) }
    var pull by remember { mutableStateOf(Offset.Zero) }
    val trace = if (!glass) Modifier else Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            var touch: androidx.compose.ui.input.pointer.PointerId? = null
            var start = Offset.Zero
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val tracked = event.changes.firstOrNull { it.id == touch }
                if (tracked != null && tracked.pressed) {
                    point = tracked.position
                    pull = tracked.position - start
                } else if (touch != null) {
                    touch = null
                    pull = Offset.Zero
                } else {
                    val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                    if (down != null) {
                        touch = down.id
                        start = down.position
                        point = start
                    }
                }
            }
        }
    }
    Row(modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }
        .padding(horizontal = Editorial.edge, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(Modifier.weight(1f).then(trace).graphicsLayer {
            val smallest = minOf(size.width, size.height)
            val swell = (smallest * 0.10f).coerceIn(2.dp.toPx(), 5.dp.toPx()) * movement
            if (smallest > 0f) {
                val x = (pull.x / 40.dp.toPx()).coerceIn(-1f, 1f)
                val y = (pull.y / 40.dp.toPx()).coerceIn(-1f, 1f)
                val bias = movement.coerceAtLeast(0f)
                scaleX = 1f + swell / size.width + (kotlin.math.abs(x) * .05f - kotlin.math.abs(y) * .025f) * bias
                scaleY = 1f + swell / size.height + (kotlin.math.abs(y) * .05f - kotlin.math.abs(x) * .025f) * bias
                translationX = x * 3.dp.toPx() * bias
                translationY = y * 3.dp.toPx() * bias
            }
        }, shape = EnfoldDesign.pill,
            color = if (glass) Color.Transparent else colors.surface,
            shadowElevation = if (glass) 0.dp else 2.dp) {
            val material = if (glass) Modifier.enfoldGlass(colors.surface, colors.outline, { movement }, { point }) else Modifier
            val count = PrimaryDestinations.size
            val index = PrimaryDestinations.indexOfFirst {
                it == selected || (selected == Destination.Trash && it == Destination.Settings)
            }.coerceAtLeast(0)
            var drag by remember { mutableStateOf<Float?>(null) }
            val position by animateFloatAsState(drag ?: index.toFloat(),
                if (drag != null) snap() else spring(dampingRatio = .62f, stiffness = 420f), label = "Tab indicator")
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val haptics = LocalHapticFeedback.current
            val go by rememberUpdatedState(navigate)
            val indicator = colors.primaryContainer
            Row(material.selectableGroup().padding(6.dp)
                .pointerInput(rtl, count) {
                    fun slot(x: Float) = ((if (rtl) size.width - x else x) / (size.width.toFloat() / count) - .5f)
                        .coerceIn(0f, count - 1f)
                    detectHorizontalDragGestures(
                        onDragStart = { drag = slot(it.x) },
                        onDragEnd = { drag?.let { go(PrimaryDestinations[Math.round(it)]) }; drag = null },
                        onDragCancel = { drag = null },
                    ) { change, _ ->
                        change.consume()
                        val next = slot(change.position.x)
                        if (Math.round(next) != Math.round(drag ?: next)) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        drag = next
                    }
                }
                .drawBehind {
                    val cell = size.width / count
                    val stretch = kotlin.math.abs((drag ?: index.toFloat()) - position).coerceAtMost(1f)
                    val width = cell * (1f + stretch * .35f)
                    val start = cell * position - (width - cell) / 2f
                    drawRoundRect(indicator, Offset(if (rtl) size.width - start - width else start, 0f),
                        Size(width, size.height), CornerRadius(size.height / 2f))
                }) {
                PrimaryDestinations.forEach { destination ->
                    val active = destination == selected ||
                        (selected == Destination.Trash && destination == Destination.Settings)
                    val anchor = if (active) Modifier.testTag(if (glass) "enfold-chrome-glass" else "enfold-chrome-flat")
                        else Modifier
                    DestinationItem(destination, active, { navigate(destination) }, Modifier.weight(1f).then(anchor), touches, filled = false)
                }
            }
        }
        AddButton(60.dp, add, enabled)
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
        AddButton(if (short) 48.dp else 56.dp, add, enabled)
        PrimaryDestinations.forEach { destination ->
            DestinationItem(destination, destination == selected || (selected == Destination.Trash && destination == Destination.Settings), { navigate(destination) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DestinationItem(destination: Destination, selected: Boolean, onClick: () -> Unit, modifier: Modifier,
    interactions: MutableInteractionSource? = null, filled: Boolean = true) {
    val pop by animateFloatAsState(if (selected) 1.14f else 1f, spring(dampingRatio = .45f, stiffness = 500f), label = "Tab icon")
    val scheme = MaterialTheme.colorScheme
    val action = if (interactions == null) Modifier.selectable(selected, role = Role.Tab, onClick = onClick)
        else Modifier.selectable(selected, interactionSource = interactions, indication = ripple(),
            role = Role.Tab, onClick = onClick)
    Surface(modifier.clip(EnfoldDesign.pill).then(action),
        shape = EnfoldDesign.pill, color = if (selected && filled) scheme.primaryContainer else Color.Transparent,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant) {
        Column(Modifier.heightIn(min = 48.dp).padding(horizontal = 2.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(destination.icon), contentDescription = null, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = pop; scaleY = pop })
            Text(stringResource(destination.label), style = navigationCaption(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun AddButton(size: Dp, add: () -> Unit, enabled: Boolean) {
    val label = stringResource(R.string.capture_wall)
    EnfoldTooltip(label) {
        Surface(modifier = Modifier.size(size).semantics { contentDescription = label }
            .enfoldPress(23.dp, enabled = enabled, restShape = Editorial.addShape, onClick = add),
            shape = Editorial.addShape, color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary, shadowElevation = 5.dp) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_wall_add), contentDescription = null, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun AddTile(title: Int, desc: Int, modifier: Modifier, onClick: () -> Unit) {
    val secondary = title == R.string.capture_import
    val icon = when (title) {
        R.string.voice -> R.drawable.ic_mic
        R.string.capture_photo -> R.drawable.ic_photo
        R.string.take_photo -> R.drawable.ic_take_photo
        R.string.capture_file -> R.drawable.ic_editorial_document
        R.string.capture_import -> R.drawable.ic_restore
        else -> R.drawable.ic_widget_text
    }
    val label = stringResource(desc)
    Surface(modifier.enfoldPress(20.dp, onClick = onClick), shape = EnfoldDesign.card,
        color = if (secondary) Color.Transparent else MaterialTheme.colorScheme.surface) {
        if (secondary) {
            Row(Modifier.heightIn(min = 56.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(icon), null, Modifier.size(24.dp))
                Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Icon(painterResource(R.drawable.ic_editorial_forward), null, Modifier.size(24.dp))
            }
        } else Column(Modifier.heightIn(min = 108.dp).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), label, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScrollDialog(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        // A refused dismissal keeps this composed, so bring the sheet back.
        onDismissRequest = { dismiss(); scope.launch { sheet.show() } },
        sheetState = sheet, shape = EnfoldDesign.sheet,
    ) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            content()
        }
    }
}

@Composable
private fun ReadablePanel(model: CaptureModel, busy: Boolean) {
    Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.read_hint))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Readable.entries.forEach { format ->
                    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri ->
                        if (uri != null) model.readable(uri, format)
                    }
                    TextButton(enabled = !busy, onClick = {
                        model.flushDetailEdits()
                        picker.launch("Enfold-" + format.name + "." + format.suffix)
                    }) { Text(stringResource(format.label)) }
                }
            }
        }
    }
}
