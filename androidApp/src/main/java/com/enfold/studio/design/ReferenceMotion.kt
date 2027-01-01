package com.enfold.studio.design

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.spring
import kotlin.math.PI

// Mornye e5de828 lib/theme/app_motion.dart uses Flutter 3.50.4's unit-mass
// duration/bounce parameterization, rather than preset Compose stiffness.
internal object ReferenceMotion {
    const val fastMillis = 250
    const val standardMillis = 350
    const val slowMillis = 500
    const val effectsFastMillis = 150
    const val glassMillis = 300
    const val glassBounce = 0.25f

    fun <T> fast(): SpringSpec<T> = spring(fastMillis)
    fun <T> standard(): SpringSpec<T> = spring(standardMillis)
    fun <T> slow(): SpringSpec<T> = spring(slowMillis)
    fun <T> reveal() = tween<T>(durationMillis = 210, easing = FastOutSlowInEasing)
    fun <T> meter() = tween<T>(durationMillis = 90)
    fun <T> effects(): SpringSpec<T> = spring(effectsFastMillis)
    fun <T> glass(): SpringSpec<T> = spring(glassMillis, glassBounce)

    private fun <T> spring(duration: Int, bounce: Float = 0f): SpringSpec<T> =
        spring(dampingRatio = 1f - bounce, stiffness = stiffness(duration))

    fun stiffness(duration: Int): Float {
        val radiansPerSecond = (2.0 * PI * 1000.0) / duration
        return (radiansPerSecond * radiansPerSecond).toFloat()
    }
}

/** Animate only painting, not measured size or scroll position. The Compose frame clock honors system motion scale. */
@Composable
internal fun Modifier.enfoldReveal(trigger: Any?, lift: Dp = 0.dp): Modifier {
    val progress = remember(trigger) { Animatable(0f) }
    val liftPx = with(LocalDensity.current) { lift.toPx() }
    LaunchedEffect(progress) { progress.animateTo(1f, ReferenceMotion.reveal()) }
    return graphicsLayer {
        alpha = progress.value
        translationY = liftPx * (1f - progress.value)
    }
}


// Keep scroll and focus owners mounted; only the incoming surface is painted in motion.
@Composable
internal fun Modifier.enfoldPageEnter(
    route: Any, reverse: Boolean = false, animateInitial: Boolean = true,
): Modifier {
    val animate = android.animation.ValueAnimator.areAnimatorsEnabled()
    val mounted = remember { mutableStateOf(false) }
    val progress = remember(route, animate) {
        Animatable(if (animate && (animateInitial || mounted.value)) 0f else 1f)
    }
    val direction = (if (reverse) -1 else 1) *
        (if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1)
    val distance = with(LocalDensity.current) { 24.dp.toPx() } * direction
    LaunchedEffect(progress) {
        mounted.value = true
        if (animate && progress.value < 1f) progress.animateTo(1f, ReferenceMotion.reveal())
    }
    return graphicsLayer {
        alpha = 0.25f + progress.value * 0.75f
        translationX = distance * (1f - progress.value)
    }
}


/** Follow the physical arrows in the collection navigation reference. */
internal fun collectionPageSlide(opening: Boolean): ContentTransform {
    val direction = if (opening) 1 else -1
    return slideInHorizontally(ReferenceMotion.reveal()) { width -> -direction * width } togetherWith
        slideOutHorizontally(ReferenceMotion.reveal()) { width -> direction * width }
}
