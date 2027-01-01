package com.enfold.studio.design

import com.enfold.studio.LocalEnfoldPreferences

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

internal object EnfoldDesign {
    val tiny = 4.dp
    val small = 8.dp
    val medium = 12.dp
    val large = 16.dp
    val section = 24.dp
    val card = RoundedCornerShape(28.dp)
    val input = RoundedCornerShape(20.dp)
    val pill = RoundedCornerShape(50)
    val sheet = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)

    val light = lightColorScheme(
        primary = Color(0xFF0B6B58),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFCDEDE2),
        onPrimaryContainer = Color(0xFF00201A),
        inversePrimary = Color(0xFFFFB4A3),
        secondary = Color(0xFF765348),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE3E9E7),
        onSecondaryContainer = Color(0xFF16201D),
        tertiary = Color(0xFF365E51),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD1E9DF),
        onTertiaryContainer = Color(0xFF0C2B23),
        background = Color(0xFFF2F4F5),
        onBackground = Color(0xFF14181A),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF14181A),
        surfaceVariant = Color(0xFFE6EAEB),
        onSurfaceVariant = Color(0xFF545D60),
        surfaceTint = Color(0xFF0B6B58),
        inverseSurface = Color(0xFF362D29),
        inverseOnSurface = Color(0xFFFFF1EB),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        outline = Color(0xFF737C7F),
        outlineVariant = Color(0xFFD5DBDD),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFFFFDFC),
        surfaceDim = Color(0xFFE3D9D2),
        surfaceContainer = Color(0xFFECEFF0),
        surfaceContainerHigh = Color(0xFFE6EAEB),
        surfaceContainerHighest = Color(0xFFDFE4E5),
        surfaceContainerLow = Color(0xFFFAFBFB),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        primaryFixed = Color(0xFFFFDAD1),
        primaryFixedDim = Color(0xFFFFB4A3),
        onPrimaryFixed = Color(0xFF3C0800),
        onPrimaryFixedVariant = Color(0xFF80281A),
        secondaryFixed = Color(0xFFF6DDD5),
        secondaryFixedDim = Color(0xFFD9C2B9),
        onSecondaryFixed = Color(0xFF2A1813),
        onSecondaryFixedVariant = Color(0xFF60443D),
        tertiaryFixed = Color(0xFFD1E9DF),
        tertiaryFixedDim = Color(0xFFAECFC3),
        onTertiaryFixed = Color(0xFF09221B),
        onTertiaryFixedVariant = Color(0xFF304B42),
    )
    val dark = darkColorScheme(
        primary = Color(0xFF7FDBC2),
        onPrimary = Color(0xFF00382D),
        primaryContainer = Color(0xFF0F4F42),
        onPrimaryContainer = Color(0xFFCDEDE2),
        inversePrimary = Color(0xFF993B28),
        secondary = Color(0xFFE5BFB3),
        onSecondary = Color(0xFF44281F),
        secondaryContainer = Color(0xFF2A3230),
        onSecondaryContainer = Color(0xFFE3E9E7),
        tertiary = Color(0xFFAECFC3),
        onTertiary = Color(0xFF14372F),
        tertiaryContainer = Color(0xFF304B42),
        onTertiaryContainer = Color(0xFFD1E9DF),
        background = Color(0xFF1B1B1B),
        onBackground = Color(0xFFE8E8E8),
        surface = Color(0xFF232323),
        onSurface = Color(0xFFE8E8E8),
        surfaceVariant = Color(0xFF323232),
        onSurfaceVariant = Color(0xFFCBCBCB),
        surfaceTint = Color(0xFF7FDBC2),
        inverseSurface = Color(0xFFEFE4DD),
        inverseOnSurface = Color(0xFF382F2B),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF8A9396),
        outlineVariant = Color(0xFF3A4144),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF3B3B3B),
        surfaceDim = Color(0xFF1B1B1B),
        surfaceContainer = Color(0xFF292929),
        surfaceContainerHigh = Color(0xFF303030),
        surfaceContainerHighest = Color(0xFF383838),
        surfaceContainerLow = Color(0xFF252525),
        surfaceContainerLowest = Color(0xFF191919),
        primaryFixed = Color(0xFFFFDAD1),
        primaryFixedDim = Color(0xFFFFB4A3),
        onPrimaryFixed = Color(0xFF3C0800),
        onPrimaryFixedVariant = Color(0xFF80281A),
        secondaryFixed = Color(0xFFF6DDD5),
        secondaryFixedDim = Color(0xFFD9C2B9),
        onSecondaryFixed = Color(0xFF2A1813),
        onSecondaryFixedVariant = Color(0xFF60443D),
        tertiaryFixed = Color(0xFFD1E9DF),
        tertiaryFixedDim = Color(0xFFAECFC3),
        onTertiaryFixed = Color(0xFF09221B),
        onTertiaryFixedVariant = Color(0xFF304B42),
    )
}

/** Preserve wallpaper accents while keeping dark content surfaces neutral and readable. */
private fun ColorScheme.withNeutralDarkSurfaces(): ColorScheme {
    val neutral = EnfoldDesign.dark
    return copy(
        background = neutral.background, onBackground = neutral.onBackground,
        surface = neutral.surface, onSurface = neutral.onSurface,
        surfaceVariant = neutral.surfaceVariant, onSurfaceVariant = neutral.onSurfaceVariant,
        surfaceDim = neutral.surfaceDim, surfaceBright = neutral.surfaceBright,
        surfaceContainerLowest = neutral.surfaceContainerLowest,
        surfaceContainerLow = neutral.surfaceContainerLow, surfaceContainer = neutral.surfaceContainer,
        surfaceContainerHigh = neutral.surfaceContainerHigh, surfaceContainerHighest = neutral.surfaceContainerHighest,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EnfoldTheme(dynamic: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val preferences = LocalEnfoldPreferences.current
    val dark = preferences.theme.isDark(isSystemInDarkTheme())
    val colors = if (Build.VERSION.SDK_INT >= 31 && dynamic && preferences.dynamic) {
        if (dark) dynamicDarkColorScheme(context).withNeutralDarkSurfaces() else dynamicLightColorScheme(context)
    } else if (dark) EnfoldDesign.dark else EnfoldDesign.light
    val canvas = androidx.compose.animation.animateColorAsState(colors.background, label = "Canvas")
    val tier = glassTier(enabled = true)
    androidx.compose.runtime.CompositionLocalProvider(LocalControlGlass provides tier) {
        MaterialExpressiveTheme(colorScheme = colors.copy(background = canvas.value),
            motionScheme = MotionScheme.standard(), typography = enfoldTypography(), content = content)
    }
}

internal fun appearancePreferences(context: Context) =
    context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
