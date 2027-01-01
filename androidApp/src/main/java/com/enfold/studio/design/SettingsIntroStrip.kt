package com.enfold.studio.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** The art is optional; the description and controls never depend on it. */
@Composable
internal fun SettingsIntroStrip(icon: Int, description: Int, art: Int, short: Boolean) {
    val colors = MaterialTheme.colorScheme
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val showArt = !short && fontScale < 1.6f && maxWidth >= 300.dp
        if (!showArt) {
            Row(Modifier.padding(horizontal = EnfoldDesign.small),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.medium)) {
                SettingsGlyph(icon)
                Text(stringResource(description), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        } else {
            Surface(shape = EnfoldDesign.card, color = colors.surfaceContainerLow) {
                Row(Modifier.fillMaxWidth().padding(horizontal = EnfoldDesign.large, vertical = EnfoldDesign.small),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(EnfoldDesign.large)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(EnfoldDesign.small)) {
                        SettingsGlyph(icon)
                        Text(stringResource(description), style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface)
                    }
                    // A light paper tile keeps the original monochrome line art legible in either app theme.
                    Surface(
                        shape = EnfoldDesign.card,
                        color = if (colors.surface.luminance() < 0.5f) colors.inverseSurface else colors.secondaryContainer,
                    ) {
                        Box(Modifier.size(width = 94.dp, height = 90.dp), contentAlignment = Alignment.BottomCenter) {
                            Image(painterResource(art), contentDescription = null, modifier = Modifier.height(88.dp),
                                contentScale = ContentScale.Fit)
                        }
                    }
                }
            }
        }
    }
}
