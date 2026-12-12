package com.example.ui

import com.example.text.matchesArabicQuery

/**
 * مركز الإعدادات والأدوات (1.0.73): تنظيم الوصول فقط.
 *
 * كانت الأدوات المتقدمة قائمة مسطّحة من ١٤ زرًا متشابهًا أسفل
 * شاشة الإعدادات، وأقسام «حول» (قفل/هدوء/نسخ/احتفاظ/تقرير)
 * لا تُبلغ إلا بالتمرير داخلها. هذا الكتالوج يجمّع كل وجهة
 * قائمة في مجموعات عربية بسيطة داخل شاشة الإعدادات نفسها —
 * لأن بحث الإعدادات أعلى الشاشة أصلًا ولأن نقل المركز لشاشة
 * جديدة كان سيكسر مسارات واختصارات قائمة بلا فائدة — وكل بند
 * يفتح وجهته الحقيقية نفسها (أقسام «حول» تقفز لقسمها).
 * لا قدرة حُذفت ولا سلوك شاشة داخلية تغيّر: نقل وتجميع فقط.
 *
 * المنطق هنا نقي قابل للاختبار: التجميع والترتيب وتصفية
 * البحث والحالات المختصرة من وقائع تُمرَّر إليه، بلا قراءة
 * جهاز أو شبكة أو أرقام مخترعة.
 */

/** وجهة بند في المركز: مسار قائم أو قسم داخل «حول». */
enum class SettingsCenterAction {
    HEALTH,
    RELIABILITY,
    PENDING,
    DIAGNOSTICS,
    PROVIDERS,
    CONNECTORS,
    USAGE,
    WEEKLY_SUMMARY,
    BENCHMARK,
    TEST_LOOP,
    LEARNED,
    GLOBAL_SEARCH,
    WAKE_ENROLL,
    ABOUT_LOCK,
    ABOUT_QUIET,
    ABOUT_BACKUP,
    ABOUT_RETENTION,
    DELETE_ALL_DATA,
    GUIDE,
    GUIDED_SETUP,
    ABOUT_PROBLEM,
    ABOUT
}

data class SettingsCenterItem(
    val action: SettingsCenterAction,
    val titleAr: String,
    val descriptionAr: String,
    /** كلمات بحث إضافية فوق العنوان والوصف. */
    val keywordsAr: String,
    /** وسم اختبار الزر — وسوم الأزرار القديمة محفوظة حيث وُجدت. */
    val testTag: String
)

data class SettingsCenterGroup(
    val titleAr: String,
    val items: List<SettingsCenterItem>
)

object SettingsCenterCatalog {

