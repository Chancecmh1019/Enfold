package com.enfold.studio.design

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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

/** Transfer width only between immediate neighbors; the row and gutter keep their total width. */
internal fun connectedWeights(base: List<Float>, presses: List<Float>): List<Float> {
    if (base.size < 2) return base
    val result = base.toMutableList()
    for (active in base.indices) {
        val strength = presses[active].coerceIn(0f, 1f)
        if (strength == 0f) continue
        val neighbors = listOf(active - 1, active + 1).filter { it in base.indices }
        val available = neighbors.sumOf { base[it].toDouble() }.toFloat()
        val transferred = minOf(base[active], available) * 0.15f * strength
        for (neighbor in neighbors) result[neighbor] -= transferred * base[neighbor] / available
        result[active] += transferred
    }
    return result
}

/** Observe the physical down event without taking it away from the click or sheet scroll. */
internal class ConnectedPress(private val scope: CoroutineScope) {
    var index by mutableIntStateOf(-1)
        private set
    private var pointer: PointerId? = null
    private var release: Job? = null

    private fun down(id: PointerId, button: Int) {
        release?.cancel()
        pointer = id
        index = button
    }

    private fun finish(id: PointerId, cancelled: Boolean) {
        if (pointer != id) return
        release?.cancel()
        if (cancelled) {
            pointer = null
            index = -1
        } else {
            release = scope.launch {
                // A tap completed between frames still gets a visible spatial response.
                // The actual click is handled separately and is never delayed here.
                val first = withFrameNanos { it }
                do {
                    val now = withFrameNanos { it }
                } while (now - first < 32_000_000L)
                if (pointer == id) {
                    pointer = null
                    index = -1
                }
            }
        }
    }

    fun target(button: Int, enabled: Boolean): Modifier {
        if (!enabled) return Modifier
        return Modifier.pointerInput(this, button) {
            awaitEachGesture {
                val touch = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (touch.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                down(touch.id, button)
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == touch.id }
                        if (change == null || (change.isConsumed && change.position != change.previousPosition)) {
                            finish(touch.id, cancelled = true)
                            break
                        }
                        if (!change.pressed) {
                            finish(touch.id, cancelled = false)
                            break
                        }
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    finish(touch.id, cancelled = true)
                    throw cancelled
                }
            }
        }
    }
}

@Composable
internal fun rememberConnectedControls(
    base: List<Float>, keys: List<Int>, enabled: Boolean,
): Triple<List<MutableInteractionSource>, List<Float>, ConnectedPress> {
    val scope = rememberCoroutineScope()
    val group = remember(keys, enabled) { ConnectedPress(scope) }
    val sources = remember(keys) { List(base.size) { MutableInteractionSource() } }
    val motion = enabled && ValueAnimator.areAnimatorsEnabled()
    val focusedPresses = sources.map { it.collectIsPressedAsState().value }
    val pressed = group.index.takeIf { it >= 0 } ?: focusedPresses.indexOfFirst { it }
    val strengths = sources.indices.map { index ->
        val movement by animateFloatAsState(if (motion && index == pressed) 1f else 0f,
            animationSpec = ReferenceMotion.fast(), label = "Connected action width")
        movement
    }
    return Triple(sources, connectedWeights(base, strengths), group)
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
