package com.example.night

import com.example.executor.ScheduledTaskPolicy

/**
 * Agent ai v1.0.22 — الدفعة 2 (الوكيل الليلي): منطق إعادة جدولة التذكيرات.
 *
 * كود نقي 100% بلا أي استيراد من أندرويد، ليكون قابلاً للاختبار الوحدوي
 * بـ kotlinc العادي دون Robolectric ودون محاكٍ. يستخدمه مستقبِل الإقلاع
 * وفحص 03:00 الليلي معاً (عبر NightRescheduleRunner) — قرار واحد لا نسختين.
 *
 * التغييرات عن v1.0.21 (انظر FIX-1.0.22.md):
 * - O3: حدّ الفائت صار `<` مثل F33 (`due < now` فائت، `due == now` يُعاد
 *   جدولته في وقته فيُطلق فوراً) بدل `<=`.
 * - O5/F2: الاحتياط «+10 دقائق» لمهمة بلا وقت إطلاقاً صار مقصوراً على
 *   التذكيرات والمنبهات (REMINDER/ALARM)؛ مهمة عادية بلا وقت تُتخطى
 *   (NO_DUE_TIME) بدل أن تطلق «تذكيراً» بعد كل إقلاع.
 * - F1: إزالة تكرار رموز الطلب داخل التشغيل الواحد — المهمة الثانية
 *   بالرمز نفسه تُتخطى (DUPLICATE_REQUEST_CODE) وتُحصى بصدق، لأن
 *   FLAG_UPDATE_CURRENT كان يجعل الثانية تكتب فوق الأولى مع عدّها
 *   «أُعيدت جدولتها» كذباً.
 * - F3: `computeDueMillis` صارت التنفيذَ القانوني الوحيد (تستدعيها
 *   ChatIntentRouter الآن بدل نسختها الخاصة)؛ أضيف لها معامل
 *   `delayMinutes` الاختياري الذي كانت نسخة الموجّه وحدها تدعمه،
 *   وحدّ الانقلاب للغد صار `<` مثل حدّ الفائت: ساعة/دقيقة تساوي الآن
 *   تماماً تُطلق اليوم (الآن) بدل الغد.
 *
 * ما بقي كما هو عمداً (O6): رمز الطلب المخزن `alarmRequestCode` أولاً
 * وإلا `task.id` — يختلف عن F33 التي تستخدم `task.id.toInt()` دائماً،
 * لأن الإلغاء بعد الإقلاع لا يعمل إلا بالرمز المخزن نفسه.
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
    val isMissed: Boolean,
    /** 1.1.5: موقوف بيد علي — لا إعادة جدولة ولا إطلاق فائت. */
    val isPaused: Boolean = false,
    /** هل نوع المهمة REMINDER أو ALARM (من AgentTaskEntity.taskType)؟ */
    val isReminderOrAlarm: Boolean = true,
    /** 1.1.7: صيغة التكرار (DAILY/WEEKLY:…) أو null لمرة واحدة. */
    val recurrencePattern: String? = null
)

