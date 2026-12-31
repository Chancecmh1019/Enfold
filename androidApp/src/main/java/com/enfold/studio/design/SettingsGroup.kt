package com.enfold.studio.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.enfold.studio.R

@Composable
internal fun SettingsGroup(
    title: Int, summary: Int, icon: Int, initiallyOpen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(initiallyOpen) }
    val color = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if (open) 90f else 0f, Editorial.settle(), label = "Settings disclosure")
    val status = stringResource(if (open) R.string.settings_group_open else R.string.settings_group_closed)
    Surface(Modifier.fillMaxWidth(), shape = ReferenceChrome.group, color = color.surfaceContainerLow) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target)
                .semantics { stateDescription = status }
                .clickable(role = Role.Button) { open = !open }.padding(horizontal = ReferenceChrome.rowHorizontal, vertical = ReferenceChrome.rowVertical),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ReferenceChrome.rowIconGap)) {
                Surface(shape = EnfoldDesign.pill, color = color.primaryContainer, contentColor = color.onPrimaryContainer) {
                    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.padding(10.dp).size(24.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny / 2)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(summary), style = MaterialTheme.typography.bodySmall, color = color.onSurfaceVariant)
                }
                Icon(painterResource(R.drawable.ic_editorial_forward), contentDescription = null,
                    modifier = Modifier.size(ReferenceChrome.chevron).rotate(rotation), tint = color.onSurfaceVariant)
            }
            AnimatedVisibility(open, enter = expandVertically(Editorial.settle()) + fadeIn(),
                exit = shrinkVertically(Editorial.settle()) + fadeOut()) {
                Column(Modifier.fillMaxWidth().padding(start = EnfoldDesign.large, end = EnfoldDesign.large,
                    bottom = EnfoldDesign.large), verticalArrangement = Arrangement.spacedBy(Editorial.join),
                    content = content)
            }
        }
    }
}
