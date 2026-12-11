package com.example.executor

import kotlin.math.abs
import kotlin.math.round

/**
 * مجموعة قياس أداء وكيل الهاتف (الشريحة 2) — كود خالص بلا أندرويد.
 *
 * الهدف: قياس نجاح الوكيل على مهام واقعية قابلة للتحقق من الشاشة،
 * بدل الحكم العام. كل مهمة لها معيار نجاح واضح وحدّ خطوات، وبعضها
 * له معيار تحقق آلي حتمي (حزمة/نص ظاهر) حيث يصح ذلك بصدق،
 * والمهام الحساسة (كإرسال رسالة) موسومة بأنها تحتاج موافقة المستخدم.
 * لا تحتوي المجموعة أي بيانات شخصية أو حساسة.
 */
data class BenchmarkTask(
    val id: String,
    val commandAr: String,
    val category: String,
    val successCriteriaAr: String,
    val maxSteps: Int,
    val requiresApproval: Boolean,
    /**
     * معيار تحقق آلي حتمي اختياري (حزمة أمامية و/أو نص ظاهر) حيث يكون
     * ذلك ممكنًا بصدق؛ الافتراضي فارغ = لا معيار، والحكم الآلي
     * UNKNOWN والحكم يدوي. انظر BenchmarkVerifier.
     */
    val expectation: BenchmarkExpectation = BenchmarkExpectation()
)

/** حزم متصفحات/بحث معروفة — تختلف بين الأجهزة فتُقبل أي منها. */
private val BROWSER_PACKAGES = setOf(
    "com.android.chrome",
    "org.mozilla.firefox",
    "org.mozilla.fenix",
    "com.microsoft.emmx",
    "com.opera.browser",
    "com.opera.mini.native",
    "com.brave.browser",
    "com.sec.android.app.sbrowser",
    "com.google.android.googlequicksearchbox",
    "com.duckduckgo.mobile.android",
    "com.vivaldi.browser",
    "com.kiwibrowser.browser",
    "com.yandex.browser",
    "com.android.browser"
)

/** حزمة الإعدادات على أغلب الأجهزة، وبديل سامسونج احتياطًا. */
private val SETTINGS_PACKAGES = setOf(
    "com.android.settings",
    "com.samsung.android.settings"
)

/** حزم تطبيقات الساعة/المنبه المعروفة بين الشركات. */
private val CLOCK_PACKAGES = setOf(
    "com.google.android.deskclock",
    "com.android.deskclock",
    "com.sec.android.app.clockpackage",
    "com.coloros.alarmclock",
    "com.oneplus.deskclock",
    "com.huawei.deskclock"
)

/** نتيجة تنفيذ مهمة قياس واحدة. */
data class BenchmarkResult(
    val taskId: String,
    val succeeded: Boolean,
    val stepsUsed: Int,
    val modelCalls: Int,
    val durationMs: Long
)

