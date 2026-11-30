package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// لوحة HIG+Cyber الداكنة — المعتمدة من علي (2026-11-27)
// القاعدة: خلفية داكنة، النيون السماوي للحدود والتوهج فقط، النص أبيض نظيف على الداكن.
// أسماء القيم كما هي لتعمل كل الاستخدامات الحالية دون تغيير — تغيّرت القيم فقط.
val CyberBgDeep = Color(0xFF05060B)            // خلفية التطبيق العميقة (أسود مزرق)
val CyberSurfaceNavy = Color(0xFF101019)       // بطاقات داكنة
val CyberSurfaceElevated = Color(0xFF1B1B28)   // حقول الإدخال والأسطح المرتفعة
val CyberSurfaceVariant = Color(0xFF262633)    // تعبئة ثانوية وخطوط فاصلة داكنة

val CyberElectricCyan = Color(0xFF00E5FF)      // نيون سماوي — التمييز والحدود والأيقونات
val CyberElectricBlue = Color(0xFF00E5FF)      // لون الأزرار المملوءة (نفس النيون)
val CyberSoftCyan = Color(0xFF00B8D4)          // سماوي عميق لنصوص التمييز الصغيرة
val CyberBorderGlow = Color(0xFF00E5FF)        // لون حدود التوهج (يُستخدم دائماً مع alpha)
val CyberGridLine = Color(0xFF1F1F2C)          // خطوط الشبكة الخافتة

val CyberTextPrimary = Color(0xFFFFFFFF)       // نص أبيض نظيف
val CyberTextSecondary = Color(0xFFA8A8B8)     // نص ثانوي رمادي مزرق
val CyberOnCyan = Color(0xFF04222A)            // نص داكن فوق النيون السماوي (أزرار وفقاعات)
val CyberOnBlue = Color(0xFF04222A)

// ألوان حالات داكنة متوافقة (نفس المعنى، حاويات داكنة بدل الفاتحة)
val StatusSuccess = Color(0xFF34D399)          // أخضر ساطع مقروء على الداكن
val StatusSuccessContainer = Color(0xFF0D2B1D)

val StatusPending = Color(0xFFFFB020)          // كهرماني
val StatusPendingContainer = Color(0xFF2E230A)

val StatusCancelled = Color(0xFFFF453A)        // أحمر iOS الداكن
val StatusCancelledContainer = Color(0xFF381512)

val StatusCyanInfo = Color(0xFF00E5FF)
val StatusCyanInfoContainer = Color(0xFF0A2E38)
