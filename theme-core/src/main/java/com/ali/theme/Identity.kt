package com.ali.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.sharp.List
import androidx.compose.material.icons.automirrored.sharp.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.sharp.AccountCircle
import androidx.compose.material.icons.sharp.Add
import androidx.compose.material.icons.sharp.Build
import androidx.compose.material.icons.sharp.Check
import androidx.compose.material.icons.sharp.CheckCircle
import androidx.compose.material.icons.sharp.Close
import androidx.compose.material.icons.sharp.DateRange
import androidx.compose.material.icons.sharp.Delete
import androidx.compose.material.icons.sharp.Edit
import androidx.compose.material.icons.sharp.Email
import androidx.compose.material.icons.sharp.Favorite
import androidx.compose.material.icons.sharp.Home
import androidx.compose.material.icons.sharp.Info
import androidx.compose.material.icons.sharp.Lock
import androidx.compose.material.icons.sharp.Menu
import androidx.compose.material.icons.sharp.MoreVert
import androidx.compose.material.icons.sharp.Notifications
import androidx.compose.material.icons.sharp.Person
import androidx.compose.material.icons.sharp.Phone
import androidx.compose.material.icons.sharp.Place
import androidx.compose.material.icons.sharp.PlayArrow
import androidx.compose.material.icons.sharp.Refresh
import androidx.compose.material.icons.sharp.Search
import androidx.compose.material.icons.sharp.Settings
import androidx.compose.material.icons.sharp.Share
import androidx.compose.material.icons.sharp.ShoppingCart
import androidx.compose.material.icons.sharp.Star
import androidx.compose.material.icons.sharp.ThumbUp
import androidx.compose.material.icons.sharp.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight

/**
 * هوية الثيم الكاملة — الشريحة الثالثة.
 * الثيم لم يعد ألوانًا فقط: لكل عائلة خلفيتها المرسومة، وأسلوب أيقوناتها،
 * وشخصية مكوناتها، وإيقاع حركتها، ووزن خطها.
 * القياسات (مسافات/لمس/هوامش) لا تتغير أبدًا بين الثيمات.
 */

/** معالجة خلفية الشاشة الكاملة، تُرسم بـ Canvas دون أي صور خارجية. */
enum class AliBackgroundStyle {
    /** شبكة ألوان ديناميكية ناعمة من ألوان الخلفية (Material You). */
    DYNAMIC_MESH,

    /** فقاعات ملوّنة ضبابية المظهر تحت أسطح شفافة (زجاجي). */
    GLASS_BLOBS,

    /** أسود حقيقي مع توهّج خافت عند الحواف (AMOLED). */
    AMOLED_GLOW,

    /** أسطح بارزة ناعمة بلون الخلفية نفسه (نيومورفيزم). */
    NEUMORPHIC,

    /** شبكة نيون وخطوط مسح (سايبربانك). */
    CYBER_GRID,

    /** تلال عضوية متطبقة وأوراق خفيفة (طبيعة). */
    NATURE_HILLS,

    /** ورق نظيف بنقاط خفيفة جدًا (كلاسيكي). */
    CLASSIC_PAPER,

    /** نمط هندسي عربي (غيريه) خفيف بالذهبي والزمردي. */
    ARABIC_GIRIH,

    /** مظهر نظام نظيف مجمّع بخطوط فاصلة شعرية (آيفون). */
    IOS_GROUPED,

    /** أكريليك شفاف بعمق ناعم ولمعات ضوئية (Fluent). */
    FLUENT_ACRYLIC,

    /** باستيل ناعم وبطاقات كبيرة مستديرة (One UI). */
    ONEUI_PASTEL,

    /** تدرّجات هوائية خفيفة وأقواس رفيعة (HyperOS). */
    HYPEROS_AIRY,

    /** موجات هادئة بأزرق ورمادي ناعمين (HarmonyOS). */
    HARMONY_CALM,
}

/** أسلوب الأيقونات الموحّد للعائلة. */
enum class AliIconStyle { FILLED, OUTLINED, ROUNDED, SHARP }

/** شخصية شكل الأزرار والشرائح. */
enum class AliButtonShape {
    /** كبسولة كاملة الاستدارة. */
    PILL,

    /** زوايا حادة شبه قائمة. */
    SHARP,

    /** زوايا كبيرة ناعمة. */
    SOFT,

