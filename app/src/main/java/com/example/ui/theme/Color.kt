package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Apple dark palette — v1.0.29 restyle (Ali 2026-12-04).
// The cyber palette is gone: no neon cyan, no glow borders. Values are
// the iOS dark system colors (MA AppleUiKit, reference only) with a dark
// NAVY background per Ali's screenshot wording; teal 0xFF14B8A6 is the
// accent for primary actions.
// Val names are UNCHANGED so every existing call site keeps compiling —
// only the values changed. New code uses the Apple* tokens in
// AppleTheme.kt directly.
// v1.0.30: the old compat aliases are gone — deleted here, and every
// call site now uses the Apple* tokens in AppleTheme.kt (same values).

// iOS dark status colours
val StatusSuccess = Color(0xFF30D158)          // iOS systemGreen
val StatusSuccessContainer = Color(0xFF0D2B1D)

val StatusPending = Color(0xFFFF9F0A)          // iOS systemOrange
val StatusPendingContainer = Color(0xFF2E230A)

val StatusCancelled = Color(0xFFFF453A)        // iOS systemRed
val StatusCancelledContainer = Color(0xFF381512)

val StatusCyanInfo = Color(0xFF0A84FF)         // iOS systemBlue
val StatusCyanInfoContainer = Color(0xFF0A2E38)

// 1.1.6: حاويات الحالة ثابتة داكنة في كل الثيمات، فنصها
// فاتح ثابت — كان نص الثيم الفاتح داكنًا عليها فلا يُقرأ
// (رُصد في لقطة recovery-ios-light).
val OnStatusContainer = Color(0xFFF2F7F5)
val OnStatusContainerSecondary = Color(0xFFC7D2CE)
