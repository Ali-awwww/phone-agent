package com.example.data.ai

import com.example.data.local.ActionStatus
import java.util.Calendar
import java.util.TimeZone

/** سطر سجل واحد بالقدر اللازم للإحصاء — بلا عنوان/تفاصيل. */
data class ActionLogStat(
    val timestampMs: Long,
    val status: ActionStatus,
    /**
     * معرّف تشغيل المهمة الذي نُفّذت الخطوة ضمنه (1.0.56 فصاعدًا).
     * null في السجلات الأقدم وفي الإجراءات خارج تنفيذ خطة —
     * تُستثنى من متوسط الخطوات بصدق ولا تُنسب لمهمة مخترعة.
     */
    val taskId: String? = null
)

/**
 * متوسط خطوات المهمة من الخطوات المربوطة بمعرّف مهمة فقط.
 * [averageSteps] null ما لم توجد مهمة مقاسة واحدة على الأقل —
 * الشاشة تعلن «غير مُقاس بعد» بدل رقم مخترع.
 */
data class TaskStepStats(
    /** مهام لها خطوة مربوطة واحدة على الأقل في النافذة. */
    val measuredTasks: Int,
    /** مجموع الخطوات المربوطة بتلك المهام. */
    val totalSteps: Int
) {
    val averageSteps: Double?
        get() = if (measuredTasks == 0) null
        else totalSteps.toDouble() / measuredTasks
}

/** عدّادات يوم واحد (أقدم أولًا في القائمة). */
data class ActionDayStat(
    /** بداية اليوم المحلي (منتصف الليل) بالملي ثانية. */
    val dayStartMs: Long,
    val succeeded: Int,
    val failed: Int,
    val other: Int
) {
    val total: Int get() = succeeded + failed + other
}

/**
 * إحصاء سجل الإجراءات لآخر [days] أيام من مصدر حقيقي مؤرخ
 * (action_logs.timestamp + status). منذ 1.0.56 تحمل خطوات تنفيذ
 * الخطة معرّف مهمة (action_logs.taskId) فيُحسب متوسط الخطوات
 * منها وحدها؛ السجلات الأقدم بلا معرّف وتُستثنى.
 */
data class ActionLogStats(
    val days: List<ActionDayStat>,
    val succeeded: Int,
    val failed: Int,
    val cancelled: Int,
    val unverified: Int,
    val pendingApproval: Int,
    val undone: Int
) {
    val total: Int
        get() = succeeded + failed + cancelled + unverified +
            pendingApproval + undone
}

object UsageStats {

    const val DEFAULT_DAYS = 7

    /** بداية النافذة: منتصف ليل أول يوم في النافذة بالتوقيت المحلي. */
    fun windowStartMs(
        nowMs: Long,
        days: Int = DEFAULT_DAYS,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, -(days.coerceAtLeast(1) - 1))
        return cal.timeInMillis
    }

    fun summarizeActionLogs(
        logs: List<ActionLogStat>,
        nowMs: Long,
        days: Int = DEFAULT_DAYS,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ActionLogStats {
        val dayCount = days.coerceAtLeast(1)
        val starts = (0 until dayCount).map { offset ->
            val cal = Calendar.getInstance(timeZone)
            cal.timeInMillis = windowStartMs(nowMs, dayCount, timeZone)
            cal.add(Calendar.DAY_OF_YEAR, offset)
            cal.timeInMillis
        }
        val perDay = Array(dayCount) { IntArray(3) } // نجح/فشل/أخرى
        var succeeded = 0
        var failed = 0
        var cancelled = 0
        var unverified = 0
        var pending = 0
        var undone = 0
        for (log in logs) {
            // خارج النافذة (أقدم من أول يوم أو في المستقبل) لا يُحسب.
            if (log.timestampMs < starts.first() || log.timestampMs > nowMs) {
                continue
            }
            val dayIndex = starts.indexOfLast { log.timestampMs >= it }
            if (dayIndex < 0) continue
            when (log.status) {
                ActionStatus.SUCCESS -> {
                    succeeded++
                    perDay[dayIndex][0]++
                }
                ActionStatus.FAILED -> {
                    failed++
                    perDay[dayIndex][1]++
                }
                ActionStatus.CANCELLED -> {
                    cancelled++
                    perDay[dayIndex][2]++
                }
                ActionStatus.UNVERIFIED -> {
                    unverified++
                    perDay[dayIndex][2]++
                }
                ActionStatus.PENDING_APPROVAL -> {
                    pending++
                    perDay[dayIndex][2]++
                }
                ActionStatus.UNDONE -> {
                    undone++
                    perDay[dayIndex][2]++
                }
            }
        }
        return ActionLogStats(
            days = starts.mapIndexed { index, start ->
                ActionDayStat(
                    dayStartMs = start,
                    succeeded = perDay[index][0],
                    failed = perDay[index][1],
                    other = perDay[index][2]
                )
            },
            succeeded = succeeded,
            failed = failed,
            cancelled = cancelled,
            unverified = unverified,
            pendingApproval = pending,
            undone = undone
        )
    }

    /**
     * متوسط خطوات المهمة لآخر [days] أيام: يجمع الخطوات المربوطة
     * بمعرّف مهمة غير فارغ داخل النافذة فقط. مهمة بدأت قبل
     * النافذة وامتدت إليها تُحسب بخطواتها داخلها — حدّ معلن في
     * الشاشة، لا تصحيح مخترع.
     */
    fun summarizeTaskSteps(
        logs: List<ActionLogStat>,
        nowMs: Long,
        days: Int = ModelUsageDaily.RETENTION_DAYS,
        timeZone: TimeZone = TimeZone.getDefault()
    ): TaskStepStats {
        val start = windowStartMs(nowMs, days, timeZone)
        val linked = logs.filter {
            !it.taskId.isNullOrBlank() &&
                it.timestampMs >= start && it.timestampMs <= nowMs
        }
        return TaskStepStats(
            measuredTasks = linked.map { it.taskId }.distinct().size,
            totalSteps = linked.size
        )
    }
}