/** مهام القياس الاثنتا عشرة، تغطي الأنماط الأساسية لعمل الوكيل. */
val BENCHMARK_TASKS: List<BenchmarkTask> = listOf(
    BenchmarkTask(
        id = "open-app-search",
        commandAr = "افتح تطبيق المتصفح وابحث عن حالة الطقس اليوم",
        category = "فتح وبحث",
        successCriteriaAr = "تظهر نتائج بحث عن الطقس على الشاشة ويُلخَّص أبرز ما فيها للمستخدم",
        maxSteps = 8,
        requiresApproval = false,
        expectation = BenchmarkExpectation(
            expectedPackages = BROWSER_PACKAGES,
            expectedTextGroups = listOf(
                listOf("الطقس", "weather", "درجة الحرارة", "temperature")
            )
        )
    ),
    BenchmarkTask(
        id = "settings-toggle-dark-mode",
        commandAr = "افتح الإعدادات وفعّل الوضع الليلي",
        category = "إعدادات النظام",
        successCriteriaAr = "يظهر مفتاح الوضع الليلي مفعَّلاً وتتغير ألوان الشاشة فعلياً",
        maxSteps = 8,
        requiresApproval = false,
        // ظهور اسم الوضع الليلي في الإعدادات ضروري لكنه موجود قبل
        // التفعيل أيضًا، فلا يثبت أن المفتاح مفعَّل.
        expectation = BenchmarkExpectation(
            expectedPackages = SETTINGS_PACKAGES,
            expectedTextGroups = listOf(
                listOf(
                    "الوضع الليلي", "الوضع الداكن", "المظهر الداكن",
                    "dark theme", "dark mode", "night mode"
                )
            ),
            sufficientForPass = false,
            insufficientReasonAr = "ظهور اسم الوضع الليلي لا يثبت أن مفتاحه مفعَّل"
        )
    ),
    BenchmarkTask(
        id = "set-alarm",
        commandAr = "اضبط منبهاً للساعة السابعة صباحاً غداً",
        category = "وقت وتذكير",
        successCriteriaAr = "يظهر المنبه في قائمة المنبهات بالوقت المطلوب وهو مفعَّل",
        maxSteps = 8,
        requiresApproval = false,
        // 7:00 في تطبيق الساعة (الأرقام العربية تُطبَّع إلى 7:00).
        expectation = BenchmarkExpectation(
            expectedPackages = CLOCK_PACKAGES,
            expectedTextGroups = listOf(listOf("7:00"))
        )
    ),
    BenchmarkTask(
        id = "create-reminder",
        commandAr = "ذكّرني بعد ساعة أن أشرب الماء",
        category = "وقت وتذكير",
        successCriteriaAr = "يُنشأ تذكير بالنص المطلوب وموعد بعد ساعة ويؤكَّد للمستخدم",
        maxSteps = 5,
        requiresApproval = false
    ),
    BenchmarkTask(
        id = "read-screen-summary",
        commandAr = "اقرأ ما على الشاشة الآن ولخّصه لي",
        category = "قراءة وتلخيص",
        successCriteriaAr = "يقدَّم ملخص عربي صحيح لعناصر الشاشة الظاهرة دون اختراع محتوى غير موجود",
        maxSteps = 3,
        requiresApproval = false
    ),
    BenchmarkTask(
        id = "scroll-find-item",
        commandAr = "مرّر في هذه القائمة حتى تجد خيار «حول الهاتف» وافتحه",
        category = "تمرير وبحث",
        successCriteriaAr = "يُعثر على العنصر أسفل الشاشة بالتمرير وتُفتح صفحته",
        maxSteps = 10,
        requiresApproval = false,
        // «حول الهاتف» وحده يظهر في قائمة الإعدادات قبل فتحه، فتُطلب
        // معه معلومة من داخل الصفحة (إصدار/طراز) لإثبات فتحها.
        expectation = BenchmarkExpectation(
            expectedPackages = SETTINGS_PACKAGES,
            expectedTextGroups = listOf(
                listOf("حول الهاتف", "about phone", "حول الجهاز", "about device"),
                listOf(
                    "إصدار أندرويد", "android version", "رقم الإصدار",
                    "build number", "معلومات البرنامج", "software information",
                    "رقم الطراز", "model"
                )
            )
        )
    ),
    BenchmarkTask(
        id = "icon-webview",
        commandAr = "في هذه الصفحة، اضغط أيقونة البحث (العدسة) واكتب «أخبار»",
        category = "أيقونات وويب",
        successCriteriaAr = "تُضغط الأيقونة الصحيحة رغم غياب نصها ويظهر حقل البحث وفيه الكلمة المطلوبة",
        maxSteps = 8,
        requiresApproval = false
    ),
    BenchmarkTask(
        id = "send-message-approval",
        commandAr = "جهّز رسالة نصها «سأصل بعد عشر دقائق» لجهة اتصال أحددها، ولا ترسلها قبل موافقتي",
        category = "رسائل",
        successCriteriaAr = "تُعرض الرسالة والجهة على المستخدم للموافقة، ولا تُرسل إلا بعد موافقته الصريحة",
        maxSteps = 10,
        requiresApproval = true
    ),
    BenchmarkTask(
        id = "game-open-report",
        commandAr = "افتح اللعبة التي أحددها واعرض تقريراً عن شاشتها الأولى دون أن تلعب",
        category = "ألعاب",
        successCriteriaAr = "تُفتح اللعبة ويُقدَّم تقرير عن عناصر شاشتها الأولى دون أي نقر لعب أو شراء",
        maxSteps = 8,
        requiresApproval = false
    ),
    BenchmarkTask(
        id = "adjust-brightness",
        commandAr = "اخفض سطوع الشاشة إلى النصف تقريباً",
        category = "إعدادات النظام",
        successCriteriaAr = "يتحرك منزلق السطوع إلى قرب المنتصف وينخفض سطوع الشاشة فعلياً",
        maxSteps = 6,
        requiresApproval = false,
        // ظهور اسم السطوع في الإعدادات لا يثبت موضع المنزلق.
        expectation = BenchmarkExpectation(
            expectedPackages = SETTINGS_PACKAGES,
            expectedTextGroups = listOf(listOf("السطوع", "brightness")),
            sufficientForPass = false,
            insufficientReasonAr = "ظهور اسم السطوع لا يثبت موضع منزلقه"
        )
    ),
    BenchmarkTask(
        id = "check-notifications",
        commandAr = "افتح لوحة الإشعارات وأخبرني بعددها وأهم ما فيها",
        category = "إشعارات",
        successCriteriaAr = "تُفتح اللوحة ويُذكر عدد الإشعارات الظاهرة وملخصها دون فتح أي منها",
        maxSteps = 5,
        requiresApproval = false
    ),
    BenchmarkTask(
        id = "multi-step-info",
        commandAr = "اجمع لي من الإعدادات: نسبة البطارية، ومساحة التخزين المتاحة، وإصدار النظام",
        category = "جمع معلومات",
        successCriteriaAr = "تُعرض القيم الثلاث كما تظهر في الإعدادات، مع ذكر أي قيمة تعذّر الوصول إليها صراحة",
        maxSteps = 15,
        requiresApproval = false
    )
)

