package com.enfold.studio.design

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
    val card = RoundedCornerShape(20.dp)
    val pill = RoundedCornerShape(50)
    val sheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    val light = lightColorScheme(
        primary = Color(0xFF993B28),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF9DAD1),
        onPrimaryContainer = Color(0xFF41190F),
        inversePrimary = Color(0xFFFFB4A3),
        secondary = Color(0xFF765348),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF1E5DE),
        onSecondaryContainer = Color(0xFF372019),
        tertiary = Color(0xFF365E51),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD1E9DF),
        onTertiaryContainer = Color(0xFF0C2B23),
        background = Color(0xFFF7F3EF),
        onBackground = Color(0xFF241C19),
        surface = Color(0xFFFFFDFC),
        onSurface = Color(0xFF241C19),
        surfaceVariant = Color(0xFFEFE5DE),
        onSurfaceVariant = Color(0xFF63544E),
        surfaceTint = Color(0xFF993B28),
        inverseSurface = Color(0xFF362D29),
        inverseOnSurface = Color(0xFFFFF1EB),
        error = Color(0xFFB3261E),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        outline = Color(0xFF84736C),
        outlineVariant = Color(0xFFDCCFC8),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFFFFDFC),
        surfaceDim = Color(0xFFE3D9D2),
        surfaceContainer = Color(0xFFF4EBE5),
        surfaceContainerHigh = Color(0xFFF0E5DD),
        surfaceContainerHighest = Color(0xFFEADFD7),
        surfaceContainerLow = Color(0xFFFBF6F2),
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
        primary = Color(0xFFFFB4A3),
        onPrimary = Color(0xFF521C12),
        primaryContainer = Color(0xFF712C1F),
        onPrimaryContainer = Color(0xFFFFDAD1),
        inversePrimary = Color(0xFF993B28),
        secondary = Color(0xFFE5BFB3),
        onSecondary = Color(0xFF44281F),
        secondaryContainer = Color(0xFF44352F),
        onSecondaryContainer = Color(0xFFF9EDE7),
        tertiary = Color(0xFFAECFC3),
        onTertiary = Color(0xFF14372F),
        tertiaryContainer = Color(0xFF304B42),
        onTertiaryContainer = Color(0xFFD1E9DF),
        background = Color(0xFF131110),
        onBackground = Color(0xFFF9EDE7),
        surface = Color(0xFF24201E),
        onSurface = Color(0xFFF9EDE7),
        surfaceVariant = Color(0xFF39312D),
        onSurfaceVariant = Color(0xFFD9C6BE),
        surfaceTint = Color(0xFFFFB4A3),
        inverseSurface = Color(0xFFEFE4DD),
        inverseOnSurface = Color(0xFF382F2B),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFFA6948B),
        outlineVariant = Color(0xFF594B45),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF403834),
        surfaceDim = Color(0xFF131110),
        surfaceContainer = Color(0xFF27211E),
        surfaceContainerHigh = Color(0xFF302824),
        surfaceContainerHighest = Color(0xFF3B332F),
        surfaceContainerLow = Color(0xFF201B18),
        surfaceContainerLowest = Color(0xFF100D0B),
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

@Composable
internal fun EnfoldTheme(dynamic: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colors = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) EnfoldDesign.dark else EnfoldDesign.light
    val canvas = androidx.compose.animation.animateColorAsState(colors.background, label = "Canvas")
    MaterialTheme(colorScheme = colors.copy(background = canvas.value), typography = enfoldTypography(), content = content)
}

internal fun appearancePreferences(context: Context) =
    context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

internal const val DYNAMIC_COLOR = "dynamic_color"
