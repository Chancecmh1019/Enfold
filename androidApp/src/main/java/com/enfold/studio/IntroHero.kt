package com.enfold.studio

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.enfold.studio.design.Editorial

private enum class IntroForm { Petal, Leaf, Fold }
private data class IntroShape(val form: IntroForm, val x: Float, val y: Float, val width: Float,
    val tilt: Float, val ink: Int, val travel: Float)

private fun IntroStage.figures() = when (this) {
    IntroStage.Language, IntroStage.Welcome -> listOf(
        IntroShape(IntroForm.Petal, .48f, .51f, .69f, -14f, 0, 1f),
        IntroShape(IntroForm.Leaf, .28f, .68f, .39f, 28f, 1, -.75f),
        IntroShape(IntroForm.Fold, .72f, .33f, .32f, 9f, 2, .5f),
    )
    IntroStage.Capture -> listOf(
        IntroShape(IntroForm.Fold, .44f, .53f, .64f, -19f, 1, -.75f),
        IntroShape(IntroForm.Fold, .52f, .47f, .61f, 15f, 0, 1f),
        IntroShape(IntroForm.Leaf, .71f, .67f, .30f, -28f, 2, -.55f),
    )
    IntroStage.Permissions -> listOf(
        IntroShape(IntroForm.Leaf, .51f, .52f, .72f, 18f, 0, .65f),
        IntroShape(IntroForm.Petal, .33f, .45f, .37f, -22f, 1, -.9f),
        IntroShape(IntroForm.Leaf, .68f, .61f, .30f, 46f, 2, .5f),
    )
    IntroStage.Appearance -> listOf(
        IntroShape(IntroForm.Petal, .43f, .49f, .67f, 32f, 1, 1f),
        IntroShape(IntroForm.Petal, .58f, .52f, .58f, -2f, 0, -.75f),
        IntroShape(IntroForm.Fold, .72f, .70f, .28f, 20f, 2, .65f),
    )
    IntroStage.Models -> listOf(
        IntroShape(IntroForm.Fold, .48f, .49f, .66f, -27f, 0, .95f),
        IntroShape(IntroForm.Leaf, .33f, .68f, .31f, 14f, 1, -.65f),
        IntroShape(IntroForm.Petal, .68f, .33f, .34f, 28f, 2, .75f),
    )
    IntroStage.Restore -> listOf(
        IntroShape(IntroForm.Leaf, .48f, .53f, .71f, -18f, 1, 1f),
        IntroShape(IntroForm.Fold, .53f, .50f, .53f, 9f, 0, -.75f),
        IntroShape(IntroForm.Leaf, .71f, .30f, .30f, 13f, 2, .5f),
    )
    IntroStage.Ready -> listOf(
        IntroShape(IntroForm.Fold, .47f, .54f, .65f, -8f, 1, .75f),
        IntroShape(IntroForm.Petal, .54f, .47f, .65f, 12f, 0, 1f),
        IntroShape(IntroForm.Leaf, .73f, .64f, .29f, 31f, 2, -.6f),
    )
}

