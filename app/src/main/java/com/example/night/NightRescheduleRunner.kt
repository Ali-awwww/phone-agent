package com.example.night

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.local.AgentTaskEntity
import com.example.data.local.AgentTaskType
import com.example.data.local.PhoneAgentDatabase
import com.example.executor.ReminderReceiver

/**
 * Agent ai v1.0.22 — الدفعة 2: منفّذ إعادة الجدولة المشترك.
 *
 * مستخرج من BootCompletedReceiver في v1.0.21 (كان المنطق كله فيه) ليعمل
 * مساران بالتنفيذ نفسه دون نسختين: الإقلاع، وفحص 03:00 الليلي. القرارات
 * كلها في [BootRescheduleDecider] النقي؛ هذا المنفّذ ينفّذها فقط ويسجّل.
 *
 * إصلاحات المراجع والفاحص المدمجة هنا (انظر FIX-1.0.22.md):
 * - O1: بناء NightRunLogStore داخل try (لا خارجها) — إن فشل بناؤه
 *   يُلتقط الخطأ ويستمر العمل، ويُحفظ السجل فقط إن وُجد المخزن.
 * - O2: مسار AlarmManager-null يسجّل exactAlarmAvailable=false (كان
 *   true مضللاً — لا نعرف أصلاً إن كان المنبه الدقيق متاحاً).
 * - O4: الفائت يُعلَّم أولاً مثل F33 (insertTask قبل الجدولة)، فإن
 *   فشلت الجدولة يُتراجع عن التعليمة (isMissed=false) ليعيد فحص F33
 *   أو التشغيل التالي المحاولة — فلا إشعار مكرر (مشكلة الترتيب القديم)
 *   ولا ضياع صامت. الخطر المتبقي: فشل التراجع نفسه — يُسجَّل في السجل
 *   واللوغ، ويبقى نادراً (يحتاج فشلين متتاليين في Room).
 * - F1: عدّاد رموز مكررة من الخطة + تحذير في اللوغ بأسماء المهام.
 * - O5/F2 وO3 وO6: في Decider نفسه، لا هنا.
 */
object NightRescheduleRunner {

