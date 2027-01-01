package com.enfold.studio.design

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.enfold.studio.R

internal data class SettingsChoice<T>(val value: T, val label: String, val font: FontFamily? = null)

/** A single entry with its current value. Alternatives occupy a scrollable modal, never the page. */
@Composable
internal fun <T> SettingsChoiceRow(
    title: Int,
    icon: Int,
    selected: SettingsChoice<T>,
    options: List<SettingsChoice<T>>,
    shape: Shape = EnfoldDesign.card,
    onChoice: (T) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var choosing by remember { mutableStateOf(false) }
    val label = stringResource(title)
    Surface(onClick = { choosing = true }, modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
        shape = shape, color = colors.surfaceContainer) {
        Row(Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target)
            .padding(horizontal = EnfoldDesign.medium, vertical = EnfoldDesign.small),
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.small),
            verticalAlignment = Alignment.CenterVertically) {
            SettingsGlyph(icon)
            Text(label, Modifier.weight(1.1f), style = MaterialTheme.typography.bodyLarge)
            Text(selected.label, Modifier.weight(0.9f), style = MaterialTheme.typography.bodyMedium,
                fontFamily = selected.font, color = colors.onSurfaceVariant, textAlign = TextAlign.End)
            Icon(painterResource(R.drawable.ic_editorial_forward), contentDescription = null,
                modifier = Modifier.size(ReferenceChrome.chevron).graphicsLayer { rotationZ = 90f },
                tint = colors.onSurfaceVariant)
        }
    }
    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(label) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()).selectableGroup()) {
                    options.forEach { option ->
                        val active = option.value == selected.value
                        Row(Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target)
                            .selectable(active, role = Role.RadioButton, onClick = {
                                choosing = false
                                if (!active) onChoice(option.value)
                            }).padding(vertical = EnfoldDesign.small),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                            RadioButton(active, onClick = null)
                            Text(option.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                                fontFamily = option.font)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                EnfoldTextButton(onClick = { choosing = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
