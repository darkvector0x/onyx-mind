package com.onyxmind.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class OnyxSpacing(
    val xs: Dp = 4.dp,
    val small: Dp = 8.dp,
    val mediumSmall: Dp = 12.dp,
    val medium: Dp = 16.dp,
    val large: Dp = 20.dp,
    val extraLarge: Dp = 24.dp,
    val xxl: Dp = 32.dp,
)

object OnyxDimensions {
    val ScreenHorizontal = 20.dp
    val ButtonHeight = 52.dp
    val IconButtonSize = 48.dp
    val IconSize = 20.dp
    val BorderWidth = 1.dp
    val BottomNavigationHeight = 68.dp
}

val LocalOnyxSpacing = staticCompositionLocalOf { OnyxSpacing() }
