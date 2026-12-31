package com.enfold.studio.design

import com.enfold.studio.R
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// A single cmap provides bundled glyphs in mixed-script runs even on API 26–28.
// Android handles color emoji and characters outside the bundled coverage.
private val EnfoldSerif = FontFamily(
    Font(R.font.enfold_serif_regular),
    Font(R.font.enfold_serif_bold, androidx.compose.ui.text.font.FontWeight.Bold),
)

// Role sizes, tracking and weights come from Mornye's TextTheme and its
// inherited Flutter 3.50.4 Cupertino text styles. The Enfold font is retained.
private fun role(size: Int, tracking: Float, weight: Int = 400): TextStyle =
    TextStyle(
        fontFamily = EnfoldSerif,
        fontSynthesis = FontSynthesis.None,
        fontSize = size.sp,
        letterSpacing = tracking.sp,
        fontWeight = FontWeight(weight),
    )

private val EnfoldTypography = Typography(
    displayLarge = role(57, 0.38f, 700),
    displayMedium = role(45, 0.38f, 700),
    displaySmall = role(36, 0.38f, 700),
    headlineLarge = role(34, 0.38f, 700),
    headlineMedium = role(28, 0.36f, 700),
    headlineSmall = role(22, 0.35f, 700),
    titleLarge = role(20, 0.38f, 600),
    titleMedium = role(17, -0.41f, 500),
    titleSmall = role(15, -0.23f, 600),
    bodyLarge = role(17, -0.41f),
    bodyMedium = role(15, -0.23f),
    bodySmall = role(13, -0.08f),
    labelLarge = role(17, -0.41f, 600),
    labelMedium = role(13, -0.08f, 500),
    labelSmall = role(11, -0.24f, 500),
)

internal fun enfoldTypography(): Typography = EnfoldTypography

internal fun navigationCaption(): TextStyle = role(11, -0.12f, 500)
