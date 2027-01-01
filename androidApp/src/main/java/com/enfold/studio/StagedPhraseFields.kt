package com.enfold.studio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.EnfoldIconButton
import com.enfold.studio.design.EnfoldTooltip

@Composable
internal fun StagedPhraseInput(
    value: String, onValueChange: (String) -> Unit, label: Int, addLabel: Int,
    enabled: Boolean, canAdd: Boolean, onAdd: () -> Unit,
) {
    OutlinedTextField(
        value, onValueChange, enabled = enabled,
        modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { event ->
            val enter = event.key == Key.Enter ||
                event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
            if (enter && event.type == KeyEventType.KeyUp && enabled && canAdd) onAdd()
            enter
        }, shape = EnfoldDesign.input, singleLine = true,
        label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (enabled && canAdd) onAdd() }),
        trailingIcon = {
            val description = stringResource(addLabel)
            EnfoldTooltip(description) {
                EnfoldIconButton(onClick = onAdd, enabled = enabled && canAdd) {
                    Icon(painterResource(R.drawable.ic_terms_add), description)
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> StagedPhraseChips(
    entries: List<T>, stableKey: (T) -> Any, label: (T) -> String,
    removeLabel: Int, enabled: Boolean, remove: ((T) -> Unit)?,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val limit = maxWidth
        FlowRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
            // Flow lays items out in the order supplied without rebalancing earlier rows.
            entries.forEach { entry ->
                key(stableKey(entry)) {
                    val title = label(entry)
                    Surface(modifier = Modifier.widthIn(max = limit), shape = EnfoldDesign.input,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.padding(start = EnfoldDesign.medium,
                            end = if (remove == null) EnfoldDesign.medium else 0.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("#$title", Modifier.weight(1f, fill = false)
                                .padding(vertical = EnfoldDesign.small), style = MaterialTheme.typography.bodyMedium)
                            if (remove != null) {
                                val description = stringResource(removeLabel, title)
                                EnfoldTooltip(description) {
                                    EnfoldIconButton(onClick = { remove(entry) }, enabled = enabled,
                                        modifier = Modifier.size(48.dp)) {
                                        Icon(painterResource(R.drawable.ic_nav_trash), description,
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
