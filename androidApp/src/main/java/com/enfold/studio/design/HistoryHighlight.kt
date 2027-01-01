package com.enfold.studio.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Contrast-matched marker inks for meaningful OCR changes, independent of wallpaper tint. */
@Composable
internal fun historyHighlight(added: Boolean): Pair<Color, Color> {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.35f
    return when {
        added && dark -> Color(0xFF6F5411) to Color(0xFFFFF1AA)
        added -> Color(0xFFFFF09A) to Color(0xFF2B2100)
        dark -> Color(0xFF722737) to Color(0xFFFFE0E4)
        else -> Color(0xFFFFD7DF) to Color(0xFF41131E)
    }
}
