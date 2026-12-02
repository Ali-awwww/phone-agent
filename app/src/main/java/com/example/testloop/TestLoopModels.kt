package com.example.testloop

/**
 * حلقة «اختبر وبلّغ» (v1.0.16 — البند 3 من قائمة التحسينات، خارطة الطريق v1.1
 * في phone-agent-path-gap.md):
 *
 * يشغّل الوكيل تطبيقاً، يراقب عبر خدمة إمكانية الوصول هل بقي حياً، وإن خرج
 * قاد واجهة النظام نفسها (الإعدادات ← خيارات المطوّر ← أخذ تقرير أخطاء)
 * وفتح شاشة المشاركة ليرسل التقرير إلى المطوّر معاذ.
 *
 * قيود ثابتة (من ملف الهدف): بلا إذن جديد، بلا روت، بلا Shizuku، بلا قراءة
 * مباشرة لسجل logcat — قيادة واجهة النظام فقط. وتقرير الأخطاء يحتوي بيانات
 * حساسة للجهاز، فلا يُؤخذ ولا يُشارك إلا بموافقة صريحة من المستخدم
 * (حوار تأكيد في شاشة الاختبار قبل مرحلة التقرير).
 */

/** ثوابت زمنية واحدة لكل الحلقة — تُضبط هنا فقط. */
object TestLoopConfig {
    /** مهلة ظهور التطبيق في المقدمة بعد الإطلاق (إقلاع بارد بطيء على Infinix). */
    const val GRACE_WINDOW_MS: Long = 10_000L

    /** الفاصل بين قراءتي حالة المقدمة أثناء المراقبة. */
    const val POLL_INTERVAL_MS: Long = 500L

    /** عدد القراءات المتتالية التي يكون فيها التطبيق خارج المقدمة قبل اعتبارها خروجاً. */
    const val CONFIRM_EXIT_POLLS: Int = 2

    /** مدة المراقبة الافتراضية (3 دقائق — نفس مهلة التلخيص TRY_SUMMARIZE_TIMEOUT_MS). */
    const val DEFAULT_WATCH_MS: Long = 180_000L

    /** مدة المراقبة القصيرة والطويلة المعروضة في الواجهة. */
    val WATCH_OPTIONS_MS: List<Long> = listOf(60_000L, 180_000L, 300_000L)

    /** أقصى انتظار لاكتمال توليد تقرير الأخطاء بعد الضغط على «تقرير». */
    const val BUG_REPORT_WAIT_MS: Long = 180_000L

    /** الفاصل بين فحوصات إشعار «تم التقاط التقرير» أثناء الانتظار. */
    const val BUG_REPORT_POLL_MS: Long = 5_000L

    /** أقصى عدد مرات التمرير للأسفل أثناء البحث عن عنصر في شاشة الإعدادات. */
    const val SETTINGS_MAX_SCROLLS: Int = 5
}

/** التطبيق المستهدف بالاختبار. */
data class TestTarget(
    val packageName: String,
    val label: String,
    val versionName: String? = null
)

/** نتيجة الاختبار — ما حدث للتطبيق أثناء المراقبة. */
enum class TestOutcome(val labelAr: String) {
    /** بقي التطبيق في المقدمة طوال مدة المراقبة. */
    ALIVE("بقي حياً طوال مدة الاختبار"),

    /** ظهر حوار «توقّف التطبيق» — انهيار مؤكد. */
    CRASHED("انهار — ظهر حوار توقّف التطبيق"),

    /** غادر المقدمة فجأة دون حوار انهيار (قد يكون انهياراً صامتاً أو خروجاً غير متوقع). */
    EXITED_UNEXPECTEDLY("خرج فجأة دون حوار انهيار"),

    /** لم يظهر في المقدمة أبداً خلال مهلة الإطلاق. */
    LAUNCH_FAILED("تعذّر فتحه"),

    /** ألغى المستخدم الاختبار قبل اكتماله. */
    CANCELLED("أُلغي الاختبار")
}

/** حالة تقرير الأخطاء (الملف الذي يولّده النظام). */
enum class BugReportStatus(val labelAr: String) {
    /** لم يُطلب تقرير أخطاء أصلاً (التطبيق لم يخرج، أو فشل الإطلاق، أو أُلغي الاختبار). */
    NOT_NEEDED("غير مطلوب — التطبيق لم يخرج"),

    /** أخذه الوكيل من واجهة النظام وفتح شاشة المشاركة؛ الاختيار النهائي للمستلم بيد المستخدم. */
    TAKEN_AND_SHARE_OPENED("أُخذ التقرير وفُتحت شاشة المشاركة"),

