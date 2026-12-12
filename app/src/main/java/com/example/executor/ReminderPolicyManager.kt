package com.example.executor

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.AgentTaskEntity
import com.example.data.local.AgentTaskType
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.alarmRequestCodeForRowId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ReminderPolicyManager {

    /**
     * F34: فحص دوري لإذن المنبه الدقيق (Exact Alarm Permission)
     */
    fun checkExactAlarmPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            return alarmManager?.canScheduleExactAlarms() ?: true
        }
        return true
    }

    /**
     * F33: فحص التذكيرات الفائتة التي لم تُعرض بسبب رفض الإذن أو انغلاق التطبيق، وعرضها عند الفتح.
     */
    suspend fun checkAndProcessMissedReminders(context: Context): List<AgentTaskEntity> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        val db = PhoneAgentDatabase.getInstance(appContext)
        val activeTasks = db.agentTaskDao().getActiveTasks()
        val now = System.currentTimeMillis()
        val missedTasks = mutableListOf<AgentTaskEntity>()

        for (task in activeTasks) {
            if (task.isCompleted || task.isCancelled || task.isPaused) continue
            val due = task.dueAtMillis ?: continue
            if (due < now && !task.isMissed) {
                val missedTask = task.copy(isMissed = true)
                db.agentTaskDao().insertTask(missedTask)
                missedTasks.add(missedTask)
                // 1.1.5: تأجيل معلَن في سجل التشغيلات، لا صمت.
                ScheduledRunLogStore(appContext).record(
                    task.title, ScheduledRunOutcome.DEFERRED_MISSED
                )
                if (canNotify) {
                    ReminderReceiver.ensureReminderChannel(appContext)
                    val reminderId = task.id.toInt()
                    val receiverIntent = Intent(appContext, ReminderReceiver::class.java).apply {
                        putExtra(ReminderReceiver.EXTRA_TITLE, "تذكير فائت: ${task.title}")
                        putExtra(ReminderReceiver.EXTRA_MESSAGE, task.title)
                        putExtra(ReminderReceiver.EXTRA_NOTIFICATION_ID, reminderId)
                        putExtra(ReminderReceiver.EXTRA_TASK_ID, task.id)
                    }
                    val pendingIntent = PendingIntent.getBroadcast(
                        appContext,
                        reminderId,
                        receiverIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    runCatching { pendingIntent.send() }
                }
                // 1.1.7: المتكرر الفائت يُعلَن مرة ثم يتقدّم للوقوع
                // التالي ويُجدول — لا يبقى عالقًا فائتًا ولا ينطلق
                // متراكمًا. التقدّم هنا والمستقبِل معًا آمن: الثاني
                // يرى الاستحقاق مستقبليًا فلا يفعل شيئًا.
                if (ScheduledTaskPolicy.isRecurring(task.recurrencePattern)) {
                    advanceRecurringTask(appContext, task.id, now)
                }
            } else if (due < now && task.isMissed &&
                ScheduledTaskPolicy.isRecurring(task.recurrencePattern)
            ) {
                // أُعلن فائتًا سابقًا ولم يتقدّم (إغلاق/حجب إشعار):
                // تقدّم صامت للوقوع التالي بلا إعلان ثانٍ.
                advanceRecurringTask(appContext, task.id, now)
            }
        }
        missedTasks
    }

    /**
     * 1.1.7: جدولة منبه مهمة واحدة بمعرّف صفها (المستقبِل يعرف
     * الصف فيقدّم المتكرر بعد الإطلاق). يعيد (نجحت، دقيقة؟).
     */
    fun scheduleTaskAlarm(
        context: Context,
        task: AgentTaskEntity,
        dueAtMillis: Long
    ): Pair<Boolean, Boolean> {
        return try {
            val appContext = context.applicationContext
            ReminderReceiver.ensureReminderChannel(appContext)
            val alarmManager =
                appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val code = task.alarmRequestCode ?: alarmRequestCodeForRowId(task.id)
            val typeAr = AgentTaskType.entries
                .firstOrNull { it.name == task.taskType }?.titleAr ?: "تذكير"
            val receiverIntent = Intent(appContext, ReminderReceiver::class.java).apply {
                putExtra(ReminderReceiver.EXTRA_TITLE, "$typeAr: ${task.title}")
                putExtra(ReminderReceiver.EXTRA_MESSAGE, task.title)
                putExtra(ReminderReceiver.EXTRA_NOTIFICATION_ID, code)
                putExtra(ReminderReceiver.EXTRA_TASK_ID, task.id)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                code,
                receiverIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val canExact = checkExactAlarmPermission(appContext)
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, dueAtMillis, pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, dueAtMillis, pendingIntent
                )
            }
            true to canExact
        } catch (_: Exception) {
            false to false
        }
    }

    /**
     * 1.1.7: تقدّم مهمة متكررة استحقاقها الحالي حان/فات إلى
     * وقوعها التالي وجدولته ومسح علم الفوات. لا يفعل شيئًا إن
     * لم تكن متكررة أو استحقاقها مستقبلي أو مكتملة/ملغاة/موقوفة
     * — فنداؤه من المستقبِل وفحص الفائت والإقلاع معًا لا يكرر
     * تقدّمًا. يعيد الاستحقاق الجديد أو null إن لم يتقدّم.
     */
    suspend fun advanceRecurringTask(
        context: Context,
        taskId: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val dao = PhoneAgentDatabase.getInstance(appContext).agentTaskDao()
        val task = dao.getTaskById(taskId) ?: return@withContext null
        if (task.isCompleted || task.isCancelled || task.isPaused) {
            return@withContext null
        }
        val due = task.dueAtMillis ?: return@withContext null
        if (due > nowMillis) return@withContext null
        val next = ScheduledTaskPolicy.advanceDueMillis(
            task.recurrencePattern, task.hour, task.minute, due, nowMillis
        ) ?: return@withContext null
        val advanced = task.copy(dueAtMillis = next, isMissed = false)
        dao.insertTask(advanced)
        scheduleTaskAlarm(appContext, advanced, next)
        next
    }
}
