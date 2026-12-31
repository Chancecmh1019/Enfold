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
    val small = 8.dp
    val medium = 12.dp
    val large = 16.dp
    val section = 24.dp
    val card = RoundedCornerShape(20.dp)
    val pill = RoundedCornerShape(50)
    val sheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

    val light = lightColorScheme(
        background = Color(0xFFF3F4F1), surface = Color(0xFFFFFFFF),
        onBackground = Color(0xFF1B201E), onSurface = Color(0xFF1B201E),
        primary = Color(0xFF1F5C4A), onPrimary = Color.White,
        secondary = Color(0xFF426054), onSecondary = Color.White,
        primaryContainer = Color(0xFFD4E9DF), onPrimaryContainer = Color(0xFF184B3B),
        secondaryContainer = Color(0xFFE5E9E4), onSecondaryContainer = Color(0xFF1B201E),
        onSurfaceVariant = Color(0xFF56605B), surfaceVariant = Color(0xFFE5E9E4),
        surfaceContainerLow = Color(0xFFFFFFFF), surfaceContainer = Color(0xFFE9ECE7),
        surfaceContainerHigh = Color(0xFFE5E9E4), outline = Color(0xFF68766E),
        outlineVariant = Color(0xFFD6DDD7),
        inverseSurface = Color(0xFF26332D), inverseOnSurface = Color(0xFFF3F4F1),
    )
    val dark = darkColorScheme(
        background = Color(0xFF111412), surface = Color(0xFF1D221F),
        onBackground = Color(0xFFECEFEA), onSurface = Color(0xFFECEFEA),
        primary = Color(0xFF9FD8C2), onPrimary = Color(0xFF14372C),
        secondary = Color(0xFFACCABB), onSecondary = Color(0xFF20372D),
        primaryContainer = Color(0xFF27473B), onPrimaryContainer = Color(0xFFD2F0E2),
        secondaryContainer = Color(0xFF2B342E), onSecondaryContainer = Color(0xFFECEFEA),
        onSurfaceVariant = Color(0xFFB5BFB8), surfaceVariant = Color(0xFF2B342E),
        surfaceContainerLow = Color(0xFF1D221F), surfaceContainer = Color(0xFF191F1B),
        surfaceContainerHigh = Color(0xFF2B342E), outline = Color(0xFF929E96),
        outlineVariant = Color(0xFF3E4941),
        inverseSurface = Color(0xFFD8E6DE), inverseOnSurface = Color(0xFF1B201E),
    )
}

@Composable
internal fun EnfoldTheme(dynamic: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colors = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) EnfoldDesign.dark else EnfoldDesign.light
    MaterialTheme(colorScheme = colors, typography = enfoldTypography(), content = content)
}

internal fun appearancePreferences(context: Context) =
    context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

internal const val DYNAMIC_COLOR = "dynamic_color"