    /** سلّم الزوايا القياسي مضروبًا بمضاعف الثيم. */
    STANDARD,
}

/** معالجة الشريط السفلي. */
enum class AliBottomBarStyle {
    /** شريط كامل العرض بسطح الثيم وخط علوي رفيع. */
    FULL_WIDTH,

    /** كبسولة عائمة فوق الخلفية بظل. */
    FLOATING_PILL,

    /** شريط شفاف يمرّر الخلفية تحته (زجاجي). */
    TRANSLUCENT,

    /** سطح بارز ناعم بلون الخلفية (نيومورفيزم). */
    NEUMORPHIC,
}

/** معالجة الشريط العلوي. */
enum class AliTopBarStyle {
    /** عنوان نظيف بلا زخرفة. */
    PLAIN,

    /** خط تمييز قصير بلون الثيم تحت العنوان. */
    ACCENT_RULE,

    /** لوح شفاف مستدير خلف العنوان (زجاجي). */
    PANEL,
}

/** إيقاع الحركة: مدة ومنحنى انتقالات الثيم والشاشات. */
enum class AliEasingKind { STANDARD, SNAPPY, GENTLE, SPRINGY }

data class AliMotionProfile(
    val durationMs: Int,
    val easing: AliEasingKind,
) {
    fun easingFunction(): Easing = when (easing) {
        AliEasingKind.STANDARD -> FastOutSlowInEasing
        AliEasingKind.SNAPPY -> FastOutLinearInEasing
        AliEasingKind.GENTLE -> LinearOutSlowInEasing
        // تجاوز خفيف مرح (Material You / طبيعة)
        AliEasingKind.SPRINGY -> CubicBezierEasing(0.34f, 1.3f, 0.64f, 1f)
    }

    /** مواصفة حركة جاهزة لأي انتقال داخل التطبيق. */
    fun <T> spec(): FiniteAnimationSpec<T> = tween(durationMs, easing = easingFunction())
}

/**
 * هوية عائلة ثيم كاملة.
 * ملاحظة خطية: لا تباعد أحرف (letterSpacing) أبدًا — يكسر اتصال
 * الحروف العربية؛ شخصية الخط تأتي من الأوزان فقط.
 */
data class AliThemeIdentity(
    val background: AliBackgroundStyle,
    val iconStyle: AliIconStyle,
    val buttonShape: AliButtonShape,
    val bottomBar: AliBottomBarStyle,
    val topBar: AliTopBarStyle,
    val motion: AliMotionProfile,
    /** وزن العناوين الكبيرة من أوزان تجوّل المضمّنة. */
    val headlineWeight: FontWeight,
    /** وزن عناوين البطاقات والتبويبات. */
    val titleWeight: FontWeight,
    /** وصف عربي قصير لهوية العائلة يظهر في المعاينة. */
    val descriptionAr: String,
)

/** هويات العائلات الثلاث عشرة. */
object AliIdentities {

    val materialYou = AliThemeIdentity(
        background = AliBackgroundStyle.DYNAMIC_MESH,
        iconStyle = AliIconStyle.ROUNDED,
        buttonShape = AliButtonShape.PILL,
        bottomBar = AliBottomBarStyle.FLOATING_PILL,
        topBar = AliTopBarStyle.PLAIN,
        motion = AliMotionProfile(350, AliEasingKind.SPRINGY),
        headlineWeight = FontWeight.Bold,
        titleWeight = FontWeight.SemiBold,
        descriptionAr = "ألوان من خلفيتك، أيقونات مستديرة، أزرار كبسولة وشريط عائم وحركة مرنة",
    )

    val glass = AliThemeIdentity(
        background = AliBackgroundStyle.GLASS_BLOBS,
        iconStyle = AliIconStyle.OUTLINED,
        buttonShape = AliButtonShape.PILL,
        bottomBar = AliBottomBarStyle.TRANSLUCENT,
        topBar = AliTopBarStyle.PANEL,
        motion = AliMotionProfile(450, AliEasingKind.GENTLE),
        headlineWeight = FontWeight.Bold,
        titleWeight = FontWeight.SemiBold,
        descriptionAr = "فقاعات ملوّنة تحت زجاج شفاف، أيقونات خطّية وحركة انسيابية هادئة",
    )

