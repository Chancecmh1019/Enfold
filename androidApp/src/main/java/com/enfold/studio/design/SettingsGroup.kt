package com.enfold.studio.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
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
    title: Int, icon: Int, featured: Boolean = false, showHeading: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = EnfoldDesign.card, color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth().enfoldReveal(title)) {
        Column(Modifier.padding(if (featured) EnfoldDesign.section else EnfoldDesign.large),
            verticalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
            if (showHeading) Row(verticalAlignment = Alignment.CenterVertically,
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

/** Compact destinations share an inset badge; only the primary tile gets a larger scale. */
@Composable
internal fun SettingsCategoryRow(
    title: Int, summary: Int, icon: Int, featured: Boolean = false,
    shape: Shape = EnfoldDesign.card, open: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = open, modifier = Modifier.fillMaxWidth(), shape = shape,
        color = if (featured) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (featured) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (featured) 88.dp else ReferenceChrome.target)
                .padding(horizontal = EnfoldDesign.large,
                    vertical = if (featured) EnfoldDesign.large else EnfoldDesign.medium),
            horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = if (featured) colors.primary else colors.secondaryContainer,
                contentColor = if (featured) colors.onPrimary else colors.onSecondaryContainer,
                shape = ReferenceChrome.control,
            ) {
                Box(Modifier.size(if (featured) 46.dp else 30.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(icon), contentDescription = null,
                        modifier = Modifier.size(if (featured) 24.dp else 18.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.tiny)) {
                Text(stringResource(title), style = if (featured) MaterialTheme.typography.headlineSmall
                    else MaterialTheme.typography.titleSmall)
                Text(stringResource(summary), style = MaterialTheme.typography.bodySmall,
                    color = if (featured) colors.onPrimaryContainer else colors.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.ic_editorial_forward), null, Modifier.size(ReferenceChrome.chevron))
        }
    }
}
