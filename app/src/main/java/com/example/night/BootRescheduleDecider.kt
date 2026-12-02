package com.example.night

/**
 * وكيل الهاتف v1.0.21 — الدفعة 1 (N1): منطق إعادة جدولة التذكيرات بعد الإقلاع.
 *
 * كود نقي 100% بلا أي استيراد من أندرويد، ليكون قابلاً للاختبار الوحدوي
 * بـ kotlinc العادي دون Robolectric ودون محاكٍ.
 *
 * السياق (مقروء من HEAD 419a6d5):
 * - التذكيرات تعيش في Room جدول `agent_tasks` ‏(AgentTaskEntity) وتُقرأ عبر
 *   `AgentTaskDao.getActiveTasks()` ‏(غير الملغاة فقط).
 * - ‏BootCompletedReceiver‏ كان يُعيد جدولة المهام المستقبلية فقط، ويتجاهل
 *   الفائتة صامتاً (`if (dueMillis <= now) continue`) ويبتلع الأخطاء صامتاً.
 * - ‏ReminderPolicyManager.checkAndProcessMissedReminders (F33)‏ هو السابقة
 *   المعتمدة داخل التطبيق للفائت: يعلّم المهمة `isMissed = true` ويُظهرها
 *   للمستخدم بعنوان «تذكير فائت: …» بدل إسقاطها صامتاً.
 *
 * قرار الفائت في هذه الدفعة (نهائي — انظر FIX-1.0.21.md):
 * التذكير الذي فات وقته أثناء إطفاء الهاتف لا يُسقط أبداً — يُجدول ليُطلق
 * بعد الإقلاع بـ 60 ثانية بعنوان «تذكير فائت: …»، ويُعلَّم `isMissed = true`
 * في Room حتى لا يُطلق مرة ثانية عند أي إقلاع لاحق. الفائت المعلَّم أصلاً
 * يُتخطى (سبق عرضه مرة).
 *
 * قاعدة رمز الطلب: يُستخدم `alarmRequestCode` المخزن عندما يوجد (هو الرمز
 * الذي جدوله CommandsViewModel أصلاً عند إنشاء التذكير)، فيسري إلغاء
 * المنبه لاحقاً على المنبه المُعاد جدولته أيضاً؛ وإلا يُستخدم `task.id`.
 * (المستقبِل القديم كان يستخدم `task.id` دائماً، فكان الإلغاء بعد الإقلاع
 * يفوّت المنبه المُعاد جدولته.)
 *
 * سلوك محفوظ كما هو من المستقبِل القديم (لم يُغيَّر في هذه الدفعة):
 * مهمة بلا `dueAtMillis` وبلا ساعة/دقيقة تُجدول بعد الإقلاع بـ 10 دقائق.
 */
data class BootReminderTask(
    val id: Long,
    val title: String,
    val dueAtMillis: Long?,
    val hour: Int?,
    val minute: Int?,
    val alarmRequestCode: Int?,
    val isCompleted: Boolean,
    val isCancelled: Boolean,
    val isMissed: Boolean
)

enum class BootSkipReason {
    COMPLETED,
    CANCELLED,
    ALREADY_MISSED
}

sealed interface BootDecision {
    val task: BootReminderTask

    /** مهمة مستقبلية: أعد جدولتها في وقتها الأصلي. */
    data class Reschedule(
        override val task: BootReminderTask,
        val triggerAtMillis: Long,
        val requestCode: Int,
        val title: String,
        val message: String
    ) : BootDecision

    /** مهمة فائتة غير معلَّمة: أطلقها قريباً بعد الإقلاع وعلّمها فائتة. */
    data class FireMissedSoon(
        override val task: BootReminderTask,
        val fireAtMillis: Long,
        val requestCode: Int,
        val title: String,
        val message: String
    ) : BootDecision

