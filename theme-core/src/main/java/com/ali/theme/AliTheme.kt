package com.ali.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** الثيم الفعّال الحالي متاح لأي مكوّن داخل الشاشة. */
val LocalAliTheme = staticCompositionLocalOf<AliThemeData> { AliThemes.deepNight }

/**
 * غلاف الثيم: يطبّق الألوان والخطوط والأشكال والقياسات،
 * ويتحكم بأيقونات شريطي الحالة والتنقل حسب الثيم.
 * ثيمات Material You تأخذ ألوانها من خلفية الجهاز (أندرويد 12+)
 * وترجع لألوانها الاحتياطية على الأجهزة الأقدم.
 * ملاحظة: تفعيل الحافة إلى الحافة نفسه يتم في النشاط عبر enableEdgeToEdge().
 */
@Composable
fun AliTheme(
    theme: AliThemeData,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            // أشرطة شفافة: خلفية الثيم هي التي تظهر تحتها
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = theme.darkSystemBarIcons
            controller.isAppearanceLightNavigationBars = theme.darkSystemBarIcons
        }
    }
    val context = LocalContext.current
    // أداء: لا إعادة بناء مخطط/خط/أشكال عند كل إعادة تركيب.
    val colorScheme = remember(theme) {
        if (theme.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (theme.dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            theme.toColorScheme()
        }
    }
    val typography = remember(theme.identity) { AliType.typographyFor(theme.identity) }
    val shapes = remember(theme.cornerScale) { AliRadii.shapesScaled(theme.cornerScale) }
    CompositionLocalProvider(LocalAliTheme provides theme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }
}

/**
 * حاوية الشاشة الكاملة: خلفية هوية الثيم المرسومة تمتد تحت أشرطة النظام،
 * بينما يبقى المحتوى داخل منطقة آمنة بهوامش الشاشة الموحّدة.
 * هذا ما يمنع الأزرار من الدخول تحت شريط التنقل أو النتوء.
 * مع Material You يُبنى التدرّج من ألوان الخلفية الديناميكية نفسها.
 */
@Composable
fun AliScreen(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val theme = LocalAliTheme.current
    val scheme = MaterialTheme.colorScheme
    Box(modifier = modifier.fillMaxSize()) {
        // خلفية الهوية تنساب عند تبديل الثيم بإيقاع حركة العائلة الجديدة
        Crossfade(
            targetState = theme,
            animationSpec = theme.identity.motion.spec(),
            label = "ali-theme-background",
        ) { target ->
            AliThemeBackground(theme = target, scheme = scheme)
        }
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val margin = aliScreenMargin(maxWidth)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = margin),
            ) {
                content()
            }
        }
    }
}

/** لون خلفية صلب من الثيم (للحوارات والأسطح التي لا تريد تدرّجًا). */
@Composable
fun aliBackgroundColor(): Color = MaterialTheme.colorScheme.background
