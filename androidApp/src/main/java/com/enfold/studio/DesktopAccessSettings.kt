package com.enfold.studio

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun DesktopAccessSettings(model: CaptureModel, state: InboxState) {
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<DesktopExcerptSnapshot?>(null) }
    var loading by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(remember { DesktopExcerptDestination() }) {
        model.completeDesktopExcerptExport(it)
    }
    SettingsSection(R.string.desktop_access_title) {
        Text(stringResource(R.string.desktop_access_how), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.desktop_access_boundary), style = MaterialTheme.typography.bodySmall)
    }
    HorizontalDivider()
    SettingsSection(R.string.collections) {
        if (state.library.collections.isEmpty()) Text(stringResource(R.string.desktop_access_no_collections))
        for (collection in state.library.collections) {
            EnfoldOutlinedButton(onClick = {
                loading = true
                scope.launch {
                    try {
                        preview = model.inspectDesktopExcerpts(collection.id)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        model.platformFailure(R.string.desktop_export_changed)
                    } finally {
                        loading = false
                    }
                }
            }, modifier = Modifier.fillMaxWidth(), enabled = !loading && !state.busy) {
                Text(collection.name)
            }
        }
    }
    preview?.let { approved ->
        ScrollDialog(stringResource(R.string.desktop_access_preview), { preview = null }) {
            if (approved.items.isEmpty()) Text(stringResource(R.string.desktop_access_empty))
            else {
                var page by remember(approved) { mutableIntStateOf(0) }
                val lastPage = (approved.items.size - 1) / PREVIEW_PAGE_SIZE
                Text(stringResource(R.string.desktop_access_preview_count, approved.items.size),
                    style = MaterialTheme.typography.titleMedium)
                for (item in approved.items.drop(page * PREVIEW_PAGE_SIZE).take(PREVIEW_PAGE_SIZE)) {
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                            Text(item.title.ifBlank { stringResource(R.string.untitled) },
                                style = MaterialTheme.typography.labelLarge)
                            Text(item.excerpt, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    HorizontalDivider()
                }
                if (lastPage > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    EnfoldTextButton(enabled = page > 0, onClick = { page-- }) {
                        Text(stringResource(R.string.previous_page))
                    }
                    EnfoldTextButton(enabled = page < lastPage, onClick = { page++ }) {
                        Text(stringResource(R.string.next_page))
                    }
                }
                Text(stringResource(R.string.desktop_access_plain_warning), style = MaterialTheme.typography.bodySmall)
                EnfoldButton(onClick = {
                    model.prepareDesktopExcerptExport(approved)
                    preview = null
                    save.launch("Enfold-desktop-excerpts.json")
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.desktop_access_export))
                }
            }
        }
    }
}

private class DesktopExcerptDestination : ActivityResultContracts.CreateDocument("application/json") {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

private const val PREVIEW_PAGE_SIZE = 20
