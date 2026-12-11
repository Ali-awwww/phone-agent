package com.ali.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * نظام القياسات — قلب المكتبة.
 * القاعدة: لا أرقام مرتجلة في أي شاشة؛ كل مسافة وحجم من هذه الرموز فقط.
 */

/** سلّم المسافات الثابت: مضاعفات 4dp فقط. */
object AliSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val xxxl: Dp = 48.dp
}

/** أحجام ثابتة للمكونات والشاشة. */
object AliSizes {
    /** هامش الشاشة الجانبي للهاتف. */
    val screenMargin: Dp = 16.dp

    /** هامش الشاشة الجانبي للشاشات الأوسع (≥600dp). */
    val screenMarginWide: Dp = 24.dp

    /** أصغر هدف لمس مسموح لأي عنصر قابل للضغط. */
    val minTouchTarget: Dp = 48.dp

    /** ارتفاع الأزرار الأساسية والثانوية. */
    val buttonHeight: Dp = 52.dp

    /** ارتفاع حقول الإدخال. */
    val inputHeight: Dp = 56.dp

    /** حشوة البطاقة الداخلية. */
    val cardPadding: Dp = 16.dp

    /** الفجوة بين عناصر القائمة. */
    val itemGap: Dp = 12.dp

    /** ارتفاع الشريط العلوي (بدون حشوة شريط الحالة). */
    val topBarHeight: Dp = 64.dp

    /** ارتفاع الشريط السفلي (بدون حشوة شريط التنقل). */
    val bottomBarHeight: Dp = 64.dp
}

/** نصف قطر الزوايا من سلّم ثابت حسب نوع العنصر. */
object AliRadii {
    val small: Dp = 8.dp    // شرائح وعناصر صغيرة
    val medium: Dp = 12.dp  // أزرار وحقول
    val large: Dp = 16.dp   // بطاقات
    val xlarge: Dp = 24.dp  // حوارات وأوراق سفلية

    val shapes = shapesScaled(1f)

    /**
     * أشكال الثيم: نفس سلّم الزوايا مضروبًا بمضاعف الثيم
     * (حاد للسايبربانك، مستدير للنيومورفيزم) دون كسر القياسات الأخرى.
     */
    fun shapesScaled(scale: Float) = Shapes(
        extraSmall = RoundedCornerShape(small * scale),
        small = RoundedCornerShape(small * scale),
        medium = RoundedCornerShape(medium * scale),
        large = RoundedCornerShape(large * scale),
        extraLarge = RoundedCornerShape(xlarge * scale),
    )
}

/**
 * خط تجوّل العربي الحر (رخصة OFL 1.1، ملف الرخصة في licenses/)
 * مضمّنًا في المكتبة بأربعة أوزان، مع رجوع تلقائي لخط النظام
 * لأي حرف لا يغطيه الخط.
 */
val AliFontFamily = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_medium, FontWeight.SemiBold),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_extrabold, FontWeight.ExtraBold),
)

/**
 * سلّم النصوص الثابت: 12/14/16/20/24/32sp فقط، بخط تجوّل المضمّن.
 * شخصية الخط لكل عائلة تأتي من أوزان العناوين فقط —
 * لا تباعد أحرف أبدًا لأنه يكسر اتصال الحروف العربية.
 */
object AliType {
    val typography = typographyFor(AliIdentities.classic)

    /** سلّم النصوص بأوزان عناوين هوية العائلة. */
    fun typographyFor(identity: AliThemeIdentity) = Typography(
        displayLarge = TextStyle(
            fontFamily = AliFontFamily, fontWeight = identity.headlineWeight,
            fontSize = 32.sp, lineHeight = 40.sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = AliFontFamily, fontWeight = identity.headlineWeight,
            fontSize = 24.sp, lineHeight = 32.sp,
        ),
        titleLarge = TextStyle(
            fontFamily = AliFontFamily, fontWeight = identity.titleWeight,
            fontSize = 20.sp, lineHeight = 28.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = AliFontFamily, fontWeight = identity.titleWeight,
            fontSize = 16.sp, lineHeight = 24.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = AliFontFamily, fontWeight = FontWeight.Normal,
            fontSize = 16.sp, lineHeight = 24.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = AliFontFamily, fontWeight = FontWeight.Normal,
            fontSize = 14.sp, lineHeight = 20.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = AliFontFamily, fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp, lineHeight = 20.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = AliFontFamily, fontWeight = FontWeight.Medium,
            fontSize = 12.sp, lineHeight = 16.sp,
        ),
    )
}

/** نقاط التحول القياسية لعرض الشاشة. */
enum class AliWindowClass { COMPACT, MEDIUM, EXPANDED }

fun aliWindowClass(width: Dp): AliWindowClass = when {
    width < 600.dp -> AliWindowClass.COMPACT
    width < 840.dp -> AliWindowClass.MEDIUM
    else -> AliWindowClass.EXPANDED
}

/** هامش الشاشة المناسب لعرضها الحالي. */
fun aliScreenMargin(width: Dp): Dp =
    if (aliWindowClass(width) == AliWindowClass.COMPACT) AliSizes.screenMargin
    else AliSizes.screenMarginWide
