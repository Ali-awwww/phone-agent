package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// مخطط HIG+Cyber الداكن: نفس بنية HIG (عناوين كبيرة، بطاقات مجمّعة مستديرة، مسافات
// متساوية) مع شكل سايبراني داكن — النيون للحدود والتوهج فقط، والنص أبيض نظيف.
private val CyberDarkColorScheme = darkColorScheme(
    primary = CyberElectricCyan,
    onPrimary = CyberOnCyan,
    primaryContainer = Color(0xFF0A2E38),
    onPrimaryContainer = CyberElectricCyan,
    secondary = CyberSoftCyan,
    onSecondary = CyberOnCyan,
    secondaryContainer = Color(0xFF0A2E38),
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
    outline = CyberBorderGlow.copy(alpha = 0.28f),
    outlineVariant = CyberSurfaceVariant,
    error = StatusCancelled,
    onError = Color.White,
    errorContainer = StatusCancelledContainer,
    onErrorContainer = StatusCancelled,
    scrim = Color.Black
)

// زوايا iPhone الدائرية الناعمة والمتناسقة (16–20dp للبطاقات) — كما هي، لم تتغير
val PhoneAgentShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PhoneAgentTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CyberDarkColorScheme,
        typography = AppTypography,
        shapes = PhoneAgentShapes,
        content = content
    )
}
