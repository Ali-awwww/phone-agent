package com.example.executor

import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionStatus
import com.example.data.local.TaskRunEntity
import com.example.security.SensitiveDataScrubber

/**
 * سجل مهام حقيقي (1.0.57) فوق معرّف تشغيل المهمة: خطوات
 * `action_logs` المربوطة بـ taskId (منذ 1.0.56) تُجمَّع تحت
 * رأسها في `task_runs` (الأمر الأصلي + وقت البدء، منذ 1.0.57).
 *
 * صدق التجميع:
 * - سجل بلا taskId (قديم أو خارج خطة) لا يُنسب لأي مهمة —
 *   يبقى في عرض «سجل الأفعال» المسطّح كما كان.
 * - مهمة بخطوات مربوطة وبلا رأس (نُفّذت قبل 1.0.57) تظهر
 *   بأمر غير مسجل، لا أمر مخترع من عنوان أول خطوة.
 * - رأس بلا خطوات محمّلة (خطة لم تُنفّذ خطوة بعد أو خطواتها
 *   خارج الصفحة المحمّلة) لا يظهر كمهمة فارغة.
 * منطق نقي بلا Android — قابل للاختبار مباشرة.
 */
enum class TaskOutcome(val labelAr: String) {
    SUCCESS("نجحت"),
    PARTIAL("اكتملت جزئيًا"),
    FAILED("فشلت"),
    CANCELLED("أُلغيت"),
    UNVERIFIED("تعذّر التحقق"),
    PENDING_APPROVAL("بانتظار الموافقة"),
    UNDONE("تم التراجع")
}

/** فلتر نتيجة المهام في الواجهة (1.0.58). */
enum class TaskOutcomeFilter(val labelAr: String) {
    ALL("الكل"),
    SUCCESS("ناجحة"),
    FAILED("فاشلة"),
    CANCELLED("ملغاة")
}

/** إحصاء نجاح مهام نافذة زمنية — انظر [TaskHistory.successStats]. */
data class TaskSuccessStats(
    val windowDays: Int,
    val totalTasks: Int,
    val succeeded: Int,
    val partial: Int,
    val failed: Int,
    val cancelled: Int,
    /** بانتظار موافقة/تعذّر تحقق/تراجع — لم تُحسم نجاحًا أو فشلًا. */
    val other: Int,
    /** نسبة النجاح الكامل، أو null لقلة البيانات. */
    val successRatePercent: Int?
)

data class TaskHistoryEntry(
    val taskId: String,
    /** الأمر الأصلي، أو null لمهمة قبل 1.0.57 (غير مسجل). */
    val commandAr: String?,
    val startedAtMs: Long,
    /** الخطوات بترتيب التنفيذ (الأقدم أولًا). */
    val steps: List<ActionLogEntity>,
    val outcome: TaskOutcome
) {
    /** مدة مقاسة من أول خطوة لآخرها، أو null بخطوة واحدة. */
    val durationMs: Long?
        get() = if (steps.size < 2) null
        else (steps.last().timestamp - steps.first().timestamp).coerceAtLeast(0L)
}

object TaskHistory {

    fun group(
        logs: List<ActionLogEntity>,
        runs: List<TaskRunEntity>
    ): List<TaskHistoryEntry> {
        val runById = runs.associateBy { it.taskId }
        return logs
            .filter { !it.taskId.isNullOrBlank() }
            .groupBy { it.taskId!! }
            .map { (taskId, taskLogs) ->
                val steps = taskLogs.sortedWith(
                    compareBy<ActionLogEntity> { it.timestamp }.thenBy { it.id }
                )
                val run = runById[taskId]
                TaskHistoryEntry(
                    taskId = taskId,
                    commandAr = run?.commandAr?.takeIf { it.isNotBlank() },
                    startedAtMs = run?.startedAtMs ?: steps.first().timestamp,
                    steps = steps,
                    outcome = outcomeOf(steps)
                )
            }
            .sortedByDescending { it.startedAtMs }
    }

    /**
     * النتيجة الإجمالية من حالات الخطوات فقط:
     * انتظار موافقة يعلو الكل (المهمة لم تُحسم)، ثم فشل صريح
     * (جزئي إن نجحت خطوة أيضًا)، ثم إلغاء بلا نجاح، ثم تعذّر
     * تحقق، ثم تراجع كامل، وإلا نجاح.
     */
    fun outcomeOf(steps: List<ActionLogEntity>): TaskOutcome {
        val statuses = steps.map { ActionStatus.fromName(it.status) }
        val anySuccess = ActionStatus.SUCCESS in statuses
        return when {
            statuses.isEmpty() -> TaskOutcome.UNVERIFIED
            ActionStatus.PENDING_APPROVAL in statuses -> TaskOutcome.PENDING_APPROVAL
            ActionStatus.FAILED in statuses ->
                if (anySuccess) TaskOutcome.PARTIAL else TaskOutcome.FAILED
            ActionStatus.CANCELLED in statuses ->
                if (anySuccess) TaskOutcome.PARTIAL else TaskOutcome.CANCELLED
            ActionStatus.UNVERIFIED in statuses ->
                if (anySuccess) TaskOutcome.PARTIAL else TaskOutcome.UNVERIFIED
            statuses.all { it == ActionStatus.UNDONE } -> TaskOutcome.UNDONE
            else -> TaskOutcome.SUCCESS
        }
    }

