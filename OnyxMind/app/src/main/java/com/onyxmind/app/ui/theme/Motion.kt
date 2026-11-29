package com.onyxmind.app.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

object OnyxMotion {
    const val Fast = 160
    const val Standard = 220
    const val Slow = 400
}

val LocalOnyxReducedMotion = staticCompositionLocalOf { false }

@Composable
fun <T> onyxAnimationSpec(
    durationMillis: Int = OnyxMotion.Standard,
): FiniteAnimationSpec<T> = if (LocalOnyxReducedMotion.current) {
    snap()
} else {
    tween(durationMillis = durationMillis)
}
