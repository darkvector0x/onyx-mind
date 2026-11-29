package com.onyxmind.app.ui.theme

import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
fun OnyxMindTheme(
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    CompositionLocalProvider(
        LocalOnyxSpacing provides OnyxSpacing(),
        LocalOnyxReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = OnyxColorScheme,
            typography = OnyxTypography,
            shapes = OnyxShapes,
            content = content,
        )
    }
}

object OnyxTheme {
    val spacing: OnyxSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalOnyxSpacing.current

    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalOnyxReducedMotion.current
}
