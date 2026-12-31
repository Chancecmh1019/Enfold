package com.enfold.studio.design

import com.enfold.studio.R
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis

// A single cmap provides bundled glyphs in mixed-script runs even on API 26–28.
// Android handles color emoji and characters outside the bundled coverage.
private val EnfoldSerif = FontFamily(
    Font(R.font.enfold_serif_regular),
    Font(R.font.enfold_serif_bold, androidx.compose.ui.text.font.FontWeight.Bold),
)

private fun TextStyle.withEnfoldSerif(): TextStyle =
    copy(fontFamily = EnfoldSerif, fontSynthesis = FontSynthesis.None)

private val EnfoldTypography = Typography().let { scale ->
    Typography(
        displayLarge = scale.displayLarge.withEnfoldSerif(),
        displayMedium = scale.displayMedium.withEnfoldSerif(),
        displaySmall = scale.displaySmall.withEnfoldSerif(),
        headlineLarge = scale.headlineLarge.withEnfoldSerif(),
        headlineMedium = scale.headlineMedium.withEnfoldSerif(),
        headlineSmall = scale.headlineSmall.withEnfoldSerif(),
        titleLarge = scale.titleLarge.withEnfoldSerif(),
        titleMedium = scale.titleMedium.withEnfoldSerif(),
        titleSmall = scale.titleSmall.withEnfoldSerif(),
        bodyLarge = scale.bodyLarge.withEnfoldSerif(),
        bodyMedium = scale.bodyMedium.withEnfoldSerif(),
        bodySmall = scale.bodySmall.withEnfoldSerif(),
        labelLarge = scale.labelLarge.withEnfoldSerif(),
        labelMedium = scale.labelMedium.withEnfoldSerif(),
        labelSmall = scale.labelSmall.withEnfoldSerif(),
    )
}

internal fun enfoldTypography(): Typography = EnfoldTypography