@Composable
internal fun IntroHero(stage: IntroStage, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val background = when (stage) {
        IntroStage.Language, IntroStage.Welcome, IntroStage.Ready -> colors.surfaceContainerHigh
        IntroStage.Capture, IntroStage.Appearance, IntroStage.Models -> colors.secondaryContainer
        IntroStage.Permissions, IntroStage.Restore -> colors.tertiaryContainer
    }
    val inks = listOf(colors.primary, colors.tertiary.copy(alpha = .62f), colors.secondary.copy(alpha = .78f))
    val border = colors.onSurface.copy(alpha = .14f)
    val shapes = remember(stage) { stage.figures() }
    val animation = rememberIntroMotion()
    val drift = if (animation) {
        rememberInfiniteTransition(label = "Intro forms").animateFloat(
            initialValue = -12f, targetValue = 12f,
            animationSpec = infiniteRepeatable(tween(10200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "Intro form rotation",
        )
    } else null
    Surface(modifier, shape = Editorial.featureShape, color = background) {
        Canvas(Modifier.fillMaxSize()) {
            val frame = size.minDimension
            val axis = Offset(size.width / 2f, size.height / 2f)
            val center = Offset(axis.x - frame / 2, axis.y - frame / 2)
            drawOval(border, topLeft = axis - Offset(frame * .48f, frame * .32f),
                size = Size(frame * .96f, frame * .64f), style = Stroke(.8.dp.toPx()))
            drawOval(border, topLeft = axis - Offset(frame * .54f, frame * .40f),
                size = Size(frame * 1.08f, frame * .80f), style = Stroke(.8.dp.toPx()))
            drawCircle(border, frame * .018f, center + Offset(frame * .16f, frame * .28f))
            drawCircle(border, frame * .012f, center + Offset(frame * .78f, frame * .77f))
            val angle = drift?.value ?: 0f
            for (figure in shapes) {
                val position = center + Offset(frame * figure.x, frame * figure.y)
                val radius = frame * figure.width / 2f
                rotate(figure.tilt + angle * figure.travel, pivot = position) {
                    drawIntroForm(figure.form, position, radius, inks[figure.ink])
                }
            }
        }
    }
}

private fun DrawScope.drawIntroForm(form: IntroForm, center: Offset, radius: Float, color: Color) {
    val path = Path()
    fun head(x: Float, y: Float) = path.moveTo(center.x + radius * x, center.y + radius * y)
    fun bend(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float) = path.cubicTo(
        center.x + radius * a, center.y + radius * b, center.x + radius * c, center.y + radius * d,
        center.x + radius * e, center.y + radius * f,
    )
    when (form) {
        IntroForm.Petal -> {
            head(-.89f, -.17f)
            bend(-.89f, -.56f, -.62f, -.71f, -.42f, -.63f)
            bend(-.20f, -.52f, -.20f, -.87f, .16f, -.84f)
            bend(.43f, -.83f, .47f, -.55f, .71f, -.47f)
            bend(1f, -.37f, .98f, -.03f, .81f, .19f)
            bend(.65f, .39f, .78f, .65f, .46f, .75f)
            bend(.15f, .90f, .01f, .62f, -.30f, .66f)
            bend(-.65f, .71f, -.89f, .42f, -.86f, .19f)
            bend(-.82f, .05f, -.89f, -.04f, -.89f, -.17f)
        }
        IntroForm.Leaf -> {
            head(-.93f, .03f)
            bend(-.84f, -.33f, -.40f, -.63f, .08f, -.69f)
            bend(.42f, -.72f, .70f, -.71f, .92f, -.56f)
            bend(1.01f, -.48f, .97f, -.28f, .88f, -.10f)
            bend(.71f, .24f, .14f, .67f, -.28f, .70f)
            bend(-.67f, .74f, -1.02f, .47f, -.93f, .03f)
        }
        IntroForm.Fold -> {
            head(-.90f, -.05f)
            bend(-.92f, -.43f, -.63f, -.66f, -.15f, -.65f)
            bend(.14f, -.64f, .36f, -.82f, .64f, -.69f)
            bend(.96f, -.55f, .88f, -.12f, .91f, .21f)
            bend(.96f, .56f, .64f, .66f, .36f, .64f)
            bend(.07f, .61f, -.09f, .87f, -.41f, .77f)
            bend(-.71f, .68f, -.87f, .46f, -.90f, -.05f)
        }
    }
    path.close()
    drawPath(path, color)
}

@Composable
private fun rememberIntroMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var enabled by remember(resolver) { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                enabled = ValueAnimator.areAnimatorsEnabled()
            }
        }
        val watching = runCatching {
            resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        }.isSuccess
        onDispose { if (watching) resolver.unregisterContentObserver(observer) }
    }
    return enabled
}
