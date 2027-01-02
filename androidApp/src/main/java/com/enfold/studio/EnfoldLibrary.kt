package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldTextButton

import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.WallIconAction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.clip
import com.enfold.studio.design.Editorial
import com.enfold.studio.design.ReferenceChrome
import com.enfold.studio.design.SettingsOverviewRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

@Composable
internal fun CollectionPicker(
    model: CaptureModel, members: Set<String>, busy: Boolean,
    dismiss: () -> Unit, save: (Set<String>) -> Unit,
) {
    var failed by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<Capture>?>(null) }
    var chosen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    LaunchedEffect(model) {
        try {
            rows = model.activeCaptures()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    ScrollDialog(stringResource(R.string.add_captures), dismiss, allowDismiss = { !busy }) {
        val captures = rows?.filterNot { it.id in members }
        when {
            failed -> Text(stringResource(R.string.operation_error))
            captures == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            captures.isEmpty() -> Text(stringResource(R.string.no_items_to_add))
            else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp),
                verticalArrangement = Arrangement.spacedBy(Editorial.join)) {
                itemsIndexed(captures, key = { _, row -> row.id }) { index, row ->
                    val selected = row.id in chosen
                    CollectionCaptureChoice(row, model, selected, enabled = !busy,
                        shape = Editorial.rowShape(index, captures.lastIndex)) { checked ->
                        chosen = ArrayList(if (checked) chosen + row.id else chosen - row.id)
                    }
                }
            }
        }
        val valid = captures.orEmpty().mapTo(mutableSetOf()) { it.id }.intersect(chosen.toSet())
        EnfoldButton(onClick = { save(valid) }, enabled = valid.isNotEmpty() && !busy,
            modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.save)) }
    }
}

@Composable
private fun CollectionCaptureChoice(
    row: Capture, model: CaptureModel, selected: Boolean, enabled: Boolean,
    shape: androidx.compose.ui.graphics.Shape, onChange: (Boolean) -> Unit,
) {
    val progress = captureTitleProgress(row, model)
    val visibleTitle = shownCaptureTitle(row, progress)
    val titleLoading = showCaptureTitlePlaceholder(visibleTitle, progress)
    val title = visibleTitle ?: stringResource(kindLabel(row))
    val file = row.asset?.let(model::asset)
    val readableDocument = if (file != null && row.isReadableTextDocument()) EnfoldTextPreview(file) else null
    val excerpt = sequenceOf(row.searchableOcr(), row.text, readableDocument, row.note, row.transcript())
        .firstOrNull { !it.isNullOrBlank() && it != title }?.take(768)
    val thumbnail = file?.takeIf { row.canRecognize() }
    val icon = when (row.kind) {
        "image" -> R.drawable.ic_photo
        "url" -> R.drawable.ic_editorial_link
        else -> if (row.mime?.startsWith("audio/") == true) R.drawable.ic_mic else R.drawable.ic_editorial_document
    }
    SettingsOverviewRow(
        title, icon, summary = stringResource(R.string.wall_meta, stringResource(kindLabel(row)), wallDate(row.created)),
        shape = shape, selected = selected, enabled = enabled, titleLoading = titleLoading,
        modifier = Modifier.toggleable(selected, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
        leading = if (thumbnail != null) ({
            EnfoldMediaPreview(thumbnail, row.kind, row.name,
                Modifier.size(48.dp).clip(ReferenceChrome.control), cropAspectRatio = 1f)
        }) else null,
        supporting = if (excerpt != null) ({
            Text(excerpt, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }) else null,
        trailing = { Checkbox(selected, onCheckedChange = null, enabled = enabled) },
    )
}

@Composable
internal fun BackupPasswordDialog(
    exporting: Boolean, busy: Boolean, failure: Int?,
    dismiss: () -> Unit, submit: (CharArray) -> Unit,
) {
    // Deliberately not saveable: Android instance state must not contain a backup password.
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val valid = if (exporting) password.length >= 12 && password == confirm else password.isNotEmpty()
    val title = if (exporting) R.string.export_encrypted else R.string.unlock_backup
    ScrollDialog(stringResource(title), dismiss, allowDismiss = { !busy }) {
        Text(stringResource(if (exporting) R.string.backup_password_warning else R.string.backup_password_import))
        OutlinedTextField(password, { if (it.length <= 1024) password = it },
            label = { Text(stringResource(R.string.backup_password)) }, singleLine = true, enabled = !busy,
            shape = EnfoldDesign.input,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        if (exporting) OutlinedTextField(confirm, { if (it.length <= 1024) confirm = it },
            label = { Text(stringResource(R.string.backup_password_confirm)) }, singleLine = true, enabled = !busy,
            shape = EnfoldDesign.input,
            visualTransformation = PasswordVisualTransformation(), isError = confirm.isNotEmpty() && confirm != password,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        if (failure != null) Text(stringResource(failure), color = MaterialTheme.colorScheme.error)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
            EnfoldButton(enabled = valid && !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                val submitted = password.toCharArray()
                password = ""
                confirm = ""
                submit(submitted)
            }) { Text(stringResource(title), textAlign = TextAlign.Center) }
            EnfoldTextButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = dismiss) {
                Text(stringResource(R.string.cancel), textAlign = TextAlign.Center)
            }
        }
    }
}
