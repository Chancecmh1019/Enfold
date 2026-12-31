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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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

/** A rounded six-sided face. Its center and hit region do not rotate with the painted face. */
internal object CaptureWheelShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.49f
        val vertices = List(6) { index ->
            val angle = (index * 60.0 - 90.0) * PI / 180.0
            center + Offset(cos(angle).toFloat() * radius, sin(angle).toFloat() * radius)
        }
        fun towards(from: Offset, to: Offset) = from + (to - from) * 0.26f
        return Outline.Generic(Path().apply {
            vertices.forEachIndexed { index, point ->
                val entry = towards(point, vertices[(index + 5) % 6])
                val exit = towards(point, vertices[(index + 1) % 6])
                if (index == 0) moveTo(entry.x, entry.y) else lineTo(entry.x, entry.y)
                quadraticTo(point.x, point.y, exit.x, exit.y)
            }
            close()
        })
    }
}
