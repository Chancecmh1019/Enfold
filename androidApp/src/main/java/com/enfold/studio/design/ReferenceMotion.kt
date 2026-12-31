package com.enfold.studio.design

import androidx.compose.animation.core.SpringSpec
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
    fun <T> effects(): SpringSpec<T> = spring(effectsFastMillis)
    fun <T> glass(): SpringSpec<T> = spring(glassMillis, glassBounce)

    private fun <T> spring(duration: Int, bounce: Float = 0f): SpringSpec<T> =
        spring(dampingRatio = 1f - bounce, stiffness = stiffness(duration))

    fun stiffness(duration: Int): Float {
        val radiansPerSecond = (2.0 * PI * 1000.0) / duration
        return (radiansPerSecond * radiansPerSecond).toFloat()
    }
}