    val amoled = AliThemeIdentity(
        background = AliBackgroundStyle.AMOLED_GLOW,
        iconStyle = AliIconStyle.OUTLINED,
        buttonShape = AliButtonShape.SOFT,
        bottomBar = AliBottomBarStyle.FULL_WIDTH,
        topBar = AliTopBarStyle.ACCENT_RULE,
        motion = AliMotionProfile(250, AliEasingKind.STANDARD),
        headlineWeight = FontWeight.ExtraBold,
        titleWeight = FontWeight.Bold,
        descriptionAr = "أسود حقيقي بتوهّج حواف خافت، أيقونات خطّية وعناوين عريضة",
    )

    val neumorphism = AliThemeIdentity(
        background = AliBackgroundStyle.NEUMORPHIC,
        iconStyle = AliIconStyle.ROUNDED,
        buttonShape = AliButtonShape.SOFT,
        bottomBar = AliBottomBarStyle.NEUMORPHIC,
        topBar = AliTopBarStyle.PLAIN,
        motion = AliMotionProfile(500, AliEasingKind.GENTLE),
        headlineWeight = FontWeight.Bold,
        titleWeight = FontWeight.SemiBold,
        descriptionAr = "أسطح بارزة ناعمة بلون الخلفية، زوايا مستديرة وحركة بطيئة مريحة",
    )

    val cyberpunk = AliThemeIdentity(
        background = AliBackgroundStyle.CYBER_GRID,
        iconStyle = AliIconStyle.SHARP,
        buttonShape = AliButtonShape.SHARP,
        bottomBar = AliBottomBarStyle.FULL_WIDTH,
        topBar = AliTopBarStyle.ACCENT_RULE,
        motion = AliMotionProfile(150, AliEasingKind.SNAPPY),
        headlineWeight = FontWeight.ExtraBold,
        titleWeight = FontWeight.Bold,
        descriptionAr = "شبكة نيون وخطوط مسح، زوايا حادة وأيقونات حادة وحركة خاطفة",
    )

    val nature = AliThemeIdentity(
        background = AliBackgroundStyle.NATURE_HILLS,
        iconStyle = AliIconStyle.ROUNDED,
        buttonShape = AliButtonShape.PILL,
        bottomBar = AliBottomBarStyle.FLOATING_PILL,
        topBar = AliTopBarStyle.PLAIN,
        motion = AliMotionProfile(500, AliEasingKind.GENTLE),
        headlineWeight = FontWeight.Bold,
        titleWeight = FontWeight.SemiBold,
        descriptionAr = "تلال خضراء متطبقة، أيقونات مستديرة وأزرار كبسولة وحركة هادئة",
    )

    val classic = AliThemeIdentity(
        background = AliBackgroundStyle.CLASSIC_PAPER,
        iconStyle = AliIconStyle.FILLED,
        buttonShape = AliButtonShape.STANDARD,
        bottomBar = AliBottomBarStyle.FULL_WIDTH,
        topBar = AliTopBarStyle.PLAIN,
        motion = AliMotionProfile(300, AliEasingKind.STANDARD),
        headlineWeight = FontWeight.Bold,
        titleWeight = FontWeight.SemiBold,
        descriptionAr = "ورق نظيف بنقاط خفيفة، أيقونات ممتلئة وحركة قياسية متوازنة",
    )

    val arabic = AliThemeIdentity(
        background = AliBackgroundStyle.ARABIC_GIRIH,
        iconStyle = AliIconStyle.FILLED,
        buttonShape = AliButtonShape.SOFT,
        bottomBar = AliBottomBarStyle.FULL_WIDTH,
        topBar = AliTopBarStyle.ACCENT_RULE,
        motion = AliMotionProfile(400, AliEasingKind.GENTLE),
        headlineWeight = FontWeight.ExtraBold,
        titleWeight = FontWeight.Bold,
        descriptionAr = "نمط هندسي عربي بالذهبي والزمردي، عناوين عريضة وحدود ذهبية رفيعة",
    )

    val ios = AliThemeIdentity(
        background = AliBackgroundStyle.IOS_GROUPED,
        iconStyle = AliIconStyle.FILLED,
        buttonShape = AliButtonShape.SOFT,
        bottomBar = AliBottomBarStyle.TRANSLUCENT,
        topBar = AliTopBarStyle.PLAIN,
        motion = AliMotionProfile(300, AliEasingKind.SPRINGY),
        headlineWeight = FontWeight.ExtraBold,
        titleWeight = FontWeight.SemiBold,
        descriptionAr = "مظهر نظام نظيف: قوائم مجمّعة وخطوط فاصلة شعرية وشريط سفلي شفاف مموّه المظهر وحركة مرنة ناعمة",
    )

