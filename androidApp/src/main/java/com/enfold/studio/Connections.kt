package com.enfold.studio

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** No registered clients. Implementations must keep each account isolated. */
internal interface ExternalProvider {
    val accountScope: String
    suspend fun preview(selection: String): List<String>
    suspend fun disconnect()
    suspend fun removeLocalCopies()
    suspend fun revoke()
}

internal data class RemoteRequest(val excerpt: String, val destination: String, val estimatedCost: String)

@Composable
internal fun Connections(model: CaptureModel, openItems: () -> Unit) {
    val context = LocalContext.current
    // Re-read when focus returns from Android's app information page.
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val microphoneAllowed = remember(context, windowFocused) {
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
        ConnectionSection(R.string.connection_privacy_heading) {
            Text(stringResource(R.string.connection_offline_scope), style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider()
            Text(stringResource(if (microphoneAllowed) R.string.connection_mic_granted else R.string.connection_mic_not_granted),
                style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.connection_temporary_access), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
            EnfoldOutlinedButton(onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + context.packageName)))
                } catch (_: android.content.ActivityNotFoundException) {
                    model.platformFailure(R.string.operation_error)
                } catch (_: SecurityException) {
                    model.platformFailure(R.string.operation_error)
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.connection_android_settings), textAlign = TextAlign.Center)
            }
            EnfoldTextButton(onClick = openItems, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.memory_item_scope))
            }
        }
    }
}

internal enum class CaptureImport { Link, Contact }

@Composable
internal fun CaptureImportDialog(entry: CaptureImport, model: CaptureModel, busy: Boolean, dismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contact by remember { mutableStateOf<String?>(null) }
    var readingContact by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var confirmedPreview by remember { mutableStateOf(false) }
    var linkError by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.data
        contact = null
        if (uri?.scheme != "content" || uri.authority != android.provider.ContactsContract.AUTHORITY) {
            model.platformFailure(R.string.operation_error)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            readingContact = true
            try {
                contact = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER),
                            null, null, null)?.use { cursor ->
                            if (!cursor.moveToFirst()) null else {
                                val number = cursor.getString(1)?.trim()?.takeIf(String::isNotBlank)
                                number?.let { listOfNotNull(cursor.getString(0)?.takeIf(String::isNotBlank), it)
                                    .joinToString("\n").take(512) }
                            }
                        }
                    }.getOrNull()
                }
                if (contact.isNullOrBlank()) model.platformFailure(R.string.operation_error)
            } finally {
                readingContact = false
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val title = if (entry == CaptureImport.Link) R.string.capture_add_url else R.string.connection_contacts_heading
    ScrollDialog(stringResource(title), dismiss, allowDismiss = { !busy }) {
        when (entry) {
            CaptureImport.Link -> {
                val link = if (confirmedPreview) offlineLink(address) else null
                if (link == null) {
                    OutlinedTextField(address, {
                        address = it.take(2049)
                        linkError = it.length > 2048
                    }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                        shape = EnfoldDesign.input, label = { Text(stringResource(R.string.connection_url_label)) },
                        isError = linkError)
                    if (linkError) Text(stringResource(R.string.link_capture_invalid), color = colors.error,
                        style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.connection_url_no_fetch), style = MaterialTheme.typography.bodySmall)
                    EnfoldButton(onClick = {
                        val parsed = offlineLink(address)
                        linkError = parsed == null
                        confirmedPreview = parsed != null
                    }, enabled = !busy && address.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.connection_preview_url))
                    }
                } else {
                    Text(link.host, style = MaterialTheme.typography.titleMedium)
                    SelectionContainer { Text(link.value, style = MaterialTheme.typography.bodyMedium) }
                    Text(stringResource(R.string.connection_url_no_fetch), style = MaterialTheme.typography.bodySmall)
                    EnfoldButton(onClick = { model.savePastedLink(link.value, dismiss) }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save)) }
                    EnfoldTextButton(onClick = { confirmedPreview = false }, enabled = !busy) { Text(stringResource(R.string.back)) }
                }
            }
            CaptureImport.Contact -> {
                val value = contact
                if (value == null) {
                    Text(stringResource(R.string.connection_contact_scope), style = MaterialTheme.typography.bodyMedium)
                    EnfoldButton(onClick = {
                        runCatching { pick.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }
                            .onFailure { model.platformFailure(R.string.operation_error) }
                    }, enabled = !busy && !readingContact, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.pick_number), textAlign = TextAlign.Center)
                    }
                    if (readingContact) LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    SelectionContainer { Text(value, style = MaterialTheme.typography.titleMedium) }
                    Text(stringResource(R.string.connection_contact_confirm), style = MaterialTheme.typography.bodySmall)
                    EnfoldButton(onClick = { model.manual(value, dismiss) }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save)) }
                    EnfoldTextButton(onClick = { contact = null }, enabled = !busy) { Text(stringResource(R.string.back)) }
                }
            }
        }
    }
}

@Composable
private fun ConnectionSection(title: Int, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Surface(Modifier.fillMaxWidth(), shape = EnfoldDesign.card, color = colors.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(EnfoldDesign.large),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small), content = content)
        }
    }
}

@Composable
internal fun MapHandoff(row: Capture) {
    var query by androidx.compose.runtime.saveable.rememberSaveable(row.id) { mutableStateOf("") }
    val context = LocalContext.current
    var failed by remember(row.id) { mutableStateOf(false) }
    Text(stringResource(R.string.map_check), style = MaterialTheme.typography.titleMedium)
    EditLine(query, R.string.map_query) { query = it; failed = false }
    Text(stringResource(R.string.map_help), style = MaterialTheme.typography.bodySmall)
    if (failed) Text(stringResource(R.string.operation_error))
    WallAction(R.string.map_send, {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query.trim()))))
            failed = false
        }.onFailure { failed = true }
    }, query.isNotBlank())
}
