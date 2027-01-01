package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldTextButton

import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.WallIconAction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                items(captures, key = { it.id }) { row ->
                    CaptureCard(row, model, active = row.id in chosen, selecting = true, query = "",
                        onClick = {
                            if (!busy) chosen = ArrayList(
                                if (row.id in chosen) chosen - row.id else chosen + row.id
                            )
                        })
                }
            }
        }
        val valid = captures.orEmpty().mapTo(mutableSetOf()) { it.id }.intersect(chosen.toSet())
        EnfoldButton(onClick = { save(valid) }, enabled = valid.isNotEmpty() && !busy,
            modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.save)) }
    }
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