    /**
     * المجموعات بترتيبها، وداخل كل مجموعة الأكثر استعمالًا
     * أولًا. كل وجهة كانت في بطاقة «أدوات متقدمة» أو قسمًا في
     * «حول» موجودة هنا مرة واحدة.
     */
    val groups: List<SettingsCenterGroup> = listOf(
        SettingsCenterGroup(
            "الحالة والصحة",
            listOf(
                SettingsCenterItem(
                    SettingsCenterAction.HEALTH,
                    "صحة الوكيل",
                    "فحص شامل بضغطة واحدة وأهم إجراء",
                    "فحص صحة نظرة شاملة حالة تشخيص شامل",
                    "open_health_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.RELIABILITY,
                    "موثوقية الخلفية",
                    "بطارية وتشغيل تلقائي وحالات مقاسة",
                    "خلفية بطارية البطارية تشغيل تلقائي إعفاء",
                    "open_reliability_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.PENDING,
                    "الأوامر المعلقة",
                    "ما ينتظر التنفيذ وحالته وعمره",
                    "طابور انتظار شبكة أوامر تنتظر",
                    "open_pending_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.DIAGNOSTICS,
                    "التشخيص",
                    "زمن الإقلاع المقاس وسجل الأعطال",
                    "أعطال إقلاع كراش سجل أعطال",
                    "open_diagnostics_button"
                )
            )
        ),
        SettingsCenterGroup(
            "الذكاء والمزوّدات",
            listOf(
                SettingsCenterItem(
                    SettingsCenterAction.PROVIDERS,
                    "المزوّدات المجانية",
                    "احتياطي نصي بمفتاحك عند نفاد الحصة",
                    "مفتاح حصة احتياطي Groq OpenRouter نموذج بديل تبديل",
                    "open_providers_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.CONNECTORS,
                    "الموصّلات",
                    "خوادم MCP خارجية بأدوات تفعّلها بنفسك",
                    "موصلات موصّل MCP خادم أدوات خارجية رمز",
                    "open_connectors_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.USAGE,
                    "الاستهلاك",
                    "الاستعمال والحصص ولماذا تفشل مهامي وبطاريتي ونداءات النموذج وسرعة الخطوة",
                    "توكنات نداءات نموذج تكلفة إحصاء سرعة خطوة زمن مراحل أداء أبطأ مرحلة بطء حصص حصة نفاد حد إجراءات اليوم مزود لماذا تفشل مهامي أسباب فشل توقف موثوقية بطاريتي بطارية استماع خدمة تعمل مدة",
                    "open_usage_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.WEEKLY_SUMMARY,
                    "ملخص آخر ٧ أيام",
                    "حصاد الوكيل: مهام واستهلاك وتعلّم",
                    "ملخص أسبوعي حصاد أسبوع مهام نتائج",
                    "open_weekly_summary_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.BENCHMARK,
                    "قياس الأداء المرجعي",
                    "١٢ مهمة قياسية بنجاح مقاس أو حكمك",
                    "قياس أداء مرجعي مهام نجاح",
                    "open_benchmark_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.TEST_LOOP,
                    "اختبر وبلّغ",
                    "حلقة اختبار التطبيقات والإجراءات المعلَّمة",
                    "اختبار تطبيقات إجراءات معلمة",
                    "open_testloop_button"
                )
            )
        ),
        SettingsCenterGroup(
            "الذاكرة والتعلم",
            listOf(
                SettingsCenterItem(
                    SettingsCenterAction.LEARNED,
                    "ما تعلّمه الوكيل",
                    "حقائق وعادات وإجراءات وذاكرة ألعاب",
                    "ذاكرة حقائق عادات إجراءات ألعاب حذف",
                    "open_learned_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.GLOBAL_SEARCH,
                    "بحث شامل",
                    "حقل واحد في كل ما يعرفه الوكيل",
                    "كل شيء بحث ذاكرة مهام إعدادات",
                    "open_global_search_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.WAKE_ENROLL,
                    "عينات كلمة التنبيه",
                    "سجّل «يا وكيل» بصوتك واختبر الميكروفون",
                    "تنبيه يا وكيل صوت ميكروفون استيقاظ حساسية اختبار عينات خصوصية",
                    "open_wake_enroll_button"
                )
            )
        ),
        SettingsCenterGroup(
            "الخصوصية والأمان",
            listOf(
                SettingsCenterItem(
                    SettingsCenterAction.ABOUT_LOCK,
                    "قفل التطبيق",
                    "بصمة أو اعتماد جهاز عند الفتح",
                    "قفل بصمة حماية رمز",
                    "open_app_lock_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.ABOUT_QUIET,
                    "ساعات الهدوء",
                    "كتم السرد وإشعار الاكتمال ليلًا",
                    "هدوء ساعات ليل كتم صمت",
                    "open_quiet_hours_button"
                )
            )
        ),
        SettingsCenterGroup(
            "النسخ والبيانات",
            listOf(
                SettingsCenterItem(
                    SettingsCenterAction.ABOUT_BACKUP,
                    "النسخ الاحتياطي",
                    "تصدير واستيراد ونسخ تلقائي محلي",
                    "نسخ تصدير استيراد تلقائي استعادة",
                    "open_backup_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.ABOUT_RETENTION,
                    "الاحتفاظ بالبيانات",
                    "حذف السجلات الأقدم من حد تختاره",
                    "احتفاظ حذف قديم سجلات تنظيف",
                    "open_retention_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.DELETE_ALL_DATA,
                    "حذف كل بياناتي",
                    "حذف شامل واحد لكل ما يملكه التطبيق محليًا",
                    "حذف كل بياناتي شامل نهائي مسح تصفير خصوصية",
                    "open_delete_all_data_button"
                )
            )
        ),
        SettingsCenterGroup(
            "المساعدة",
            listOf(
                SettingsCenterItem(
                    SettingsCenterAction.GUIDED_SETUP,
                    "إعداد أول تشغيل موجَّه",
                    "سبع خطوات بالأهمية: أساسي ثم أول أمر ناجح ثم اختياري",
                    "إعداد أول تشغيل موجه بداية ترحيب خطوات تهيئة جديد أول أمر نجاح أمثلة",
                    "open_guided_setup_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.GUIDE,
                    "دليل الاستخدام",
                    "شرح قصير صادق لما يفعله التطبيق",
                    "استخدام شرح مساعدة كيف",
                    "open_guide_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.ABOUT_PROBLEM,
                    "إرسال تقرير مشكلة",
                    "نص واحد بمعاينة حرفية قبل المشاركة",
                    "تقرير مشكلة عطل بلاغ",
                    "open_problem_report_button"
                ),
                SettingsCenterItem(
                    SettingsCenterAction.ABOUT,
                    "حول التطبيق",
                    "الإصدار وسجل التغييرات وسجل الأعطال",
                    "حول إصدار نسخة ما الجديد تغييرات",
                    "open_about_button"
                )
            )
        )
    )

    val allItems: List<SettingsCenterItem> =
        groups.flatMap { it.items }

