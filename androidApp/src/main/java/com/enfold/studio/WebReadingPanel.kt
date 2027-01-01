package com.enfold.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton

@Composable
internal fun WebReadingPanel(row: Capture, result: WebReading?, service: WebReadingService) {
    val setting = LocalEnfoldPreferences.current.webReading
    val current = result?.text
    if (current != null) {
        var reading by rememberSaveable(row.id) { mutableStateOf(false) }
        SettingsSection(R.string.web_reading_copy, R.drawable.ic_editorial_link) {
            SelectionContainer {
                Text(current.take(460).let { if (current.length > it.length) "$it…" else it },
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (result?.partial == true) Text(stringResource(R.string.web_reading_partial),
                style = MaterialTheme.typography.bodySmall)
            EnfoldOutlinedButton({ reading = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.web_reading_open_copy))
            }
        }
        if (reading) ScrollDialog(stringResource(R.string.web_reading_copy), { reading = false }) {
            val chunks = remember(current) { current.chunked(5_000) }
            SelectionContainer {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                    chunks.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                }
            }
            if (result?.partial == true) Text(stringResource(R.string.web_reading_partial))
        }
        return
    }
    if (!row.allowsOrganization()) return
    SettingsSection(R.string.web_reading_copy, R.drawable.ic_editorial_link) {
        val label = when (result?.status) {
            "queued" -> R.string.web_reading_pending
            "Cleartext" -> R.string.web_reading_https_required
            "InvalidAddress", "UnsafeDestination" -> R.string.web_reading_unsafe
            "Timeout" -> R.string.web_reading_timeout
            "HttpStatus" -> R.string.web_reading_denied
            "UnsupportedContent" -> R.string.web_reading_unsupported
            "Empty" -> R.string.web_reading_empty
            "RedirectLimit", "InvalidResponse", "Network" -> R.string.web_reading_failed
            else -> if (setting) R.string.web_reading_not_saved else R.string.web_reading_turned_off
        }
        val message = result?.takeIf { it.status == "HttpStatus" }?.httpStatus?.let {
            stringResource(R.string.web_reading_http_error, it)
        } ?: stringResource(label)
        Text(message, style = MaterialTheme.typography.bodyMedium)
        if (result?.status == "queued") LinearProgressIndicator(Modifier.fillMaxWidth())
        if (setting && result?.status != "queued" && row.webReadingAddress() != null) {
            EnfoldOutlinedButton({ service.retry(row.id) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (result == null) R.string.web_reading_fetch else R.string.web_reading_retry))
            }
        }
    }
}
