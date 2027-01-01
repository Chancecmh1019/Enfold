package com.enfold.studio

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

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
