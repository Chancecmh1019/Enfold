package com.enfold.studio.design

import com.enfold.studio.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale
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

private val JapaneseSerif = FontFamily(Font(R.font.enfold_serif_ja_regular), Font(R.font.enfold_serif_ja_bold, FontWeight.Bold))
private val KoreanSerif = FontFamily(Font(R.font.enfold_serif_ko_regular), Font(R.font.enfold_serif_ko_bold, FontWeight.Bold))

internal fun enfoldSerifFamily(locale: Locale?): FontFamily = when (locale?.language) {
    "ja" -> JapaneseSerif
    "ko" -> KoreanSerif
    else -> EnfoldSerif
}

// Role sizes, tracking and weights come from Mornye's TextTheme and its
// inherited Flutter 3.50.4 Cupertino text styles. The Enfold font is retained.
private fun FontFamily.role(size: Int, tracking: Float, weight: Int = 400): TextStyle =
    TextStyle(
        fontFamily = this,
        fontSynthesis = FontSynthesis.None,
        fontSize = size.sp,
        letterSpacing = tracking.sp,
        fontWeight = FontWeight(weight),
    )

private fun FontFamily.typography() = Typography(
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

private val DefaultTypography = EnfoldSerif.typography()
private val JapaneseTypography = JapaneseSerif.typography()
private val KoreanTypography = KoreanSerif.typography()

@Composable
internal fun enfoldTypography(): Typography = when (LocalConfiguration.current.locales[0].language) {
    "ja" -> JapaneseTypography
    "ko" -> KoreanTypography
    else -> DefaultTypography
}

@Composable
internal fun navigationCaption(): TextStyle =
    enfoldSerifFamily(LocalConfiguration.current.locales[0]).role(11, -0.12f, 500)