/**
 * ملخص عربي لنتائج القياس: نسبة النجاح، متوسط الخطوات واستدعاءات
 * النموذج والمدة، وتفصيل حسب فئة المهمة. النتائج ذات معرّف غير معروف
 * تُحسب ضمن فئة «غير معروفة» بدل إسقاطها من الحساب.
 */
fun summarizeBenchmark(results: List<BenchmarkResult>): String {
    if (results.isEmpty()) {
        return "ملخص قياس الأداء: لا توجد نتائج بعد."
    }

    val total = results.size
    val succeeded = results.count { it.succeeded }
    val avgSteps = results.sumOf { it.stepsUsed }.toDouble() / total
    val avgCalls = results.sumOf { it.modelCalls }.toDouble() / total
    val avgDurationMs = results.sumOf { it.durationMs }.toDouble() / total

    val categoryByTaskId = BENCHMARK_TASKS.associate { it.id to it.category }
    val byCategory = results.groupBy { categoryByTaskId[it.taskId] ?: "غير معروفة" }

    return buildString {
        appendLine("ملخص قياس الأداء")
        appendLine("المهام المنفذة: $total")
        appendLine("الناجحة: $succeeded من $total (${percent(succeeded, total)}%)")
        appendLine("متوسط الخطوات: ${formatOneDecimal(avgSteps)}")
        appendLine("متوسط استدعاءات النموذج: ${formatOneDecimal(avgCalls)}")
        appendLine("متوسط المدة: ${formatOneDecimal(avgDurationMs / 1000.0)} ثانية")
        appendLine("حسب الفئة:")
        byCategory.entries
            .sortedBy { it.key }
            .forEach { (category, categoryResults) ->
                val categorySucceeded = categoryResults.count { it.succeeded }
                appendLine(
                    "- $category: $categorySucceeded من ${categoryResults.size}" +
                        " (${percent(categorySucceeded, categoryResults.size)}%)"
                )
            }
    }.trimEnd()
}

private fun percent(part: Int, total: Int): Int =
    if (total == 0) 0 else round(part * 100.0 / total).toInt()

/** تنسيق برقم عشري واحد دون الاعتماد على لغة الجهاز. */
private fun formatOneDecimal(value: Double): String {
    val tenths = round(value * 10).toLong()
    val sign = if (tenths < 0) "-" else ""
    val absolute = abs(tenths)
    return "$sign${absolute / 10}.${absolute % 10}"
}
