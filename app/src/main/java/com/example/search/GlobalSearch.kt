package com.example.search

import com.example.security.SensitiveDataScrubber
import com.example.text.matchesArabicQuery

/**
 * بحث شامل داخل الوكيل (1.0.67): كل ما يعرفه الوكيل محليًا في
 * متناول علي بسؤال واحد — مهام سابقة، حقائق متذكرة، إجراءات
 * متعلمة، عادات مستنتجة، أوامر مفضلة، ذاكرة ألعاب، وأقسام
 * الدليل/الإعدادات بوجهات حقيقية.
 *
 * قواعد ثابتة:
 * - المصادر بيانات محفوظة محليًا ومحمّلة فقط؛ لا شبكة ولا نموذج.
 * - لا تنفيذ مباشر من البحث أبدًا ولا حذف منه: المهمة/المفضلة/
 *   الإجراء تصل حقل الإدخال مسودة، والحقيقة/العادة/اللعبة
 *   تنتقل لشاشة «ما تعلّمه الوكيل»، والدليل/الإعداد لوجهته.
 * - كل عنوان وسياق يُنقّى من الأسرار عند البناء والعرض معًا.
 * - حد أقصى معروض لكل قسم مع عدّاد صادق للمطابق الكلي وتصريح
 *   إن قُصّت النتائج.
 * منطق نقي بلا Android — قابل للاختبار مباشرة.
 */
enum class GlobalSearchCategory(val titleAr: String) {
    TASKS("مهام سابقة"),
    FACTS("حقائق متذكرة"),
    PROCEDURES("إجراءات متعلمة"),
    HABITS("عادات مستنتجة"),
    FAVORITES("أوامر مفضلة"),
    GAMES("ذاكرة ألعاب"),
    GUIDE("الدليل والإعدادات")
}

/** فعل النتيجة الآمن الوحيد — لا تنفيذ ولا حذف من البحث. */
sealed interface GlobalSearchAction {
    /** نص يصل حقل الإدخال مسودة؛ التنفيذ بضغطة إرسال علي فقط. */
    data class Draft(val text: String) : GlobalSearchAction

    /** انتقال لشاشة «ما تعلّمه الوكيل» (إدارة وحذف هناك فقط). */
    data object Learned : GlobalSearchAction

    /** انتقال لوجهة حقيقية بمسارها في التنقل. */
    data class Destination(val route: String) : GlobalSearchAction
}

data class GlobalSearchItem(
    val category: GlobalSearchCategory,
    /** عنوان منقّى من الأسرار — يُبنى عبر [GlobalSearch.item]. */
    val titleAr: String,
    /** سطر سياق قصير صادق مما هو محفوظ فعلًا (تاريخ/نتيجة/عدد). */
    val contextAr: String,
    /** نص البحث الكامل (عنوان + سياق + كلمات إضافية). */
    val haystackAr: String,
    val action: GlobalSearchAction
) {
    /** عنوان الزر بحسب الفعل — يصرّح أنه مسودة/انتقال لا تنفيذ. */
    val actionLabelAr: String
        get() = when (action) {
            is GlobalSearchAction.Draft -> "كمسودة"
            GlobalSearchAction.Learned -> "في «ما تعلّمه الوكيل»"
            is GlobalSearchAction.Destination -> "افتح"
        }
}

data class GlobalSearchSection(
    val category: GlobalSearchCategory,
    /** كل المطابق في القسم قبل القص. */
    val totalMatches: Int,
    /** المعروض فعلًا (بحد أقصى لكل قسم). */
    val shown: List<GlobalSearchItem>
) {
    val truncated: Boolean get() = totalMatches > shown.size
}

data class GlobalSearchResults(
    val query: String,
    val sections: List<GlobalSearchSection>
) {
    val totalMatches: Int get() = sections.sumOf { it.totalMatches }
    val isEmpty: Boolean get() = totalMatches == 0
}

object GlobalSearch {

    /** حد معروض لكل قسم حتى لا تغرق الشاشة؛ القص مصرّح به. */
    const val MAX_PER_SECTION = 5

    /** حد سجلات خطوات المهام المحمّلة للبحث — مصرّح به في الشاشة. */
    const val TASK_LOG_LIMIT = 200

    /** تنقية عرض: سر محجوب، والفارغ بعد التنقية عنوان محجوب صريح. */
    fun displayText(raw: String, blockedAr: String): String {
        val clean = SensitiveDataScrubber.scrub(raw).trim()
        return clean.ifBlank { blockedAr }
    }

