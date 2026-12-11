package com.example.reports

import com.example.data.ai.UsageStats
import com.example.executor.TaskOutcome
import com.example.security.SensitiveDataScrubber
import java.util.TimeZone

/**
 * ملخص آخر ٧ أيام صادق (1.0.69): حصاد الوكيل بأرقام حقيقية فقط
 * من مصادرها القائمة — مهام ذات ترويسة في `task_runs` فقط،
 * تجميع استهلاك النموذج اليومي كما أبلغ الخادم، وما تعلّمه
 * الوكيل بتواريخه الحقيقية. لا تقدير ولا استنتاج: ما لا يُقاس
 * يُقال إنه غير مقاس، وما لا يحفظه السجل (كتطبيق كل مهمة) لا
 * يُخترع له قسم.
 *
 * منطق نقي بلا Android — قابل للاختبار مباشرة. التحميل من
 * التخزين في الشاشة، وهنا التجميع وبناء نص المشاركة فقط.
 */

/** مهمة واحدة بالقدر اللازم للملخص — من تجميع سجل المهام القائم. */
data class WeeklyTaskInput(
    /** الأمر الأصلي، أو null لمهمة بلا ترويسة (قبل 1.0.57). */
    val commandAr: String?,
    val startedAtMs: Long,
    val outcome: TaskOutcome,
    val steps: Int
)

/** نوع عنصر متعلَّم ومعنى تاريخه الحقيقي — لا تاريخ مخترع. */
enum class WeeklyLearnedKind(
    val labelAr: String,
    /** معنى التاريخ المحفوظ فعلًا لهذا النوع. */
    val dateMeaningAr: String
) {
    FACT("حقائق متذكرة جديدة", "بتاريخ حفظها"),
    PROCEDURE("إجراءات متعلمة جديدة", "بتاريخ إنشائها"),
    // العادة لا تحفظ تاريخ إنشاء — آخر ظهور فقط، فيُقال ذلك.
    HABIT("عادات مستنتجة ظهرت", "بآخر ظهور مسجل"),
    // ذاكرة اللعبة تحفظ آخر تحديث لا أول جلسة.
    GAME("ذاكرة ألعاب حُدّثت", "بآخر تحديث مسجل")
}

data class WeeklyLearnedInput(
    val kind: WeeklyLearnedKind,
    val titleRaw: String,
    val atMs: Long
)

/** استهلاك النموذج في الفترة كما أبلغ الخادم — بلا أي تقدير. */
data class WeeklyUsageInput(
    val calls: Int = 0,
    val fallbackCalls: Int = 0,
    /** نداءات وصلت معها usageMetadata فعلًا. */
    val callsWithTokens: Int = 0,
    val promptTokens: Long = 0,
    val candidatesTokens: Long = 0,
    val callsMissingCandidatesTokens: Int = 0,
    val totalTokens: Long = 0
)

data class WeeklyLearnedGroup(
    val kind: WeeklyLearnedKind,
    val count: Int,
    /** عناوين منقّاة، الأحدث أولًا، حتى حد العرض. */
    val titles: List<String>
)

data class WeeklyRepeatedCommand(
    val commandAr: String,
    val count: Int
)

data class WeeklySummaryData(
    /** بداية الفترة: منتصف ليل أول يوم من السبعة محليًا. */
    val windowStartMs: Long,
    /** لحظة بناء الملخص — نهاية الفترة الفعلية. */
    val generatedAtMs: Long,
    val totalTasks: Int,
    val succeeded: Int,
    val partial: Int,
    val failed: Int,
    val cancelled: Int,
    /** تعذّر تحقق/بانتظار موافقة/تراجع — لم تُحسم. */
    val otherTasks: Int,
    /** متوسط خطوات المهمة المحسوبة، أو null بلا مهام محسوبة. */
    val averageSteps: Double?,
    val totalSteps: Int,
    val usage: WeeklyUsageInput,
    val learnedGroups: List<WeeklyLearnedGroup>,
    /** أوامر تكررت مرتين فأكثر في الفترة، الأكثر أولًا. */
    val repeatedCommands: List<WeeklyRepeatedCommand>
) {
    val learnedCount: Int get() = learnedGroups.sumOf { it.count }

    /** لا بيانات كافية بعد: لا مهام محسوبة ولا متعلَّم ولا نداءات. */
    val isEmpty: Boolean
        get() = totalTasks == 0 && learnedCount == 0 && usage.calls == 0
}

