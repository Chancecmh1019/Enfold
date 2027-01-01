package com.enfold.studio.roadmap.tables

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.enfold.studio.Capture
import com.enfold.studio.CaptureModel
import com.enfold.studio.R
import com.enfold.studio.ScrollDialog
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.TrailingFormActions
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.reviewData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun Lane.label() = when (this) {
    Lane.Original -> R.string.table_lane_original
    Lane.Ocr -> R.string.table_lane_ocr
    Lane.OcrCorrection -> R.string.table_lane_ocr_correction
    Lane.Asr -> R.string.table_lane_asr
    Lane.TranscriptCorrection -> R.string.table_lane_transcript_correction
}

private fun Template.label() = when (this) {
    Template.Expense -> R.string.table_template_expense
    Template.Appointment -> R.string.table_template_appointment
    Template.Notice -> R.string.table_template_notice
}

internal class LiveTableEditor {
    var session by mutableStateOf<TableSession?>(null)
    var draft by mutableStateOf<TableRow?>(null)
    var pending by mutableStateOf<TableSession?>(null)
}

@Composable
internal fun LiveTableReview(capture: Capture, model: CaptureModel) {
    val lanes = remember(capture) {
        val review = reviewData(capture.review)
        val voice = capture.voiceSource() != null
        listOf(
            Lane.Original to capture.text,
            Lane.Ocr to capture.ocrText,
            Lane.OcrCorrection to capture.ocrCorrection,
            Lane.Asr to if (voice) review.opt("asr") as? String else null,
            Lane.TranscriptCorrection to if (voice) review.opt("transcript") as? String else null,
        ).filter { (_, text) -> !text.isNullOrBlank() && text.length <= 65536 }.map { it.first }
    }
    if (lanes.isEmpty()) return
    var open by rememberSaveable(capture.id) { mutableStateOf(false) }
    EnfoldTextButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.table_create))
    }
    if (open) ReviewedTableSheet(capture, model, lanes) {
        model.closeLiveTableEditor(capture.id)
        open = false
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ReviewedTableSheet(capture: Capture, model: CaptureModel, lanes: List<Lane>, dismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var laneName by rememberSaveable { mutableStateOf(lanes.first().name) }
    val lane = lanes.firstOrNull { it.name == laneName } ?: lanes.first()
    var template by rememberSaveable { mutableStateOf(Template.Expense) }
    val editor = remember(capture.id) { model.openLiveTableEditor(capture.id) }
    var quote by remember { mutableStateOf<Pair<Citation, String>?>(null) }
    var notice by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val loaded = editor.session
    val editing = editor.draft
    val current = editing?.let { it.current(capture) } == true
    val modified = editing != null && editing.cells != loaded?.row?.cells
    val exportable = current && !modified && loaded != null && !loaded.stale && loaded.revision != null && editing?.ready() == true

    fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = null
        scope.launch {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: TableConflict) { notice = R.string.roadmap_tables_stale }
            catch (_: Exception) { notice = R.string.table_failed }
            finally { busy = false }
        }
    }

    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val chosen = editor.pending.also { editor.pending = null }
        if (uri != null && chosen != null) work {
            model.exportReviewedTable(uri, chosen, Format.Csv)
            notice = R.string.table_exported
        }
    }
    val markdown = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        val chosen = editor.pending.also { editor.pending = null }
        if (uri != null && chosen != null) work {
            model.exportReviewedTable(uri, chosen, Format.Markdown)
            notice = R.string.table_exported
        }
    }

    ScrollDialog(stringResource(R.string.table_create), dismiss, allowDismiss = { !busy && !modified }) {
        if (loaded == null || editing == null) {
            Text(stringResource(R.string.table_select_source))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                lanes.forEach { available ->
                    FilterChip(enabled = !busy, selected = available == lane, onClick = { laneName = available.name },
                        label = { Text(stringResource(available.label())) })
                }
            }
            Text(stringResource(R.string.table_select_template))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                Template.entries.forEach { choice ->
                    FilterChip(enabled = !busy, selected = choice == template, onClick = { template = choice },
                        label = { Text(stringResource(choice.label())) })
                }
            }
            EnfoldButton(onClick = {
                work {
                    val found = model.loadReviewedTable(TableKey(capture.id, lane, template)) ?: throw TableConflict()
                    editor.session = found
                    editor.draft = found.row
                }
            }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.table_review)) }
        } else {
            Text(stringResource(loaded.key.lane.label()) + " / " + stringResource(loaded.key.template.label()),
                style = MaterialTheme.typography.titleSmall)
            if (loaded.stale) Text(stringResource(R.string.table_previous_stale))
            if (current) {
                TableReviewPanel(listOf(editing), { capture }, { _, next -> editor.draft = next }, { citation ->
                    work {
                        val text = model.resolveReviewedTableCitation(citation) ?: throw TableConflict()
                        quote = citation to text
                    }
                }, quote = quote, enabled = !busy)
            } else Text(stringResource(R.string.roadmap_tables_stale))
            if (exportable) {
                Text(stringResource(R.string.table_plaintext), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                    EnfoldTextButton(onClick = { editor.pending = loaded; csv.launch("Enfold-reviewed-table.csv") },
                        enabled = !busy && editor.pending == null) { Text(stringResource(R.string.roadmap_tables_csv)) }
                    EnfoldTextButton(onClick = { editor.pending = loaded; markdown.launch("Enfold-reviewed-table.md") },
                        enabled = !busy && editor.pending == null) { Text(stringResource(R.string.roadmap_tables_markdown)) }
                }
            }
            EnfoldTextButton(enabled = !busy && !modified && editor.pending == null, onClick = {
                editor.session = null; editor.draft = null; quote = null; notice = null
            }) { Text(stringResource(R.string.table_reset)) }
        }
        notice?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
        TrailingFormActions {
            EnfoldTextButton(enabled = !busy, onClick = dismiss) {
                Text(stringResource(if (modified) R.string.table_discard_close else R.string.close))
            }
            if (current && loaded != null && editing != null) {
                EnfoldButton(onClick = {
                    work {
                        val saved = model.saveReviewedTable(loaded, editing)
                        editor.session = saved
                        editor.draft = saved.row
                        notice = R.string.table_saved
                    }
                }, enabled = !busy && editing.ready() && (modified || loaded.revision == null || loaded.stale)) {
                    Text(stringResource(if (loaded.stale) R.string.table_replace else R.string.save))
                }
            }
        }
    }
}
