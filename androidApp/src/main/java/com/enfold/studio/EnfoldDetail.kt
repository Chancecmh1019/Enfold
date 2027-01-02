package com.enfold.studio

import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.SettingsMenuAction
import com.enfold.studio.design.SettingsOverviewMenu
import com.enfold.studio.roadmap.tables.LiveTableReview
import com.enfold.studio.roadmap.tables.reviewedTableLanes
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.TrailingFormActions
import com.enfold.studio.design.EnfoldFilledTonalButton

import com.enfold.studio.design.WallIconAction
import com.enfold.studio.design.rememberConnectedControls
import androidx.compose.foundation.interaction.MutableInteractionSource

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.enfold.studio.design.DetailDesign
import com.enfold.studio.design.GlassScene
import com.enfold.studio.design.GlassTier
import com.enfold.studio.design.enfoldGlass
import com.enfold.studio.design.glassTier
import com.enfold.studio.design.historyHighlight
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.EnfoldDesign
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
    sourceHits: List<EvidenceHit> = emptyList(),
) {
    var edit by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
    val progress = captureTitleProgress(row, model)
    val visibleTitle = edit?.takeIf(String::isNotBlank) ?: shownCaptureTitle(row, progress)
    val title = edit ?: userCaptureTitle(row.title, row.name, row.text) ?: progress?.title.orEmpty()
    val titleLoading = showCaptureTitlePlaceholder(visibleTitle, progress)
    var menu by remember { mutableStateOf(false) }
    var reminderOpen by rememberSaveable(row.id) { mutableStateOf(false) }
    var reviewedTableOpen by rememberSaveable(row.id) { mutableStateOf(false) }
    val tableLanes = remember(row) {
        if (row.allowsOrganization()) reviewedTableLanes(row) else emptyList()
    }
    var privacyEditor by rememberSaveable(row.id) { mutableStateOf(false) }
    if (privacyEditor && !row.trashed) ScrollDialog(stringResource(R.string.privacy_item_title),
        { privacyEditor = false }, allowDismiss = { !state.busy }) {
        ItemPrivacyEditor(row, model, state.busy) { privacyEditor = false }
    }
    val summaryAllowed = !row.trashed && !row.excluded &&
        reviewData(row.review).optString("zone") != "private" && row.evidence().isNotBlank()
    var titleEditor by rememberSaveable(row.id) { mutableStateOf(false) }
    val detailScroll = rememberScrollState()
    val attachment = row.asset?.let(model::asset)
    val media = attachment?.takeIf { row.canRecognize() }
    val photo = media?.takeIf { row.kind == "image" }
    var viewingPhoto by rememberSaveable(row.id) { mutableStateOf(false) }
    val seed = if (!row.excluded && media != null) EnfoldMediaColor(media, row.kind) else null
    val base = MaterialTheme.colorScheme
    val colors = remember(base, seed, inSheet) {
        if (inSheet) base.copy(background = base.surface) else seed?.let { DetailDesign.colors(base, it) } ?: base
    }
    val saveOriginal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) row.asset?.let { model.saveOriginal(uri, it) }
    }
    val context = LocalContext.current
    val browserChooserTitle = stringResource(R.string.detail_web_open)
    val links = remember(row.text) { row.text?.let { sharedWebLinks(it) }.orEmpty() }
    val webService = model.webReading
    val web by produceState<WebReading?>(null, row.id, row.kind, webService) {
        value = null
        if (row.kind == "url" && webService != null) webService.updates.collect {
            value = withContext(Dispatchers.IO) { webService.snapshot(row.id) }
        }
    }
    val textActions = rememberDetailTextActions(row, model, shareOriginal = { share(row) }, copied = copied)
    fun editTitle(newTitle: String) {
        edit = newTitle
        model.edit(row.id, newTitle, row.note)
    }

    MaterialTheme(colorScheme = colors) {
        if (reminderOpen && !row.trashed) DetailReminderDialog(row) { reminderOpen = false }
        if (reviewedTableOpen && tableLanes.isNotEmpty()) {
            LiveTableReview(row, model, tableLanes) { reviewedTableOpen = false }
        }
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                val split = !short && maxWidth >= DetailDesign.splitWidth && LocalDensity.current.fontScale < 1.55f
                val inset = if (short) EnfoldDesign.medium else EnfoldDesign.large
                val tier = glassTier(enabled = true)
                val density = LocalDensity.current
                var headerPixels by remember { mutableIntStateOf(0) }
                val toolbarHeight = if (headerPixels == 0) 56.dp else with(density) { headerPixels.toDp() }
                val header: @Composable (Modifier, Boolean) -> Unit = { modifier, glass ->
                    val frame = modifier.fillMaxWidth().onSizeChanged { headerPixels = it.height }
                    val toolbarModifier = if (glass) frame.enfoldGlass(colors.surface, colors.outline,
                        movement = { 0f }, shape = androidx.compose.ui.graphics.RectangleShape,
                        tintedControl = true, backdropBlur = 14.dp)
                    else frame.background(colors.surface)
                    Row(toolbarModifier.padding(horizontal = inset, vertical = EnfoldDesign.tiny),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        WallIconAction(
                            if (inSheet) R.drawable.ic_wall_close else R.drawable.ic_wall_back,
                            if (inSheet) R.string.close else R.string.back,
                            back,
                        )
                        when {
                            photo != null -> Spacer(Modifier.weight(1f))
                            titleLoading -> CaptureTitlePlaceholder(Modifier.weight(1f).padding(horizontal = 12.dp), 28.dp)
                            visibleTitle != null -> Text(visibleTitle, Modifier.weight(1f).padding(horizontal = 12.dp)
                                .semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            else -> Spacer(Modifier.weight(1f))
                        }
                        Box {
                            WallIconAction(R.drawable.ic_wall_more, R.string.more) { menu = true }
                            val actions = buildList {
                                add(SettingsMenuAction(stringResource(R.string.detail_edit_title), R.drawable.ic_rename_collection) {
                                    menu = false
                                    titleEditor = true
                                })
                                add(SettingsMenuAction(stringResource(R.string.export_this_capture), R.drawable.ic_export_items,
                                    enabled = !state.busy) { menu = false; export() })
                                if (removeFromCollection != null) add(SettingsMenuAction(
                                    stringResource(R.string.remove_from_collection), R.drawable.ic_nav_collections,
                                    enabled = !state.busy) { menu = false; removeFromCollection() })
                                if (row.asset != null) add(SettingsMenuAction(stringResource(R.string.save_original),
                                    R.drawable.ic_settings_disk, enabled = !state.busy) {
                                    menu = false
                                    saveOriginal.launch(row.name ?: "attachment")
                                })
                                if (!row.trashed) {
                                    if (tableLanes.isNotEmpty()) add(SettingsMenuAction(stringResource(R.string.table_create),
                                        R.drawable.ic_editorial_document, enabled = !state.busy) {
                                        menu = false
                                        reviewedTableOpen = true
                                    })
                                    add(SettingsMenuAction(stringResource(R.string.privacy_item_title), R.drawable.ic_settings_privacy,
                                        enabled = !state.busy) { menu = false; privacyEditor = true })
                                    if (!row.excluded && row.canRecognize() && row.ocrState != "queued") {
                                        add(SettingsMenuAction(stringResource(R.string.ocr_retry), R.drawable.ic_settings_scan,
                                            enabled = !state.busy) { menu = false; model.queueOcr(row.id) })
                                    }
                                    add(SettingsMenuAction(stringResource(R.string.move_to_trash), R.drawable.ic_nav_trash,
                                        enabled = !state.busy, destructive = true) {
                                        menu = false
                                        back()
                                        model.trash(row.id)
                                    })
                                }
                            }
                            SettingsOverviewMenu(menu, { menu = false }, actions)
                        }
                    }
                }
                val content: @Composable () -> Unit = {
                    Column(Modifier.fillMaxSize().verticalScroll(detailScroll)
                        .padding(top = toolbarHeight, bottom = EnfoldDesign.section),
                        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
                        val showPreview = media != null || row.kind == "text" || row.kind == "url"
                        val preview: @Composable (Modifier) -> Unit = { modifier ->
                            DetailPreview(row, media, short, modifier, sharedPreview,
                                openPhoto = photo?.let { { viewingPhoto = true } })
                        }
                        val material: @Composable (Modifier) -> Unit = { modifier ->
                            Column(modifier.padding(horizontal = inset), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                                if (photo == null) DetailMetadata(row)
                                else if (titleLoading) CaptureTitlePlaceholder(height = 32.dp)
                                else if (visibleTitle != null) {
                                    Text(visibleTitle, Modifier.semantics { heading() },
                                        style = MaterialTheme.typography.headlineSmall)
                                }
                                if (sourceHits.isNotEmpty()) DetailSearchEvidence(sourceHits)
                                if (!row.trashed && row.kind == "url" && webService != null) {
                                    WebReadingPanel(row, web, webService)
                                }
                                if (row.allowsOrganization()) {
                                    LocalSummaryPanel(row, model, allowSource = row.kind != "url" ||
                                        web?.let { !it.partial && !it.text.isNullOrBlank() } == true)
                                }
                                if (summaryAllowed) RecoveredEvidencePanel(row)
                                if (row.voiceAsset != null || row.asset != null && row.mime?.startsWith("audio/") == true) {
                                    VoicePanel(row, model)
                                }
                                if (row.trashed) {
                                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                                        com.enfold.studio.design.EnfoldButton(enabled = !state.busy, modifier = Modifier.fillMaxWidth(),
                                            onClick = { model.restore(row.id, back) }) {
                                            Text(stringResource(R.string.restore))
                                        }
                                        EnfoldTextButton(enabled = !state.busy, onClick = confirm, modifier = Modifier.fillMaxWidth(),
                                            colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
                                            Text(stringResource(R.string.delete_forever))
                                        }
                                    }
                                } else DetailActions(
                                    row, model, state.busy || !textActions.ready, textActions.hasCopy, textActions.copy, textActions.share,
                                    addToCollection, remind = { reminderOpen = true }, imageFirst = photo != null,
                                )
                                if (!row.trashed && links.isNotEmpty()) DetailSection {
                                    DetailLabel(stringResource(R.string.detail_web_links))
                                    for (link in links) {
                                        EnfoldTextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(link.value))
                                                .addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                                            try {
                                                context.startActivity(android.content.Intent.createChooser(
                                                    intent, browserChooserTitle))
                                            } catch (_: android.content.ActivityNotFoundException) {
                                                model.platformFailure(R.string.detail_web_unavailable)
                                            }
                                        }) {
                                            Text(stringResource(R.string.detail_web_open_host, link.host),
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                        }
                                    }
                                }
                                if (photo != null) DetailMetadata(row)
                                if (row.kind == "url" || row.isReadableTextDocument()) {
                                    DetailSection {
                                        DetailLabel(stringResource(R.string.original))
                                        row.text?.let { value -> SelectionContainer { Text(value) } }
                                        if (row.isReadableTextDocument() && attachment != null) {
                                            key(row.id) { TextAttachment(attachment) }
                                        }
                                    }
                                }
                                if (row.note.isNotBlank()) DetailSection {
                                    SelectionContainer { Text(row.note) }
                                }
                                if (row.canRecognize()) DetailSection {
                                    DetailOcr(row, model, state.busy)
                                }
                            }
                        }
                        if (split && showPreview) {
                            Row(Modifier.fillMaxWidth().padding(start = if (photo == null) 0.dp else inset),
                                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.section)) {
                                preview(Modifier.weight(1.1f))
                                material(Modifier.weight(1f))
                            }
                        } else {
                            if (showPreview) preview(Modifier.fillMaxWidth()
                                .padding(horizontal = if (photo == null) 0.dp else inset))
                            material(Modifier.fillMaxWidth())
                        }
                    }
                }
                Box(Modifier.widthIn(max = DetailDesign.maxWidth).fillMaxSize()) {
                    if (tier == GlassTier.Flat) {
                        content()
                        header(Modifier.align(Alignment.TopCenter), false)
                    } else {
                        GlassScene(GlassTier.Frosted, backdrop = content) {
                            header(Modifier.align(Alignment.TopCenter), true)
                        }
                    }
                }
            }
        }
        if (viewingPhoto && photo != null) {
            FullImagePreview(photo, { viewingPhoto = false }) { DetailMetadata(row) }
        }
        if (titleEditor) ScrollDialog(stringResource(R.string.detail_edit_title), { titleEditor = false }) {
            OutlinedTextField(title, { if (it.length <= 255) editTitle(it) }, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.title)) }, shape = EnfoldDesign.input)
            EnfoldFilledTonalButton(modifier = Modifier.fillMaxWidth(),
                onClick = { model.flushDetailEdit(row.id); titleEditor = false }) {
                Text(stringResource(R.string.close), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun DetailPreview(
    row: Capture, media: File?, short: Boolean, modifier: Modifier, sharedPreview: Modifier,
    openPhoto: (() -> Unit)?,
) {
    val shape = RoundedCornerShape(DetailDesign.previewRadius)
    Column(modifier) {
        if (media != null) {
            val openLabel = stringResource(R.string.open_original_image)
            val hero = Modifier.fillMaxWidth().then(sharedPreview).then(
                if (openPhoto == null) Modifier else Modifier.clip(shape).clickable(onClickLabel = openLabel, onClick = openPhoto),
            )
            EnfoldMediaPreview(media, row.kind,
                if (openPhoto == null) row.name else stringResource(R.string.original), hero,
                large = true, contentScale = ContentScale.Fit,
                previewHeightLimit = when {
                    short -> DetailDesign.shortPreviewHeight
                    openPhoto != null -> DetailDesign.photoPreviewHeight
                    else -> DetailDesign.maxPreviewHeight
                }, fittedImageShape = if (openPhoto != null) shape else null)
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
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = colors.surfaceContainer) {
        Column(Modifier.padding(EnfoldDesign.large),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            for ((label, value) in listOf(R.string.capture_origin to source, R.string.capture_time to date)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                    Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text(value, Modifier.weight(2f), style = MaterialTheme.typography.bodyMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
}

private data class DetailAction(val label: Int, val dominant: Boolean = false, val click: () -> Unit) {
    val compactLabel: Int
        get() = when (label) {
            R.string.m4a_detail_copy -> R.string.detail_action_copy_short
            R.string.m4a_detail_share -> R.string.detail_action_share_short
            R.string.m4a_detail_collection -> R.string.detail_action_collect_short
            R.string.reminder_setup_title -> R.string.detail_action_remind_short
            R.string.ocr_run -> R.string.detail_action_scan_short
            R.string.ocr_retry -> R.string.detail_action_retry_short
            R.string.ocr_cancel -> R.string.detail_action_stop_short
            else -> label
        }
}

@Composable
private fun DetailActions(
    row: Capture, model: CaptureModel, busy: Boolean, hasText: Boolean,
    copy: () -> Unit, share: () -> Unit, collect: (() -> Unit)?, remind: () -> Unit, imageFirst: Boolean = false,
) {
    val queued = row.canRecognize() && row.ocrState == "queued" && !row.trashed
    val recognizable = !row.excluded && row.canRecognize() && !row.trashed
    val primary = when {
        hasText -> DetailAction(R.string.m4a_detail_copy, true, copy)
        imageFirst -> DetailAction(R.string.m4a_detail_share, true, share)
        queued -> DetailAction(R.string.ocr_cancel, true) { model.cancelOcr(row.id) }
        recognizable -> DetailAction(if (row.ocrState == "idle") R.string.ocr_run else R.string.ocr_retry, true) {
            model.queueOcr(row.id)
        }
        else -> DetailAction(R.string.m4a_detail_share, true, share)
    }
    val side = if (primary.label != R.string.m4a_detail_share) DetailAction(R.string.m4a_detail_share, click = share) else null
    val trailing = collect?.let { DetailAction(R.string.m4a_detail_collection, click = it) }
    val actions = listOfNotNull(primary, side, trailing, DetailAction(R.string.reminder_setup_title, click = remind))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val textMeasurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
        val totalWeight = actions.sumOf { if (it.dominant) 1.4 else 1.0 }
        val usableWidth = maxWidth - DetailDesign.actionGap * (actions.size - 1)
        val fitted = actions.all { action ->
            val weight = if (action.dominant) 1.4 else 1.0
            // Keep spare room for the connected-control press animation, not just rest width.
            val safeLabelWidth = usableWidth * (0.88 * weight / totalWeight).toFloat() - 10.dp
            val labelWidth = textMeasurer.measure(stringResource(action.compactLabel), style, maxLines = 1,
                softWrap = false).size.width
            labelWidth <= with(density) { safeLabelWidth.toPx() }
        }
        val stack = density.fontScale >= 1.55f || maxWidth < 300.dp || !fitted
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
            val (sources, weights, group) = rememberConnectedControls(
                actions.map { if (it.dominant) 1.4f else 1f }, actions.map { it.label }, enabled = !busy,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(DetailDesign.actionGap), verticalAlignment = Alignment.CenterVertically) {
                actions.forEachIndexed { index, action ->
                    val start = if (index == 0) Editorial.outer else Editorial.inner
                    val end = if (index == actions.lastIndex) Editorial.outer else Editorial.inner
                    DetailActionButton(action, busy, Modifier.weight(weights[index]).then(group.target(index, !busy)),
                        RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
                        interaction = sources[index], horizontal = true)
                }
            }
        }
    }
}

@Composable
private fun DetailActionButton(
    action: DetailAction, busy: Boolean, modifier: Modifier, shape: RoundedCornerShape,
    interaction: MutableInteractionSource? = null,
    horizontal: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val fullLabel = stringResource(action.label)
    val displayLabel = if (horizontal) stringResource(action.compactLabel) else fullLabel
    Surface(
        onClick = action.click, enabled = !busy,
        interactionSource = interaction,
        modifier = modifier.heightIn(min = DetailDesign.actionHeight).testTag("enfold-detail-action-${action.label}")
            .then(if (horizontal) Modifier.semantics { contentDescription = fullLabel } else Modifier),
        shape = shape,
        color = if (action.dominant) colors.primaryContainer else colors.secondaryContainer,
        contentColor = if (action.dominant) colors.onPrimaryContainer else colors.onSecondaryContainer,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = if (horizontal) 6.dp else 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(painterResource(when (action.label) {
                    R.string.m4a_detail_copy -> R.drawable.ic_copy
                    R.string.m4a_detail_share -> R.drawable.ic_share_capture
                    R.string.m4a_detail_collection -> R.drawable.ic_nav_collections
                    R.string.reminder_setup_title -> R.drawable.ic_reminder_clock
                    else -> R.drawable.ic_editorial_document
                }), null, Modifier.size(24.dp))
                // The connected press changes width without moving the centered label down.
                Text(displayLabel, modifier = if (horizontal) Modifier.clearAndSetSemantics { } else Modifier,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    softWrap = !horizontal, maxLines = if (horizontal) 1 else Int.MAX_VALUE,
                    overflow = if (horizontal) TextOverflow.Ellipsis else TextOverflow.Clip)
            }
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
    val recognized = row.searchableOcr().orEmpty()
    var draft by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable(row.id) { mutableStateOf(false) }
    var historyOpen by rememberSaveable(row.id) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val edited = draft
    val editing = !row.trashed && edited != null
    val canEdit = !row.trashed && (row.ocrState != "queued" || recognized.isNotBlank())
    val canSave = edited != null && edited != recognized && (recognized.isNotBlank() || edited.isNotBlank())
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        Box(Modifier.weight(1f)) { DetailLabel(stringResource(R.string.ocr_heading)) }
        if (!editing && canEdit) {
            EnfoldTextButton(onClick = { draft = recognized }, enabled = !busy) {
                Text(stringResource(if (recognized.isBlank()) R.string.ocr_add_text else R.string.ocr_edit))
            }
        }
    }
    val status = when (row.ocrState) {
        "queued" -> R.string.ocr_pending
        "cancelled" -> R.string.ocr_cancelled
        "failed" -> R.string.ocr_failed
        else -> if (!editing && recognized.isBlank()) R.string.ocr_empty else null
    }
    status?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    if (row.ocrPartial) Text(stringResource(R.string.ocr_partial), style = MaterialTheme.typography.bodySmall)
    if (editing) {
        TextField(
            value = edited.orEmpty(), onValueChange = { if (it.length <= MAX_OCR) draft = it },
            enabled = !busy, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
            shape = EnfoldDesign.input,
            label = { Text(stringResource(if (recognized.isBlank()) R.string.ocr_add_text else R.string.ocr_edit)) },
            colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent),
        )
        TrailingFormActions {
            EnfoldTextButton(onClick = { draft = null }, enabled = !busy) {
                Text(stringResource(R.string.cancel))
            }
            if (canSave && edited != null) {
                EnfoldButton(enabled = !busy, onClick = {
                    model.saveOcrCorrection(row.id, edited) { draft = null }
                }) { Text(stringResource(R.string.save)) }
            }
        }
    } else if (recognized.isNotBlank()) {
        val toggleLabel = stringResource(if (expanded) R.string.ocr_preview_collapse else R.string.ocr_preview_expand)
        Surface(
            shape = EnfoldDesign.card, color = colors.surfaceContainer,
            modifier = Modifier.fillMaxWidth().clip(EnfoldDesign.card)
                .clickable(onClickLabel = toggleLabel, onClick = { expanded = !expanded }),
        ) {
            SelectionContainer {
                Text(if (expanded) recognized else recognized.take(700), Modifier.padding(EnfoldDesign.large),
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    if (row.ocrText != null || row.ocrCorrection != null) {
        com.enfold.studio.design.SettingsDestination(R.string.history,
            summary = R.string.ocr_history_hint, icon = R.drawable.ic_restore) { historyOpen = true }
    }
    if (historyOpen) OcrHistory(row, model) { historyOpen = false }
}

internal data class TextHistoryVersion(val id: String, val text: String, val recordedAt: String)

@Composable
private fun OcrHistory(row: Capture, model: CaptureModel, dismiss: () -> Unit) {
    var offset by rememberSaveable(row.id) { mutableIntStateOf(0) }
    val page by produceState<List<OcrVersion>?>(null, row.id, offset, row.ocrCorrection, row.ocrText) {
        value = null
        value = model.ocrVersions(row.id, offset, detailHistoryPageSize + 1)
    }
    DetailTextHistory(
        key = row.id, first = row.ocrText.orEmpty(), current = row.searchableOcr().orEmpty(),
        page = page?.map { TextHistoryVersion(it.id, it.text, it.recordedAt) },
        offset = offset, onPage = { offset = it }, dismiss = dismiss,
        firstLabel = R.string.ocr_history_original,
    )
}

internal const val detailHistoryPageSize = 8

@Composable
internal fun DetailTextHistory(
    key: String, first: String, current: String, page: List<TextHistoryVersion>?,
    offset: Int, onPage: (Int) -> Unit, dismiss: () -> Unit,
    firstLabel: Int, emptyLabel: Int = R.string.ocr_no_text,
) {
    var chosen by rememberSaveable(key) { mutableStateOf<String?>(null) }
    var showCurrent by rememberSaveable(key) { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    val pageSize = detailHistoryPageSize
    val saved = page?.firstOrNull { it.id == chosen }
    val before = saved?.text ?: first
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val timeFormatter = remember(locale) {
        java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
            .withLocale(locale).withZone(java.time.ZoneId.systemDefault())
    }
    fun timeOf(version: TextHistoryVersion) = runCatching {
        timeFormatter.format(java.time.Instant.parse(version.recordedAt))
    }.getOrElse { version.recordedAt }
    var highlights by remember(before, current) { mutableStateOf<OcrHighlights?>(null) }
    LaunchedEffect(before, current) {
        highlights = withContext(Dispatchers.Default) { ocrHighlights(before, current) }
    }
    val matching = page.orEmpty().take(pageSize)
    ScrollDialog(stringResource(R.string.history), dismiss) {
        if (page == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else if (matching.isNotEmpty() || offset > 0) {
            Box(Modifier.fillMaxWidth()) {
                com.enfold.studio.design.EnfoldOutlinedButton(
                    onClick = { menu = true }, modifier = Modifier.fillMaxWidth(),
                ) { Text(saved?.let(::timeOf) ?: stringResource(firstLabel)) }
                val originalVersion = SettingsMenuAction(stringResource(firstLabel), R.drawable.ic_editorial_document,
                    selected = chosen == null) { chosen = null; menu = false }
                val savedVersions = matching.map { version ->
                    SettingsMenuAction(timeOf(version), R.drawable.ic_reminder_clock, selected = chosen == version.id) {
                        chosen = version.id
                        menu = false
                    }
                }
                SettingsOverviewMenu(menu, { menu = false }, listOf(originalVersion) + savedVersions)
            }
            if (offset > 0 || page.orEmpty().size > pageSize) FlowRow {
                if (offset > 0) EnfoldTextButton(onClick = { onPage(offset - pageSize); chosen = null }) {
                    Text(stringResource(R.string.previous_page))
                }
                if (page.orEmpty().size > pageSize) EnfoldTextButton(onClick = { onPage(offset + pageSize); chosen = null }) {
                    Text(stringResource(R.string.next_page))
                }
            }
        } else {
            Text(stringResource(firstLabel), style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant)
        }
        val diff = highlights
        when {
            diff == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            before == current -> Text(stringResource(R.string.ocr_no_changes),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            else -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    FilterChip(selected = showCurrent, onClick = { showCurrent = true },
                        label = { Text(stringResource(R.string.ocr_current_text)) })
                    FilterChip(selected = !showCurrent, onClick = { showCurrent = false },
                        label = { Text(stringResource(R.string.ocr_version_text)) })
                }
                val legend = if (diff.approximate) R.string.ocr_highlight_approximate
                    else if (showCurrent) R.string.ocr_highlight_added else R.string.ocr_highlight_removed
                val ranges = if (showCurrent) diff.added else diff.removed
                if (ranges.isNotEmpty() || diff.approximate) {
                    Text(stringResource(legend), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        val showAfter = before == current || showCurrent
        val text = if (showAfter) current else before
        val ranges = if (showAfter) diff?.added.orEmpty() else diff?.removed.orEmpty()
        val (highlight, highlightInk) = historyHighlight(added = showAfter)
        val emptyText = stringResource(emptyLabel)
        val rendered = remember(text, ranges, highlight, highlightInk, emptyText) {
            buildAnnotatedString {
                append(text.ifEmpty { emptyText })
                ranges.forEach { range ->
                    if (!range.isEmpty()) addStyle(SpanStyle(color = highlightInk, background = highlight),
                        range.first, range.last + 1)
                }
            }
        }
        Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = colors.surfaceContainerHigh) {
            SelectionContainer {
                Text(rendered, Modifier.padding(EnfoldDesign.large), style = MaterialTheme.typography.bodyLarge)
            }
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
