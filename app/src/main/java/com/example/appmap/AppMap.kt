package com.example.appmap

import com.example.text.normalizeArabicForSearch
import com.example.ui.SettingsCenterAction
import com.example.ui.SettingsCenterCatalog

/**
 * خريطة التطبيق الكاملة للوكيل (1.0.89) — طلب علي:
 * «أعطِ الوكيل خريطة التطبيق بالكامل يستدعيها متى أراد
 * ليفهم التطبيق الذي يعمل به، مثلًا أظهر موصّل كذا».
 *
 * مصدر حقيقة واحد بلا انحراف: المسارات ثوابت هنا يستعملها
 * التنقّل نفسه، وبنود مركز الإعدادات تُبنى من كتالوجه القائم
 * (عنوان/وصف/كلمات/مجموعة)، والتبويبات والميزات الداخلية
 * مداخل صريحة قليلة. اختبار اكتمال يتحقق أن كل مسار وكل
 * بند مركز له مدخل خريطة، فإضافة شاشة بلا مدخل تكسر
 * الاختبار لا تنحرف بصمت.
 *
 * الخريطة بنية التطبيق فقط: لا أسرار ولا مفاتيح ولا بيانات
 * علي. تُحقن مضغوطة في مخطط الخطة عند الحاجة فقط (أمر عن
 * التطبيق نفسه) لا في كل نداء، والنموذج نفسه يقرر الوجهة
 * منها — البوابة هنا تقرر الحقن وشكل العرض فقط، لا تنفّذ
 * ولا تختار وجهة بدل النموذج (قاعدة علي: لا مهام بلا نموذج).
 */

/** مسارات التنقّل الحقيقية — التنقّل والخريطة من هنا معًا. */
object AppRoutes {
    const val COMMANDS = "commands"
    const val APPS = "apps"
    const val TEST_LOOP = "testloop"
    const val LOGS = "logs"
    const val THEMES = "themes"
    const val SETTINGS = "permissions"
    const val BENCHMARK = "benchmark"
    const val DIAGNOSTICS = "diagnostics"
    const val WAKE_ENROLL = "wake-enroll"
    const val ABOUT = "about"
    const val GUIDE = "guide"
    const val USAGE = "usage"
    const val RELIABILITY = "reliability"
    const val PENDING = "pending"
    const val GLOBAL_SEARCH = "global-search"
    const val WEEKLY_SUMMARY = "weekly-summary"
    const val PROVIDERS = "providers"
    const val CONNECTORS = "connectors"
    const val HEALTH = "health"
    const val GUIDED_SETUP = "guided-setup"
    const val LEARNED = "learned"

    /** كل مسار أساسي في NavHost — اختبار الاكتمال يقارن به. */
    val all: List<String> = listOf(
        COMMANDS, APPS, TEST_LOOP, LOGS, THEMES, SETTINGS,
        BENCHMARK, DIAGNOSTICS, WAKE_ENROLL, ABOUT, GUIDE,
        USAGE, RELIABILITY, PENDING, GLOBAL_SEARCH,
        WEEKLY_SUMMARY, PROVIDERS, CONNECTORS, HEALTH,
        GUIDED_SETUP, LEARNED
    )

    /** قسم داخل «حول» بقفزة مباشرة (مسار قائم منذ 1.0.73). */
    fun aboutSection(section: String): String =
        "$ABOUT?section=$section"
}

/**
 * مدخل خريطة: معرف ثابت يختاره النموذج حرفيًا، واسم ووصف
 * وكلمات بحث عربية، ووجهة تنقّل حقيقية، ومكان بشري يجيب
 * «وين بلاقي كذا؟»، وعنصر إبراز إن كانت الشاشة تدعمه.
 */
data class AppMapEntry(
    val id: String,
    val titleAr: String,
    val descriptionAr: String,
    val keywordsAr: String,
    val route: String,
    val locationAr: String,
    /** معرف عنصر داخل الشاشة يُبرز عند الفتح، إن وُجد. */
    val highlightId: String? = null
)

/** شكل طلب علي عن التطبيق نفسه — للعرض فقط لا للوجهة. */
enum class AppMapKind {
    /** «أظهر/افتح كذا» — تنقّل فوري بعد قرار النموذج. */
    SHOW,

