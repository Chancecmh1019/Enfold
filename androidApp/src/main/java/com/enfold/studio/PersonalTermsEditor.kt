package com.enfold.studio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldIconButton
import com.enfold.studio.design.EnfoldOutlinedButton
import com.enfold.studio.design.EnfoldTextButton
import com.enfold.studio.design.EnfoldTooltip
import com.enfold.studio.design.WallIconAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PersonalTermsSettingsEntry() {
    var open by rememberSaveable { mutableStateOf(false) }
    EnfoldOutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.personal_terms_title))
    }
    if (open) PersonalTermsEditor { open = false }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PersonalTermsEditor(close: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("voice", 0) }
    var saved by rememberSaveable { mutableStateOf(preferences.getString("terms", "").orEmpty()) }
    var draft by rememberSaveable { mutableStateOf(saved) }
    var entered by rememberSaveable { mutableStateOf("") }
    var warn by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dirty = draft != saved || entered.isNotBlank()
    val latestDirty by rememberUpdatedState(dirty)
    val latestSaving by rememberUpdatedState(saving)
    val canAdd = stagePersonalTerm(draft, entered) != null
    val terms = remember(draft) { personalTerms(draft) }
    fun add() {
        if (saving) return
        val staged = stagePersonalTerm(draft, entered) ?: return
        draft = staged
        entered = ""
        warn = false
    }
    fun requestClose() {
        if (!saving) {
            if (dirty) warn = true else close()
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { next ->
        if (next == SheetValue.Hidden && (latestSaving || latestDirty)) {
            if (!latestSaving) warn = true
            false
        } else true
    })
    ModalBottomSheet(onDismissRequest = ::requestClose, sheetState = sheet, shape = EnfoldDesign.sheet) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = EnfoldDesign.large)
            .padding(bottom = EnfoldDesign.large),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
                verticalAlignment = Alignment.CenterVertically) {
                WallIconAction(R.drawable.ic_wall_close, R.string.close, ::requestClose)
                Text(stringResource(R.string.personal_terms_title), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
                if (draft != saved) EnfoldTextButton(enabled = !saving, onClick = {
                    val target = draft
                    val baseline = saved
                    saving = true
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                // Do not overwrite a newer list saved by a parallel editor.
                                synchronized(preferences) {
                                    preferences.getString("terms", "").orEmpty() == baseline &&
                                        preferences.edit().putString("terms", target).commit()
                                }
                            }
                            if (result) {
                                saved = target
                                warn = false
                            }
                            error = !result
                        } finally {
                            saving = false
                        }
                    }
                }) { Text(stringResource(R.string.save)) }
            }
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                if (warn) {
                    Text(stringResource(R.string.terms_discard_warning), color = MaterialTheme.colorScheme.error)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        EnfoldTextButton(onClick = { warn = false }) {
                            Text(stringResource(R.string.terms_keep_editing))
                        }
                        EnfoldTextButton(onClick = close, enabled = !saving, colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        )) { Text(stringResource(R.string.terms_discard_changes)) }
                    }
                }
                if (error) Text(stringResource(R.string.terms_save_conflict), color = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.terms_editor_help), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.terms_organizer_help), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    entered, { if (it.length <= PERSONAL_TERMS_LIMIT) entered = it }, enabled = !saving,
                    modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { event ->
                        val enter = event.key == Key.Enter ||
                            event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                        if (enter && event.type == KeyEventType.KeyUp) add()
                        enter
                    }, shape = EnfoldDesign.input, singleLine = true,
                    label = { Text(stringResource(R.string.privacy_new_term)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    trailingIcon = {
                        val label = stringResource(R.string.privacy_add_term)
                        EnfoldTooltip(label) {
                            EnfoldIconButton(onClick = ::add, enabled = canAdd) {
                                Icon(painterResource(R.drawable.ic_terms_add), label)
                            }
                        }
                    },
                )
                if (entered.isNotBlank() && !canAdd) {
                    Text(stringResource(R.string.terms_invalid), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
                if (terms.isEmpty()) Text(stringResource(R.string.terms_editor_empty), style = MaterialTheme.typography.bodySmall)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val maxChipWidth = maxWidth
                    FlowRow(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
                        verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        terms.forEach { term ->
                            Surface(modifier = Modifier.widthIn(max = maxChipWidth), shape = EnfoldDesign.input,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Row(Modifier.padding(start = EnfoldDesign.medium), verticalAlignment = Alignment.CenterVertically) {
                                    Text("#${term.text}", Modifier.weight(1f, fill = false)
                                        .padding(vertical = EnfoldDesign.small), style = MaterialTheme.typography.bodyMedium)
                                    val label = stringResource(R.string.privacy_remove_term, term.text)
                                    EnfoldTooltip(label) {
                                        EnfoldIconButton(onClick = {
                                            draft = removePersonalTerm(draft, term)
                                            warn = false
                                        }, enabled = !saving, modifier = Modifier.size(48.dp)) {
                                            Icon(painterResource(R.drawable.ic_nav_trash), label,
                                                modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