enum class BootSkipReason {
    COMPLETED,
    CANCELLED,
    PAUSED,
    ALREADY_MISSED,
    /** مهمة عادية بلا أي وقت (لا dueAtMillis ولا ساعة/دقيقة) — O5/F2. */
    NO_DUE_TIME,
    /** رمز طلب مكرر مع مهمة سابقة في التشغيل نفسه — F1. */
    DUPLICATE_REQUEST_CODE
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
    val skippedCount: Int,
    /** كم مهمة أُسقطت لأن رمز طلبها مكرر في هذا التشغيل (F1). */
    val duplicateCodeCount: Int = 0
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
        val seenRequestCodes = HashSet<Int>()
        var rescheduled = 0
        var missed = 0
        var skipped = 0
        var duplicates = 0
        for (task in tasks) {
            var decision = decideOne(task, nowMillis)
            // F1: رمز الطلب مكرر في هذا التشغيل — الثانية تكتب فوق الأولى
            // بـ FLAG_UPDATE_CURRENT فلا تصل أبداً؛ تُتخطى بصدق بدل عدّها
            // «أُعيدت جدولتها». الأولى (الأقدم استحقاقاً حسب ترتيب القائمة)
            // تحتفظ بالرمز.
            if (decision is BootDecision.Reschedule || decision is BootDecision.FireMissedSoon) {
                val code = when (decision) {
                    is BootDecision.Reschedule -> decision.requestCode
                    is BootDecision.FireMissedSoon -> decision.requestCode
                    else -> -1
                }
                if (!seenRequestCodes.add(code)) {
                    decision = BootDecision.Skip(task, BootSkipReason.DUPLICATE_REQUEST_CODE)
                    duplicates++
                }
            }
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
            skippedCount = skipped,
            duplicateCodeCount = duplicates
        )
    }

    fun decideOne(task: BootReminderTask, nowMillis: Long): BootDecision {
        if (task.isCompleted) return BootDecision.Skip(task, BootSkipReason.COMPLETED)
        if (task.isCancelled) return BootDecision.Skip(task, BootSkipReason.CANCELLED)
        if (task.isPaused) return BootDecision.Skip(task, BootSkipReason.PAUSED)
        // O5/F2: لا وقت إطلاقاً وليست تذكيراً/منبهاً — لا منبه لها أصلاً
        // عند الإنشاء، فلا تُخترع لها «تذكير» بعد كل إقلاع. (ساعة أو دقيقة
        // وحدها تُعامل كحالة الاحتياط القديمة: +10 دقائق — لم تُغيَّر.)
        if (task.dueAtMillis == null && task.hour == null && task.minute == null &&
            !task.isReminderOrAlarm
        ) {
            return BootDecision.Skip(task, BootSkipReason.NO_DUE_TIME)
        }
        // 1.1.7: متكرر بلا استحقاق محفوظ — وقوعه التالي من
        // ساعته/أيامه لا احتياط «+10 دقائق».
        val recurringNext = if (task.dueAtMillis == null) {
            ScheduledTaskPolicy.nextOccurrenceMillis(
                task.recurrencePattern, task.hour, task.minute, nowMillis
            )
        } else {
            null
        }
        val dueMillis = task.dueAtMillis ?: recurringNext
            ?: computeDueMillis(task.hour, task.minute, nowMillis)
        val requestCode = requestCodeFor(task)
        return if (dueMillis < nowMillis) {
            // O3: فائت تعني due < now فقط (مثل F33)؛ due == now تُعاد
            // جدولتها في وقتها فتُطلق فوراً. الفائت المعلَّم أصلاً يُتخطى
            // — سبق عرضه مرة، فلا إطلاق مكرر عند أي إقلاع لاحق.
            // 1.1.7 استثناء المتكرر: المعلَّم فائتًا يتقدّم لوقوعه
            // التالي ويُجدول (المنفّذ يحفظ الاستحقاق الجديد) بدل
            // تخطيه للأبد؛ وغير المعلَّم يُعلَن فائتًا مرة ثم يقدّمه
            // المستقبِل بعد الإطلاق.
            val advanced = if (task.isMissed) {
                ScheduledTaskPolicy.advanceDueMillis(
                    task.recurrencePattern, task.hour, task.minute,
                    dueMillis, nowMillis
                )
            } else {
                null
            }
            if (advanced != null) {
                BootDecision.Reschedule(
                    task = task,
                    triggerAtMillis = advanced,
                    requestCode = requestCode,
                    title = REMINDER_TITLE_PREFIX + task.title,
                    message = task.title
                )
            } else if (task.isMissed) {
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

    /** رمز طلب المنبه: المخزن أولاً، وإلا معرّف صف قاعدة البيانات (O6 — مقصود). */
    fun requestCodeFor(task: BootReminderTask): Int =
        task.alarmRequestCode ?: task.id.toInt()

    /**
     * حساب وقت الاستحقاق — التنفيذ القانوني الوحيد (F3):
     * ChatIntentRouter.computeDueMillis تستدعي هذه الدالة الآن بدل نسختها.
     *
     * - `delayMinutes` يقدَّم على كل شيء (مسار «بعد N دقيقة» عند الإنشاء).
     * - تأخير سالب يُعامل كلا تأخير (v1.0.28/134): لا يعيد وقتاً ماضياً
     *   أبداً — ينتقل إلى فرع الساعة/الدقيقة ثم إلى احتياط 10 دقائق.
     * - ساعة/دقيقة: اليوم في تلك الساعة، أو الغد إن مرّ وقتها؛ والمساواة
     *   التامة للآن تعني اليوم (O3: `<` لا `<=`) فيُطلق فوراً بدل الغد.
     * - بلا ساعة/دقيقة إطلاقاً يُعاد بعد 10 دقائق (احتياط الإنشاء القديم؛
     *   مسار الإقلاع يضيّقه بـ O5 قبل الوصول هنا).
     */
    /**
     * يحسب وقت الاستحقاق (millis) لتذكير/منبه.
     *
     * @param dayOffset v1.0.29 (153): إزاحة الأيام — 0 اليوم، 1
     *   غداً («بكرا الساعة 8» / «tomorrow at 8»). تُضاف قبل فحص
     *   «فات الوقت» (فذاك الفحص لمن قال ساعة اليوم فقط)؛ فغداً
     *   الساعة 8 تُحسب غداً 8:00 لا بعد غد.
     */
    fun computeDueMillis(
        hour: Int?,
        minute: Int?,
        nowMillis: Long,
        delayMinutes: Int? = null,
        dayOffset: Int = 0
    ): Long {
        // v1.0.28 (134): sign check before scheduling — a negative
        // delay must never produce a past due time (a past alarm
        // fires immediately). The router can no longer produce a
        // negative delay (Long math + clamp in parseReminderTiming),
        // so this is defence in depth for any other caller: fall
        // through to the hour/minute branch, else the 10-minute
        // fallback, exactly as if no delay had been given.
        if (delayMinutes != null && delayMinutes >= 0) {
            return nowMillis + delayMinutes * 60_000L
        }
        if (hour != null && minute != null) {
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
            cal.set(java.util.Calendar.HOUR_OF_DAY, hour)
            cal.set(java.util.Calendar.MINUTE, minute)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            if (dayOffset > 0) {
                cal.add(java.util.Calendar.DAY_OF_YEAR, dayOffset)
            } else if (cal.timeInMillis < nowMillis) {
                cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }
        return nowMillis + NO_DUE_FALLBACK_DELAY_MILLIS
    }
}