    /** «وين بلاقي كذا؟» — جواب بالمكان وزر فتح. */
    WHERE,

    /** «شو فيك تعمل؟» — ملخص قدرات من الخريطة. */
    CAPABILITIES
}

object AppMap {

    /**
     * وجهة كل بند مركز إعدادات: مسار قائم أو قفزة قسم «حول».
     * كل إجراء مركز موجود هنا — اختبار الاكتمال يفرضه.
     */
    private val centerRoutes: Map<SettingsCenterAction, String> =
        mapOf(
            SettingsCenterAction.HEALTH to AppRoutes.HEALTH,
            SettingsCenterAction.RELIABILITY to
                AppRoutes.RELIABILITY,
            SettingsCenterAction.PENDING to AppRoutes.PENDING,
            SettingsCenterAction.DIAGNOSTICS to
                AppRoutes.DIAGNOSTICS,
            SettingsCenterAction.PROVIDERS to AppRoutes.PROVIDERS,
            SettingsCenterAction.CONNECTORS to
                AppRoutes.CONNECTORS,
            SettingsCenterAction.USAGE to AppRoutes.USAGE,
            SettingsCenterAction.WEEKLY_SUMMARY to
                AppRoutes.WEEKLY_SUMMARY,
            SettingsCenterAction.BENCHMARK to AppRoutes.BENCHMARK,
            SettingsCenterAction.TEST_LOOP to AppRoutes.TEST_LOOP,
            SettingsCenterAction.LEARNED to AppRoutes.LEARNED,
            SettingsCenterAction.GLOBAL_SEARCH to
                AppRoutes.GLOBAL_SEARCH,
            SettingsCenterAction.WAKE_ENROLL to
                AppRoutes.WAKE_ENROLL,
            SettingsCenterAction.ABOUT_LOCK to
                AppRoutes.aboutSection("lock"),
            SettingsCenterAction.ABOUT_QUIET to
                AppRoutes.aboutSection("quiet"),
            SettingsCenterAction.ABOUT_BACKUP to
                AppRoutes.aboutSection("backup"),
            SettingsCenterAction.ABOUT_RETENTION to
                AppRoutes.aboutSection("retention"),
            SettingsCenterAction.DELETE_ALL_DATA to
                AppRoutes.SETTINGS,
            SettingsCenterAction.GUIDE to AppRoutes.GUIDE,
            SettingsCenterAction.GUIDED_SETUP to
                AppRoutes.GUIDED_SETUP,
            SettingsCenterAction.ABOUT_PROBLEM to
                AppRoutes.aboutSection("problem"),
            SettingsCenterAction.ABOUT to AppRoutes.ABOUT
        )

    /** معرف خريطة ثابت لكل بند مركز (يختاره النموذج حرفيًا). */
    private val centerIds: Map<SettingsCenterAction, String> =
        mapOf(
            SettingsCenterAction.HEALTH to "health",
            SettingsCenterAction.RELIABILITY to "reliability",
            SettingsCenterAction.PENDING to "pending",
            SettingsCenterAction.DIAGNOSTICS to "diagnostics",
            SettingsCenterAction.PROVIDERS to "providers",
            SettingsCenterAction.CONNECTORS to "connectors",
            SettingsCenterAction.USAGE to "usage",
            SettingsCenterAction.WEEKLY_SUMMARY to
                "weekly-summary",
            SettingsCenterAction.BENCHMARK to "benchmark",
            SettingsCenterAction.TEST_LOOP to "test-loop",
            SettingsCenterAction.LEARNED to "learned",
            SettingsCenterAction.GLOBAL_SEARCH to "global-search",
            SettingsCenterAction.WAKE_ENROLL to "wake-enroll",
            SettingsCenterAction.ABOUT_LOCK to "app-lock",
            SettingsCenterAction.ABOUT_QUIET to "quiet-hours",
            SettingsCenterAction.ABOUT_BACKUP to "backup",
            SettingsCenterAction.ABOUT_RETENTION to "retention",
            SettingsCenterAction.DELETE_ALL_DATA to
                "delete-all-data",
            SettingsCenterAction.GUIDE to "guide",
            SettingsCenterAction.GUIDED_SETUP to "guided-setup",
            SettingsCenterAction.ABOUT_PROBLEM to
                "problem-report",
            SettingsCenterAction.ABOUT to "about"
        )

