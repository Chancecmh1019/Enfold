package com.enfold.studio.design

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

internal object DetailDesign {
    val previewRadius = 36.dp
    val maxWidth = 976.dp
    val splitWidth = 744.dp
    val photoPreviewHeight = 460.dp
    val maxPreviewHeight = 352.dp
    val shortPreviewHeight = 216.dp
    val actionHeight = 56.dp
    val actionGap = 3.dp

    fun colors(base: ColorScheme, seed: Color): ColorScheme {
        val dark = base.background.luminance() < 0.2f
        val background = lerp(base.background, seed, if (dark) 0.16f else 0.22f)
        val surface = lerp(base.surface, seed, if (dark) 0.13f else 0.12f)
        val controls = lerp(base.surfaceVariant, seed, if (dark) 0.18f else 0.28f)
        val action = lerp(seed, if (dark) Color.White else Color.Black, if (dark) 0.55f else 0.35f)
        val actionText = on(action)
        return base.copy(
            background = background, onBackground = on(background),
            surface = surface, onSurface = on(surface),
            surfaceVariant = controls, onSurfaceVariant = on(controls),
            surfaceContainerLow = surface, surfaceContainer = surface, surfaceContainerHigh = controls,
            primary = readableAccent(action, surface),
            onPrimary = on(readableAccent(action, surface)),
            primaryContainer = action, onPrimaryContainer = actionText,
            secondaryContainer = controls, onSecondaryContainer = on(controls),
        )
    }

    private fun readableAccent(accent: Color, surface: Color): Color {
        val end = on(surface)
        var tone = accent
        repeat(7) {
            if (contrast(tone, surface) >= 4.5f) return tone
            tone = lerp(tone, end, 0.23f)
        }
        return end
    }

    private fun on(surface: Color): Color {
        val darkInk = Color(0xFF102019)
        val lightInk = Color(0xFFF7FBF7)
        return when {
            contrast(darkInk, surface) >= 5f -> darkInk
            contrast(lightInk, surface) >= 5f -> lightInk
            contrast(Color.Black, surface) >= contrast(Color.White, surface) -> Color.Black
            else -> Color.White
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val first = a.luminance() + 0.05f
        val second = b.luminance() + 0.05f
        return max(first, second) / min(first, second)
    }
}
