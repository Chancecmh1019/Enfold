package com.enfold.studio.design

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

internal enum class GlassTier { Flat, Frosted, Liquid }

private data class GlassSource(val layer: GraphicsLayer, val position: () -> Offset, val tier: GlassTier)
private val LocalGlassSource = staticCompositionLocalOf<GlassSource?> { null }
internal val LocalFloatingChromeInset = staticCompositionLocalOf { 0.dp }

@Composable
internal fun glassTier(enabled: Boolean): GlassTier {
    val context = LocalContext.current
    val view = LocalView.current
    val lowRam = remember(context) { context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    var useContrast by remember(context) { mutableStateOf(Build.VERSION.SDK_INT >= 34 && contrast(context)) }
    val disabled = !enabled || Build.VERSION.SDK_INT < 31 || lowRam || !view.isHardwareAccelerated
    if (!disabled) {
        DisposableEffect(context, power) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    saving = power?.isPowerSaveMode == true
                }
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED)
            onDispose { context.unregisterReceiver(receiver) }
        }
        if (Build.VERSION.SDK_INT >= 34) {
            DisposableEffect(context) {
                val manager = context.getSystemService(UiModeManager::class.java)
                val listener = UiModeManager.ContrastChangeListener { useContrast = it > 0f }
                manager?.addContrastChangeListener(context.mainExecutor, listener)
                onDispose { manager?.removeContrastChangeListener(listener) }
            }
        }
    }
    return when {
        disabled || saving || useContrast -> GlassTier.Flat
        Build.VERSION.SDK_INT < 33 || !ValueAnimator.areAnimatorsEnabled() -> GlassTier.Frosted
        else -> GlassTier.Liquid
    }
}

@RequiresApi(34)
private fun contrast(context: Context) =
    (context.getSystemService(UiModeManager::class.java)?.contrast ?: 0f) > 0f

@Composable
internal fun GlassScene(tier: GlassTier, backdrop: @Composable () -> Unit,
    overlay: @Composable BoxScope.() -> Unit) {
    val layer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }) {
            backdrop()
        }
        CompositionLocalProvider(LocalGlassSource provides GlassSource(layer, { origin }, tier)) {
            overlay()
        }
    }
}

@Composable
internal fun Modifier.enfoldGlass(
    surface: Color, edge: Color, movement: () -> Float, lightCenter: (() -> Offset)? = null,
    shape: Shape? = null, tintedControl: Boolean = false, backdropBlur: Dp = 8.dp,
): Modifier {
    val source = LocalGlassSource.current ?: return this
    val layer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    val blurPx = with(LocalDensity.current) { backdropBlur.toPx() }
    val bendPx = with(LocalDensity.current) { 3.dp.toPx() }
    val frosted = remember(blurPx) { BlurEffect(blurPx, blurPx, TileMode.Clamp) }
    val lens = remember(source.tier) {
        if (source.tier == GlassTier.Liquid && Build.VERSION.SDK_INT >= 33) {
            runCatching { Lens() }.getOrNull()
        } else null
    }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawWithContent {
        val backdrop = source.position()
        val radius = size.minDimension / 2f
        val outline = shape?.createOutline(size, layoutDirection, this)
        val clip = when (outline) {
            is Outline.Generic -> outline.path
            is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
            null -> Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius))) }
        }
        clipPath(clip) {
            if (origin != Offset.Unspecified && backdrop != Offset.Unspecified && source.layer.size.width > 0) {
                val offset = origin - backdrop
                val margin = 12.dp.toPx().roundToInt()
                val capture = IntSize(size.width.roundToInt() + 2 * margin, size.height.roundToInt() + 2 * margin)
                layer.record(size = capture) {
                    translate(margin - offset.x, margin - offset.y) { drawLayer(source.layer) }
                }
                layer.renderEffect = if (Build.VERSION.SDK_INT >= 33 && lens != null && movement() < 0.02f)
                    lens.render(size.width, size.height, margin.toFloat(), blurPx, bendPx) ?: frosted
                else frosted
                translate(-margin.toFloat(), -margin.toFloat()) { drawLayer(layer) }
            } else {
                drawRect(surface)
            }
            val darkFace = surface.luminance() < 0.25f
            val tint = when {
                tintedControl || lens == null -> if (darkFace) 0.68f else 0.72f
                darkFace -> 0.56f
                else -> 0.60f
            }
            drawRect(surface.copy(alpha = tint))
            drawRect(Brush.verticalGradient(listOf(
                (if (darkFace) Color.White else Color.Black).copy(alpha = if (darkFace) 0.085f else 0.027f),
                Color.Transparent, Color.Transparent,
            )))
            val strength = movement().coerceIn(0f, 1f)
            if (strength > 0f && lightCenter != null) {
                val focus = lightCenter().takeIf { it != Offset.Unspecified } ?: center
                drawRect(Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.20f * strength), Color.Transparent),
                    center = focus,
                    radius = size.maxDimension.coerceIn(40.dp.toPx(), 180.dp.toPx()),
                ))
            }
            drawPath(clip,
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (darkFace) 0.25f else 0.44f),
                    edge.copy(alpha = if (darkFace) 0.16f else 0.22f))),
                style = Stroke(width = 1.dp.toPx()))
        }
        // Foreground icons and text never traverse the shader.
        drawContent()
    }
}

