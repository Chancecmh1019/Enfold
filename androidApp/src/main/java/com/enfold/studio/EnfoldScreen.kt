package com.enfold.studio

import android.net.Uri

import com.enfold.studio.design.*
import android.os.Build
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.ui.text.style.TextOverflow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.LayoutDirection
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

private enum class SettingsCategory(val title: Int, val icon: Int, val summary: Int) {
    Backup(R.string.release_backup_and_export, R.drawable.ic_restore, R.string.release_backup_summary),
    RuleReview(R.string.local_rules_title, R.drawable.ic_nav_collections, R.string.local_rules_summary),
    Storage(R.string.storage_heading, R.drawable.ic_settings_disk, R.string.release_storage_summary),
    Trash(R.string.trash, R.drawable.ic_nav_trash, R.string.trash_settings_summary),
    Capture(R.string.release_capture_recognition, R.drawable.ic_settings_scan, R.string.release_capture_summary),
    Shortcuts(R.string.capture_shortcuts_title, R.drawable.ic_capture_tile, R.string.capture_shortcuts_summary),
    Appearance(R.string.release_appearance, R.drawable.ic_settings_appearance, R.string.release_appearance_summary),
    Desktop(R.string.desktop_access_title, R.drawable.ic_desktop_scope, R.string.desktop_access_summary),
    Privacy(R.string.release_privacy_permissions, R.drawable.ic_settings_privacy, R.string.release_privacy_summary),
    About(R.string.about_action, R.drawable.ic_enfold_about, R.string.release_about_summary),
    Models(R.string.models, R.drawable.ic_settings_chip, R.string.model_settings_summary),
    Memory(R.string.memory_personalization, R.drawable.ic_nav_inbox, R.string.memory_settings_summary),
    Diagnostics(R.string.perf_diagnostics, R.drawable.ic_wall_search, R.string.perf_explanation),
}

private val SettingsCategory.introArt: Int?
    get() = when (this) {
        SettingsCategory.Backup, SettingsCategory.RuleReview, SettingsCategory.Storage ->
            R.drawable.settings_peep_library
        SettingsCategory.Capture, SettingsCategory.Shortcuts, SettingsCategory.Desktop ->
            R.drawable.settings_peep_capture
        SettingsCategory.Appearance, SettingsCategory.Privacy, SettingsCategory.Models, SettingsCategory.Memory ->
            R.drawable.settings_peep_preferences
        SettingsCategory.About, SettingsCategory.Diagnostics, SettingsCategory.Trash -> null
    }

private enum class AboutPage(val title: Int) {
    Policy(R.string.privacy_policy),
    Licenses(R.string.third_party_licenses),
}