    /**
     * تقرير مهمة نصي للمشاركة: الأمر والخطوات والنتائج والمدة
     * إن قيست. كل نص يمر بمنقّي الأسرار نفسه المستعمل في سجل
     * الأعطال والسجل (حتى لو كان منقّى عند الحفظ — دفاع مزدوج
     * قبل خروج النص من التطبيق).
     */
    fun reportAr(entry: TaskHistoryEntry, formatTime: (Long) -> String): String {
        val sb = StringBuilder()
        sb.appendLine("تقرير مهمة — وكيل الهاتف")
        sb.appendLine(
            "الأمر: " + SensitiveDataScrubber.scrub(
                entry.commandAr ?: "غير مسجل (مهمة قبل 1.0.57)"
            )
        )
        sb.appendLine("البدء: ${formatTime(entry.startedAtMs)}")
        entry.durationMs?.let { sb.appendLine("المدة بين أول وآخر خطوة: ${durationAr(it)}") }
        sb.appendLine("النتيجة: ${entry.outcome.labelAr} — ${entry.steps.size} خطوة")
        sb.appendLine()
        entry.steps.forEachIndexed { index, step ->
            val status = ActionStatus.fromName(step.status)
            sb.appendLine(
                "${index + 1}. [${status.labelAr}] " +
                    SensitiveDataScrubber.scrub(step.title) +
                    " (${formatTime(step.timestamp)})"
            )
            if (step.details.isNotBlank()) {
                sb.appendLine("   " + SensitiveDataScrubber.scrub(step.details))
            }
        }
        return sb.toString().trimEnd()
    }

    /**
     * بحث وفلترة المهام (1.0.58) على المحمّل حاليًا فقط —
     * الواجهة تعلن ذلك و«تحميل المزيد» يوسّع النطاق. البحث
     * بمطابقة عربية متسامحة في الأمر وعناوين الخطوات وتفاصيلها
     * (كل كلمات الاستعلام في مجموعها). «فاشلة» تشمل الجزئية
     * لأن فيها فشلًا صريحًا، و«ناجحة» النجاح الكامل فقط.
     */
    fun filter(
        tasks: List<TaskHistoryEntry>,
        query: String,
        outcomeFilter: TaskOutcomeFilter
    ): List<TaskHistoryEntry> = tasks.filter { task ->
        val outcomeMatches = when (outcomeFilter) {
            TaskOutcomeFilter.ALL -> true
            TaskOutcomeFilter.SUCCESS -> task.outcome == TaskOutcome.SUCCESS
            TaskOutcomeFilter.FAILED ->
                task.outcome == TaskOutcome.FAILED ||
                    task.outcome == TaskOutcome.PARTIAL
            TaskOutcomeFilter.CANCELLED -> task.outcome == TaskOutcome.CANCELLED
        }
        if (!outcomeMatches) return@filter false
        if (query.isBlank()) return@filter true
        val haystack = buildString {
            append(task.commandAr ?: "")
            task.steps.forEach { step ->
                append(' ')
                append(step.title)
                append(' ')
                append(step.details)
            }
        }
        com.example.text.matchesArabicQuery(query, haystack)
    }

    /**
     * إحصاء نجاح حقيقي (1.0.58): مهام آخر [windowDays] يومًا
     * ذات رأس مسجل في `task_runs` فقط (commandAr معروف) —
     * مهام ما قبل 1.0.57 بلا رأس لا تُحسب في العدد ولا النسبة
     * حتى لا تُخترع نسبة من بيانات ناقصة. النسبة نجاح كامل من
     * مجموع المحسوب، وتُحجب (null) إن قلّ المحسوب عن
     * [MIN_TASKS_FOR_RATE] فتقول الواجهة «لا بيانات كافية بعد».
     * المدخل هو المهام المحمّلة — الواجهة تعلن حدّ التحميل.
     */
    fun successStats(
        tasks: List<TaskHistoryEntry>,
        nowMs: Long,
        windowDays: Int = 30
    ): TaskSuccessStats {
        val windowStart = nowMs - windowDays.coerceAtLeast(1) * 86_400_000L
        val counted = tasks.filter {
            it.commandAr != null && it.startedAtMs in windowStart..nowMs
        }
        val succeeded = counted.count { it.outcome == TaskOutcome.SUCCESS }
        return TaskSuccessStats(
            windowDays = windowDays,
            totalTasks = counted.size,
            succeeded = succeeded,
            partial = counted.count { it.outcome == TaskOutcome.PARTIAL },
            failed = counted.count { it.outcome == TaskOutcome.FAILED },
            cancelled = counted.count { it.outcome == TaskOutcome.CANCELLED },
            other = counted.count {
                it.outcome != TaskOutcome.SUCCESS &&
                    it.outcome != TaskOutcome.PARTIAL &&
                    it.outcome != TaskOutcome.FAILED &&
                    it.outcome != TaskOutcome.CANCELLED
            },
            successRatePercent = if (counted.size >= MIN_TASKS_FOR_RATE) {
                succeeded * 100 / counted.size
            } else {
                null
            }
        )
    }

    /** أقل عدد مهام محسوبة قبل عرض نسبة نجاح. */
    const val MIN_TASKS_FOR_RATE = 3

    fun durationAr(durationMs: Long): String {
        val totalSeconds = durationMs / 1000
        return when {
            totalSeconds < 60 -> "$totalSeconds ثانية"
            totalSeconds < 3600 ->
                "${totalSeconds / 60} دقيقة و${totalSeconds % 60} ثانية"
            else -> "${totalSeconds / 3600} ساعة و${(totalSeconds % 3600) / 60} دقيقة"
        }
    }
}
