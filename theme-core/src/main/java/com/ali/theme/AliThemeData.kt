package com.ali.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * الألوان الدلالية للثيم: أسماء حسب الدور لا حسب اللون،
 * حتى يتبدل الثيم كاملًا دون لمس أي شاشة.
 */
data class AliColors(
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val background: Color,
    val onBackground: Color,
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val error: Color,
    val onError: Color,
    val success: Color,
    val onSuccess: Color,
)

/**
 * ثيم شاشة كاملة: ليس لوحة ألوان فقط، بل خلفية الشاشة كلها
 * وأشرطة النظام والأشكال معها — على نفس نظام القياسات الثابت دائمًا.
 */
data class AliThemeData(
    val id: String,
    /** الاسم المعروض للمستخدم بالعربية. */
    val nameAr: String,
    /** عائلة الثيم في الكتالوج (لتجميع المعاينة). */
    val familyAr: String,
    val dark: Boolean,
    val colors: AliColors,
    /** تدرّج خلفية الشاشة الكاملة من الأعلى إلى الأسفل. */
    val backgroundGradient: List<Color>,
    /** true إذا كانت أيقونات شريطي الحالة والتنقل داكنة (لثيم فاتح). */
    val darkSystemBarIcons: Boolean,
    /** Material You: ألوان ديناميكية من خلفية الجهاز (أندرويد 12+)، والألوان هنا احتياطية. */
    val dynamicColor: Boolean = false,
    /** شفافية الأسطح (البطاقات والشرائط) — أقل من 1 للزجاجي. */
    val surfaceAlpha: Float = 1f,
    /** شفافية حدود البطاقات؛ 0 يعني بلا حدود. */
    val cardBorderAlpha: Float = 0f,
    /** ارتفاع ظل البطاقات بالـ dp — للنيومورفيزم الناعم. */
    val cardElevationDp: Float = 0f,
    /** مضاعف نصف قطر الزوايا فوق سلّم القياسات (حاد للسايبربانك، مستدير للنيومورفيزم). */
    val cornerScale: Float = 1f,
    /** هوية العائلة الكاملة: خلفية وأيقونات ومكونات وحركة وخط. */
    val identity: AliThemeIdentity = AliIdentities.classic,
) {
    /** تحويل الألوان الدلالية إلى مخطط Material 3. */
    fun toColorScheme(): ColorScheme {
        val c = colors
        return if (dark) {
            darkColorScheme(
                primary = c.primary, onPrimary = c.onPrimary,
                secondary = c.secondary, onSecondary = c.onSecondary,
                background = c.background, onBackground = c.onBackground,
                surface = c.surface, onSurface = c.onSurface,
                surfaceVariant = c.surfaceVariant, onSurfaceVariant = c.onSurfaceVariant,
                outline = c.outline, error = c.error, onError = c.onError,
            )
        } else {
            lightColorScheme(
                primary = c.primary, onPrimary = c.onPrimary,
                secondary = c.secondary, onSecondary = c.onSecondary,
                background = c.background, onBackground = c.onBackground,
                surface = c.surface, onSurface = c.onSurface,
                surfaceVariant = c.surfaceVariant, onSurfaceVariant = c.onSurfaceVariant,
                outline = c.outline, error = c.error, onError = c.onError,
            )
        }
    }
}

/**
 * كتالوج الثيمات العالمية — الشريحة الثانية، وهويات كاملة في الثالثة.
 * 13 عائلة مستوحاة من لغات تصميم عالمية دون نسخ أصول أي شركة،
 * كلها على نفس نظام القياسات، وكل نصوصها تجتاز تباين WCAG AA
 * (تحقق حسابي عند التوليد، أسوأ زوج 5.10، وآيفون أسوأ زوج 4.66).
 */
object AliThemes {

