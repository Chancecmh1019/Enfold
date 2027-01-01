package com.enfold.studio

import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.enfold.studio.design.EnfoldButton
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
internal fun ContactCaptureDialog(model: CaptureModel, busy: Boolean, dismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contact by remember { mutableStateOf<String?>(null) }
    var readingContact by remember { mutableStateOf(false) }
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
    ScrollDialog(stringResource(R.string.connection_contacts_heading), dismiss, allowDismiss = { !busy }) {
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
