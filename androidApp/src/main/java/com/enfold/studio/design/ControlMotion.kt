package com.enfold.studio.design

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.unit.dp

internal val LocalControlGlass = staticCompositionLocalOf { GlassTier.Flat }
internal val LocalCaptureRoll = staticCompositionLocalOf<() -> Float> { { 0f } }

/** The visual finish is shared by solid-background controls. An actual backdrop lens, when present, is drawn separately. */
@Composable
internal fun Modifier.controlFinish(
    shape: androidx.compose.ui.graphics.Shape,
    interaction: MutableInteractionSource? = null,
    enabled: Boolean = true,
): Modifier {
    if (LocalControlGlass.current == GlassTier.Flat || !enabled) return this
    val pressed = interaction?.collectIsPressedAsState()?.value ?: false
    val intensity by animateFloatAsState(if (pressed && ValueAnimator.areAnimatorsEnabled()) 1f else 0f,
        animationSpec = ReferenceMotion.fast(), label = "Control highlight")
    return drawWithContent {
        drawContent()
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, Brush.linearGradient(
            colors = listOf(Color.White.copy(alpha = 0.32f + 0.18f * intensity),
                Color.White.copy(alpha = 0.04f), Color.Black.copy(alpha = 0.14f)),
            start = Offset.Zero, end = Offset(size.width, size.height),
        ), style = Stroke(1.dp.toPx()))
    }
}

/** Transfer width only between touching slots and keep the sum of all weights unchanged. */
internal fun connectedWeights(base: List<Float>, presses: List<Float>): List<Float> {
    if (base.size < 2) return base
    val result = base.toMutableList()
    for (active in base.indices) {
        val strength = presses[active].coerceIn(0f, 1f)
        if (strength == 0f) continue
        for (neighbor in listOf(active - 1, active + 1).filter { it in base.indices }) {
            val amount = base[neighbor] * strength * 0.10f
            result[neighbor] -= amount
            result[active] += amount
        }
    }
    return result
}

@Composable
internal fun rememberConnectedControls(base: List<Float>): Pair<List<MutableInteractionSource>, List<Float>> {
    val sources = remember(base.size) { List(base.size) { MutableInteractionSource() } }
    val motion = ValueAnimator.areAnimatorsEnabled()
    val presses = sources.map { source ->
        val pressed by source.collectIsPressedAsState()
        val movement by animateFloatAsState(if (motion && pressed) 1f else 0f,
            animationSpec = ReferenceMotion.fast(), label = "Connected button spacing")
        movement
    }
    return sources to connectedWeights(base, presses)
}
