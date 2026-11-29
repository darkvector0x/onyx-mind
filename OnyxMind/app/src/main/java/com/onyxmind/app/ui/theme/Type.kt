package com.onyxmind.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.onyxmind.app.R

val FigtreeFontFamily = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold),
)

private fun figtreeStyle(
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight,
    letterSpacing: TextUnit = 0.sp,
) = TextStyle(
    fontFamily = FigtreeFontFamily,
    fontWeight = fontWeight,
    fontSize = fontSize,
    lineHeight = lineHeight,
    letterSpacing = letterSpacing,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

val OnyxTypography = Typography(
    displaySmall = figtreeStyle(32.sp, 38.sp, FontWeight.SemiBold, (-1.1).sp),
    headlineLarge = figtreeStyle(30.sp, 36.sp, FontWeight.SemiBold, (-1.0).sp),
    headlineMedium = figtreeStyle(28.sp, 33.sp, FontWeight.SemiBold, (-0.98).sp),
    headlineSmall = figtreeStyle(24.sp, 29.sp, FontWeight.SemiBold, (-0.72).sp),
    titleLarge = figtreeStyle(22.sp, 27.sp, FontWeight.SemiBold, (-0.66).sp),
    titleMedium = figtreeStyle(18.sp, 22.sp, FontWeight.SemiBold, (-0.36).sp),
    titleSmall = figtreeStyle(16.sp, 21.sp, FontWeight.SemiBold, (-0.24).sp),
    bodyLarge = figtreeStyle(16.sp, 25.sp, FontWeight.Normal),
    bodyMedium = figtreeStyle(14.sp, 22.sp, FontWeight.Normal),
    bodySmall = figtreeStyle(12.sp, 18.sp, FontWeight.Normal),
    labelLarge = figtreeStyle(15.sp, 20.sp, FontWeight.SemiBold),
    labelMedium = figtreeStyle(12.sp, 17.sp, FontWeight.Medium),
    labelSmall = figtreeStyle(12.sp, 16.sp, FontWeight.Medium),
)

object OnyxTechnicalTypography {
    val Eyebrow = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 1.56.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val Metadata = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 1.08.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val Numeric = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontFeatureSettings = "tnum",
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
}
