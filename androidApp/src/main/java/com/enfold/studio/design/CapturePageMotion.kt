package com.enfold.studio.design

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class CapturePose(val scale: Float, val x: Float, val y: Float, val radius: Float, val opacity: Float)

internal object ReferencePage {
    const val scrim = 0.2f
    private const val solidAt = 0.35f
    private const val goneAt = 0.10f
    const val largestCorner = 32f

    fun pose(
        value: Float, width: Float, height: Float, anchor: Rect?, corner: Float, largest: Float,
        closing: Boolean, rtl: Boolean = false, gesture: Boolean = false, released: Float? = null,
    ): CapturePose {
        val t = value.coerceIn(0f, 1f)
        if (width <= 0 || height <= 0 || t == 1f) return CapturePose(1f, 0f, 0f, 0f, 1f)
        fun swipe(at: Float): CapturePose {
            val pulled = 1f - at
            val scale = 1f - 0.4f * pulled
            return CapturePose(scale, if (rtl) 0f else width * (1f - scale),
                height * (1f - scale) * 0.5f, largest * (pulled * 10f).coerceAtMost(1f), 1f)
        }
        if (gesture) return swipe(t)
        val source = anchor?.takeIf { it.width > 0 && it.overlaps(Rect(0f, 0f, width, height)) }
        val x = source?.left ?: width * 0.25f
        val y = source?.top ?: height * 0.25f
        val scale = (source?.width ?: width * 0.5f) / width
        fun lerp(from: Float, to: Float, at: Float) = from + (to - from) * at
        if (released != null && released > 0f) {
            val held = swipe(released)
            val back = (t / released).coerceIn(0f, 1f)
            return CapturePose(lerp(scale, held.scale, back), lerp(x, held.x, back), lerp(y, held.y, back),
                lerp(corner, held.radius, back), (back / solidAt).coerceIn(0f, 1f))
        }
        val xx = x * (1f - t)
        val yy = y * (1f - t)
        val ss = lerp(scale, 1f, t)
        val inset = minOf(xx, yy, width * (1f - ss) - xx)
        val below = height * (1f - ss) - yy
        val actualInset = if (below >= 0f) minOf(inset, below) else inset
        val radius = minOf(lerp(corner, largest, t), maxOf(actualInset, corner * (1f - t))).coerceAtLeast(0f)
        val from = if (closing) goneAt else 0f
        return CapturePose(ss, xx, yy, radius, ((t - from) / (solidAt - from)).coerceIn(0f, 1f))
    }
}

private data class PageAnchor(val bounds: Rect, val corner: Dp)
private class AnchorIndex {
    val positions = hashMapOf<String, PageAnchor>()
}

private val LocalPageAnchors = staticCompositionLocalOf<AnchorIndex?> { null }

@Composable
internal fun capturePageAnchor(id: String, radius: Dp): Modifier {
    val index = LocalPageAnchors.current ?: return Modifier
    DisposableEffect(index, id) {
        onDispose { index.positions.remove(id) }
    }
    return Modifier.onGloballyPositioned { coordinates ->
        val start = coordinates.positionInWindow()
        val size = coordinates.size
        if (start != Offset.Unspecified && size.width > 0 && size.height > 0) {
            index.positions[id] = PageAnchor(Rect(start.x, start.y, start.x + size.width, start.y + size.height), radius)
        }
    }
}

@Composable
internal fun CapturePageScene(
    open: Boolean, captureId: String?, canPredict: Boolean, close: () -> Unit,
    home: @Composable () -> Unit, detail: @Composable () -> Unit,
) {
    val anchors = remember { AnchorIndex() }
    val progress = remember { Animatable(if (open) 1f else 0f) }
    var scenePosition by remember { mutableStateOf(Offset.Zero) }
    var anchor by remember { mutableStateOf<PageAnchor?>(null) }
    var gesturing by remember { mutableStateOf(false) }
    var releaseProgress by remember { mutableFloatStateOf(-1f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val noMotion = !android.animation.ValueAnimator.areAnimatorsEnabled()
    LaunchedEffect(open, captureId, noMotion) {
        if (open && !gesturing) {
            anchor = captureId?.let { anchors.positions[it] }
            releaseProgress = -1f
        }
        if (noMotion) progress.snapTo(if (open) 1f else 0f)
        else progress.animateTo(if (open) 1f else 0f, ReferenceMotion.standard())
        if (!open) releaseProgress = -1f
    }
    PredictiveBackHandler(enabled = open && canPredict) { events ->
        try {
            gesturing = true
            events.collect { progress.snapTo(1f - it.progress.coerceIn(0f, 1f)) }
            releaseProgress = progress.value
            gesturing = false
            close()
        } catch (cancelled: CancellationException) {
            scope.launch {
                progress.animateTo(1f, ReferenceMotion.standard())
                gesturing = false
            }
            throw cancelled
        }
    }
    val overlay = open || progress.value > 0f
    val moving = gesturing || progress.isRunning || (open && progress.value < 1f)
    Box(Modifier.fillMaxSize().clipToBounds().onGloballyPositioned { scenePosition = it.positionInWindow() }) {
        CompositionLocalProvider(LocalPageAnchors provides anchors) {
            Box(Modifier.fillMaxSize().then(if (overlay) Modifier.semantics { hideFromAccessibility() } else Modifier)) {
                home()
            }
        }
        if (overlay) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = ReferencePage.scrim * progress.value)))
            val bounds = anchor?.bounds?.translate(-scenePosition)
            val corner = with(density) { (anchor?.corner ?: 28.dp).toPx() }
            val limit = with(density) { ReferencePage.largestCorner.dp.toPx() }
            Box(Modifier.fillMaxSize().graphicsLayer {
                val pose = ReferencePage.pose(progress.value, size.width, size.height, bounds, corner, limit,
                    closing = !open, rtl = rtl, gesture = gesturing, released = releaseProgress.takeIf { it >= 0 })
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = pose.scale
                scaleY = pose.scale
                translationX = pose.x
                translationY = pose.y
                alpha = pose.opacity
                clip = pose.radius > 0f
                if (clip) shape = RoundedCornerShape((pose.radius / pose.scale / density.density).dp)
            }) { detail() }
            if (moving) Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            })
        }
    }
}