    /** لا تفعل شيئاً بهذه المهمة، مع السبب. */
    data class Skip(
        override val task: BootReminderTask,
        val reason: BootSkipReason
    ) : BootDecision
}

data class BootReschedulePlan(
    val decisions: List<BootDecision>,
    val rescheduledCount: Int,
    val missedCount: Int,
    val skippedCount: Int
)

object BootRescheduleDecider {

    /** تأخير إطلاق الفائت بعد الإقلاع: دقيقة واحدة (ليستقر النظام). */
    const val MISSED_FIRE_DELAY_MILLIS: Long = 60_000L

    /** احتياط مهمة بلا وقت إطلاقاً: بعد الإقلاع بـ 10 دقائق (كما في المستقبِل القديم). */
    const val NO_DUE_FALLBACK_DELAY_MILLIS: Long = 10 * 60_000L

    const val MISSED_TITLE_PREFIX: String = "تذكير فائت: "
    const val REMINDER_TITLE_PREFIX: String = "تذكير: "

    fun decide(tasks: List<BootReminderTask>, nowMillis: Long): BootReschedulePlan {
        val decisions = ArrayList<BootDecision>(tasks.size)
        var rescheduled = 0
        var missed = 0
        var skipped = 0
        for (task in tasks) {
            val decision = decideOne(task, nowMillis)
            decisions.add(decision)
            when (decision) {
                is BootDecision.Reschedule -> rescheduled++
                is BootDecision.FireMissedSoon -> missed++
                is BootDecision.Skip -> skipped++
            }
        }
        return BootReschedulePlan(
            decisions = decisions,
            rescheduledCount = rescheduled,
            missedCount = missed,
            skippedCount = skipped
        )
    }

    fun decideOne(task: BootReminderTask, nowMillis: Long): BootDecision {
        if (task.isCompleted) return BootDecision.Skip(task, BootSkipReason.COMPLETED)
        if (task.isCancelled) return BootDecision.Skip(task, BootSkipReason.CANCELLED)
        val dueMillis = task.dueAtMillis ?: computeDueMillis(task.hour, task.minute, nowMillis)
        val requestCode = requestCodeFor(task)
        return if (dueMillis <= nowMillis) {
            // فائت: لا يُسقط أبداً. إن سبق تعليمه فائتاً فقد عُرض من قبل — يُتخطى.
            if (task.isMissed) {
                BootDecision.Skip(task, BootSkipReason.ALREADY_MISSED)
            } else {
                BootDecision.FireMissedSoon(
                    task = task,
                    fireAtMillis = nowMillis + MISSED_FIRE_DELAY_MILLIS,
                    requestCode = requestCode,
                    title = MISSED_TITLE_PREFIX + task.title,
                    message = task.title
                )
            }
        } else {
            BootDecision.Reschedule(
                task = task,
                triggerAtMillis = dueMillis,
                requestCode = requestCode,
                title = REMINDER_TITLE_PREFIX + task.title,
                message = task.title
            )
        }
    }

    /** رمز طلب المنبه: المخزن أولاً، وإلا معرّف صف قاعدة البيانات. */
    fun requestCodeFor(task: BootReminderTask): Int =
        task.alarmRequestCode ?: task.id.toInt()

    /**
     * حساب وقت الاستحقاق من ساعة/دقيقة — نفس دلالات المستقبِل القديم حرفياً:
     * اليوم في تلك الساعة، أو الغد إن مرّ وقتها؛ وبلا ساعة/دقيقة إطلاقاً
     * يُعاد بعد 10 دقائق.
     */
    fun computeDueMillis(hour: Int?, minute: Int?, nowMillis: Long): Long {
        if (hour != null && minute != null) {
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
            cal.set(java.util.Calendar.HOUR_OF_DAY, hour)
            cal.set(java.util.Calendar.MINUTE, minute)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            if (cal.timeInMillis <= nowMillis) {
                cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }
        return nowMillis + NO_DUE_FALLBACK_DELAY_MILLIS
    }
}
