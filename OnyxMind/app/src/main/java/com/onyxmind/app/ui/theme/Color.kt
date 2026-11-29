package com.onyxmind.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

object OnyxColors {
    val Ink = Color(0xFF0A0A0A)
    val Surface = Color(0xFF111311)
    val SurfaceRaised = Color(0xFF181B19)
    val SurfaceHover = Color(0xFF141714)
    val Navigation = Color(0xF50D0F0D)

    val Green = Color(0xFF22C55E)
    val GreenHover = Color(0xFF4ADE80)
    val GreenSoft = Color(0xFF12341F)
    val GreenBorder = Color(0xFF286640)
    val GreenSecondary = Color(0xFF102217)
    val GreenPanel = Color(0xFF101D14)
    val GreenUserBubble = Color(0xFF163320)
    val GreenToast = Color(0xFF17231A)
    val GreenGlowCenter = Color(0x47173320)

    val OffWhite = Color(0xFFE9EBE5)
    val Muted = Color(0xFF9BA29C)
    val Line = Color(0xFF2B302C)
    val ButtonText = Color(0xFF06130B)

    val Warning = Color(0xFFF3B65B)
    val WarningSoft = Color(0xFF342819)
    val WarningBorder = Color(0xFF785C35)
    val Danger = Color(0xFFF0A29C)
    val DangerSoft = Color(0xFF221614)
    val DangerBorder = Color(0xFF68443F)
}

internal val OnyxColorScheme = darkColorScheme(
    primary = OnyxColors.Green,
    onPrimary = OnyxColors.ButtonText,
    primaryContainer = OnyxColors.GreenSoft,
    onPrimaryContainer = OnyxColors.Green,
    secondary = OnyxColors.GreenHover,
    onSecondary = OnyxColors.ButtonText,
    secondaryContainer = OnyxColors.GreenSecondary,
    onSecondaryContainer = OnyxColors.Green,
    tertiary = OnyxColors.Warning,
    onTertiary = OnyxColors.Ink,
    tertiaryContainer = OnyxColors.WarningSoft,
    onTertiaryContainer = OnyxColors.Warning,
    background = OnyxColors.Ink,
    onBackground = OnyxColors.OffWhite,
    surface = OnyxColors.Surface,
    onSurface = OnyxColors.OffWhite,
    surfaceVariant = OnyxColors.SurfaceRaised,
    onSurfaceVariant = OnyxColors.Muted,
    surfaceTint = OnyxColors.Green,
    inverseSurface = OnyxColors.OffWhite,
    inverseOnSurface = OnyxColors.Ink,
    inversePrimary = OnyxColors.GreenSoft,
    error = OnyxColors.Danger,
    onError = OnyxColors.Ink,
    errorContainer = OnyxColors.DangerSoft,
    onErrorContainer = OnyxColors.Danger,
    outline = OnyxColors.Line,
    outlineVariant = OnyxColors.Line,
    scrim = Color(0xB8000000),
    surfaceBright = OnyxColors.SurfaceRaised,
    surfaceDim = OnyxColors.Ink,
    surfaceContainer = OnyxColors.Surface,
    surfaceContainerHigh = OnyxColors.SurfaceRaised,
    surfaceContainerHighest = OnyxColors.SurfaceHover,
    surfaceContainerLow = OnyxColors.Ink,
    surfaceContainerLowest = OnyxColors.Ink,
)