    /**
     * تصفية بحث الإعدادات: مجموعة بلا بند مطابق لا تظهر،
     * واستعلام فارغ يعرض الكل. المطابقة عربية متسامحة قائمة،
     * وتشمل عنوان المجموعة فبحث «خصوصية» يعرض مجموعتها.
     */
    fun filter(query: String): List<SettingsCenterGroup> {
        if (query.isBlank()) return groups
        return groups.mapNotNull { group ->
            val items = group.items.filter { item ->
                matchesArabicQuery(
                    query,
                    "${group.titleAr} ${item.titleAr} " +
                        "${item.descriptionAr} ${item.keywordsAr} " +
                        "أدوات متقدمة مركز إعدادات"
                )
            }
            if (items.isEmpty()) null
            else group.copy(items = items)
        }
    }
}

/**
 * حالات مختصرة صادقة لبنود المركز من وقائع رخيصة القراءة
 * (تفضيلات وعدّادات قائمة) — لا فحص شبكة ولا عمل ثقيل،
 * وما تعذّر بلا كلفة يبقى وصفه فقط بلا حالة.
 */
object SettingsCenterStatus {

    /** «الأذونات الجاهزة N من M» من قائمة الأذونات المعروضة. */
    fun permissionsReady(granted: Int, total: Int): String? =
        if (total <= 0) null
        else "الأذونات الجاهزة $granted من $total"

    /**
     * المزوّدات الاحتياطية: جاهز واحد على الأقل يسمّى، وإلا
     * «بلا مفتاح» إن لم يُدخل أي مفتاح، وإلا حالة المفاتيح
     * القائمة بلا ادعاء جاهزية (نفاد/خطأ/معطّل).
     */
    fun providers(
        readyCount: Int,
        withKeyCount: Int
    ): String = when {
        readyCount > 0 -> "احتياطي جاهز: $readyCount"
        withKeyCount > 0 -> "مفتاح موجود — غير جاهز الآن"
        else -> "بلا مفتاح — Gemini وحده"
    }

    /** الموصّلات: عددها وأدواتها المفعّلة، أو لا موصّلات بعد. */
    fun connectors(connectorCount: Int, enabledToolCount: Int): String =
        when {
            connectorCount == 0 -> "لا موصّلات بعد"
            enabledToolCount > 0 ->
                "$connectorCount موصّل — $enabledToolCount أداة مفعّلة"
            else -> "$connectorCount موصّل — لا أدوات مفعّلة"
        }

    /** ما تعلّمه: عدّادا الحقائق والعادات المحمّلان أصلًا. */
    fun learned(facts: Int, habits: Int): String =
        "$facts حقيقة و$habits عادة محفوظة"

    fun appLock(enabled: Boolean): String =
        if (enabled) "مفعّل" else "مطفأ"

    /**
     * الهدوء: فعّال الآن يسمّى بنهايته، ومفعّل غير فعّال
     * ببدايته، ومطفأ يقال مطفأ. الأوقات نصوص جاهزة معزولة
     * الاتجاه من سياسة الهدوء القائمة.
     */
    fun quiet(
        enabled: Boolean,
        activeNow: Boolean,
        startText: String,
        endText: String
    ): String = when {
        !enabled -> "مطفأة"
        activeNow -> "فعّالة الآن حتى $endText"
        else -> "تبدأ $startText وتنتهي $endText"
    }

    /**
     * النسخ التلقائي: آخر نسخة بعمرها النسبي إن وُجدت،
     * والفشل الأحدث من آخر نجاح يسمّى، والمطفأ يقال مطفأ
     * مع بقاء النسخ القائمة مذكورة بعددها.
     */
    fun autoBackup(
        enabled: Boolean,
        count: Int,
        latestAgeAr: String?,
        hasRecentFailure: Boolean
    ): String = when {
        hasRecentFailure -> "فشل آخر إنشاء — افتح للتفاصيل"
        count > 0 && latestAgeAr != null ->
            "آخر نسخة $latestAgeAr ($count محفوظة)"
        count > 0 -> "$count نسخة محفوظة"
        enabled -> "مفعّل — لا نسخة بعد"
        else -> "مطفأ — لا نسخ محفوظة"
    }

    /** عمر نسبي بسيط صادق من فرق زمني مقاس. */
    fun ageAr(ageMs: Long): String {
        val minutes = ageMs / 60_000L
        val hours = minutes / 60
        val days = hours / 24
        return when {
            ageMs < 0 -> "بتوقيت لاحق لساعة الجهاز"
            minutes < 1 -> "قبل لحظات"
            minutes < 60 -> "قبل $minutes دقيقة"
            hours < 24 -> "قبل $hours ساعة"
            days == 1L -> "قبل يوم"
            else -> "قبل $days يوم"
        }
    }
}
