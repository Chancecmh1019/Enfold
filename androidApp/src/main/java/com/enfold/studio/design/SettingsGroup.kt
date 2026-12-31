package com.enfold.studio.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.enfold.studio.R

/** One navigation destination or action, never an expandable cluster. */
@Composable
internal fun SettingsDestination(
    title: Int, summary: Int? = null, icon: Int? = null, enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        shape = EnfoldDesign.card, color = colors.surface) {
        Row(Modifier.fillMaxWidth().heightIn(min = ReferenceChrome.target)
            .padding(horizontal = ReferenceChrome.rowHorizontal, vertical = ReferenceChrome.rowVertical),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ReferenceChrome.rowIconGap)) {
            if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), tint = colors.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                if (summary != null) Text(stringResource(summary), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_editorial_forward), null,
                Modifier.size(ReferenceChrome.chevron), tint = colors.onSurfaceVariant)
        }
    }
}

/** A non-clickable settings group whose contents are directly operable. */
@Composable
internal fun SettingsContentCard(
    title: Int, icon: Int, featured: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = EnfoldDesign.card, color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth().enfoldReveal(title)) {
        Column(Modifier.padding(if (featured) EnfoldDesign.section else EnfoldDesign.large),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                Surface(shape = CaptureWheelShape, color = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer) {
                    Box(Modifier.size(if (featured) 52.dp else 42.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(icon), null, Modifier.size(if (featured) 26.dp else 22.dp))
                    }
                }
                Text(stringResource(title), style = if (featured) MaterialTheme.typography.headlineSmall
                    else MaterialTheme.typography.titleLarge)
            }
            content()
        }
    }
}