    /**
     * بناء نتيجة منقّاة: العنوان والسياق منقّيان، ونص المسودة
     * منقّى أيضًا حتى لا يصل سر لحقل الإدخال من البحث.
     */
    fun item(
        category: GlobalSearchCategory,
        titleRaw: String,
        contextRaw: String,
        keywordsAr: String = "",
        action: GlobalSearchAction
    ): GlobalSearchItem {
        val title = displayText(titleRaw, "عنصر محجوب — محتواه يشبه سرًا")
        val context = SensitiveDataScrubber.scrub(contextRaw).trim()
        val safeAction = when (action) {
            is GlobalSearchAction.Draft -> GlobalSearchAction.Draft(
                SensitiveDataScrubber.scrub(action.text).trim()
            )
            else -> action
        }
        return GlobalSearchItem(
            category = category,
            titleAr = title,
            contextAr = context,
            haystackAr = "$title $context $keywordsAr",
            action = safeAction
        )
    }

    /**
     * بحث وتصنيف: مطابقة عربية متسامحة قائمة، أقسام بترتيب
     * التعداد، قسم بلا مطابق لا يظهر، واستعلام فارغ بلا نتائج
     * (الشاشة تعرض حالة «قبل الكتابة» بدل إغراق بكل شيء).
     */
    fun search(
        query: String,
        items: List<GlobalSearchItem>,
        maxPerSection: Int = MAX_PER_SECTION
    ): GlobalSearchResults {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return GlobalSearchResults(trimmed, emptyList())
        }
        val limit = maxPerSection.coerceAtLeast(1)
        val sections = GlobalSearchCategory.entries.mapNotNull { category ->
            val matches = items.filter {
                it.category == category &&
                    matchesArabicQuery(trimmed, it.haystackAr)
            }
            if (matches.isEmpty()) {
                null
            } else {
                GlobalSearchSection(
                    category = category,
                    totalMatches = matches.size,
                    shown = matches.take(limit)
                )
            }
        }
        return GlobalSearchResults(trimmed, sections)
    }

    /**
     * أقسام إعدادات/أدوات بوجهات حقيقية فقط — كل مسار هنا موجود
     * فعلًا في تنقّل التطبيق، والكلمات ما قد يكتبه علي للوصول.
     */
    fun settingsItems(): List<GlobalSearchItem> = listOf(
        settingsItem(
            "حول التطبيق",
            "الإصدار وسجل التغييرات وسجل الأعطال",
            "حول إصدار نسخة ما الجديد تغييرات",
            com.example.appmap.AppRoutes.ABOUT
        ),
        // أقسام «حول» بوجهات قفز حقيقية (1.0.73): المركز
        // والبحث الشامل يصلان لقسمهما مباشرة بلا تمرير.
        settingsItem(
            "قفل التطبيق",
            "بصمة أو اعتماد جهاز عند الفتح",
            "قفل بصمة حماية رمز خصوصية",
            com.example.appmap.AppRoutes.aboutSection("lock")
        ),
        settingsItem(
            "ساعات الهدوء",
            "كتم السرد وإشعار الاكتمال ليلًا",
            "هدوء ساعات ليل كتم صمت",
            com.example.appmap.AppRoutes.aboutSection("quiet")
        ),
        settingsItem(
            "النسخ الاحتياطي",
            "تصدير واستيراد ونسخ تلقائي محلي",
            "نسخ احتياطي تصدير استيراد تلقائي استعادة",
            com.example.appmap.AppRoutes.aboutSection("backup")
        ),
        settingsItem(
            "الاحتفاظ بالبيانات",
            "حذف السجلات الأقدم من حد تختاره",
            "احتفاظ حذف قديم سجلات تنظيف",
            com.example.appmap.AppRoutes.aboutSection("retention")
        ),
        settingsItem(
            "إرسال تقرير مشكلة",
            "نص واحد بمعاينة حرفية قبل المشاركة",
            "تقرير مشكلة عطل بلاغ",
            com.example.appmap.AppRoutes.aboutSection("problem")
        ),
        settingsItem(
            "صحة الوكيل",
            "فحص شامل بضغطة واحدة: أذونات ومزوّدات ونسخ وأوامر معلقة وأعطال",
            "صحة الوكيل فحص صحة نظرة شاملة حالة الوكيل تشخيص شامل",
            com.example.appmap.AppRoutes.HEALTH
        ),
        settingsItem(
            "الاستهلاك",
            "نداءات النموذج والتوكنات ومتوسط خطوات المهمة",
            "استهلاك توكنات نداءات نموذج تكلفة إحصاء",
            com.example.appmap.AppRoutes.USAGE
        ),
        settingsItem(
            "ملخص آخر ٧ أيام",
            "حصاد الوكيل: مهام واستهلاك وما تعلّمه جديدًا",
            "ملخص أسبوعي حصاد أسبوع مهام نتائج إحصاء",
            com.example.appmap.AppRoutes.WEEKLY_SUMMARY
        ),
        settingsItem(
            "المزوّدات المجانية",
            "احتياطي نصي بمفتاحك عند نفاد حصة Gemini وحالة كل مزوّد",
            "مزوّدات مجانية مفتاح حصة احتياطي Groq OpenRouter نموذج بديل تبديل",
            com.example.appmap.AppRoutes.PROVIDERS
        ),
        settingsItem(
            "الموصّلات",
            "خوادم MCP خارجية بأدوات تفعّلها وموافقة قبل كل نداء",
            "موصلات موصّل MCP خادم أدوات خارجية رمز اتصال",
            com.example.appmap.AppRoutes.CONNECTORS
        ),
        settingsItem(
            "موثوقية الخلفية",
            "بطارية وتشغيل تلقائي وحالات مقاسة من الجهاز",
            "موثوقية خلفية بطارية البطارية تشغيل تلقائي إعفاء",
            com.example.appmap.AppRoutes.RELIABILITY
        ),
        settingsItem(
            "الأوامر المعلقة",
            "ما ينتظر التنفيذ وحالته وعمره",
            "معلقة طابور انتظار شبكة أوامر تنتظر",
            com.example.appmap.AppRoutes.PENDING
        ),
        settingsItem(
            "ما تعلّمه الوكيل",
            "حقائق وعادات وإجراءات وذاكرة ألعاب وإدارتها",
            "ذاكرة حقائق عادات إجراءات ألعاب تعلمه حذف",
            com.example.appmap.AppRoutes.LEARNED
        ),
        settingsItem(
            "إعداد أول تشغيل موجَّه",
            "سبع خطوات بحالات مقاسة وتخطي واستئناف من حيث توقفت",
            "إعداد أول تشغيل موجه بداية ترحيب خطوات تهيئة جديد",
            com.example.appmap.AppRoutes.GUIDED_SETUP
        ),
        settingsItem(
            "دليل الاستخدام",
            "شرح قصير صادق لما يفعله التطبيق",
            "دليل استخدام شرح مساعدة كيف",
            com.example.appmap.AppRoutes.GUIDE
        ),
        settingsItem(
            "الثيمات",
            "معاينة الأنماط وتثبيتها على التطبيق كاملًا",
            "ثيمات نمط مظهر ألوان هوية",
            com.example.appmap.AppRoutes.THEMES
        ),
        settingsItem(
            "الإعدادات والأذونات",
            "أذونات الوكيل ومركز إعداداته وأدواته",
            "أذونات إعدادات صلاحيات إمكانية وصول إشعارات مركز أدوات",
            com.example.appmap.AppRoutes.SETTINGS
        ),
        settingsItem(
            "سجل المهام والأفعال",
            "مهام سابقة بخطواتها ونتائجها وسلة المهملات",
            "سجل مهام أفعال تاريخ نتائج سلة",
            com.example.appmap.AppRoutes.LOGS
        ),
        settingsItem(
            "قياس الأداء المرجعي",
            "١٢ مهمة قياس بحكم آلي ويدوي",
            "قياس أداء مرجعي اختبار مهام",
            com.example.appmap.AppRoutes.BENCHMARK
        ),
        settingsItem(
            "التشخيص",
            "قياس الإقلاع وسجل الأعطال المنقّى",
            "تشخيص أعطال كراش إقلاع أخطاء",
            com.example.appmap.AppRoutes.DIAGNOSTICS
        ),
        settingsItem(
            "عينات كلمة التنبيه «يا وكيل»",
            "تسجيل عينات صوتك لتدريب كلمة التنبيه",
            "كلمة تنبيه يا وكيل عينات صوت تدريب",
            com.example.appmap.AppRoutes.WAKE_ENROLL
        )
    )

    private fun settingsItem(
        titleAr: String,
        contextAr: String,
        keywordsAr: String,
        route: String
    ): GlobalSearchItem = item(
        category = GlobalSearchCategory.GUIDE,
        titleRaw = titleAr,
        contextRaw = contextAr,
        keywordsAr = keywordsAr,
        action = GlobalSearchAction.Destination(route)
    )
}
