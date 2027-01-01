package com.enfold.studio

import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldTextButton

import com.enfold.studio.design.EnfoldDesign
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.net.URI

internal fun captureWebUrl(data: Uri?): String? {
    val uri = data ?: return null
    val raw = uri.toString()
    if (raw.length > MAX_TEXT || !uri.isHierarchical || uri.host.isNullOrBlank()) return null
    val parsed = runCatching { URI(raw) }.getOrNull() ?: return null
    if (!parsed.scheme.equals("http", ignoreCase = true) && !parsed.scheme.equals("https", ignoreCase = true)) {
        return null
    }
    return raw.takeIf { parsed.rawAuthority != null }
}

@Composable
internal fun ConfirmWebLink(url: String, onCancel: () -> Unit, onSave: () -> Unit) = key(url) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.link_capture_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
            ) {
                Text(stringResource(R.string.link_capture_body))
                SelectionContainer { Text(url) }
            }
        },
        confirmButton = { EnfoldButton(onClick = onSave) { Text(stringResource(R.string.save)) } },
        dismissButton = { EnfoldTextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
        shape = EnfoldDesign.card,
    )
}