    val entries: List<AppMapEntry> = buildList {
        // التبويبات اليومية الخمسة.
        add(
            AppMapEntry(
                id = "commands",
                titleAr = "الأوامر",
                descriptionAr = "المحادثة الرئيسية: اكتب أو قل " +
                    "أمرك، خطط وموافقات ونتائج، وضع لعب، " +
                    "أوامر مفضلة وبحث في المحادثة",
                keywordsAr = "أوامر محادثة دردشة رئيسية أمر صوت " +
                    "ميكروفون لعب مفضلة بحث محادثة مهام مجدولة " +
                    "تذكيرات إيقاف مؤقت استئناف تشغيلات تكرار " +
                    "متكرر يومي أسبوعي كل يوم منتقي أيام " +
                    "أيام التكرار السبت الأحد الاثنين تعديل ساعة منتقي ساعة دقيقة موعد التذكير مسودة جدولة حفظ الجدولة معاينة قبل الحفظ حارس انتهاء سقف خطوات حد الخطوات تكرار حذف إيقاف الحلقة حارس رصد حديث شاشة تغيرت إبطال قرار نقرة عمياء",
                route = AppRoutes.COMMANDS,
                locationAr = "تبويب «الأوامر» في الشريط السفلي"
            )
        )
        add(
            AppMapEntry(
                id = "apps",
                titleAr = "تطبيقاتي",
                descriptionAr = "تطبيقات الهاتف مجمّعة بمجلدات " +
                    "مع بحث وفتح ولعب",
                keywordsAr = "تطبيقاتي تطبيقات مجلدات ألعاب مثبتة",
                route = AppRoutes.APPS,
                locationAr = "تبويب «تطبيقاتي» في الشريط السفلي"
            )
        )
        add(
            AppMapEntry(
                id = "logs",
                titleAr = "سجل المهام والأفعال",
                descriptionAr = "مهام سابقة بخطواتها ونتائجها " +
                    "ونسبة نجاح وإعادة كمسودة وسلة مهملات",
                keywordsAr = "سجل مهام أفعال تاريخ نتائج نجاح سلة",
                route = AppRoutes.LOGS,
                locationAr = "تبويب «السجل» في الشريط السفلي"
            )
        )
        add(
            AppMapEntry(
                id = "themes",
                titleAr = "الثيمات",
                descriptionAr = "معاينة أنماط الواجهة قبل " +
                    "تثبيتها على التطبيق كاملًا",
                keywordsAr = "ثيمات نمط مظهر ألوان هوية معاينة",
                route = AppRoutes.THEMES,
                locationAr = "تبويب «الثيمات» في الشريط السفلي"
            )
        )
        add(
            AppMapEntry(
                id = "settings",
                titleAr = "الإعدادات",
                descriptionAr = "الأذونات الأساسية ومركز " +
                    "الإعدادات والأدوات وبحث الإعدادات " +
                    "واقتراحات لك والسماح الدائم",
                keywordsAr = "إعدادات أذونات صلاحيات إمكانية " +
                    "وصول إشعارات مركز أدوات بحث إعدادات",
                route = AppRoutes.SETTINGS,
                locationAr = "تبويب «الإعدادات» في الشريط السفلي"
            )
        )
        // بنود مركز الإعدادات من كتالوجه نفسه — لا نسخ يدوي.
        SettingsCenterCatalog.groups.forEach { group ->
            group.items.forEach { item ->
                add(
                    AppMapEntry(
                        id = centerIds.getValue(item.action),
                        titleAr = item.titleAr,
                        descriptionAr = item.descriptionAr,
                        keywordsAr = item.keywordsAr,
                        route = centerRoutes.getValue(item.action),
                        locationAr = "تبويب «الإعدادات» ← " +
                            "مركز الإعدادات والأدوات ← " +
                            "«${group.titleAr}» ← " +
                            "«${item.titleAr}»"
                    )
                )
            }
        }
        // ميزات داخل شاشات قائمة (ليست بنود مركز).
        add(
            AppMapEntry(
                id = "permanent-allow",
                titleAr = "السماح الدائم",
                descriptionAr = "إدارة السماح الدائم للموافقات: " +
                    "كل سماح ونطاقه وتاريخ منحه وإلغاء فردي " +
                    "أو الكل",
                keywordsAr = "سماح دائم موافقة دائمة منح إلغاء " +
                    "لا تسألني تدرج",
                route = AppRoutes.SETTINGS,
                locationAr = "تبويب «الإعدادات» ← بطاقة " +
                    "«السماح الدائم»",
                highlightId = "permanent-allow"
            )
        )
        add(
            AppMapEntry(
                id = "suggestions",
                titleAr = "اقتراحات لك",
                descriptionAr = "اقتراحات من وقائع جهازك " +
                    "الحالية تفتح وجهاتها فقط بلا تفعيل تلقائي",
                keywordsAr = "اقتراحات لك اقتراح نصيحة",
                route = AppRoutes.SETTINGS,
                locationAr = "تبويب «الإعدادات» ← أعلى مركز " +
                    "الإعدادات والأدوات",
                highlightId = "suggestions"
            )
        )
        add(
            AppMapEntry(
                id = "guided-key-fetch",
                titleAr = "اجلب مفتاحي بمساعدتي",
                descriptionAr = "جلب مفتاح أي مزوّد بمساعدة " +
                    "الوكيل: خطوات عربية وصفحة مفتاح وشريط " +
                    "مرافق، وأنت تسجّل وتنشئ وتنسخ بنفسك؛ " +
                    "المخصص يحتاج صفحة مفتاح في إعداده أولًا",
                keywordsAr = "اجلب مفتاحي مفتاح Groq OpenRouter " +
                    "مخصص صفحة المفتاح احصل على مفتاح " +
                    "مساعدة مفتاح اختبار المفتاح تشخيص",
                route = AppRoutes.PROVIDERS,
                locationAr = "تبويب «الإعدادات» ← «المزوّدات " +
                    "المجانية» ← زر «اجلب مفتاحي بمساعدتي» " +
                    "في بطاقة المزوّد",
                highlightId = "guided-key-fetch"
            )
        )
        add(
            AppMapEntry(
                id = "play-mode",
                titleAr = "وضع اللعب",
                descriptionAr = "تقرير قبل اللعب ثم لعب بسهم " +
                    "مرئي وشارة تقول مين ماسك التحكم وتسليم " +
                    "بينك وبين الوكيل وإيقاف فوري بملخص جلسة",
                keywordsAr = "لعب وضع اللعب العب لعبة سهم تحكم تسليم أنت تتحكم إيقاف ملخص جلسة",
                route = AppRoutes.COMMANDS,
                locationAr = "تبويب «الأوامر» ← زر وضع اللعب، " +
                    "أو قل «العب» واسم اللعبة"
            )
        )
        add(
            AppMapEntry(
                id = "favorites",
                titleAr = "الأوامر المفضلة",
                descriptionAr = "أوامر محفوظة كمسودات جاهزة " +
                    "فوق حقل الإدخال بلا تنفيذ قبل إرسالك",
                keywordsAr = "مفضلة أوامر مفضلة سريعة نجمة مسودة",
                route = AppRoutes.COMMANDS,
                locationAr = "تبويب «الأوامر» ← صف الأوامر " +
                    "السريعة فوق حقل الإدخال"
            )
        )
        add(
            AppMapEntry(
                id = "conversation-search",
                titleAr = "بحث المحادثة",
                descriptionAr = "بحث في محادثة الأوامر وتصديرها",
                keywordsAr = "بحث محادثة تصدير محادثة دردشة",
                route = AppRoutes.COMMANDS,
                locationAr = "تبويب «الأوامر» ← أيقونة البحث " +
                    "أعلى المحادثة"
            )
        )
    }

