package com.enfold.studio

import androidx.compose.foundation.layout.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.enfold.studio.design.EnfoldButton
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.SettingsContentCard
import com.enfold.studio.roadmap.automation.Choice
import com.enfold.studio.roadmap.automation.Reason
import com.enfold.studio.roadmap.automation.Signal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
internal fun LocalRuleReviewPanel(model: CaptureModel, library: CollectionBackup, busy: Boolean) {
    val state by model.state.collectAsState()
    var rows by remember { mutableStateOf(emptyList<Capture>()) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var collectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var staleOnly by rememberSaveable { mutableStateOf(false) }
    var shown by remember { mutableStateOf<CollectionRulePreview?>(null) }
    var outcome by remember { mutableStateOf<Int?>(null) }
    var working by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val enabled = !working && !busy
    LaunchedEffect(state.rows, library) {
        try {
            rows = model.activeCaptures()
            error = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            rows = emptyList()
            error = true
        } finally {
            loaded = true
        }
    }
    val candidates = remember(rows, staleOnly) {
        val today = LocalDate.now()
        rows.filter { row ->
            !row.trashed && !row.excluded &&
                runCatching { reviewData(row.review).optString("zone", "personal") in setOf("personal", "work") }
                    .getOrDefault(false) && (!staleOnly || row.expired(today))
        }
    }
    val active = candidates.find { it.id == selectedId }
    val target = library.collections.find { it.id == collectionId }
    SettingsContentCard(R.string.local_rules_title, R.drawable.ic_nav_collections, showHeading = false) {
        Text(stringResource(R.string.local_rules_help), style = MaterialTheme.typography.bodyMedium)
        if (!loaded || error) {
            Text(stringResource(if (error) R.string.local_rules_unavailable else R.string.local_rules_loading))
            return@SettingsContentCard
        }
        if (library.collections.isEmpty()) {
            Text(stringResource(R.string.local_rules_create_collection))
            return@SettingsContentCard
        }
        if (shown == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                FilterChip(selected = !staleOnly, enabled = enabled, onClick = {
                    staleOnly = false
                    selectedId = null
                    outcome = null
                }, label = { Text(stringResource(R.string.local_rules_saved_items)) })
                FilterChip(selected = staleOnly, enabled = enabled, onClick = {
                    staleOnly = true
                    selectedId = null
                    outcome = null
                }, label = { Text(stringResource(R.string.local_rules_expired_items)) })
            }
            OutlinedTextField(query, { query = it.take(160) }, Modifier.fillMaxWidth(),
                enabled = enabled, label = { Text(stringResource(R.string.local_rules_find_item)) },
                singleLine = true)
            val filtered = candidates.filter { query.isBlank() || it.title.contains(query, ignoreCase = true) }
            if (filtered.isEmpty()) Text(stringResource(R.string.local_rules_no_matches))
            filtered.take(12).forEach { row ->
                FilterChip(selected = selectedId == row.id, enabled = enabled, onClick = {
                    selectedId = row.id
                    outcome = null
                }, modifier = Modifier.fillMaxWidth(), label = {
                    Text(row.title.ifBlank { stringResource(R.string.untitled) })
                })
            }
            if (filtered.size > 12) Text(stringResource(R.string.local_rules_narrow))
            Box(Modifier.fillMaxWidth()) {
                EnfoldOutlinedButton(enabled = enabled, onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(target?.name ?: stringResource(R.string.local_rules_pick_collection))
                }
                DropdownMenu(menu, { menu = false }) {
                    library.collections.forEach { entry ->
                        DropdownMenuItem(text = { Text(entry.name) }, onClick = {
                            collectionId = entry.id
                            menu = false
                            outcome = null
                        })
                    }
                }
            }
            if (active != null && target != null) {
                fun preview(test: Boolean) {
                    working = true
                    outcome = null
                    scope.launch {
                        try {
                            shown = model.previewCollectionRule(active.id, target.id,
                                if (staleOnly) Signal.Stale else Signal.Saved, test)
                            if (shown == null) outcome = R.string.local_rules_unavailable
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            outcome = R.string.local_rules_unavailable
                        } finally {
                            working = false
                        }
                    }
                }
                EnfoldButton(enabled = enabled, onClick = { preview(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.local_rules_preview))
                }
                EnfoldOutlinedButton(enabled = enabled, onClick = { preview(true) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.local_rules_test))
                }
            }
        }
        shown?.let { result ->
            // A live policy or library change must immediately hide an outdated preview.
            if (active == null || target != result.collection) {
                LaunchedEffect(result) {
                    shown = null
                    outcome = R.string.local_rules_changed
                }
            } else {
                Text(stringResource(R.string.local_rules_proposal,
                    result.targetLabel.ifBlank { stringResource(R.string.untitled) }, result.collection.name),
                    style = MaterialTheme.typography.titleMedium)
                if (result.decision.testOnly) {
                    Text(stringResource(R.string.local_rules_test_explainer))
                } else {
                    fun decide(choice: Choice) {
                        working = true
                        scope.launch {
                            try {
                                outcome = when (model.decideCollectionRule(result, choice)) {
                                    Reason.Confirmed -> R.string.local_rules_applied
                                    Reason.Vetoed -> R.string.local_rules_declined
                                    Reason.Duplicate -> R.string.local_rules_duplicate
                                    else -> R.string.local_rules_changed
                                }
                                shown = null
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                outcome = R.string.local_rules_unavailable
                            } finally {
                                working = false
                            }
                        }
                    }
                    EnfoldButton(enabled = enabled, onClick = { decide(Choice.Confirm) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.local_rules_confirm))
                    }
                    EnfoldOutlinedButton(enabled = enabled, onClick = { decide(Choice.Veto) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.local_rules_decline_action))
                    }
                }
                EnfoldOutlinedButton(enabled = enabled, onClick = { shown = null }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.local_rules_back_to_selection))
                }
            }
        }
        outcome?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
    }
}
