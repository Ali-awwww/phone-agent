package com.example.executor

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.local.AgentTaskEntity
import com.example.data.local.PhoneAgentDatabase
import com.example.night.BootDecision
import com.example.night.BootReminderTask
import com.example.night.BootRescheduleDecider
import com.example.night.NightRunLog
import com.example.night.NightRunLogStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * وكيل الهاتف v1.0.21 — الدفعة 1 (N1): إعادة جدولة التذكيرات بعد الإقلاع.
 *
 * ما كان عليه قبل هذه الدفعة (HEAD 419a6d5، مقروء من الملف الحقيقي):
 * كان يُعيد جدولة المهام المستقبلية فقط، ويتجاهل الفائتة صامتاً
 * (`if (dueMillis <= now) continue`)، ويبتلع أي خطأ صامتاً بلا سجل،
 * وبرمز طلب `task.id` دائماً (فكان إلغاء المنبه بعد الإقلاع يفوّت المنبه
 * المُعاد جدولته، لأن الأصل جُدول برمز آخر مخزن في `alarmRequestCode`).
 *
 * ما تغيّر هنا:
 * 1. القرارات كلها في [BootRescheduleDecider] النقي القابل للاختبار؛
 *    هذا المستقبِل ينفّذها فقط.
 * 2. الفائت لا يُسقط أبداً: يُجدول ليُطلق بعد الإقلاع بـ 60 ثانية بعنوان
 *    «تذكير فائت: …» ويُعلَّم `isMissed = true` — لكن التعليمة لا تُكتب
 *    إلا بعد نجاح الجدولة، فإن فشلت الجدولة بقيت المهمة غير معلَّمة
 *    ليعرضها فحص الفائت عند فتح التطبيق (F33) في فرصة لاحقة.
 * 3. كل تشغيل — ناجحاً كان أو فاشلاً — يُسجل في [NightRunLogStore]
 *    (وقت + أُعيدت جدولته + فائت + تم تخطيه + خطأ)، فلا صمت بعد اليوم.
 * 4. رمز الطلب: `alarmRequestCode` المخزن أولاً، وإلا `task.id`.
 *
 * لا تغيير في الـ Manifest (المستقبِل والإذن موجودان)، ولا ترقية DB (v6).
 */
class BootCompletedReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            val appContext = context.applicationContext
            scope.launch {
                val logStore = NightRunLogStore(appContext)
                var rescheduled = 0
                var missed = 0
                var skipped = 0
                var firstError: String? = null
                var exactAlarmAvailable = true
                try {
                    val db = PhoneAgentDatabase.getInstance(appContext)
                    val dao = db.agentTaskDao()
                    val tasks = dao.getActiveTasks()
                    val entitiesById = tasks.associateBy { it.id }
                    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                    if (alarmManager == null) {
                        firstError = "تعذر الوصول لخدمة المنبهات"
                        Log.w(TAG, "Boot reschedule: AlarmManager is null")
                    } else {
                        exactAlarmAvailable = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                            alarmManager.canScheduleExactAlarms()
                        val now = System.currentTimeMillis()
                        val plan = BootRescheduleDecider.decide(
                            tasks.map { it.toBootTask() },
                            now
                        )
                        for (decision in plan.decisions) {
                            when (decision) {
                                is BootDecision.Reschedule -> {
                                    try {
                                        scheduleReminderAlarm(
                                            appContext, alarmManager, exactAlarmAvailable,
                                            decision.requestCode, decision.triggerAtMillis,
                                            decision.title, decision.message
                                        )
                                        rescheduled++
                                    } catch (e: Exception) {
                                        Log.w(TAG, "Boot reschedule failed for task ${decision.task.id}", e)
                                        if (firstError == null) firstError = e.message ?: e.javaClass.simpleName
                                    }
                                }
                                is BootDecision.FireMissedSoon -> {
                                    try {
                                        scheduleReminderAlarm(
                                            appContext, alarmManager, exactAlarmAvailable,
                                            decision.requestCode, decision.fireAtMillis,
                                            decision.title, decision.message
                                        )
                                        // التعليمة بعد نجاح الجدولة فقط (انظر توثيق الملف).
                                        val entity = entitiesById[decision.task.id]
                                        if (entity != null) {
                                            dao.insertTask(entity.copy(isMissed = true))
                                        }
                                        missed++
                                    } catch (e: Exception) {
                                        Log.w(TAG, "Boot missed-reminder failed for task ${decision.task.id}", e)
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
                    Log.w(TAG, "Boot reschedule failed", e)
                    if (firstError == null) firstError = e.message ?: e.javaClass.simpleName
                }
                runCatching {
                    logStore.saveRun(
                        NightRunLog(
                            lastRunAtMillis = System.currentTimeMillis(),
                            rescheduledCount = rescheduled,
                            missedCount = missed,
                            skippedCount = skipped,
                            exactAlarmAvailable = exactAlarmAvailable,
                            errorMessage = firstError
                        )
                    )
                }
            }
        }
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
        message: String
    ) {
        ReminderReceiver.ensureReminderChannel(context)
        val receiverIntent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TITLE, title)
            putExtra(ReminderReceiver.EXTRA_MESSAGE, message)
            putExtra(ReminderReceiver.EXTRA_NOTIFICATION_ID, requestCode)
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
            isMissed = isMissed
        )
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
