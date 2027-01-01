package com.enfold.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.EnfoldDesign
import com.enfold.studio.design.enfoldSerifFamily

internal data class AppLanguageControls(val selection: EnfoldLanguage, val onSelection: (EnfoldLanguage) -> Unit)
internal val LocalAppLanguageControls = staticCompositionLocalOf<AppLanguageControls?> { null }

@Composable
internal fun AppLanguagePreference(showTitle: Boolean = true) {
    val actions = LocalAppLanguageControls.current ?: return
    if (showTitle) Text(stringResource(R.string.app_language_title), style = MaterialTheme.typography.titleMedium)
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        for (language in EnfoldLanguage.entries) {
            val selected = actions.selection == language
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .selectable(selected, role = Role.RadioButton, onClick = { actions.onSelection(language) }),
                verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected, onClick = null)
                Text(language.label, Modifier.padding(start = EnfoldDesign.medium),
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = enfoldSerifFamily(language.locale())))
            }
        }
    }
}