    fun byId(id: String): AppMapEntry? =
        entries.firstOrNull { it.id == id.trim() }

    /** كلمات طلب لا تحمل وجهة — تُحذف قبل مطابقة البحث. */
    private val stopWords = setOf(
        "افتح", "اظهر", "أظهر", "اعرض", "وريني", "روح", "وديني",
        "خذني", "وين", "اين", "أين", "بلاقي", "الاقي", "اجد",
        "أجد", "مكان", "لي", "لو", "سمحت", "من", "فضلك", "عندي",
        "عندك", "في", "التطبيق", "تطبيقك", "شاشة", "صفحة",
        "قسم", "زر", "show", "open", "where", "is", "the"
    )

    private fun tokens(text: String): List<String> =
        normalizeArabicForSearch(text)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 }

    /**
     * بحث عربي متسامح مرتّب: عنوان أقوى من كلمات مفتاحية
     * أقوى من وصف/مكان. كلمات الطلب العامة لا تصنع نتيجة،
     * وبلا مطابقة حقيقية لا نتيجة — لا تخمين وجهة.
     */
    fun search(query: String, limit: Int = 5): List<AppMapEntry> {
        val queryTokens = tokens(query)
            .filter { it !in stopWords }
            .distinct()
        if (queryTokens.isEmpty()) return emptyList()
        return entries.map { entry ->
            val title = normalizeArabicForSearch(entry.titleAr)
            val keywords =
                normalizeArabicForSearch(entry.keywordsAr)
            val rest = normalizeArabicForSearch(
                entry.descriptionAr + " " + entry.locationAr
            )
            var score = 0
            queryTokens.forEach { token ->
                when {
                    token in title -> score += 3
                    token in keywords -> score += 2
                    token in rest -> score += 1
                }
            }
            entry to score
        }.filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit.coerceAtLeast(1))
            .map { it.first }
    }

    /**
     * بوابة الحقن: هل الأمر عن Agent ai نفسه؟ تقرر حقن
     * الخريطة وشكل العرض فقط — الوجهة قرار النموذج من
     * الخريطة. أمر خارجي عادي (تطبيق آخر، إرسال، إعدادات
     * نظام) يرجع null فلا حقن ولا كلفة.
     */
    fun classify(
        command: String,
        installedAppNames: List<String> = emptyList()
    ): AppMapKind? {
        val norm = normalizeArabicForSearch(command).trim()
        if (norm.isBlank()) return null
        if (isExternalCommand(norm, installedAppNames)) {
            return null
        }
        if (CAPABILITY_PATTERNS.any { it in norm }) {
            return AppMapKind.CAPABILITIES
        }
        val hasMatch = search(command, limit = 1).isNotEmpty()
        if (!hasMatch) return null
        return when {
            WHERE_PATTERNS.any { norm.startsWith(it) ||
                " $it " in " $norm " } -> AppMapKind.WHERE
            SHOW_PATTERNS.any { norm.startsWith(it) ||
                " $it " in " $norm " } -> AppMapKind.SHOW
            else -> null
        }
    }

    private val CAPABILITY_PATTERNS = listOf(
        "شو فيك تعمل", "شو بتقدر تعمل", "ماذا تستطيع",
        "ما الذي تستطيع", "قدراتك", "شو بتعرف تعمل",
        "شو فيك تسوي", "ماذا يمكنك", "ما هي قدراتك",
        "what can you do"
    ).map { normalizeArabicForSearch(it) }

    private val WHERE_PATTERNS = listOf(
        "وين", "اين", "مكان", "بلاقي", "الاقي", "اجد",
        "where"
    ).map { normalizeArabicForSearch(it) }

    private val SHOW_PATTERNS = listOf(
        "افتح", "اظهر", "اعرض", "وريني", "روح", "وديني",
        "خذني", "show", "open"
    ).map { normalizeArabicForSearch(it) }

    /**
     * كلمات تخرج بالأمر من التطبيق نفسه: إعدادات نظام، فعل
     * خارجي (إرسال/اتصال/شراء)، أو اسم تطبيق مثبّت آخر
     * مذكور صراحة — فلا تُحقن الخريطة ولا تُسرق الوجهة.
     */
    private fun isExternalCommand(
        norm: String,
        installedAppNames: List<String>
    ): Boolean {
        if (EXTERNAL_PATTERNS.any { it in norm }) return true
        return installedAppNames.any { name ->
            val normalizedName =
                normalizeArabicForSearch(name).trim()
            normalizedName.length >= 3 &&
                normalizedName != "agent ai" &&
                normalizedName in norm &&
                // اسم يطابق عنوان مدخل خريطة (الثيمات مثلًا)
                // ليس تطبيقًا خارجيًا بهذا الذكر وحده.
                entries.none {
                    normalizeArabicForSearch(it.titleAr) ==
                        normalizedName
                }
        }
    }

    private val EXTERNAL_PATTERNS = listOf(
        "واي فاي", "وايفاي", "بلوتوث", "اعدادات النظام",
        "اعدادات الهاتف", "اعدادات الجهاز", "ابعث", "ابعت",
        "ارسل", "اتصل ب", "اشتري", "ادفع", "احذف تطبيق",
        "امسح كاش", "wifi", "bluetooth"
    ).map { normalizeArabicForSearch(it) }

    /**
     * حلّ اسم موصّل قاله علي ضد موصّلاته الفعلية: مطابقة
     * عربية متسامحة (كاملة ثم احتواء ثم كلمات مشتركة).
     * لا مطابقة = null صريح — لا اختراع موصّل.
     */
    fun resolveConnectorName(
        spokenName: String,
        connectorNames: List<String>
    ): String? {
        val spoken = normalizeArabicForSearch(spokenName).trim()
        if (spoken.isBlank()) return null
        connectorNames.firstOrNull {
            normalizeArabicForSearch(it).trim() == spoken
        }?.let { return it }
        connectorNames.firstOrNull {
            val name = normalizeArabicForSearch(it).trim()
            name.isNotBlank() &&
                (spoken in name || name in spoken)
        }?.let { return it }
        // كلمة «موصّل» العامة وحدها لا تطابق موصّلًا بعينه:
        // «موصّل الطقس» ليس «موصّل ملاحظاتي».
        val generic = setOf("موصل", "موصّل", "connector")
            .map { normalizeArabicForSearch(it) }.toSet()
        val spokenTokens = tokens(spokenName)
            .filter { it !in generic }.toSet()
        if (spokenTokens.isEmpty()) return null
        return connectorNames.maxByOrNull { name ->
            tokens(name).count { it in spokenTokens }
        }?.takeIf { name ->
            tokens(name).any { it in spokenTokens }
        }
    }

    /**
     * سياق الخريطة المضغوط للمخطط مع عقد الجواب: النموذج
     * يختار معرفًا حرفيًا من القائمة أو يصرّح بعدم الوجود،
     * وجوابه من الخريطة لا من خياله.
     */
    fun promptContextAr(kind: AppMapKind): String = buildString {
        appendLine(
            "خريطة تطبيقك Agent ai نفسه (بنية فقط، بلا أسرار):"
        )
        entries.forEach { entry ->
            appendLine(
                "- ${entry.id} | ${entry.titleAr} | " +
                    "${entry.locationAr} | ${entry.descriptionAr}"
            )
        }
        appendLine(
            "طلب المستخدم عن تطبيقك نفسه. اختر الوجهة من " +
                "الخريطة أعلاه فقط: ضع معرفها حرفيًا في " +
                "appMapEntryId، وإن سمّى عنصرًا داخل شاشة " +
                "(موصّلًا بعينه مثلًا) ضع اسمه كما قاله في " +
                "appMapHighlightAr. اترك steps فارغة — التنقّل " +
                "الداخلي ينفّذه التطبيق بمساراته القائمة، ولا " +
                "ينفّذ إجراءً حساسًا بذاته. ردّك المنطوق " +
                "spokenReplyAr من الخريطة فقط: مكان الميزة " +
                "ووصفها بلا اختراع شاشة أو زر غير وارد. إن " +
                "لم تجد المطلوب في الخريطة اترك appMapEntryId " +
                "فارغًا وقل بصراحة إنه غير موجود فيها واقترح " +
                "أقرب ما فيها."
        )
        if (kind == AppMapKind.CAPABILITIES) {
            appendLine(
                "المستخدم يسأل عن قدراتك: لخّصها من الخريطة " +
                    "في spokenReplyAr بمجموعات قصيرة، واترك " +
                    "appMapEntryId فارغًا إلا إن طلب فتح مكان " +
                    "بعينه."
            )
        }
    }

    /** ملخص قدرات احتياطي من الخريطة إن صمت النموذج. */
    fun capabilitiesSummaryAr(): String = buildString {
        appendLine("هي خريطتي باختصار — قل «افتح» واسم أي مكان:")
        entries.groupBy { it.locationAr.substringBefore(" ←") }
            .forEach { (place, group) ->
                appendLine(
                    "• $place: " +
                        group.joinToString("، ") { it.titleAr }
                )
            }
    }.trim()
}