    /**
     * يعيد جدولة التذكيرات من Room ويسجّل التشغيل. يعيد السجل المحفوظ
     * (أو المبني إن تعذّر الحفظ) — ليستخدمه المتصل في دمج أو عرض.
     */
    suspend fun run(
        context: Context,
        runKind: String = NightRunLog.RUN_KIND_BOOT
    ): NightRunLog {
        val appContext = context.applicationContext
        var logStore: NightRunLogStore? = null
        var rescheduled = 0
        var missed = 0
        var skipped = 0
        var duplicates = 0
        var firstError: String? = null
        var exactAlarmAvailable = true
        try {
            // O1: بناء المخزن داخل try.
            logStore = NightRunLogStore(appContext)
            val db = PhoneAgentDatabase.getInstance(appContext)
            val dao = db.agentTaskDao()
            val tasks = dao.getActiveTasks()
            val entitiesById = tasks.associateBy { it.id }
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (alarmManager == null) {
                firstError = "تعذر الوصول لخدمة المنبهات"
                // O2: لا نعرف إن كان المنبه الدقيق متاحاً — false بصدق.
                exactAlarmAvailable = false
                Log.w(TAG, "Night reschedule: AlarmManager is null")
            } else {
                exactAlarmAvailable = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    alarmManager.canScheduleExactAlarms()
                val now = System.currentTimeMillis()
                val plan = BootRescheduleDecider.decide(
                    tasks.map { it.toBootTask() },
                    now
                )
                duplicates = plan.duplicateCodeCount
                if (duplicates > 0) {
                    // F1: التحذير يحمل معرّفات المهام المتصادمة فعلاً
                    // (id + عنوان) لا العدد وحده — كما يعد تعليق الملف.
                    val skippedDupes = plan.decisions
                        .filterIsInstance<BootDecision.Skip>()
                        .filter { it.reason == BootSkipReason.DUPLICATE_REQUEST_CODE }
                    Log.w(
                        TAG,
                        "Night reschedule: $duplicates task(s) skipped for duplicate " +
                            "request codes in this run (F1) — only the first keeps the code: " +
                            skippedDupes.joinToString { "id=${it.task.id} «${it.task.title}»" }
                    )
                }
                for (decision in plan.decisions) {
                    when (decision) {
                        is BootDecision.Reschedule -> {
                            try {
                                // 1.1.7: متكرر تقدّم استحقاقه (فائت
                                // مُعلَن أو بلا استحقاق) — احفظ
                                // الاستحقاق الجديد وامسح علم الفوات
                                // قبل الجدولة فلا يرجع فائتًا.
                                val entity = entitiesById[decision.task.id]
                                if (entity != null &&
                                    entity.dueAtMillis != decision.triggerAtMillis &&
                                    com.example.executor.ScheduledTaskPolicy
                                        .isRecurring(entity.recurrencePattern)
                                ) {
                                    dao.insertTask(
                                        entity.copy(
                                            dueAtMillis = decision.triggerAtMillis,
                                            isMissed = false
                                        )
                                    )
                                }
                                scheduleReminderAlarm(
                                    appContext, alarmManager, exactAlarmAvailable,
                                    decision.requestCode, decision.triggerAtMillis,
                                    decision.title, decision.message,
                                    decision.task.id
                                )
                                rescheduled++
                            } catch (e: Exception) {
                                Log.w(TAG, "Night reschedule failed for task ${decision.task.id}", e)
                                if (firstError == null) firstError = e.message ?: e.javaClass.simpleName
                            }
                        }
                        is BootDecision.FireMissedSoon -> {
                            val entity = entitiesById[decision.task.id]
                            // O4: التعليمة أولاً (مثل F33)، والتراجع عند فشل الجدولة.
                            var marked = false
                            try {
                                if (entity != null) {
                                    dao.insertTask(entity.copy(isMissed = true))
                                    marked = true
                                }
                                scheduleReminderAlarm(
                                    appContext, alarmManager, exactAlarmAvailable,
                                    decision.requestCode, decision.fireAtMillis,
                                    decision.title, decision.message,
                                    decision.task.id
                                )
                                missed++
                            } catch (e: Exception) {
                                if (marked && entity != null) {
                                    runCatching {
                                        dao.insertTask(entity.copy(isMissed = false))
                                    }.onFailure { rollbackError ->
                                        Log.w(
                                            TAG,
                                            "Night reschedule: rollback of isMissed failed " +
                                                "for task ${decision.task.id} — the reminder " +
                                                "may be lost silently",
                                            rollbackError
                                        )
                                    }
                                }
                                Log.w(TAG, "Night missed-reminder failed for task ${decision.task.id}", e)
                                if (firstError == null) firstError = e.message ?: e.javaClass.simpleName
                            }
                        }
                        is BootDecision.Skip -> {
                            skipped++
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Night reschedule failed", e)
            if (firstError == null) firstError = e.message ?: e.javaClass.simpleName
        }
        val log = NightRunLog(
            lastRunAtMillis = System.currentTimeMillis(),
            rescheduledCount = rescheduled,
            missedCount = missed,
            skippedCount = skipped,
            exactAlarmAvailable = exactAlarmAvailable,
            errorMessage = firstError,
            runKind = runKind,
            duplicateCodeCount = duplicates
        )
        runCatching { logStore?.saveRun(log) }
        return log
    }

    /**
     * مسار الجدولة نفسه المستخدم في CommandExecutor.kt (setExactAndAllowWhileIdle)
     * وفي CommandsViewModel.scheduleExactAlarmInternal: قناة التذكيرات أولاً،
     * ثم منبه دقيق عند توفر الإذن، وإلا منبه غير دقيق مع تسجيل صادق.
     */
    private fun scheduleReminderAlarm(
        context: Context,
        alarmManager: AlarmManager,
        canExact: Boolean,
        requestCode: Int,
        triggerAtMillis: Long,
        title: String,
        message: String,
        taskId: Long = -1L
    ) {
        ReminderReceiver.ensureReminderChannel(context)
        val receiverIntent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TITLE, title)
            putExtra(ReminderReceiver.EXTRA_MESSAGE, message)
            putExtra(ReminderReceiver.EXTRA_NOTIFICATION_ID, requestCode)
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun AgentTaskEntity.toBootTask(): BootReminderTask {
        return BootReminderTask(
            id = id,
            title = title,
            dueAtMillis = dueAtMillis,
            hour = hour,
            minute = minute,
            alarmRequestCode = alarmRequestCode,
            isCompleted = isCompleted,
            isCancelled = isCancelled,
            isMissed = isMissed,
            isPaused = isPaused,
            // O5: الاحتياط «+10 دقائق» للمهمة بلا وقت مقصور على التذكير/المنبه.
            isReminderOrAlarm = taskType == AgentTaskType.REMINDER.name ||
                taskType == AgentTaskType.ALARM.name,
            recurrencePattern = recurrencePattern
        )
    }

    private const val TAG = "NightRescheduleRunner"
}