object WeeklySummary {

    const val WINDOW_DAYS = 7

    /** حد عناوين المتعلَّم المعروضة لكل نوع — العدد الكلي مصرّح به. */
    const val MAX_TITLES_PER_KIND = 3

    /** حد الأوامر المتكررة المعروضة. */
    const val MAX_REPEATED = 3

    /** حد سجلات الخطوات المحمّلة لبناء المهام — مصرّح به في الشاشة. */
    const val TASK_LOG_LIMIT = 1000

    /**
     * تجميع الملخص. الفترة آخر [WINDOW_DAYS] أيام شاملة اليوم
     * بالتوقيت المحلي، من منتصف ليل أول يوم حتى لحظة البناء؛
     * ما هو في المستقبل أو قبل الفترة لا يُحسب. المهام المحسوبة
     * ذات الترويسة فقط (أمر معروف) كإحصاء النجاح القائم — مهمة
     * بلا ترويسة لا تدخل العدد ولا المتوسط ولا التكرار.
     */
    fun build(
        tasks: List<WeeklyTaskInput>,
        learned: List<WeeklyLearnedInput>,
        usage: WeeklyUsageInput,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): WeeklySummaryData {
        val windowStart = UsageStats.windowStartMs(nowMs, WINDOW_DAYS, timeZone)
        fun inWindow(ms: Long) = ms in windowStart..nowMs

        val counted = tasks.filter {
            !it.commandAr.isNullOrBlank() && inWindow(it.startedAtMs)
        }
        val totalSteps = counted.sumOf { it.steps.coerceAtLeast(0) }

        val learnedGroups = WeeklyLearnedKind.entries.mapNotNull { kind ->
            val items = learned
                .filter { it.kind == kind && inWindow(it.atMs) }
                .sortedByDescending { it.atMs }
            if (items.isEmpty()) {
                null
            } else {
                WeeklyLearnedGroup(
                    kind = kind,
                    count = items.size,
                    titles = items.take(MAX_TITLES_PER_KIND).map {
                        SensitiveDataScrubber.scrub(it.titleRaw).trim()
                            .ifBlank { "عنصر محجوب — محتواه يشبه سرًا" }
                    }
                )
            }
        }

        val repeated = counted
            .groupBy { SensitiveDataScrubber.scrub(it.commandAr!!.trim()) }
            .map { (command, runs) ->
                WeeklyRepeatedCommand(command, runs.size)
            }
            .filter { it.count >= 2 && it.commandAr.isNotBlank() }
            .sortedWith(
                compareByDescending<WeeklyRepeatedCommand> { it.count }
                    .thenBy { it.commandAr }
            )
            .take(MAX_REPEATED)

        return WeeklySummaryData(
            windowStartMs = windowStart,
            generatedAtMs = nowMs,
            totalTasks = counted.size,
            succeeded = counted.count { it.outcome == TaskOutcome.SUCCESS },
            partial = counted.count { it.outcome == TaskOutcome.PARTIAL },
            failed = counted.count { it.outcome == TaskOutcome.FAILED },
            cancelled = counted.count { it.outcome == TaskOutcome.CANCELLED },
            otherTasks = counted.count {
                it.outcome != TaskOutcome.SUCCESS &&
                    it.outcome != TaskOutcome.PARTIAL &&
                    it.outcome != TaskOutcome.FAILED &&
                    it.outcome != TaskOutcome.CANCELLED
            },
            averageSteps = if (counted.isEmpty()) {
                null
            } else {
                totalSteps.toDouble() / counted.size
            },
            totalSteps = totalSteps,
            usage = usage,
            learnedGroups = learnedGroups,
            repeatedCommands = repeated
        )
    }

