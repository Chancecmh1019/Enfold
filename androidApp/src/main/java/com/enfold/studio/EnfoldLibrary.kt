package com.enfold.studio

import com.enfold.studio.design.EnfoldDesign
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

@Composable
internal fun WallIconAction(icon: Int, label: Int, action: () -> Unit) {
    FilledTonalIconButton(onClick = action, modifier = Modifier.size(48.dp)) {
        Icon(painterResource(icon), contentDescription = stringResource(label))
    }
}

@Composable
internal fun CollectionPicker(
    model: CaptureModel, members: Set<String>, busy: Boolean,
    dismiss: () -> Unit, change: (Capture, Boolean) -> Unit,
) {
    var failed by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<Capture>?>(null) }
    LaunchedEffect(model) {
        try {
            rows = model.activeCaptures()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    Dialog(onDismissRequest = dismiss) {
        Surface(shape = EnfoldDesign.card) {
            Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).padding(EnfoldDesign.large),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                Text(stringResource(R.string.add_captures), style = MaterialTheme.typography.titleLarge)
                val captures = rows
                when {
                    failed -> Text(stringResource(R.string.operation_error))
                    captures == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    captures.isEmpty() -> Text(stringResource(R.string.wall_empty_title))
                    else -> LazyColumn(Modifier.weight(1f, fill = false)) {
                        items(captures, key = { it.id }) { row ->
                            val checked = row.id in members
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .toggleable(checked, enabled = !busy, role = Role.Checkbox) { change(row, it) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
                            ) {
                                Checkbox(checked, onCheckedChange = null, enabled = !busy)
                                Text(row.title.ifBlank { stringResource(R.string.untitled) },
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                TextButton(onClick = dismiss, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.done)) }
            }
        }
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
    ScrollDialog(stringResource(title), { if (!busy) dismiss() }) {
        Text(stringResource(if (exporting) R.string.backup_password_warning else R.string.backup_password_import))
        OutlinedTextField(password, { if (it.length <= 1024) password = it },
            label = { Text(stringResource(R.string.backup_password)) }, singleLine = true, enabled = !busy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        if (exporting) OutlinedTextField(confirm, { if (it.length <= 1024) confirm = it },
            label = { Text(stringResource(R.string.backup_password_confirm)) }, singleLine = true, enabled = !busy,
            visualTransformation = PasswordVisualTransformation(), isError = confirm.isNotEmpty() && confirm != password,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        if (failure != null) Text(stringResource(failure), color = MaterialTheme.colorScheme.error)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            Button(enabled = valid && !busy, onClick = {
                val submitted = password.toCharArray()
                password = ""
                confirm = ""
                submit(submitted)
            }) { Text(stringResource(title)) }
            TextButton(enabled = !busy, onClick = dismiss) { Text(stringResource(R.string.cancel)) }
        }
    }
}
