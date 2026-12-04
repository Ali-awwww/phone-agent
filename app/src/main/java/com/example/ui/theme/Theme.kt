package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Apple dark scheme — v1.0.29 restyle (Ali 2026-12-04).
// Same HIG structure (grouped rounded cards, even spacing) with the
// Apple dark palette: dark navy background, iOS system surfaces,
// teal primary, subtle 0.5–1dp separator outlines. No neon, no glow.
private val AppleDarkColorScheme = darkColorScheme(
    primary = CyberElectricCyan,
    onPrimary = CyberOnCyan,
    primaryContainer = Color(0xFF0F3D3A),
    onPrimaryContainer = CyberElectricCyan,
    secondary = CyberSoftCyan,
    onSecondary = CyberOnCyan,
    secondaryContainer = Color(0xFF0F3D3A),
    onSecondaryContainer = CyberTextPrimary,
    tertiary = CyberSoftCyan,
    onTertiary = CyberOnCyan,
    tertiaryContainer = CyberSurfaceElevated,
    onTertiaryContainer = CyberTextPrimary,
    background = CyberBgDeep,
    onBackground = CyberTextPrimary,
    surface = CyberSurfaceNavy,
    onSurface = CyberTextPrimary,
    surfaceVariant = CyberSurfaceElevated,
    onSurfaceVariant = CyberTextSecondary,
    surfaceTint = CyberElectricCyan,
    outline = CyberBorderGlow.copy(alpha = 0.62f),
    outlineVariant = CyberSurfaceVariant,
    error = StatusCancelled,
    onError = Color.White,
    errorContainer = StatusCancelledContainer,
    onErrorContainer = StatusCancelled,
    scrim = Color.Black
)

// Soft iPhone-like rounded corners, consistent (14dp cards — see
// AppleTheme.AppleShapes; 18dp hero, 12dp controls, 8dp compact).
val PhoneAgentShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PhoneAgentTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AppleDarkColorScheme,
        typography = AppTypography,
        shapes = PhoneAgentShapes,
        content = content
    )
}