    /**
     * نص المشاركة: نفس أرقام الشاشة حرفيًا، منقّى من الأسرار
     * دفاعًا مزدوجًا قبل الخروج، مع تصريح الفترة ونطاق القياس
     * وأنه لقطة لحظة المعاينة. لا إرسال تلقائي — علي يشاركه بنفسه
     * بعد معاينة حرفية.
     */
    fun shareTextAr(
        summary: WeeklySummaryData,
        formatDate: (Long) -> String
    ): String {
        val sb = StringBuilder()
        // «سبعة» بالحروف: منقّي الأسرار يحوّل الأرقام العربية
        // للاتينية فيتغير العنوان تحت عين علي.
        sb.appendLine("ملخص آخر سبعة أيام — وكيل الهاتف")
        sb.appendLine(
            "الفترة: من ${formatDate(summary.windowStartMs)} " +
                "إلى ${formatDate(summary.generatedAtMs)}"
        )
        sb.appendLine("لقطة لحظة المعاينة، منقّاة من الأسرار.")
        sb.appendLine()
        if (summary.isEmpty) {
            sb.appendLine(
                "لا بيانات كافية بعد في هذه الفترة: لا مهام مسجلة " +
                    "ولا جديد متعلَّم ولا نداءات نموذج مقاسة. " +
                    "يمتلئ الملخص مع استعمال الوكيل."
            )
            return SensitiveDataScrubber.scrub(sb.toString().trimEnd())
        }
        sb.appendLine("المهام (ذات ترويسة مسجلة فقط): ${summary.totalTasks}")
        sb.appendLine(
            "• نجحت ${summary.succeeded} — جزئية ${summary.partial} — " +
                "فشلت ${summary.failed} — أُلغيت ${summary.cancelled} — " +
                "غير محسومة ${summary.otherTasks}"
        )
        val average = summary.averageSteps
        if (average != null) {
            sb.appendLine(
                "• متوسط خطوات المهمة: " +
                    String.format(java.util.Locale.US, "%.1f", average) +
                    " (${summary.totalSteps} خطوة)"
            )
        }
        if (summary.repeatedCommands.isNotEmpty()) {
            sb.appendLine("أكثر الأوامر تكرارًا:")
            summary.repeatedCommands.forEach {
                sb.appendLine("• «${it.commandAr}» — ${it.count} مرة")
            }
        }
        sb.appendLine()
        sb.appendLine(usageLineAr(summary.usage))
        if (summary.learnedGroups.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("ما تعلّمه الوكيل في الفترة:")
            summary.learnedGroups.forEach { group ->
                sb.appendLine(
                    "• ${group.kind.labelAr} (${group.kind.dateMeaningAr}): " +
                        "${group.count}"
                )
                group.titles.forEach { sb.appendLine("  - $it") }
                if (group.count > group.titles.size) {
                    sb.appendLine(
                        "  … و${group.count - group.titles.size} أخرى"
                    )
                }
            }
        }
        sb.appendLine()
        sb.appendLine(
            "نطاق القياس: مهام ذات ترويسة من أحدث $TASK_LOG_LIMIT " +
                "سجل خطوة محمّل، واستهلاك نموذج من التجميع اليومي " +
                "كما أبلغ الخادم — بلا تقدير ولا تكلفة."
        )
        return SensitiveDataScrubber.scrub(sb.toString().trimEnd())
    }

    /** سطر الاستهلاك الصادق: غياب القياس يُقال ولا يُملأ برقم. */
    fun usageLineAr(usage: WeeklyUsageInput): String = when {
        usage.calls == 0 ->
            "استهلاك النموذج: لا نداءات مقاسة في الفترة."
        usage.callsWithTokens == 0 ->
            "استهلاك النموذج: ${usage.calls} نداء — " +
                "التوكنات غير مقاسة (الخادم لم يبلّغها)."
        else ->
            "استهلاك النموذج: ${usage.calls} نداء، " +
                "التوكنات كما أبلغ الخادم: إدخال ${usage.promptTokens}، " +
                "رد ${usage.candidatesTokens}، " +
                "مجموع ${usage.totalTokens} " +
                "(مقاسة في ${usage.callsWithTokens} من ${usage.calls} نداء" +
                if (usage.callsMissingCandidatesTokens > 0) {
                    "، و${usage.callsMissingCandidatesTokens} بلا توكنات رد"
                } else {
                    ""
                } + ")."
    }
}
