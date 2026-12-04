package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Apple dark palette — v1.0.29 restyle (Ali 2026-12-04).
// The cyber palette is gone: no neon cyan, no glow borders. Values are
// the iOS dark system colors (MA AppleUiKit, reference only) with a dark
// NAVY background per Ali's screenshot wording; teal 0xFF14B8A6 is the
// accent for primary actions.
// Val names are UNCHANGED so every existing call site keeps compiling —
// only the values changed. New code should use the Apple* tokens in
// AppleTheme.kt directly; these Cyber* names stay as compatibility aliases
// and are removed in a later version (see BUILD-1.0.29.md).
val CyberBgDeep = Color(0xFF070B16)            // dark navy background
val CyberSurfaceNavy = Color(0xFF1C1C1E)       // iOS card surface
val CyberSurfaceElevated = Color(0xFF2C2C2E)   // iOS secondary surface
val CyberSurfaceVariant = Color(0xFF38383A)    // iOS separator

val CyberElectricCyan = Color(0xFF14B8A6)      // teal accent (was neon cyan)
val CyberElectricBlue = Color(0xFF14B8A6)      // filled-button colour (teal)
val CyberSoftCyan = Color(0xFF2DD4BF)          // softer teal for small accent text
val CyberBorderGlow = Color(0xFF38383A)        // subtle separator (was glow)
val CyberGridLine = Color(0xFF38383A)          // (grid background removed)

val CyberTextPrimary = Color(0xFFFFFFFF)       // iOS label
val CyberTextSecondary = Color(0xFF98989F)     // iOS secondaryLabel
val CyberOnCyan = Color(0xFFFFFFFF)            // white text on teal
val CyberOnBlue = Color(0xFFFFFFFF)

// iOS dark status colours
val StatusSuccess = Color(0xFF30D158)          // iOS systemGreen
val StatusSuccessContainer = Color(0xFF0D2B1D)

val StatusPending = Color(0xFFFF9F0A)          // iOS systemOrange
val StatusPendingContainer = Color(0xFF2E230A)

val StatusCancelled = Color(0xFFFF453A)        // iOS systemRed
val StatusCancelledContainer = Color(0xFF381512)

val StatusCyanInfo = Color(0xFF0A84FF)         // iOS systemBlue
val StatusCyanInfoContainer = Color(0xFF0A2E38)