    /** Material You — ألوان خلفيتك — Material You فاتح. */
    val materialYouLight = AliThemeData(
        id = "material-you-light",
        nameAr = "Material You فاتح",
        familyAr = "Material You — ألوان خلفيتك",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF3F51B5),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF00695C),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFF4F5FF),
            onBackground = Color(0xFF161A2E),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF161A2E),
            surfaceVariant = Color(0xFFE1E5F5),
            onSurfaceVariant = Color(0xFF3E4566),
            outline = Color(0xFFB4BCD8),
            error = Color(0xFFB3261E),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF177245),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFE3E8FF), Color(0xFFF4F5FF), Color(0xFFFFFFFF)),
        darkSystemBarIcons = true,
        identity = AliIdentities.materialYou,
        dynamicColor = true,
    )

    /** Material You — ألوان خلفيتك — Material You داكن. */
    val materialYouDark = AliThemeData(
        id = "material-you-dark",
        nameAr = "Material You داكن",
        familyAr = "Material You — ألوان خلفيتك",
        dark = true,
        colors = AliColors(
            primary = Color(0xFFA8B8FF),
            onPrimary = Color(0xFF0E1B4D),
            secondary = Color(0xFF6FD3C4),
            onSecondary = Color(0xFF00332C),
            background = Color(0xFF101322),
            onBackground = Color(0xFFE6E9F8),
            surface = Color(0xFF1A1F38),
            onSurface = Color(0xFFE6E9F8),
            surfaceVariant = Color(0xFF262D4D),
            onSurfaceVariant = Color(0xFFC2C9E8),
            outline = Color(0xFF454F7A),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF1A1F3D), Color(0xFF101322), Color(0xFF0A0C18)),
        darkSystemBarIcons = false,
        identity = AliIdentities.materialYou,
        dynamicColor = true,
    )

    /** زجاجي شفاف — زجاجي فاتح. */
    val glassLight = AliThemeData(
        id = "glass-light",
        nameAr = "زجاجي فاتح",
        familyAr = "زجاجي شفاف",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF4A2FD6),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF006B5E),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFD9C8FF),
            onBackground = Color(0xFF1D1740),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1D1740),
            surfaceVariant = Color(0xFFFFFFFF),
            onSurfaceVariant = Color(0xFF332B5E),
            outline = Color(0xFF8E84C4),
            error = Color(0xFFB3261E),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF177245),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFB9D7FF), Color(0xFFD9C8FF), Color(0xFFFFD6EC)),
        darkSystemBarIcons = true,
        identity = AliIdentities.glass,
        surfaceAlpha = 0.58f,
        cardBorderAlpha = 0.55f,
        cornerScale = 1.25f,
    )

    /** زجاجي شفاف — زجاجي داكن. */
    val glassDark = AliThemeData(
        id = "glass-dark",
        nameAr = "زجاجي داكن",
        familyAr = "زجاجي شفاف",
        dark = true,
        colors = AliColors(
            primary = Color(0xFFB7A6FF),
            onPrimary = Color(0xFF22104D),
            secondary = Color(0xFF5EEAD4),
            onSecondary = Color(0xFF00332C),
            background = Color(0xFF241A52),
            onBackground = Color(0xFFF2EFFF),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFFF2EFFF),
            surfaceVariant = Color(0xFFFFFFFF),
            onSurfaceVariant = Color(0xFFDCD4FF),
            outline = Color(0xFF7E72B8),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF1B2A6B), Color(0xFF3A1C71), Color(0xFF0B3B4D)),
        darkSystemBarIcons = false,
        identity = AliIdentities.glass,
        surfaceAlpha = 0.10f,
        cardBorderAlpha = 0.45f,
        cornerScale = 1.25f,
    )

    /** داكن عميق AMOLED — ليلي عميق. */
    val deepNight = AliThemeData(
        id = "deep-night",
        nameAr = "ليلي عميق",
        familyAr = "داكن عميق AMOLED",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF7C9CFF),
            onPrimary = Color(0xFF0A1633),
            secondary = Color(0xFF4FD1C5),
            onSecondary = Color(0xFF04211D),
            background = Color(0xFF0B1020),
            onBackground = Color(0xFFE8ECF8),
            surface = Color(0xFF151C33),
            onSurface = Color(0xFFE8ECF8),
            surfaceVariant = Color(0xFF1E2745),
            onSurfaceVariant = Color(0xFFB9C2DE),
            outline = Color(0xFF3A4568),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF131B38), Color(0xFF0B1020), Color(0xFF070B16)),
        darkSystemBarIcons = false,
        identity = AliIdentities.amoled,
    )

    /** داكن عميق AMOLED — أسود حقيقي AMOLED. */
    val amoledBlack = AliThemeData(
        id = "amoled-black",
        nameAr = "أسود حقيقي AMOLED",
        familyAr = "داكن عميق AMOLED",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF8AB4FF),
            onPrimary = Color(0xFF001233),
            secondary = Color(0xFF5EEAD4),
            onSecondary = Color(0xFF00332C),
            background = Color(0xFF000000),
            onBackground = Color(0xFFFFFFFF),
            surface = Color(0xFF0A0A0A),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF161616),
            onSurfaceVariant = Color(0xFFD6D6D6),
            outline = Color(0xFF333333),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF000000), Color(0xFF000000), Color(0xFF050505)),
        darkSystemBarIcons = false,
        identity = AliIdentities.amoled,
    )

    /** نيومورفيزم ناعم — نيومورفيزم فاتح. */
    val neumorphismLight = AliThemeData(
        id = "neumorphism-light",
        nameAr = "نيومورفيزم فاتح",
        familyAr = "نيومورفيزم ناعم",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF2F4BD7),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF0E6B5C),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFE0E5EC),
            onBackground = Color(0xFF232A3D),
            surface = Color(0xFFE0E5EC),
            onSurface = Color(0xFF232A3D),
            surfaceVariant = Color(0xFFD3DAE6),
            onSurfaceVariant = Color(0xFF37415C),
            outline = Color(0xFFA9B6CC),
            error = Color(0xFFB3261E),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF177245),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFE6EBF2), Color(0xFFE0E5EC), Color(0xFFD8DFEA)),
        darkSystemBarIcons = true,
        identity = AliIdentities.neumorphism,
        cardElevationDp = 6f,
        cornerScale = 1.5f,
    )

    /** نيومورفيزم ناعم — نيومورفيزم داكن. */
    val neumorphismDark = AliThemeData(
        id = "neumorphism-dark",
        nameAr = "نيومورفيزم داكن",
        familyAr = "نيومورفيزم ناعم",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF93A7FF),
            onPrimary = Color(0xFF11162B),
            secondary = Color(0xFF5FD3C0),
            onSecondary = Color(0xFF00332C),
            background = Color(0xFF23272F),
            onBackground = Color(0xFFE8ECF4),
            surface = Color(0xFF23272F),
            onSurface = Color(0xFFE8ECF4),
            surfaceVariant = Color(0xFF2E333D),
            onSurfaceVariant = Color(0xFFC4CCDC),
            outline = Color(0xFF454D5C),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF262B34), Color(0xFF23272F), Color(0xFF1E2229)),
        darkSystemBarIcons = false,
        identity = AliIdentities.neumorphism,
        cardElevationDp = 6f,
        cornerScale = 1.5f,
    )

    /** سايبربانك نيون — سايبربانك نيون داكن. */
    val cyberpunkDark = AliThemeData(
        id = "cyberpunk-dark",
        nameAr = "سايبربانك نيون داكن",
        familyAr = "سايبربانك نيون",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF00E5FF),
            onPrimary = Color(0xFF00222A),
            secondary = Color(0xFFFF5CB8),
            onSecondary = Color(0xFF33001D),
            background = Color(0xFF0A0A12),
            onBackground = Color(0xFFF2F0FF),
            surface = Color(0xFF14101F),
            onSurface = Color(0xFFF2F0FF),
            surfaceVariant = Color(0xFF211839),
            onSurfaceVariant = Color(0xFFD8CFFF),
            outline = Color(0xFF5A3E99),
            error = Color(0xFFFF6B6B),
            onError = Color(0xFF330A0A),
            success = Color(0xFF00E676),
            onSuccess = Color(0xFF00331A),
        ),
        backgroundGradient = listOf(Color(0xFF1A0533), Color(0xFF0A0A12), Color(0xFF001A1F)),
        darkSystemBarIcons = false,
        identity = AliIdentities.cyberpunk,
        cardBorderAlpha = 0.8f,
        cornerScale = 0.4f,
    )

    /** سايبربانك نيون — سايبربانك نيون فاتح. */
    val cyberpunkLight = AliThemeData(
        id = "cyberpunk-light",
        nameAr = "سايبربانك نيون فاتح",
        familyAr = "سايبربانك نيون",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF006B7A),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFFB8006E),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFF4F0FF),
            onBackground = Color(0xFF1B1030),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1B1030),
            surfaceVariant = Color(0xFFE7DEFF),
            onSurfaceVariant = Color(0xFF3D2A6B),
            outline = Color(0xFFA58FD8),
            error = Color(0xFFB3261E),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF177245),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFE6F7FF), Color(0xFFF4F0FF), Color(0xFFFFE6F4)),
        darkSystemBarIcons = true,
        identity = AliIdentities.cyberpunk,
        cardBorderAlpha = 0.8f,
        cornerScale = 0.4f,
    )

    /** طبيعة هادئة — طبيعة فاتح. */
    val natureLight = AliThemeData(
        id = "nature-light",
        nameAr = "طبيعة فاتح",
        familyAr = "طبيعة هادئة",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF2E6B34),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF7A5410),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFF2F7EE),
            onBackground = Color(0xFF1C2A1C),
            surface = Color(0xFFFBFEF8),
            onSurface = Color(0xFF1C2A1C),
            surfaceVariant = Color(0xFFDCEAD3),
            onSurfaceVariant = Color(0xFF33482F),
            outline = Color(0xFF9DB894),
            error = Color(0xFFB3261E),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF177245),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFDFF0D2), Color(0xFFF2F7EE), Color(0xFFFFFFFF)),
        darkSystemBarIcons = true,
        identity = AliIdentities.nature,
        cornerScale = 1.25f,
    )

    /** طبيعة هادئة — طبيعة داكن. */
    val natureDark = AliThemeData(
        id = "nature-dark",
        nameAr = "طبيعة داكن",
        familyAr = "طبيعة هادئة",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF8FD694),
            onPrimary = Color(0xFF0A2410),
            secondary = Color(0xFFE0BC72),
            onSecondary = Color(0xFF33240A),
            background = Color(0xFF0E1710),
            onBackground = Color(0xFFE4F0E2),
            surface = Color(0xFF16241A),
            onSurface = Color(0xFFE4F0E2),
            surfaceVariant = Color(0xFF22331F),
            onSurfaceVariant = Color(0xFFC2D8BA),
            outline = Color(0xFF425C46),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF16281A), Color(0xFF0E1710), Color(0xFF0A120C)),
        darkSystemBarIcons = false,
        identity = AliIdentities.nature,
        cornerScale = 1.25f,
    )

    /** كلاسيكي نظيف — نهاري نظيف. */
    val cleanDay = AliThemeData(
        id = "clean-day",
        nameAr = "نهاري نظيف",
        familyAr = "كلاسيكي نظيف",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF2456C8),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF0E7C6B),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFF6F8FC),
            onBackground = Color(0xFF141A2A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF141A2A),
            surfaceVariant = Color(0xFFE4EAF5),
            onSurfaceVariant = Color(0xFF44506B),
            outline = Color(0xFFB9C4DA),
            error = Color(0xFFB3261E),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF177245),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFEAF0FC), Color(0xFFF6F8FC), Color(0xFFFFFFFF)),
        darkSystemBarIcons = true,
        identity = AliIdentities.classic,
    )

    /** كلاسيكي نظيف — كلاسيكي داكن. */
    val classicDark = AliThemeData(
        id = "classic-dark",
        nameAr = "كلاسيكي داكن",
        familyAr = "كلاسيكي نظيف",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF9DB8FF),
            onPrimary = Color(0xFF0B1B3D),
            secondary = Color(0xFF7FD1C0),
            onSecondary = Color(0xFF00332C),
            background = Color(0xFF121417),
            onBackground = Color(0xFFE8EAED),
            surface = Color(0xFF1B1E23),
            onSurface = Color(0xFFE8EAED),
            surfaceVariant = Color(0xFF262B33),
            onSurfaceVariant = Color(0xFFC3CAD6),
            outline = Color(0xFF4A525F),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF1D2129), Color(0xFF121417), Color(0xFF0C0E11)),
        darkSystemBarIcons = false,
        identity = AliIdentities.classic,
    )

    /** هوية عربية عصرية — هوية عربية فاتح. */
    val arabicLight = AliThemeData(
        id = "arabic-light",
        nameAr = "هوية عربية فاتح",
        familyAr = "هوية عربية عصرية",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF0B6B4F),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF8A5E0E),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFFAF3E7),
            onBackground = Color(0xFF2A2118),
            surface = Color(0xFFFFFDF8),
            onSurface = Color(0xFF2A2118),
            surfaceVariant = Color(0xFFEFE3CC),
            onSurfaceVariant = Color(0xFF54432A),
            outline = Color(0xFFC0AB7E),
            error = Color(0xFFB3261E),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF177245),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFF3E5C8), Color(0xFFFAF3E7), Color(0xFFFFFDF8)),
        darkSystemBarIcons = true,
        identity = AliIdentities.arabic,
        cornerScale = 1.25f,
    )

    /** هوية عربية عصرية — هوية عربية داكن. */
    val arabicDark = AliThemeData(
        id = "arabic-dark",
        nameAr = "هوية عربية داكن",
        familyAr = "هوية عربية عصرية",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF3EC6A7),
            onPrimary = Color(0xFF04231B),
            secondary = Color(0xFFE3B34E),
            onSecondary = Color(0xFF332300),
            background = Color(0xFF14100B),
            onBackground = Color(0xFFF3EAD8),
            surface = Color(0xFF1F1912),
            onSurface = Color(0xFFF3EAD8),
            surfaceVariant = Color(0xFF2C2417),
            onSurfaceVariant = Color(0xFFDCCCA9),
            outline = Color(0xFF5C4C30),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF241A0E), Color(0xFF14100B), Color(0xFF0D0A07)),
        darkSystemBarIcons = false,
        identity = AliIdentities.arabic,
        cornerScale = 1.25f,
    )

    /** آيفون — آيفون فاتح. */
    val iosLight = AliThemeData(
        id = "ios-light",
        nameAr = "آيفون فاتح",
        familyAr = "آيفون",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF0066D6),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF1E7A34),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFF2F2F7),
            onBackground = Color(0xFF1C1C1E),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1C1C1E),
            surfaceVariant = Color(0xFFE9E9EF),
            onSurfaceVariant = Color(0xFF3A3A3C),
            outline = Color(0xFFC6C6C8),
            error = Color(0xFFD70015),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF1E7A34),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFFFFFFF), Color(0xFFF2F2F7), Color(0xFFEDEDF2)),
        darkSystemBarIcons = true,
        identity = AliIdentities.ios,
        cardBorderAlpha = 0.5f,
        cornerScale = 1.25f,
    )

    /** آيفون — آيفون داكن. */
    val iosDark = AliThemeData(
        id = "ios-dark",
        nameAr = "آيفون داكن",
        familyAr = "آيفون",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF0A84FF),
            onPrimary = Color(0xFF001A33),
            secondary = Color(0xFF30D158),
            onSecondary = Color(0xFF06280F),
            background = Color(0xFF000000),
            onBackground = Color(0xFFFFFFFF),
            surface = Color(0xFF1C1C1E),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF2C2C2E),
            onSurfaceVariant = Color(0xFFC7C7CC),
            outline = Color(0xFF38383A),
            error = Color(0xFFFF453A),
            onError = Color(0xFF330A06),
            success = Color(0xFF30D158),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF1C1C1E), Color(0xFF000000), Color(0xFF000000)),
        darkSystemBarIcons = false,
        identity = AliIdentities.ios,
        cardBorderAlpha = 0.6f,
        cornerScale = 1.25f,
    )

    /** Fluent — Fluent فاتح. */
    val fluentLight = AliThemeData(
        id = "fluent-light",
        nameAr = "Fluent فاتح",
        familyAr = "Fluent",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF0067C0),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF016B6E),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFF3F3F3),
            onBackground = Color(0xFF1B1B1B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1B1B1B),
            surfaceVariant = Color(0xFFEDEBE9),
            onSurfaceVariant = Color(0xFF3B3A39),
            outline = Color(0xFFD2D0CE),
            error = Color(0xFFC42B1C),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF1E7A34),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFFFFFFF), Color(0xFFF3F3F3), Color(0xFFEDEBE9)),
        darkSystemBarIcons = true,
        identity = AliIdentities.fluent,
        surfaceAlpha = 0.82f,
        cardBorderAlpha = 0.5f,
        cornerScale = 0.6f,
    )

    /** Fluent — Fluent داكن. */
    val fluentDark = AliThemeData(
        id = "fluent-dark",
        nameAr = "Fluent داكن",
        familyAr = "Fluent",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF4CC2FF),
            onPrimary = Color(0xFF00293D),
            secondary = Color(0xFF6CB8F6),
            onSecondary = Color(0xFF06283D),
            background = Color(0xFF202020),
            onBackground = Color(0xFFFFFFFF),
            surface = Color(0xFF2B2B2B),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF383838),
            onSurfaceVariant = Color(0xFFD6D6D6),
            outline = Color(0xFF5A5A5A),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF2B2B2B), Color(0xFF202020), Color(0xFF1A1A1A)),
        darkSystemBarIcons = false,
        identity = AliIdentities.fluent,
        surfaceAlpha = 0.88f,
        cardBorderAlpha = 0.5f,
        cornerScale = 0.6f,
    )

    /** One UI — One UI فاتح. */
    val oneUiLight = AliThemeData(
        id = "one-ui-light",
        nameAr = "One UI فاتح",
        familyAr = "One UI",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF0064D1),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF5E3FD6),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFF4F6FB),
            onBackground = Color(0xFF171A21),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF171A21),
            surfaceVariant = Color(0xFFE8F0FE),
            onSurfaceVariant = Color(0xFF3C4043),
            outline = Color(0xFFC3CFE3),
            error = Color(0xFFC5221F),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF1E7A34),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFEAF1FE), Color(0xFFF4F6FB), Color(0xFFF3EEFF)),
        darkSystemBarIcons = true,
        identity = AliIdentities.oneUi,
        cornerScale = 1.75f,
    )

    /** One UI — One UI داكن. */
    val oneUiDark = AliThemeData(
        id = "one-ui-dark",
        nameAr = "One UI داكن",
        familyAr = "One UI",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF6FB1FF),
            onPrimary = Color(0xFF001A38),
            secondary = Color(0xFFB9A7FF),
            onSecondary = Color(0xFF24104D),
            background = Color(0xFF121317),
            onBackground = Color(0xFFF2F4F8),
            surface = Color(0xFF212226),
            onSurface = Color(0xFFF2F4F8),
            surfaceVariant = Color(0xFF2E3038),
            onSurfaceVariant = Color(0xFFC9CEDA),
            outline = Color(0xFF454A57),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF1B1E2A), Color(0xFF121317), Color(0xFF0E0F13)),
        darkSystemBarIcons = false,
        identity = AliIdentities.oneUi,
        cornerScale = 1.75f,
    )

    /** HyperOS — HyperOS فاتح. */
    val hyperOsLight = AliThemeData(
        id = "hyperos-light",
        nameAr = "HyperOS فاتح",
        familyAr = "HyperOS",
        dark = false,
        colors = AliColors(
            primary = Color(0xFFB34700),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF0E6B5C),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFFAF7F4),
            onBackground = Color(0xFF211A14),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF211A14),
            surfaceVariant = Color(0xFFF7E8DA),
            onSurfaceVariant = Color(0xFF5C4A3A),
            outline = Color(0xFFDFC7AE),
            error = Color(0xFFC42B1C),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF1E7A34),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFFFF3E8), Color(0xFFFAF7F4), Color(0xFFFFFFFF)),
        darkSystemBarIcons = true,
        identity = AliIdentities.hyperOs,
        cornerScale = 1.5f,
    )

    /** HyperOS — HyperOS داكن. */
    val hyperOsDark = AliThemeData(
        id = "hyperos-dark",
        nameAr = "HyperOS داكن",
        familyAr = "HyperOS",
        dark = true,
        colors = AliColors(
            primary = Color(0xFFFF8A3D),
            onPrimary = Color(0xFF331A00),
            secondary = Color(0xFF5FD3C0),
            onSecondary = Color(0xFF00332C),
            background = Color(0xFF141210),
            onBackground = Color(0xFFF7EFE8),
            surface = Color(0xFF201B17),
            onSurface = Color(0xFFF7EFE8),
            surfaceVariant = Color(0xFF2E2721),
            onSurfaceVariant = Color(0xFFDCC9B8),
            outline = Color(0xFF55463A),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF241A12), Color(0xFF141210), Color(0xFF0F0D0B)),
        darkSystemBarIcons = false,
        identity = AliIdentities.hyperOs,
        cornerScale = 1.5f,
    )

    /** HarmonyOS — HarmonyOS فاتح. */
    val harmonyOsLight = AliThemeData(
        id = "harmonyos-light",
        nameAr = "HarmonyOS فاتح",
        familyAr = "HarmonyOS",
        dark = false,
        colors = AliColors(
            primary = Color(0xFF084FC4),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFF0E6B5C),
            onSecondary = Color(0xFFFFFFFF),
            background = Color(0xFFF1F3F5),
            onBackground = Color(0xFF17202B),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF17202B),
            surfaceVariant = Color(0xFFE4E9F0),
            onSurfaceVariant = Color(0xFF3D4A5C),
            outline = Color(0xFFB8C2CF),
            error = Color(0xFFC5221F),
            onError = Color(0xFFFFFFFF),
            success = Color(0xFF1E7A34),
            onSuccess = Color(0xFFFFFFFF),
        ),
        backgroundGradient = listOf(Color(0xFFEAF1FB), Color(0xFFF1F3F5), Color(0xFFFFFFFF)),
        darkSystemBarIcons = true,
        identity = AliIdentities.harmonyOs,
        cardBorderAlpha = 0.4f,
        cornerScale = 1.25f,
    )

    /** HarmonyOS — HarmonyOS داكن. */
    val harmonyOsDark = AliThemeData(
        id = "harmonyos-dark",
        nameAr = "HarmonyOS داكن",
        familyAr = "HarmonyOS",
        dark = true,
        colors = AliColors(
            primary = Color(0xFF5B9BFF),
            onPrimary = Color(0xFF001A38),
            secondary = Color(0xFF7FD1C0),
            onSecondary = Color(0xFF00332C),
            background = Color(0xFF101418),
            onBackground = Color(0xFFEAF0F7),
            surface = Color(0xFF1A2027),
            onSurface = Color(0xFFEAF0F7),
            surfaceVariant = Color(0xFF262F39),
            onSurfaceVariant = Color(0xFFC2CEDD),
            outline = Color(0xFF455364),
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D0A06),
            success = Color(0xFF69D98C),
            onSuccess = Color(0xFF06280F),
        ),
        backgroundGradient = listOf(Color(0xFF18222E), Color(0xFF101418), Color(0xFF0B0F13)),
        darkSystemBarIcons = false,
        identity = AliIdentities.harmonyOs,
        cardBorderAlpha = 0.4f,
        cornerScale = 1.25f,
    )

    /** كل الثيمات بترتيب العرض في المعاينة. */
    val all: List<AliThemeData> = listOf(
        deepNight,
        materialYouLight,
        materialYouDark,
        glassLight,
        glassDark,
        amoledBlack,
        neumorphismLight,
        neumorphismDark,
        cyberpunkDark,
        cyberpunkLight,
        natureLight,
        natureDark,
        cleanDay,
        classicDark,
        arabicLight,
        arabicDark,
        iosLight,
        iosDark,
        fluentLight,
        fluentDark,
        oneUiLight,
        oneUiDark,
        hyperOsLight,
        hyperOsDark,
        harmonyOsLight,
        harmonyOsDark,
    )

    fun byId(id: String?): AliThemeData = all.firstOrNull { it.id == id } ?: deepNight
}