    val fluent = AliThemeIdentity(
        background = AliBackgroundStyle.FLUENT_ACRYLIC,
        iconStyle = AliIconStyle.OUTLINED,
        buttonShape = AliButtonShape.STANDARD,
        bottomBar = AliBottomBarStyle.TRANSLUCENT,
        topBar = AliTopBarStyle.PLAIN,
        motion = AliMotionProfile(250, AliEasingKind.STANDARD),
        headlineWeight = FontWeight.Bold,
        titleWeight = FontWeight.SemiBold,
        descriptionAr = "أكريليك شفاف بعمق وظلال ناعمة، زوايا معتدلة وأزرق هادئ وحركة قياسية سلسة",
    )

    val oneUi = AliThemeIdentity(
        background = AliBackgroundStyle.ONEUI_PASTEL,
        iconStyle = AliIconStyle.ROUNDED,
        buttonShape = AliButtonShape.PILL,
        bottomBar = AliBottomBarStyle.FLOATING_PILL,
        topBar = AliTopBarStyle.PLAIN,
        motion = AliMotionProfile(400, AliEasingKind.SPRINGY),
        headlineWeight = FontWeight.ExtraBold,
        titleWeight = FontWeight.Bold,
        descriptionAr = "بطاقات كبيرة مستديرة وعناوين ودودة كبيرة وأسطح باستيل وأزرار كبسولة قريبة لليد",
    )

    val hyperOs = AliThemeIdentity(
        background = AliBackgroundStyle.HYPEROS_AIRY,
        iconStyle = AliIconStyle.ROUNDED,
        buttonShape = AliButtonShape.SOFT,
        bottomBar = AliBottomBarStyle.FLOATING_PILL,
        topBar = AliTopBarStyle.PLAIN,
        motion = AliMotionProfile(400, AliEasingKind.GENTLE),
        headlineWeight = FontWeight.Bold,
        titleWeight = FontWeight.SemiBold,
        descriptionAr = "بساطة هوائية بتدرّجات ناعمة وزوايا سكويركل مستديرة ولمسة برتقالية وظلال خفيفة",
    )

    val harmonyOs = AliThemeIdentity(
        background = AliBackgroundStyle.HARMONY_CALM,
        iconStyle = AliIconStyle.OUTLINED,
        buttonShape = AliButtonShape.SOFT,
        bottomBar = AliBottomBarStyle.FULL_WIDTH,
        topBar = AliTopBarStyle.PLAIN,
        motion = AliMotionProfile(350, AliEasingKind.GENTLE),
        headlineWeight = FontWeight.Bold,
        titleWeight = FontWeight.SemiBold,
        descriptionAr = "نظافة واسعة بأزرق ورمادي ناعمين وبطاقات مستديرة وأسطح هادئة بسيطة",
    )
}

/**
 * أسماء أيقونات دلالية: التطبيق يطلب «الرئيسية» والمكتبة تعطيه
 * الأسلوب المناسب لعائلة الثيم الحالي (ممتلئ/خطّي/مستدير/حاد).
 */
enum class AliIconName {
    HOME, LIST, STAR, BUILD, SETTINGS, FAVORITE, NOTIFICATIONS, PERSON,
    SEARCH, CHECK_CIRCLE, INFO, ADD, EDIT, DELETE, SHARE, LOCK, WARNING,
    PLAY, REFRESH, MENU, CLOSE, CHECK, EMAIL, PHONE, PLACE, DATE_RANGE,
    SHOPPING_CART, THUMB_UP, ACCOUNT_CIRCLE, SEND, MORE_VERT,
}

