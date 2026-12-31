package com.enfold.studio

import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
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
internal fun Connections(model: CaptureModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contact by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && uri?.scheme == "content" &&
            uri.authority == android.provider.ContactsContract.AUTHORITY) {
            scope.launch {
                contact = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER),
                            null, null, null)?.use {
                            if (it.moveToFirst()) listOfNotNull(it.getString(0), it.getString(1))
                                .joinToString("\n").take(512) else null
                        }
                    }.getOrNull()
                }
                if (contact.isNullOrBlank()) model.platformFailure(R.string.operation_error)
            }
        }
    }
    androidx.compose.foundation.layout.Column(
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(com.enfold.studio.design.EnfoldDesign.small),
    ) {
        Text(stringResource(R.string.connections_help))
        WallAction(R.string.pick_number, {
            runCatching { pick.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }
                .onFailure { model.platformFailure(R.string.operation_error) }
        })
        contact?.takeIf(String::isNotBlank)?.let { value ->
            Text(value)
            WallAction(R.string.save, {
                model.manual(value)
                contact = null
            })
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