    /** رفض المستخدم أخذ التقرير في حوار التأكيد. */
    DECLINED_BY_USER("رفض المستخدم أخذ تقرير الأخطاء"),

    /** حاول الوكيل أخذه وفشل — انظر خطوة الفشل في التقرير. */
    FAILED("تعذّر أخذ التقرير")
}

/**
 * تقرير الاختبار الواحد الواضح: التطبيق، الإصدار، مدة البقاء حياً،
 * انهار؟ نعم/لا، وحالة تقرير الأخطاء — كما طلبت خارطة الطريق v1.1.
 */
data class TestReport(
    val target: TestTarget,
    val startedAtMs: Long,
    val outcome: TestOutcome,
    /** مدة بقاء التطبيق حياً في المقدمة بالمللي ثانية (من أول ظهور حتى الخروج). */
    val aliveMs: Long,
    /** مدة المراقبة التي طُلبت (قد تكون أطول من aliveMs إن خرج مبكراً). */
    val watchedMs: Long,
    val bugReportStatus: BugReportStatus = BugReportStatus.NOT_NEEDED,
    /** خطوة الفشل إن تعذّر أخذ تقرير الأخطاء (أو فارغ). */
    val bugReportFailureStepAr: String = "",
    /** ملاحظة تشخيصية قصيرة (مثال: «خدمة إمكانية الوصول غير مفعّلة»). */
    val noteAr: String = ""
) {
    /** هل انهار التطبيق أو خرج فجأة؟ أي هل كان يلزم تقرير أخطاء؟ */
    val needsBugReport: Boolean
        get() = outcome == TestOutcome.CRASHED || outcome == TestOutcome.EXITED_UNEXPECTEDLY

    /** مدة البقاء حياً بالثواني (للعرض). */
    val aliveSeconds: Long get() = aliveMs / 1000L

    /** نص التقرير الكامل بالعربية — يُشارك كما هو إلى معاذ (واتساب/Drive/بريد). */
    fun toShareTextAr(): String {
        val version = target.versionName?.takeIf { it.isNotBlank() } ?: "غير معروف"
        val minutes = aliveSeconds / 60
        val seconds = aliveSeconds % 60
        val aliveText = if (minutes > 0) "$minutes د $seconds ث" else "$seconds ث"
        return buildString {
            appendLine("تقرير اختبار تطبيق — وكيل الهاتف")
            appendLine("التطبيق: ${target.label} (${target.packageName})")
            appendLine("إصدار التطبيق: $version")
            appendLine("النتيجة: ${outcome.labelAr}")
            appendLine("مدة البقاء حياً: $aliveText")
            appendLine("مدة المراقبة المطلوبة: ${watchedMs / 1000L} ث")
            appendLine("تقرير الأخطاء: ${bugReportStatus.labelAr}")
            if (bugReportFailureStepAr.isNotBlank()) {
                appendLine("خطوة الفشل: $bugReportFailureStepAr")
            }
            if (noteAr.isNotBlank()) {
                appendLine("ملاحظة: $noteAr")
            }
        }.trimEnd()
    }
}

/**
 * عبارات حوار انهيار أندرويد — تُطابَق (بعد تطبيع العربية) على نصوص الشاشة
 * الملتقَطة لحظة خروج التطبيق، لتمييز الانهيار عن الخروج العادي.
 * المصدر: نصوص نظام أندرويد 14 («<App> keeps stopping» / «توقف التطبيق»).
 */
object CrashDialogPhrases {
    val PHRASES: List<String> = listOf(
        "توقف التطبيق",
        "التطبيق توقف",
        "توقف عن العمل",
        "keeps stopping",
        "has stopped",
        "isn't responding",
        "لا يستجيب",
        "app isn't responding"
    )

    /**
     * تطبيع نصوص للمطابقة — نفس قواعد
     * PhoneAgentAccessibilityService.normalizeArabicForMatch (إزالة التشكيل،
     * توحيد الألف والياء، تصغير الإنجليزية)، مكررة هنا عمداً ليبقى هذا الملف
     * خالص Kotlin بلا اعتماد على صنف أندرويد، فيُختبر على JVM مباشرة.
     */
    fun normalizeForMatch(input: String): String {
        return input
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .trim()
            .lowercase()
    }

    /** هل تحتوي أي من نصوص الشاشة على عبارة انهيار؟ */
    fun containsCrashPhrase(visibleTexts: List<String>): Boolean {
        if (visibleTexts.isEmpty()) return false
        val normalized = visibleTexts.joinToString(" | ") { text ->
            normalizeForMatch(text)
        }
        return PHRASES.any { phrase ->
            val normalizedPhrase = normalizeForMatch(phrase)
            normalizedPhrase.isNotBlank() && normalized.contains(normalizedPhrase)
        }
    }
}