/** حلّ اسم الأيقونة إلى متغير الأسلوب المطلوب. */
fun aliIconVector(name: AliIconName, style: AliIconStyle): ImageVector = when (style) {
    AliIconStyle.FILLED -> when (name) {
        AliIconName.HOME -> Icons.Filled.Home
        AliIconName.LIST -> Icons.AutoMirrored.Filled.List
        AliIconName.STAR -> Icons.Filled.Star
        AliIconName.BUILD -> Icons.Filled.Build
        AliIconName.SETTINGS -> Icons.Filled.Settings
        AliIconName.FAVORITE -> Icons.Filled.Favorite
        AliIconName.NOTIFICATIONS -> Icons.Filled.Notifications
        AliIconName.PERSON -> Icons.Filled.Person
        AliIconName.SEARCH -> Icons.Filled.Search
        AliIconName.CHECK_CIRCLE -> Icons.Filled.CheckCircle
        AliIconName.INFO -> Icons.Filled.Info
        AliIconName.ADD -> Icons.Filled.Add
        AliIconName.EDIT -> Icons.Filled.Edit
        AliIconName.DELETE -> Icons.Filled.Delete
        AliIconName.SHARE -> Icons.Filled.Share
        AliIconName.LOCK -> Icons.Filled.Lock
        AliIconName.WARNING -> Icons.Filled.Warning
        AliIconName.PLAY -> Icons.Filled.PlayArrow
        AliIconName.REFRESH -> Icons.Filled.Refresh
        AliIconName.MENU -> Icons.Filled.Menu
        AliIconName.CLOSE -> Icons.Filled.Close
        AliIconName.CHECK -> Icons.Filled.Check
        AliIconName.EMAIL -> Icons.Filled.Email
        AliIconName.PHONE -> Icons.Filled.Phone
        AliIconName.PLACE -> Icons.Filled.Place
        AliIconName.DATE_RANGE -> Icons.Filled.DateRange
        AliIconName.SHOPPING_CART -> Icons.Filled.ShoppingCart
        AliIconName.THUMB_UP -> Icons.Filled.ThumbUp
        AliIconName.ACCOUNT_CIRCLE -> Icons.Filled.AccountCircle
        AliIconName.SEND -> Icons.AutoMirrored.Filled.Send
        AliIconName.MORE_VERT -> Icons.Filled.MoreVert
    }
    AliIconStyle.OUTLINED -> when (name) {
        AliIconName.HOME -> Icons.Outlined.Home
        AliIconName.LIST -> Icons.AutoMirrored.Outlined.List
        AliIconName.STAR -> Icons.Outlined.Star
        AliIconName.BUILD -> Icons.Outlined.Build
        AliIconName.SETTINGS -> Icons.Outlined.Settings
        AliIconName.FAVORITE -> Icons.Outlined.Favorite
        AliIconName.NOTIFICATIONS -> Icons.Outlined.Notifications
        AliIconName.PERSON -> Icons.Outlined.Person
        AliIconName.SEARCH -> Icons.Outlined.Search
        AliIconName.CHECK_CIRCLE -> Icons.Outlined.CheckCircle
        AliIconName.INFO -> Icons.Outlined.Info
        AliIconName.ADD -> Icons.Outlined.Add
        AliIconName.EDIT -> Icons.Outlined.Edit
        AliIconName.DELETE -> Icons.Outlined.Delete
        AliIconName.SHARE -> Icons.Outlined.Share
        AliIconName.LOCK -> Icons.Outlined.Lock
        AliIconName.WARNING -> Icons.Outlined.Warning
        AliIconName.PLAY -> Icons.Outlined.PlayArrow
        AliIconName.REFRESH -> Icons.Outlined.Refresh
        AliIconName.MENU -> Icons.Outlined.Menu
        AliIconName.CLOSE -> Icons.Outlined.Close
        AliIconName.CHECK -> Icons.Outlined.Check
        AliIconName.EMAIL -> Icons.Outlined.Email
        AliIconName.PHONE -> Icons.Outlined.Phone
        AliIconName.PLACE -> Icons.Outlined.Place
        AliIconName.DATE_RANGE -> Icons.Outlined.DateRange
        AliIconName.SHOPPING_CART -> Icons.Outlined.ShoppingCart
        AliIconName.THUMB_UP -> Icons.Outlined.ThumbUp
        AliIconName.ACCOUNT_CIRCLE -> Icons.Outlined.AccountCircle
        AliIconName.SEND -> Icons.AutoMirrored.Outlined.Send
        AliIconName.MORE_VERT -> Icons.Outlined.MoreVert
    }
    AliIconStyle.ROUNDED -> when (name) {
        AliIconName.HOME -> Icons.Rounded.Home
        AliIconName.LIST -> Icons.AutoMirrored.Rounded.List
        AliIconName.STAR -> Icons.Rounded.Star
        AliIconName.BUILD -> Icons.Rounded.Build
        AliIconName.SETTINGS -> Icons.Rounded.Settings
        AliIconName.FAVORITE -> Icons.Rounded.Favorite
        AliIconName.NOTIFICATIONS -> Icons.Rounded.Notifications
        AliIconName.PERSON -> Icons.Rounded.Person
        AliIconName.SEARCH -> Icons.Rounded.Search
        AliIconName.CHECK_CIRCLE -> Icons.Rounded.CheckCircle
        AliIconName.INFO -> Icons.Rounded.Info
        AliIconName.ADD -> Icons.Rounded.Add
        AliIconName.EDIT -> Icons.Rounded.Edit
        AliIconName.DELETE -> Icons.Rounded.Delete
        AliIconName.SHARE -> Icons.Rounded.Share
        AliIconName.LOCK -> Icons.Rounded.Lock
        AliIconName.WARNING -> Icons.Rounded.Warning
        AliIconName.PLAY -> Icons.Rounded.PlayArrow
        AliIconName.REFRESH -> Icons.Rounded.Refresh
        AliIconName.MENU -> Icons.Rounded.Menu
        AliIconName.CLOSE -> Icons.Rounded.Close
        AliIconName.CHECK -> Icons.Rounded.Check
        AliIconName.EMAIL -> Icons.Rounded.Email
        AliIconName.PHONE -> Icons.Rounded.Phone
        AliIconName.PLACE -> Icons.Rounded.Place
        AliIconName.DATE_RANGE -> Icons.Rounded.DateRange
        AliIconName.SHOPPING_CART -> Icons.Rounded.ShoppingCart
        AliIconName.THUMB_UP -> Icons.Rounded.ThumbUp
        AliIconName.ACCOUNT_CIRCLE -> Icons.Rounded.AccountCircle
        AliIconName.SEND -> Icons.AutoMirrored.Rounded.Send
        AliIconName.MORE_VERT -> Icons.Rounded.MoreVert
    }
    AliIconStyle.SHARP -> when (name) {
        AliIconName.HOME -> Icons.Sharp.Home
        AliIconName.LIST -> Icons.AutoMirrored.Sharp.List
        AliIconName.STAR -> Icons.Sharp.Star
        AliIconName.BUILD -> Icons.Sharp.Build
        AliIconName.SETTINGS -> Icons.Sharp.Settings
        AliIconName.FAVORITE -> Icons.Sharp.Favorite
        AliIconName.NOTIFICATIONS -> Icons.Sharp.Notifications
        AliIconName.PERSON -> Icons.Sharp.Person
        AliIconName.SEARCH -> Icons.Sharp.Search
        AliIconName.CHECK_CIRCLE -> Icons.Sharp.CheckCircle
        AliIconName.INFO -> Icons.Sharp.Info
        AliIconName.ADD -> Icons.Sharp.Add
        AliIconName.EDIT -> Icons.Sharp.Edit
        AliIconName.DELETE -> Icons.Sharp.Delete
        AliIconName.SHARE -> Icons.Sharp.Share
        AliIconName.LOCK -> Icons.Sharp.Lock
        AliIconName.WARNING -> Icons.Sharp.Warning
        AliIconName.PLAY -> Icons.Sharp.PlayArrow
        AliIconName.REFRESH -> Icons.Sharp.Refresh
        AliIconName.MENU -> Icons.Sharp.Menu
        AliIconName.CLOSE -> Icons.Sharp.Close
        AliIconName.CHECK -> Icons.Sharp.Check
        AliIconName.EMAIL -> Icons.Sharp.Email
        AliIconName.PHONE -> Icons.Sharp.Phone
        AliIconName.PLACE -> Icons.Sharp.Place
        AliIconName.DATE_RANGE -> Icons.Sharp.DateRange
        AliIconName.SHOPPING_CART -> Icons.Sharp.ShoppingCart
        AliIconName.THUMB_UP -> Icons.Sharp.ThumbUp
        AliIconName.ACCOUNT_CIRCLE -> Icons.Sharp.AccountCircle
        AliIconName.SEND -> Icons.AutoMirrored.Sharp.Send
        AliIconName.MORE_VERT -> Icons.Sharp.MoreVert
    }
}

/** أيقونة بأسلوب الثيم الحالي — تُستخدم داخل أي شاشة. */
@Composable
fun aliThemedIcon(name: AliIconName): ImageVector =
    aliIconVector(name, LocalAliTheme.current.identity.iconStyle)