private val PrimaryDestinations = listOf(Destination.Inbox, Destination.Collections, Destination.Settings)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EnfoldScreen(
    model: CaptureModel, fold: FoldingFeature?, onTakePhoto: () -> Unit, onShare: (Capture) -> Unit,
    onPickAttachment: (Uri, String) -> Unit,
    captureMenuRequested: Boolean, consumeCaptureMenu: () -> Unit,
) {
    val context = LocalContext.current
    val capabilities = LocalReleaseCapabilities.current
    EnfoldTheme(dynamic = true) {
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
        val homeScroll = rememberLazyStaggeredGridState()
        val inboxScroll = rememberLazyStaggeredGridState()
        val trashScroll = rememberLazyStaggeredGridState()
        val timelineScroll = rememberLazyStaggeredGridState()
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
        var settingsCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
        var aboutPage by rememberSaveable { mutableStateOf<AboutPage?>(null) }
        var aboutDockOpen by rememberSaveable { mutableStateOf(false) }
        var selectedLicense by rememberSaveable { mutableStateOf<String?>(null) }
        var itemPrivacyLaunchId by rememberSaveable { mutableStateOf<String?>(null) }
        var destinationBackwards by rememberSaveable { mutableStateOf(false) }
        var deletingCollectionIds by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
        var selectingCollections by rememberSaveable { mutableStateOf(false) }
        var checkedCollections by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
        fun endCollectionSelection() {
            selectingCollections = false
            checkedCollections = arrayListOf()
        }
        fun toggleCollectionSelection(id: String) {
            selectingCollections = true
            checkedCollections = ArrayList(checkedCollections).apply { if (!remove(id)) add(id) }
        }
        var batchCollections by rememberSaveable { mutableStateOf(false) }
        var pickingMembers by rememberSaveable { mutableStateOf(false) }
        var exportChoice by remember { mutableStateOf<BackupScope?>(null) }
        var encryptedScope by remember { mutableStateOf<BackupScope?>(null) }
        var selectingExport by rememberSaveable { mutableStateOf(false) }
        var exportIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
        var pendingTrashIds by remember { mutableStateOf<Set<String>?>(null) }
        fun endSelection() {
            selectingExport = false
            exportIds = arrayListOf()
        }
        fun toggleExport(id: String) {
            exportIds = ArrayList(exportIds).apply { if (!remove(id)) add(id) }
        }
        var homeKind by rememberSaveable { mutableStateOf(InboxKind.All) }
        var inboxFilter by rememberSaveable { mutableStateOf(CaptureFilter.All) }
        var trashFilter by rememberSaveable { mutableStateOf(CaptureFilter.All) }
        var destination by rememberSaveable { mutableStateOf(Destination.Inbox) }
        var inboxId by rememberSaveable { mutableStateOf<String?>(null) }
        var trashId by rememberSaveable { mutableStateOf<String?>(null) }
        var inboxDetail by rememberSaveable { mutableStateOf(false) }
        var trashDetail by rememberSaveable { mutableStateOf(false) }
        var voice by rememberSaveable { mutableStateOf(false) }
        fun openVoice() {
            model.prepareVoiceCapture()
            voice = true
        }
        var adding by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(captureMenuRequested, state.writing, voice, state.busy) {
            // External invocation opens a picker only; it never starts the camera or microphone.
            if (captureMenuRequested && !state.writing && !voice && !state.busy) {
                adding = true
                consumeCaptureMenu()
            }
        }
        var pendingDestroyIds by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
        var center by rememberSaveable { mutableStateOf(false) }
        var searchFocus by remember { mutableStateOf(false) }
        val inTrash = destination == Destination.Trash
        val inCollections = destination == Destination.Collections
        val collection = state.library.collections.firstOrNull { it.id == collectionId }
        val collectionOverviewIds = remember(state.library.collections) {
            state.library.collections.map(ManualCollection::id)
        }
        val checkedCollectionIds = remember(collectionOverviewIds, checkedCollections) {
            checkedCollections.toSet().intersect(collectionOverviewIds.toSet())
        }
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
        val canSearchTrash = inTrash && state.trash && (visibleRows.isNotEmpty() || state.query.isNotBlank())
        val filter = if (inTrash) trashFilter else inboxFilter
        val homeActive = destination == Destination.Inbox && !searching
        val matching = remember(visibleRows, filter, inCollections, members, homeActive, homeKind) {
            when {
                inCollections -> visibleRows.filter { it.id in members }
                homeActive -> visibleRows.filter(homeKind::accepts)
                else -> visibleRows.filter(filter::accepts)
            }
        }
        val selectedItems = remember(matching, exportIds) {
            val requested = exportIds.toHashSet()
            matching.filter { it.id in requested }
        }
        val selectedIds = remember(selectedItems) { selectedItems.mapTo(linkedSetOf(), Capture::id) }
        val grouped = remember(matching, zone, timeline, destination) {
            if (!timeline || destination != Destination.Inbox) emptyMap() else matching.groupBy { Instant.ofEpochMilli(it.created).atZone(zone).toLocalDate() }
        }
        var lastSelectedRow by remember(selected, destination) { mutableStateOf<Capture?>(null) }
        val currentRow = visibleRows.firstOrNull { it.id == selected }
        SideEffect { if (currentRow != null) lastSelectedRow = currentRow }
        // Source search cannot fall back to a row that is no longer eligible.
        val detailRow = currentRow ?: lastSelectedRow.takeUnless { searching && state.sourcesOnly && !inTrash }
        val selectedRow = if (detailOpen) detailRow else null

        fun closeDetail() {
            selected?.let(model::flushDetailEdit)
            when {
                inTrash -> trashDetail = false
                inCollections -> collectionDetail = false
                else -> inboxDetail = false
            }
            if (itemPrivacyLaunchId != null && destination == Destination.Inbox) {
                itemPrivacyLaunchId = null
                destinationBackwards = true
                destination = Destination.Settings
                settingsCategory = SettingsCategory.Privacy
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
        fun openCollection(id: String) {
            endCollectionSelection()
            collectionId = id
            collectionCaptureId = null
            collectionDetail = false
        }
        fun closeCollection() {
            closeDetail()
            collectionId = null
            collectionCaptureId = null
        }
        fun beginSearch() {
            endSelection()
            closeDetail()
            searching = true
            searchFocus = true
        }
        fun closeSearch() {
            searching = false
            searchFocus = false
            timeline = false
            inboxFilter = CaptureFilter.All
            model.searchSources(false)
            model.query("")
        }
        fun startSelection(id: String?) {
            closeDetail()
            selectingExport = true
            exportIds = if (id == null) arrayListOf() else arrayListOf(id)
        }
        fun navigate(next: Destination) {
            if (next != destination) itemPrivacyLaunchId = null
            if (next == destination) {
                if (next == Destination.Settings) {
                    settingsCategory = null
                    aboutPage = null
                    selectedLicense = null
                }
                return
            }
            if (next == Destination.Settings) {
                settingsCategory = null
                aboutPage = null
                selectedLicense = null
                // Trash belongs to Settings; only re-entry from another primary tab resets the index.
                if (destination != Destination.Trash) paneState.removeState("settings/index")
            }
            selected?.let(model::flushDetailEdit)
            pendingDestroyIds = null
            if (next != destination) {
                endSelection()
                endCollectionSelection()
                if (destination == Destination.Inbox) closeSearch()
                if (next == Destination.Trash || destination == Destination.Trash) model.query("")
            }
            if (next != destination && (inCollections || next == Destination.Collections)) model.query("")
            destinationBackwards = next != Destination.Trash &&
                (destination == Destination.Trash || next.ordinal < destination.ordinal)
            destination = next
            model.showTrash(next == Destination.Trash)
        }
        LaunchedEffect(destination) {
            if (destination != Destination.Settings && state.trash != inTrash) model.showTrash(inTrash)
            if (inCollections && state.query.isNotEmpty()) model.query("")
        }
        val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) onPickAttachment(uri, "photo")
        }
        val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) onPickAttachment(uri, "file")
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
        fun backFromSettings() {
            when {
                settingsCategory == SettingsCategory.About && aboutPage == AboutPage.Licenses &&
                    selectedLicense != null -> selectedLicense = null
                settingsCategory == SettingsCategory.About -> {
                    aboutPage = null
                    settingsCategory = null
                    aboutDockOpen = true
                }
                else -> settingsCategory = null
            }
        }
        BackHandler(selectingExport || destination != Destination.Inbox || detailOpen || searching) {
            when {
                destination == Destination.Settings && settingsCategory != null -> backFromSettings()
                selectingExport -> endSelection()
                selectingCollections -> endCollectionSelection()
                detailOpen -> closeDetail()
                inCollections && collection != null -> closeCollection()
                inTrash -> navigate(Destination.Settings)
                searching && destination == Destination.Inbox -> closeSearch()
                else -> navigate(Destination.Inbox)
            }
        }
        val selectionBar: (@Composable (Modifier, Boolean) -> Unit)? =
            if (!selectingExport) null else { modifier, compact ->
                val allSelected = matching.isNotEmpty() && matching.size == selectedItems.size
                FixedSelectionBar(
                    count = selectedItems.size, allSelected = allSelected, modifier = modifier,
                    canSelect = matching.isNotEmpty() && !state.busy,
                    canAct = selectedIds.isNotEmpty() && !state.busy, trash = inTrash, compact = compact,
                    selectAll = { exportIds = if (allSelected) arrayListOf() else ArrayList(matching.map(Capture::id)) },
                    export = { exportChoice = BackupScope.Items(selectedIds) },
                    collect = { batchCollections = true },
                    restore = { model.restoreSelected(selectedIds, ::endSelection) },
                    delete = {
                        if (inTrash) pendingDestroyIds = ArrayList(selectedIds)
                        else pendingTrashIds = selectedIds
                    },
                    close = ::endSelection,
                )
            }
        val selectionDock: (@Composable (Modifier) -> Unit)? =
            if (homeActive || selectionBar == null) null else { modifier ->
                Surface(modifier.fillMaxWidth(), shape = EnfoldDesign.pill,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    selectionBar(Modifier, true)
                }
            }
        val reserveRailSelection = inTrash || searching || (inCollections && collection != null)
        val renderListing: @Composable (Int, Boolean, Boolean, ManualCollection?) -> Unit = listing@{ columns, short, showBrand, shownCollection ->
            if (homeActive) {
                EditorialHome(
                    rows = visibleRows, model = model, grid = homeScroll, columns = columns, short = short,
                    busy = state.busy, activeId = selectedRow?.id,
                    kind = homeKind, changeKind = { homeKind = it }, selecting = selectingExport,
                    checked = selectedIds, toggle = ::toggleExport, open = ::select, selectForExport = ::startSelection, openSearch = ::beginSearch,
                    review = { center = true },
                    selectionActions = if (selectionBar == null) null else ({ selectionBar(Modifier, true) }),
                )
                return@listing
            }
            val groupedMode = destination == Destination.Inbox && timeline
            val scrollState = when {
                inTrash -> trashScroll
                inCollections -> rememberLazyStaggeredGridState()
                groupedMode -> timelineScroll
                else -> inboxScroll
            }
            val shownRows = if (!inCollections || shownCollection?.id == collection?.id) matching else
                remember(visibleRows, state.library.items, shownCollection?.id) {
                    val ids = state.library.items.asSequence().filter { it.collectionId == shownCollection?.id }
                        .map { it.captureId }.toHashSet()
                    visibleRows.filter { it.id in ids }
                }
            val isActiveRoute = !inCollections || shownCollection?.id == collection?.id
            val requester = remember { FocusRequester() }
            LaunchedEffect(searchFocus, filter) {
                if (searchFocus) {
                    scrollState.scrollToItem(0)
                    withFrameNanos { }
                    runCatching { requester.requestFocus() }
                    searchFocus = false
                }
            }
            val collectionOverview = inCollections && shownCollection == null
            val collectionBarHeight = Editorial.filterBarTouch +
                24.dp * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)
            val titleMetrics = primaryTitleMetrics(short)
            val listingBody: @Composable () -> Unit = {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(if (groupedMode) 1 else columns),
                    state = scrollState,
                    contentPadding = PaddingValues(
                        start = EnfoldDesign.large, end = EnfoldDesign.large,
                        top = if (collectionOverview) titleMetrics.expanded + collectionBarHeight + EnfoldDesign.medium
                            else if (inTrash) EnfoldDesign.small else if (short) EnfoldDesign.tiny else EnfoldDesign.section,
                        bottom = EnfoldDesign.section + LocalFloatingChromeInset.current,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                    verticalItemSpacing = EnfoldDesign.medium,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (!collectionOverview) item("header", span = StaggeredGridItemSpan.FullLine) {
                        Column(verticalArrangement = Arrangement.spacedBy(if (short) 4.dp else EnfoldDesign.medium)) {
                            if (inCollections) {
                                if (shownCollection != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                                    ) {
                                        WallIconAction(R.drawable.ic_wall_back, R.string.back, ::closeCollection)
                                        Text(shownCollection.name, Modifier.weight(1f),
                                            style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Box {
                                            var menu by remember { mutableStateOf(false) }
                                            WallIconAction(R.drawable.ic_wall_more, R.string.more, { menu = true })
                                            CollectionActionsMenu(menu, { menu = false }, state.busy,
                                                rename = { collectionEditor = shownCollection.id },
                                                export = { exportChoice = BackupScope.Collection(shownCollection.id) },
                                                delete = { deletingCollectionIds = arrayListOf(shownCollection.id) })
                                        }
                                    }
                                }
                            } else {
                                if (inTrash || searching) Row(verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                                    WallIconAction(R.drawable.ic_wall_back, R.string.back,
                                        { if (inTrash) navigate(Destination.Settings) else closeSearch() })
                                    Text(stringResource(if (inTrash) R.string.trash else R.string.editorial_search),
                                        Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                                } else if (showBrand && !short) PaneTitle(R.string.inbox, short)
                                if (inTrash) {
                                    val page = SettingsCategory.Trash
                                    SettingsIntroStrip(page.icon, page.summary, R.drawable.settings_peep_library, short)
                                }
                                if (canSearchTrash || (!inTrash && searching)) {
                                    SearchPill(state.query, model::query, Modifier.focusRequester(requester))
                                    WallFilters(filter, filter == CaptureFilter.File || visibleRows.any(CaptureFilter.File::accepts)) {
                                        if (inTrash) trashFilter = it else inboxFilter = it
                                    }
                                }
                                if (inTrash && matching.isNotEmpty()) {
                                    SettingsDetailRow(
                                        stringResource(R.string.manage_trash_items), R.drawable.ic_nav_trash,
                                        enabled = !state.busy && !selectingExport, onClick = { startSelection(null) },
                                    )
                                }
                                if (!inTrash) {
                                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(selected = !timeline, onClick = { timeline = false }, label = { Text(stringResource(R.string.cards)) })
                                        FilterChip(selected = timeline, onClick = { timeline = true }, label = { Text(stringResource(R.string.timeline)) })
                                        if (searching && !inCollections) FilterChip(
                                            selected = state.sourcesOnly,
                                            onClick = { closeDetail(); model.searchSources(!state.sourcesOnly) },
                                            label = { Text(stringResource(R.string.evidence_sources_only)) },
                                            modifier = Modifier.testTag("source-search-filter"),
                                        )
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
                    if (collectionOverview) {
                        if (state.busy) item("collection-progress", span = StaggeredGridItemSpan.FullLine) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        if (state.library.collections.isEmpty() && !state.busy) {
                            item("empty", span = StaggeredGridItemSpan.FullLine) { WallEmpty(R.string.no_collections) }
                        }
                        items(state.library.collections, key = { "collection/" + it.id }, span = { StaggeredGridItemSpan.FullLine }) { entry ->
                            val active = entry.id in checkedCollectionIds
                            val colors = MaterialTheme.colorScheme
                            Surface(
                                shape = EnfoldDesign.card, color = colors.surface,
                                border = if (selectingCollections && active) BorderStroke(1.dp, colors.primary) else null,
                                modifier = Modifier.fillMaxWidth()
                                    .then(if (selectingCollections) Modifier.semantics { this.selected = active } else Modifier)
                                    .clip(EnfoldDesign.card).combinedClickable(
                                        enabled = isActiveRoute, role = Role.Button,
                                        onLongClickLabel = stringResource(R.string.select_collections),
                                        onClick = {
                                            if (selectingCollections) toggleCollectionSelection(entry.id)
                                            else openCollection(entry.id)
                                        },
                                        onLongClick = { toggleCollectionSelection(entry.id) },
                                    ),
                            ) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(EnfoldDesign.large),
                                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_nav_collections), null, Modifier.size(24.dp),
                                        tint = colors.primary)
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                                            overflow = TextOverflow.Ellipsis)
                                        Text(stringResource(R.string.members_count, state.library.items.count { link ->
                                            link.collectionId == entry.id && visibleRows.any { it.id == link.captureId }
                                        }), style = MaterialTheme.typography.bodySmall)
                                    }
                                    // Reserve the trailing footprint to keep wrapping and hit bounds unchanged.
                                    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                                        if (selectingCollections) Checkbox(active, null, Modifier.fillMaxSize())
                                        else Icon(painterResource(R.drawable.ic_editorial_forward), null, Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        if (shownRows.isEmpty() && !state.busy) {
                            item("empty", span = StaggeredGridItemSpan.FullLine) {
                                WallEmpty(
                                    title = when {
                                        inCollections -> R.string.empty_collection
                                        filter != CaptureFilter.All && visibleRows.isNotEmpty() -> R.string.wall_no_filter_match
                                        state.sourcesOnly && state.query.isBlank() -> R.string.evidence_enter_query
                                        state.query.isNotBlank() -> R.string.no_matches
                                        inTrash -> R.string.empty_trash
                                        else -> R.string.search_empty_library
                                    },
                                    supporting = R.string.search_empty_library_hint.takeIf {
                                        !inTrash && !inCollections && !state.sourcesOnly && visibleRows.isEmpty() && state.query.isBlank()
                                    },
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
                                    selecting = selectingExport, query = state.query,
                                    longPress = { if (selectingExport) toggleExport(row.id) else startSelection(row.id) },
                                    onClick = {
                                        if (selectingExport) toggleExport(row.id) else select(row.id)
                                    })
                            }
                        } else items(shownRows, key = { it.id }, contentType = { it.kind }) { row ->
                            CaptureCard(row, model,
                                    if (selectingExport) row.id in exportIds else selectedRow?.id == row.id,
                                    selecting = selectingExport, query = state.query,
                                    longPress = {
                                        if (isActiveRoute) {
                                            if (selectingExport) toggleExport(row.id) else startSelection(row.id)
                                        }
                                    },
                                    onClick = {
                                        if (isActiveRoute) {
                                            if (selectingExport) toggleExport(row.id) else select(row.id)
                                        }
                                    })
                        }
                    }
                }
            }
            if (collectionOverview) {
                val scrollPx = if (scrollState.firstVisibleItemIndex > 0) Int.MAX_VALUE else scrollState.firstVisibleItemScrollOffset
                PrimaryHeaderLayout(R.string.collections, titleMetrics, scrollPx, body = listingBody) {
                    Box(Modifier.fillMaxWidth().height(collectionBarHeight), contentAlignment = Alignment.CenterEnd) {
                        val anyCollections = collectionOverviewIds.isNotEmpty()
                        if (selectingCollections) {
                            val allSelected = anyCollections && checkedCollectionIds.size == collectionOverviewIds.size
                            val single = checkedCollectionIds.singleOrNull()
                            CompactSelectionBar(checkedCollectionIds.size, Modifier, ::endCollectionSelection) {
                                InboxUtilityAction(R.drawable.ic_select_all,
                                    if (allSelected) R.string.deselect_all else R.string.select_all_items,
                                    { checkedCollections = if (allSelected) arrayListOf() else ArrayList(collectionOverviewIds) },
                                    anyCollections && !state.busy)
                                InboxUtilityAction(R.drawable.ic_rename_collection, R.string.rename,
                                    { single?.let { collectionEditor = it } }, single != null && !state.busy)
                                InboxUtilityAction(R.drawable.ic_export_items, R.string.export_collection,
                                    { single?.let { exportChoice = BackupScope.Collection(it) } }, single != null && !state.busy)
                                InboxUtilityAction(R.drawable.ic_nav_trash, R.string.delete_collection,
                                    { deletingCollectionIds = ArrayList(checkedCollectionIds) },
                                    checkedCollectionIds.isNotEmpty() && !state.busy, destructive = true)
                            }
                        } else if (anyCollections) {
                            Box(Modifier.padding(end = EnfoldDesign.medium)) {
                                InboxUtilityAction(R.drawable.ic_select_all, R.string.select_collections,
                                    { selectingCollections = true }, !state.busy)
                            }
                        }
                    }
                }
            } else listingBody()
        }
        val listing: @Composable (Int, Boolean, Boolean) -> Unit = { columns, short, showBrand ->
            if (inCollections) {
                val animate = android.animation.ValueAnimator.areAnimatorsEnabled()
                AnimatedContent(
                    targetState = collection,
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    contentKey = { it?.id },
                    label = "Collection navigation",
                    transitionSpec = {
                        if (animate) collectionPageSlide(opening = targetState != null)
                        else EnterTransition.None togetherWith ExitTransition.None
                    },
                ) { page ->
                    val active = page?.id == collection?.id
                    Box(Modifier.fillMaxSize().then(if (active) Modifier else Modifier
                        .clearAndSetSemantics { }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        })) {
                        paneState.SaveableStateProvider("collections/" + (page?.id ?: "overview")) {
                            renderListing(columns, short, showBrand, page)
                        }
                    }
                }
            } else renderListing(columns, short, showBrand, null)
        }
        val detail: @Composable (Boolean, Boolean, () -> Unit) -> Unit = { short, inSheet, dismissDetail ->
            if (detailRow != null) {
                paneState.SaveableStateProvider("detail/$inTrash/${detailRow.id}") {
                    Detail(detailRow, model, state, short, dismissDetail, {
                        if (detailRow.trashed) {
                            closeDetail()
                            pendingDestroyIds = arrayListOf(detailRow.id)
                        }
                    }, onShare,
                        inSheet = inSheet,
                        sourceHits = if (searching && !inTrash && state.sourcesOnly && currentRow?.id == detailRow.id)
                            state.evidenceHits[detailRow.id].orEmpty() else emptyList(),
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
                        initialPrivacy = detailRow.id == itemPrivacyLaunchId,
                    )
                }
            } else {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.choose_capture))
                }
            }
        }
        fun openSettingsCategory(category: SettingsCategory) {
            if (category == SettingsCategory.Trash) navigate(Destination.Trash)
            else settingsCategory = category
        }
        val settings: @Composable (Boolean, Boolean, Boolean) -> Unit = { short, wideDirectory, rail ->
            val category = settingsCategory
            val about = aboutPage.takeIf { category == SettingsCategory.About }
            val licenseDetail = selectedLicense.takeIf { about == AboutPage.Licenses }
            val route = "settings/" + (category?.name ?: "index") +
                (about?.let { "/${it.name}" } ?: "") + (licenseDetail?.let { "/$it" } ?: "")
            val depth = when {
                category == null -> 0
                licenseDetail != null -> 3
                about != null -> 2
                else -> 1
            }
            val termsAvailable = capabilities.canOrganize || capabilities.canTranscribe ||
                remember(state.rows) { state.rows.any { it.hasEditableTranscript() } }
            LaunchedEffect(category, capabilities) {
                if ((category == SettingsCategory.Memory && !capabilities.canOrganize) ||
                    (category == SettingsCategory.Diagnostics && !capabilities.showDiagnostics)) backFromSettings()
            }
            val committedDepth = remember { intArrayOf(depth) }
            val returning = remember(route) { depth < committedDepth[0] }
            SideEffect { committedDepth[0] = depth }
            Box(Modifier.fillMaxSize().clipToBounds().enfoldPageEnter(route, reverse = returning, animateInitial = false),
                contentAlignment = Alignment.TopCenter) {
                paneState.SaveableStateProvider(route) {
                    val scroll = rememberScrollState()
                    val titleMetrics = primaryTitleMetrics(short)
                    val density = LocalDensity.current
                    var localHeaderPx by remember { mutableIntStateOf(0) }
                    val localHeaderInset = with(density) { localHeaderPx.toDp() }.coerceAtLeast(titleMetrics.compact)
                    val settingsBody: @Composable () -> Unit = {
                        Column(Modifier.fillMaxSize().verticalScroll(scroll)
                            .padding(horizontal = EnfoldDesign.large)
                            .padding(top = if (category == null) titleMetrics.expanded + EnfoldDesign.medium
                                else localHeaderInset + EnfoldDesign.small,
                                bottom = EnfoldDesign.section + LocalFloatingChromeInset.current),
                            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
                            if (category != null) category.introArt?.let { art ->
                                SettingsIntroStrip(category.icon, category.summary, art, short)
                            }
                            when (category) {
                                null -> {
                                    val data: @Composable () -> Unit = {
                                        SettingsCategories(R.string.release_group_data, ::openSettingsCategory,
                                            SettingsCategory.Backup, SettingsCategory.Storage, SettingsCategory.Trash,
                                            SettingsCategory.RuleReview, SettingsCategory.Desktop)
                                    }
                                    val preferences: @Composable ColumnScope.() -> Unit = {
                                        SettingsCategories(R.string.release_group_capture, ::openSettingsCategory,
                                            SettingsCategory.Capture, SettingsCategory.Shortcuts)
                                        SettingsCategories(R.string.release_group_personal, ::openSettingsCategory,
                                            SettingsCategory.Appearance, SettingsCategory.Privacy)
                                        val ai = listOfNotNull(
                                            SettingsCategory.Models,
                                            SettingsCategory.Memory.takeIf { capabilities.canOrganize },
                                        )
                                        SettingsCategories(R.string.release_group_ai, ::openSettingsCategory, *ai.toTypedArray())
                                        if (capabilities.showDiagnostics) SettingsCategories(R.string.release_group_debug,
                                            ::openSettingsCategory, SettingsCategory.Diagnostics)
                                    }
                                    if (wideDirectory) Row(Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.section)) {
                                        Box(Modifier.weight(1f)) { data() }
                                        Column(Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large),
                                            content = preferences)
                                    } else {
                                        data()
                                        preferences()
                                    }
                                }
                                SettingsCategory.Backup -> BackupAndExportContent(model, state.busy,
                                    exportEncrypted = { encryptedScope = BackupScope.All },
                                    exportPlain = { exportPlain(BackupScope.All) },
                                    importBackup = { importer.launch(arrayOf("application/zip", "application/octet-stream")) })
                                SettingsCategory.Storage -> StoragePanel(model, state.rows, state.busy)
                                SettingsCategory.RuleReview -> LocalRuleReviewPanel(model, state.library, state.busy)
                                SettingsCategory.Desktop -> DesktopAccessSettings(model, state)
                                SettingsCategory.Capture -> CaptureRecognitionSettings(model, state.busy, termsAvailable)
                                SettingsCategory.Shortcuts -> CaptureShortcutsSettings(model)
                                SettingsCategory.Appearance -> CompactAppearancePreferences()
                                SettingsCategory.Privacy -> {
                                    SettingsSection(R.string.screen_capture_label, R.drawable.ic_capture_tile) {
                                        ScreenLaunchControls(showTitle = false, compactChoices = true)
                                    }
                                    MicrophoneSettings(model)
                                    PrivacyWindowPreferencesControls(settingsPage = true)
                                    SettingsSection(R.string.privacy_affected_items, R.drawable.ic_settings_lock) {
                                        MemorySettings(state.rows, model, state.busy, showHeading = false, openItem = { id ->
                                            navigate(Destination.Inbox)
                                            itemPrivacyLaunchId = id
                                            select(id)
                                        })
                                    }
                                }
                                SettingsCategory.About -> when (about) {
                                    null -> Unit
                                    AboutPage.Policy -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        PolicyText()
                                    }
                                    AboutPage.Licenses -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        ThirdPartyLicenses(licenseDetail) { selectedLicense = it }
                                    }
                                }
                                SettingsCategory.Memory -> if (capabilities.canOrganize) {
                                    MemoryPersonalization(model, state.busy) { settingsCategory = SettingsCategory.Privacy }
                                }
                                SettingsCategory.Diagnostics -> if (capabilities.showDiagnostics) PerformanceDiagnostics()
                                SettingsCategory.Models -> ModelPanel()
                                SettingsCategory.Trash -> Unit
                            }
                        }
                    }
                    val widthLimit = when {
                        wideDirectory && category == null -> WIDE_SETTINGS_INDEX_MAX_DP.dp
                        rail -> WIDE_SETTINGS_DETAIL_MAX_DP.dp
                        else -> 780.dp
                    }
                    Box(Modifier.widthIn(max = widthLimit).fillMaxSize()) {
                        if (category == null) {
                            PrimaryHeaderLayout(R.string.settings, titleMetrics, scroll.value, body = settingsBody)
                        } else {
                            val title = about?.title ?: category.title
                            PrimaryHeaderLayout(title, PrimaryTitleMetrics(titleMetrics.compact, titleMetrics.compact),
                                scroll.value, showTitle = false, body = settingsBody) {
                                Row(Modifier.fillMaxWidth().heightIn(min = titleMetrics.compact)
                                    .onSizeChanged { localHeaderPx = it.height }
                                    .padding(horizontal = EnfoldDesign.large, vertical = EnfoldDesign.small),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                                    WallIconAction(R.drawable.ic_wall_back, R.string.back, ::backFromSettings)
                                    Text(stringResource(title), Modifier.weight(1f).semantics { heading() },
                                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
        val blurBehindDraft = state.writing && Build.VERSION.SDK_INT >= 31 &&
            LocalControlGlass.current != GlassTier.Flat
        val draftBackdrop = if (blurBehindDraft) {
            Modifier.blur(ReferenceChrome.modalBackdropBlur, BlurredEdgeTreatment.Rectangle)
        } else Modifier
        Surface(color = MaterialTheme.colorScheme.background, modifier =
            Modifier.fillMaxSize().then(draftBackdrop).onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || !event.isCtrlPressed || adding || state.writing || pendingDestroyIds != null) {
                false
            } else when (event.key) {
                Key.F -> {
                    if (destination == Destination.Trash) {
                        if (canSearchTrash) {
                            closeDetail()
                            searchFocus = true
                        }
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
                AdaptivePanes(fold, destination, destinationBackwards, ::navigate, selectedRow?.id, listing, detail, settings,
                    searching = searching, selectionDock = selectionDock, reserveRailSelection = reserveRailSelection,
                    dismissDetail = ::closeDetail,
                    add = {
                        when {
                            destination == Destination.Settings -> aboutDockOpen = true
                            inCollections && collection == null -> collectionEditor = ""
                            inCollections -> pickingMembers = true
                            else -> adding = true
                        }
                    },
                    addLabel = when {
                        destination == Destination.Settings -> R.string.about_action
                        inCollections && collection == null -> R.string.new_collection
                        inCollections -> R.string.add_to_collection_recovery
                        else -> R.string.capture_wall
                    },
                    addEnabled = destination == Destination.Settings || !state.busy, snackbar = snackbar)
            }
            panes()
        }
        if (aboutDockOpen) {
            fun openAboutPage(page: AboutPage) {
                aboutDockOpen = false
                selectedLicense = null
                settingsCategory = SettingsCategory.About
                aboutPage = page
            }
            AboutEnfoldSheet(dismiss = { aboutDockOpen = false },
                openPrivacy = { openAboutPage(AboutPage.Policy) },
                openLicenses = { openAboutPage(AboutPage.Licenses) })
        }
        pendingTrashIds?.let { requested ->
            ScrollDialog(stringResource(R.string.move_to_trash), { pendingTrashIds = null }) {
                Text(stringResource(R.string.selection_trash_confirmation, requested.size))
                CenteredConfirmation(R.string.move_to_trash, !state.busy, { pendingTrashIds = null }) {
                    pendingTrashIds = null
                    model.trashSelected(requested, ::endSelection)
                }
            }
        }
        if (center) ScrollDialog(stringResource(R.string.review_source), { center = false }) {
            val rows = state.rows.filter {
                !it.excluded && !it.trashed && it.review != "{}" &&
                    reviewData(it.review).optString("zone") != "private"
            }
                .sortedByDescending { reviewData(it.review).optBoolean("pin") }
            if (rows.isEmpty()) Text(stringResource(R.string.memory_empty))
            for (item in rows) {
                val data = reviewData(item.review)
                EnfoldTextButton(onClick = {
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
        if (voice) Recording(model) { voice = false }
        if (adding) {
            key("capture") {
                ModalBottomSheet(
                    onDismissRequest = { adding = false }, shape = EnfoldDesign.sheet,
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MaterialTheme.colorScheme.background, sheetMaxWidth = ReferenceChrome.sheetWidth,
                ) {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Editorial.edge)) {
                        val availableWidth = maxWidth
                        val single = availableWidth < 280.dp || LocalDensity.current.fontScale >= 1.6f
                        Column(Modifier.fillMaxWidth().imePadding().padding(bottom = EnfoldDesign.section),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth().padding(bottom = EnfoldDesign.medium),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                                Surface(shape = EnfoldDesign.pill,
                                    color = androidx.compose.ui.res.colorResource(R.color.launcher_background)) {
                                    androidx.compose.foundation.Image(painterResource(R.drawable.ic_launcher_foreground), null,
                                        modifier = Modifier.size(52.dp))
                                }
                                Text(stringResource(R.string.capture_wall), style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier.semantics { heading() })
                            }
                            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                                val text: () -> Unit = { adding = false; model.openDraft() }
                                val photo: () -> Unit = {
                                    adding = false
                                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                val file: () -> Unit = { adding = false; files.launch(readableDocumentMimeTypes) }
                                val camera: () -> Unit = { adding = false; onTakePhoto() }
                                if (single) {
                                    AddTile(R.string.capture_composer_modes, Modifier.fillMaxWidth(), text)
                                    AddTile(R.string.capture_file, Modifier.fillMaxWidth(), file)
                                    AddTile(R.string.take_photo, Modifier.fillMaxWidth(), camera)
                                    AddTile(R.string.capture_photo, Modifier.fillMaxWidth(), photo)
                                } else {
                                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                                        val gap = EnfoldDesign.medium
                                        val cell = (availableWidth - gap * 2) / 3
                                        AddTile(R.string.capture_composer_modes,
                                            Modifier.width(cell * 2 + gap).fillMaxHeight(), text)
                                        AddTile(R.string.capture_file, Modifier.weight(1f).fillMaxHeight(), file)
                                    }
                                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                                        AddTile(R.string.take_photo, Modifier.weight(1f).fillMaxHeight(), camera)
                                        AddTile(R.string.capture_photo, Modifier.weight(1f).fillMaxHeight(), photo)
                                    }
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
                    EnfoldOutlinedButton(
                        enabled = !included && !state.busy,
                        onClick = { model.setCollectionItem(entry.id, captureId, true); addingMembership = null },
                    ) { Text(entry.name) }
                }
                EnfoldTextButton(onClick = { addingMembership = null }) { Text(stringResource(R.string.cancel)) }
            }
        }
        val editingCollection = collectionEditor
        if (editingCollection != null) {
            val editing = state.library.collections.firstOrNull { it.id == editingCollection }
            val isNew = editingCollection.isEmpty()
            var name by rememberSaveable(editingCollection) { mutableStateOf(editing?.name.orEmpty()) }
            val nameFocus = remember { FocusRequester() }
            var attempted by rememberSaveable(editingCollection) { mutableStateOf(false) }
            val normalized = name.trim()
            val duplicate = normalized.isNotEmpty() && state.library.collections.any {
                it.id != editingCollection && it.name.trim().equals(normalized, ignoreCase = true)
            }
            val canSave = !state.busy && normalized.isNotEmpty() && !duplicate && (isNew || editing != null)
            fun saveName() {
                if (!canSave) return
                attempted = true
                if (isNew) model.createCollection(normalized) { id ->
                    if (collectionEditor == editingCollection) {
                        collectionEditor = null
                        if (destination == Destination.Collections) openCollection(id)
                    }
                } else model.renameCollection(editingCollection, normalized) {
                    if (collectionEditor == editingCollection) collectionEditor = null
                }
            }
            ScrollDialog(stringResource(if (isNew) R.string.new_collection else R.string.rename),
                { collectionEditor = null }, allowDismiss = { !attempted || !state.busy }) {
                if (isNew) LaunchedEffect(Unit) { nameFocus.requestFocus() }
                TextField(name, {
                    if (it.length <= MAX_COLLECTION_NAME) {
                        name = it
                        attempted = false
                    }
                }, enabled = !attempted || !state.busy, isError = duplicate,
                    label = { Text(stringResource(R.string.collection_name)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(nameFocus), shape = EnfoldDesign.input,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { saveName() }))
                if (duplicate || (attempted && !state.busy && state.error)) {
                    Text(stringResource(if (duplicate) R.string.collection_name_in_use else R.string.operation_error),
                        color = MaterialTheme.colorScheme.error)
                }
                if (attempted && state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    EnfoldTextButton(enabled = !attempted || !state.busy, onClick = { collectionEditor = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                    EnfoldButton(enabled = canSave, onClick = ::saveName) {
                        Text(stringResource(if (isNew) R.string.create else R.string.rename))
                    }
                }
            }
        }
        deletingCollectionIds?.let { ids ->
            ScrollDialog(stringResource(R.string.delete_collection), { deletingCollectionIds = null }) {
                if (ids.size > 1) Text(stringResource(R.string.selection_count, ids.size))
                Text(stringResource(R.string.delete_collection_note))
                val available = ids.isNotEmpty() && ids.all { id -> id in collectionOverviewIds }
                CenteredConfirmation(R.string.delete_collection, available && !state.busy, { deletingCollectionIds = null },
                    confirmTag = "collection-delete-confirm") {
                    deletingCollectionIds = null
                    if (collectionId?.let { it in ids } == true) closeCollection()
                    model.deleteCollections(ids.toSet(), ::endCollectionSelection)
                }
            }
        }
        if (pickingMembers && collection != null) {
            CollectionPicker(model, members, state.busy, { pickingMembers = false }) { ids ->
                model.addCollectionItems(collection.id, ids) { pickingMembers = false }
            }
        }
        if (batchCollections && selectingExport) {
            ScrollDialog(stringResource(R.string.add_to_collection_recovery), { batchCollections = false },
                allowDismiss = { !state.busy }) {
                if (state.library.collections.isEmpty()) Text(stringResource(R.string.no_collections))
                state.library.collections.forEach { group ->
                    val existing = state.library.items.asSequence().filter { it.collectionId == group.id }
                        .map { it.captureId }.toSet()
                    val missing = selectedIds - existing
                    EnfoldOutlinedButton(enabled = missing.isNotEmpty() && !state.busy,
                        onClick = {
                            model.addCollectionItems(group.id, missing) {
                                batchCollections = false
                                endSelection()
                            }
                        }) {
                        Text(if (missing.isEmpty()) stringResource(R.string.collection_all_added, group.name) else group.name)
                    }
                }
                EnfoldTextButton(onClick = { batchCollections = false }, enabled = !state.busy) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
        exportChoice?.let { selection ->
            ScrollDialog(stringResource(R.string.export_scope), { exportChoice = null }) {
                Text(stringResource(when (selection) {
                    is BackupScope.Collection -> R.string.export_collection_summary
                    else -> R.string.export_items_summary
                }))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    EnfoldButton(enabled = !state.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                        exportChoice = null
                        encryptedScope = selection
                    }) { Text(stringResource(R.string.export_encrypted), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    Text(stringResource(R.string.backup_plain_warning), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    EnfoldOutlinedButton(enabled = !state.busy, modifier = Modifier.fillMaxWidth(), onClick = {
                        exportChoice = null
                        exportPlain(selection)
                        endSelection()
                    }) { Text(stringResource(R.string.backup_plain_zip), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    EnfoldTextButton(onClick = { exportChoice = null }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.cancel))
                    }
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
        ImportBackupDialogs(state, model)
        if (state.writing && !voice) {
            QuickNoteOverlay(
                value = state.draft,
                onChange = model::changeDraft,
                busy = state.busy,
                error = when {
                    state.draftWriteFailed -> stringResource(R.string.draft_write_failed)
                    state.error -> state.status?.let { stringResource(it) }
                    else -> null
                },
                onDismiss = model::closeDraft,
                onSave = model::saveDraft,
                onVoice = ::openVoice,
            )
        }
        pendingDestroyIds?.let { ids ->
            ScrollDialog(stringResource(R.string.delete_forever), { pendingDestroyIds = null }) {
                Text(stringResource(R.string.confirm_delete_selected, ids.size))
                CenteredConfirmation(R.string.delete_forever, !state.busy, { pendingDestroyIds = null }) {
                    pendingDestroyIds = null
                    model.deleteSelected(ids.toSet()) {
                        ids.forEach { paneState.removeState("detail/true/$it") }
                        endSelection()
                    }
                }
            }
        }

    }
}

@Composable
private fun FixedSelectionBar(
    count: Int, allSelected: Boolean, canSelect: Boolean, canAct: Boolean, trash: Boolean, compact: Boolean,
    modifier: Modifier,
    selectAll: () -> Unit, export: () -> Unit, collect: () -> Unit,
    restore: () -> Unit, delete: () -> Unit, close: () -> Unit,
) {
    if (compact) {
        CompactSelectionBar(count, modifier, close) {
            InboxUtilityAction(R.drawable.ic_select_all,
                if (allSelected) R.string.deselect_all else R.string.select_all_items, selectAll, canSelect)
            if (trash) InboxUtilityAction(R.drawable.ic_restore, R.string.restore, restore, canAct)
            else {
                InboxUtilityAction(R.drawable.ic_export_items, R.string.selection_export, export, canAct)
                InboxUtilityAction(R.drawable.ic_nav_collections, R.string.add_to_collection_recovery, collect, canAct)
            }
            InboxUtilityAction(R.drawable.ic_nav_trash,
                if (trash) R.string.delete_forever else R.string.selection_trash, delete, canAct, destructive = true)
        }
        return
    }
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), shape = EnfoldDesign.sheet, color = colors.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(horizontal = EnfoldDesign.medium, vertical = EnfoldDesign.small),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
            Text(stringResource(R.string.selection_count, count), style = MaterialTheme.typography.labelLarge)
            FlowRow(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                SelectionAction(R.drawable.ic_select_all,
                    if (allSelected) R.string.deselect_all else R.string.select_all_items, canSelect, selectAll)
                if (trash) SelectionAction(R.drawable.ic_restore, R.string.restore, canAct, restore)
                else {
                    SelectionAction(R.drawable.ic_export_items, R.string.selection_export, canAct, export)
                    SelectionAction(R.drawable.ic_nav_collections, R.string.add_to_collection_recovery, canAct, collect)
                }
                SelectionAction(R.drawable.ic_nav_trash,
                    if (trash) R.string.delete_forever else R.string.selection_trash, canAct, delete, destructive = true)
                SelectionAction(R.drawable.ic_wall_close, R.string.cancel, true, close)
            }
        }
    }
}

@Composable
private fun CompactSelectionBar(
    count: Int, modifier: Modifier, close: () -> Unit, actions: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().padding(start = Editorial.edge, end = EnfoldDesign.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.selection_count, count), style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(end = EnfoldDesign.small), maxLines = 1)
            actions()
        }
        InboxUtilityAction(R.drawable.ic_wall_close, R.string.cancel, close)
    }
}

@Composable
private fun SelectionAction(icon: Int, text: Int, enabled: Boolean, click: () -> Unit, destructive: Boolean = false) {
    val label = stringResource(text)
    val colors = MaterialTheme.colorScheme
    EnfoldTooltip(label) {
        EnfoldFilledTonalIconButton(onClick = click, enabled = enabled, modifier = Modifier.size(48.dp),
            colors = if (destructive) IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = colors.errorContainer, contentColor = colors.onErrorContainer)
            else IconButtonDefaults.filledTonalIconButtonColors()) {
            Icon(painterResource(icon), contentDescription = label)
        }
    }
}

@Composable
internal fun CenteredConfirmation(
    label: Int, enabled: Boolean, cancel: () -> Unit, confirmTag: String? = null, confirm: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val target = if (confirmTag == null) Modifier else
        Modifier.testTag(confirmTag).semantics { testTagsAsResourceId = true }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        EnfoldButton(onClick = confirm, enabled = enabled, modifier = Modifier.fillMaxWidth().then(target),
            colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)) {
            Text(stringResource(label), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        EnfoldTextButton(onClick = cancel, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.cancel), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
internal fun ImportBackupDialogs(state: InboxState, model: CaptureModel) {
    state.encryptedImport?.let { uri ->
        BackupPasswordDialog(exporting = false, busy = state.busy,
            failure = state.status?.takeIf { state.error }, dismiss = model::cancelEncryptedImport) {
            model.inspectBackup(uri, it)
        }
    }
    state.restorePreview?.let {
        RestorePreviewDialog(it, state.busy, model::cancelRestore, model::confirmRestore)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdaptivePanes(
    fold: FoldingFeature?, destination: Destination, reverse: Boolean, navigate: (Destination) -> Unit,
    selectedId: String?, listing: @Composable (Int, Boolean, Boolean) -> Unit,
    detail: @Composable (Boolean, Boolean, () -> Unit) -> Unit, settings: @Composable (Boolean, Boolean, Boolean) -> Unit,
    searching: Boolean, selectionDock: (@Composable (Modifier) -> Unit)?, reserveRailSelection: Boolean,
    dismissDetail: () -> Unit, add: () -> Unit, addLabel: Int, addEnabled: Boolean, snackbar: SnackbarHostState,
) {
    val hasSelection = selectedId != null
    val density = LocalDensity.current
    // Only the tab's content moves. All layouts share one transition owner and keep their chrome fixed.
    val tabMotion = Modifier.enfoldPageEnter(destination, reverse = reverse, animateInitial = false)
    var rotation by remember { mutableDoubleStateOf(0.0) }
    val contentRoll = remember(density.density) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // A drag or fling only turns the face by the pixels the content actually moved.
                // Unconsumed travel at either edge must not turn it or affect a following swipe.
                if (consumed.y != 0f && android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    rotation = dockRollAfterScroll(rotation, consumed.y.toDouble() / density.density)
                }
                return Offset.Zero
            }
        }
    }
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
        val largeType = density.fontScale >= 1.6f
        val railWidth = when {
            short && largeType -> 88.dp
            short -> 72.dp
            largeType -> 104.dp
            else -> 96.dp
        }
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
        val splitPanes = vertical && rail && !short && destination != Destination.Settings &&
            splitStart >= railWidth + (if (largeType) 340.dp else 224.dp) &&
            width - splitEnd >= (if (largeType) 400.dp else 270.dp)

        if (splitPanes && hasSelection) {
            Row(Modifier.offset(y = contentTop).height(contentHeight).fillMaxWidth()) {
                DestinationRail(destination, short, railWidth, navigate, add, addEnabled, addLabel)
                Box(Modifier.width(splitStart - railWidth).fillMaxHeight().then(tabMotion), contentAlignment = Alignment.TopEnd) {
                    Box(Modifier.widthIn(max = 740.dp).fillMaxSize()) {
                        val pane = (splitStart - railWidth).coerceAtMost(740.dp)
                        val columns = adaptiveWorkspace(pane.value.toInt(), expanded = false, short = short,
                            largeType = largeType, rail = true, selected = false, settings = false).columns
                        listing(columns, short, false)
                    }
                }
                if (splitEnd > splitStart) Spacer(Modifier.width(splitEnd - splitStart)) else VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 760.dp).fillMaxSize().enfoldPageEnter(selectedId ?: "detail")) {
                        detail(short, false, dismissDetail)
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
                val workspace = adaptiveWorkspace(usableWidth.value.toInt(), expanded, short, largeType, useRail,
                    selected = hasSelection, settings = destination == Destination.Settings)
                val listDetail = workspace.split
                val body: @Composable () -> Unit = {
                    when {
                        destination == Destination.Settings ->
                            settings(short, workspace.twoColumnSettings, useRail)
                        listDetail -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                Row(Modifier.widthIn(max = workspace.contentWidthDp.dp).fillMaxSize()
                                    .semantics { testTagsAsResourceId = true }) {
                                    Box(Modifier.weight(1f).fillMaxHeight().testTag("adaptive-list-pane")) {
                                        listing(workspace.columns, short, false)
                                    }
                                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Surface(Modifier.width(workspace.detailWidthDp.dp).fillMaxHeight()
                                        .testTag("adaptive-detail-pane").enfoldPageEnter(selectedId ?: "detail"),
                                        color = MaterialTheme.colorScheme.surfaceContainer) {
                                        detail(short, false, dismissDetail)
                                    }
                                }
                            }
                        }
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            val internalBackwards = destination == Destination.Inbox && !searching
                            // Keep collection page motion separate from the short inbox search reveal.
                            key(destination) {
                                Box(Modifier.widthIn(max = workspace.contentWidthDp.dp).fillMaxSize()
                                    .enfoldPageEnter(searching, reverse = internalBackwards, animateInitial = false)) {
                                    listing(workspace.columns, short, !useRail)
                                }
                            }
                        }
                    }
                }
                val bodyAboveDock = destination == Destination.Trash
                val dockAwareBody: @Composable (Dp, @Composable () -> Unit) -> Unit = { inset, content ->
                    CompositionLocalProvider(LocalFloatingChromeInset provides if (bodyAboveDock) 0.dp else inset) {
                        Box(Modifier.fillMaxSize().padding(bottom = if (bodyAboveDock) inset else 0.dp)) { content() }
                    }
                }
                val movingBody: @Composable () -> Unit = {
                    Box(Modifier.fillMaxSize().nestedScroll(contentRoll).then(tabMotion)) {
                        // The detail sheet owns its own surface and scrim. Keep the list's
                        // header and insets stable while the sheet enters or leaves.
                        body()
                    }
                }
                if (useRail) {
                    Row(Modifier.fillMaxSize()) {
                        DestinationRail(destination, short, railWidth, navigate, add, addEnabled, addLabel)
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                            val inset = if (reserveRailSelection) Editorial.filterBarTouch + 24.dp *
                                (density.fontScale - 1f).coerceAtLeast(0f) else 0.dp
                            dockAwareBody(inset, movingBody)
                            selectionDock?.invoke(Modifier.align(Alignment.BottomCenter).height(inset))
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)
                                .padding(horizontal = EnfoldDesign.large).padding(bottom = inset))
                        }
                    }
                } else {
                    val tier = glassTier(!vertical && !horizontal)
                    if (tier != GlassTier.Flat) {
                        var barHeight by remember { mutableIntStateOf(0) }
                        val bottom = if (listDetail && hasSelection) 0.dp else with(density) { barHeight.toDp() }
                        val background = MaterialTheme.colorScheme.background
                        GlassScene(tier, backdrop = {
                            Box(Modifier.fillMaxSize().background(background)) {
                                dockAwareBody(bottom, movingBody)
                            }
                        }) {
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)
                                .padding(start = EnfoldDesign.large, end = EnfoldDesign.large, bottom = bottom))
                            val barModifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { barHeight = it.height }
                            if (!listDetail || !hasSelection || destination == Destination.Settings) {
                                StableSelectionDock(barModifier, selectionDock) {
                                    CompositionLocalProvider(LocalCaptureRoll provides { rotation.toFloat() }) {
                                        DestinationBar(destination, navigate, add, addEnabled, addLabel, glass = true)
                                    }
                                }
                            }
                        }
                    } else {
                        var barHeight by remember { mutableIntStateOf(0) }
                        val inset = if (listDetail && hasSelection) 0.dp else with(density) { barHeight.toDp() }
                        Box(Modifier.fillMaxSize()) {
                            dockAwareBody(inset, movingBody)
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)
                                .padding(horizontal = EnfoldDesign.large).padding(bottom = inset))
                            val barModifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { barHeight = it.height }
                            if (!listDetail || !hasSelection || destination == Destination.Settings) {
                                StableSelectionDock(barModifier, selectionDock) {
                                    CompositionLocalProvider(LocalCaptureRoll provides { rotation.toFloat() }) {
                                        DestinationBar(destination, navigate, add, addEnabled, addLabel)
                                    }
                                }
                            }
                        }
                    }
                }
                if (hasSelection && !listDetail && destination != Destination.Settings) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    val scope = rememberCoroutineScope()
                    val close: () -> Unit = {
                        scope.launch {
                            sheetState.hide()
                            if (!sheetState.isVisible) dismissDetail()
                        }
                    }
                    CaptureDetailSheet(
                        onDismissRequest = dismissDetail,
                        sheetState = sheetState,
                        sheetMaxWidth = 760.dp,
                        shape = EnfoldDesign.sheet,
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f),
                    ) {
                        Box(Modifier.fillMaxWidth().heightIn(max = (height - EnfoldDesign.section * 2).coerceAtLeast(0.dp))
                            .semantics { testTagsAsResourceId = true }.testTag("adaptive-detail-sheet")) {
                            detail(short, true, close)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategories(
    title: Int, openSettings: (SettingsCategory) -> Unit, vararg categories: SettingsCategory,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        Text(
            stringResource(title), Modifier.padding(start = EnfoldDesign.medium).semantics { heading() },
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(Editorial.join)) {
            categories.forEachIndexed { index, category ->
                SettingsCategoryRow(category.title, category.summary, category.icon,
                    shape = Editorial.rowShape(index, categories.lastIndex)) { openSettings(category) }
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

/** Keep the list viewport based on the navigation dock, even while showing batch actions. */
@Composable
private fun StableSelectionDock(
    modifier: Modifier, selection: (@Composable (Modifier) -> Unit)?, navigation: @Composable () -> Unit,
) {
    SubcomposeLayout(modifier.fillMaxWidth()) { constraints ->
        val normal = subcompose("navigation", navigation).single().measure(constraints)
        val batch = selection?.let { actions ->
            subcompose("selection") { actions(Modifier) }.single()
                .measure(constraints.copy(minHeight = 0, maxHeight = normal.height))
        }
        layout(normal.width, normal.height) {
            val visible = batch ?: normal
            visible.placeRelative((normal.width - visible.width) / 2, (normal.height - visible.height) / 2)
        }
    }
}

@Composable
private fun DestinationBar(selected: Destination, navigate: (Destination) -> Unit, add: () -> Unit, enabled: Boolean, addLabel: Int,
    modifier: Modifier = Modifier, glass: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val maxBand = if (LocalDensity.current.fontScale >= 1.6f) 356.dp else 310.dp
    val current by rememberUpdatedState(if (selected == Destination.Trash) Destination.Settings else selected)
    val move by rememberUpdatedState(navigate)
    val layoutDirection = LocalLayoutDirection.current
    val switchTab = Modifier.pointerInput(layoutDirection) {
        var travel = 0f
        val threshold = 36.dp.toPx()
        detectHorizontalDragGestures(
            onDragStart = { travel = 0f },
            onDragCancel = { travel = 0f },
            onDragEnd = {
                val index = PrimaryDestinations.indexOf(current)
                val next = tabAfterDrag(index, PrimaryDestinations.size, travel, threshold,
                    rtl = layoutDirection == LayoutDirection.Rtl)
                if (next != index) PrimaryDestinations.getOrNull(next)?.let(move)
            },
        ) { change, amount ->
            change.consume()
            travel += amount
        }
    }
    Box(modifier.fillMaxWidth().semantics { testTagsAsResourceId = true }
        .padding(horizontal = EnfoldDesign.medium, vertical = EnfoldDesign.small),
        contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = maxBand).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            Surface(Modifier.weight(1f), shape = EnfoldDesign.pill,
                color = if (glass) Color.Transparent else colors.surfaceContainerHigh,
                border = if (glass) null else BorderStroke(1.dp, colors.outlineVariant),
                shadowElevation = if (glass) 0.dp else 2.dp) {
                val material = if (glass) Modifier.enfoldGlass(colors.surface, colors.outline, { 0f }) else Modifier
                val tapShield = if (selected == Destination.Settings) Modifier.pointerInput(Unit) {
                    // Like the shared header, the pill's blank glass must not activate a row behind it.
                    detectTapGestures(onTap = {})
                } else Modifier
                Row(material.then(switchTab).then(tapShield).selectableGroup().padding(EnfoldDesign.tiny)) {
                    PrimaryDestinations.forEach { destination ->
                        val active = destination == selected ||
                            (selected == Destination.Trash && destination == Destination.Settings)
                        val anchor = if (active) Modifier.testTag(if (glass) "enfold-chrome-glass" else "enfold-chrome-flat")
                            else Modifier
                        DestinationItem(destination, active, { navigate(destination) }, Modifier.weight(1f).then(anchor))
                    }
                }
            }
            if (selected != Destination.Trash) {
                AddButton(CompactDockActionSize, add, enabled, addLabel, selected, glass)
            }
        }
    }
}

@Composable
private fun DestinationRail(
    selected: Destination, short: Boolean, width: Dp, navigate: (Destination) -> Unit,
    add: () -> Unit, enabled: Boolean, addLabel: Int,
) {
    Column(Modifier.width(width).fillMaxHeight().selectableGroup().verticalScroll(rememberScrollState())
        .padding(horizontal = 4.dp, vertical = if (short) EnfoldDesign.small else EnfoldDesign.section),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        if (selected != Destination.Trash) {
            AddButton(if (short) 48.dp else 56.dp, add, enabled, addLabel, selected)
        }
        PrimaryDestinations.forEach { destination ->
            DestinationItem(destination, destination == selected || (selected == Destination.Trash && destination == Destination.Settings),
                { navigate(destination) }, Modifier.fillMaxWidth(), showKeyboardFocus = true)
        }
    }
}

@Composable
private fun DestinationItem(destination: Destination, selected: Boolean, onClick: () -> Unit, modifier: Modifier,
    showKeyboardFocus: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val largeType = LocalDensity.current.fontScale >= 1.6f
    val selection by animateFloatAsState(
        if (selected) 1f else 0f, animationSpec = ReferenceMotion.reveal(), label = "Navigation selection",
    )
    val indicator = if (selected) scheme.primaryContainer.copy(alpha = selection) else Color.Transparent
    var focused by remember { mutableStateOf(false) }
    val focus = if (showKeyboardFocus) Modifier.onFocusChanged { focused = it.isFocused } else Modifier
    Surface(modifier.clip(EnfoldDesign.pill).then(focus).selectable(selected, role = Role.Tab, onClick = onClick),
        shape = EnfoldDesign.pill, color = indicator,
        border = if (showKeyboardFocus && focused) BorderStroke(2.dp, scheme.primary) else null,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant) {
        Column(Modifier.heightIn(min = if (largeType) 64.dp else 48.dp).padding(horizontal = 2.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(destination.icon), contentDescription = null, modifier = Modifier.size(24.dp)
                .graphicsLayer {
                    translationY = if (selected) (1f - selection) * 3.dp.toPx() else 0f
                })
            Text(stringResource(destination.label), style = navigationCaption(), maxLines = 2,
                overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun AddButton(size: Dp, add: () -> Unit, enabled: Boolean, addLabel: Int,
    destination: Destination, glass: Boolean = false) {
    val label = stringResource(addLabel)
    val angle = LocalCaptureRoll.current
    val roll = android.animation.ValueAnimator.areAnimatorsEnabled()
    val colors = MaterialTheme.colorScheme
    val fill = colors.primary
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val target = destination
    var displayed by remember { mutableStateOf(target) }
    val spin = remember { Animatable(0f) }
    LaunchedEffect(target, roll) {
        if (!roll) {
            displayed = target
            spin.snapTo(0f)
        } else if (displayed != target) {
            val sign = if (target.ordinal > displayed.ordinal) 1f else -1f
            spin.snapTo(0f)
            spin.animateTo(sign * 180f, tween(90, easing = LinearEasing))
            displayed = target
            spin.animateTo(sign * 360f, tween(90, easing = LinearEasing))
            spin.snapTo(0f)
        } else if (spin.value != 0f) {
            spin.snapTo(0f)
        }
    }
    val icon = when (displayed) {
        Destination.Settings, Destination.Trash -> R.drawable.ic_enfold_about
        Destination.Collections -> R.drawable.ic_nav_collections
        Destination.Inbox -> R.drawable.ic_wall_add
    }
    val caption = when (displayed) {
        Destination.Settings, Destination.Trash -> R.string.about_action
        else -> if (displayed == target && addLabel == R.string.add_to_collection_recovery)
            R.string.collection_add_short else R.string.inbox_add_short
    }
    EnfoldTooltip(label) {
        Surface(onClick = add, enabled = enabled,
            modifier = Modifier.size(size).testTag("enfold-dock-action").semantics { contentDescription = label },
            interactionSource = interaction, shape = androidx.compose.ui.graphics.RectangleShape,
            color = Color.Transparent, contentColor = colors.onPrimary) {
            Box(contentAlignment = Alignment.Center) {
                val shell = Modifier.matchParentSize().padding(2.dp)
                val scrollAngle by rememberUpdatedState(angle)
                val animate by rememberUpdatedState(roll)
                val faceAngle = remember(spin) { { if (animate) scrollAngle() + spin.value else 0f } }
                val mask = remember(faceAngle) { rollingDockOutline(faceAngle) }
                val material = if (glass) shell.enfoldGlass(fill, colors.outline, { 0f }, shape = mask, tintedControl = true)
                    else shell.graphicsLayer { rotationZ = faceAngle() }.clip(CaptureWheelShape).background(fill)
                Box(material)
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Icon(painterResource(icon), null, Modifier.size(24.dp))
                    if (size >= 56.dp) Text(stringResource(caption), style = navigationCaption(),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = EnfoldDesign.tiny).clearAndSetSemantics { })
                }
            }
        }
    }
}

@Composable
private fun AddTile(title: Int, modifier: Modifier, onClick: () -> Unit) {
    val icon = when (title) {
        R.string.capture_photo -> R.drawable.ic_photo
        R.string.take_photo -> R.drawable.ic_take_photo
        R.string.capture_file -> R.drawable.ic_editorial_document
        else -> R.drawable.ic_widget_text
    }
    val colors = MaterialTheme.colorScheme
    val isComposer = title == R.string.capture_composer_modes
    Surface(modifier.enfoldPress(Editorial.outer, keepsShape = true, onClick = onClick),
        shape = EnfoldDesign.card,
        color = if (isComposer) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (isComposer) colors.onPrimary else colors.onSurface) {
        Column(Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(EnfoldDesign.small),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), null, Modifier.size(30.dp))
            Text(stringResource(title), style = MaterialTheme.typography.bodyMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScrollDialog(
    title: String, dismiss: () -> Unit, allowDismiss: () -> Boolean = { true },
    centerTitle: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val allowed by rememberUpdatedState(allowDismiss)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true,
        confirmValueChange = { target -> target != SheetValue.Hidden || allowed() })
    ModalBottomSheet(
        onDismissRequest = { if (allowed()) dismiss() },
        sheetState = sheet, shape = EnfoldDesign.sheet,
    ) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, modifier = if (centerTitle) Modifier.fillMaxWidth() else Modifier,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = if (centerTitle) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start)
            content()
        }
    }
}

@Composable
private fun CollectionActionsMenu(
    shown: Boolean, dismiss: () -> Unit, busy: Boolean,
    rename: () -> Unit, export: () -> Unit, delete: () -> Unit,
) {
    DropdownMenu(shown, dismiss) {
        DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, enabled = !busy,
            onClick = { dismiss(); rename() })
        DropdownMenuItem(text = { Text(stringResource(R.string.export_collection)) }, enabled = !busy,
            onClick = { dismiss(); export() })
        DropdownMenuItem(text = { Text(stringResource(R.string.delete_collection), color = MaterialTheme.colorScheme.error) },
            enabled = !busy, onClick = { dismiss(); delete() })
    }
}