/** A matching canvas and narrow feather, not a card or a refractive control. */
@Composable
internal fun Modifier.inboxScrollEdge(surface: Color, fade: Dp): Modifier {
    val source = LocalGlassSource.current
    val sample = rememberGraphicsLayer()
    val mask = remember { Paint() }
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    val blurPx = with(LocalDensity.current) { 8.dp.toPx() }
    val frost = remember(blurPx) { BlurEffect(blurPx, blurPx, TileMode.Clamp) }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawWithContent {
        val band = fade.toPx().coerceAtMost(size.height)
        if (band <= 0f) {
            drawContent()
            return@drawWithContent
        }
        val top = size.height - band
        val bandOffset = Offset(0f, top)
        val bandSize = Size(size.width, band)
        val backdrop = source?.position() ?: Offset.Unspecified
        if (source != null && source.tier != GlassTier.Flat && origin != Offset.Unspecified &&
            backdrop != Offset.Unspecified && source.layer.size.width > 0 && size.width > 0f
        ) {
            val offset = origin - backdrop + bandOffset
            val margin = (blurPx * 1.5f).roundToInt()
            sample.record(size = IntSize(size.width.roundToInt() + 2 * margin, band.roundToInt() + 2 * margin)) {
                translate(margin - offset.x, margin - offset.y) { drawLayer(source.layer) }
            }
            sample.renderEffect = frost
            drawContext.canvas.saveLayer(Rect(bandOffset, bandSize), mask)
            translate(-margin.toFloat(), top - margin) { drawLayer(sample) }
            drawRect(
                Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = top, endY = size.height),
                topLeft = bandOffset, size = bandSize, blendMode = BlendMode.DstIn,
            )
            drawContext.canvas.restore()
        }
        drawRect(surface, size = Size(size.width, top))
        drawRect(
            Brush.verticalGradient(
                0f to surface, 0.42f to surface.copy(alpha = 0.82f), 1f to surface.copy(alpha = 0f),
                startY = top, endY = size.height,
            ),
            topLeft = bandOffset, size = bandSize,
        )
        drawContent()
    }
}

@RequiresApi(33)
private class Lens {
    private val shader = RuntimeShader(
        """
        uniform shader content;
        uniform float2 dimensions;
        uniform float margin;
        uniform float strength;

        half4 main(float2 p) {
            float2 center = dimensions * 0.5;
            float2 q = p - float2(margin) - center;
            float r = center.y;
            float2 axis = float2(clamp(q.x, -(center.x - r), center.x - r), 0.0);
            float2 radial = q - axis;
            float distance = length(radial);
            float rim = smoothstep(r * 0.53, r, distance);
            float2 bend = radial / max(distance, 1.0) * rim * rim * strength;
            return content.eval(p - bend);
        }
        """.trimIndent(),
    )
    private var effect: androidx.compose.ui.graphics.RenderEffect? = null
    private var previous = emptyList<Float>()

    fun render(width: Float, height: Float, padding: Float, blur: Float, bend: Float): androidx.compose.ui.graphics.RenderEffect? {
        val current = listOf(width, height, padding, blur, bend)
        if (current != previous) {
            shader.setFloatUniform("dimensions", width, height)
            shader.setFloatUniform("margin", padding)
            shader.setFloatUniform("strength", bend)
            effect = runCatching {
                // Blur before bending once. Sparse offset samples of sharp text produce visible duplicate edges.
                val backdropBlur = RenderEffect.createBlurEffect(blur, blur, android.graphics.Shader.TileMode.CLAMP)
                val lens = RenderEffect.createRuntimeShaderEffect(shader, "content")
                RenderEffect.createChainEffect(lens, backdropBlur).asComposeRenderEffect()
            }.getOrNull()
            previous = current
        }
        return effect
    }
}
