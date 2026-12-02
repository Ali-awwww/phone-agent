package com.example.night

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * وكيل الهاتف v1.0.22 — الدفعة 2 (الوكيل الليلي): جدولة العمل الليلي.
 *
 * طبقتان كما في الخطة §6 (لأن WorkManager وحده لا يضمن وقتاً دقيقاً تحت
 * Doze، وXOS يقتل الخلفية بقوة):
 * 1. منبه دقيق واحد 03:00 (فحص N1) عبر setExactAndAllowWhileIdle — النمط
 *    نفسه في CommandExecutor.kt:369 — يعيد جدولة نفسه لليوم التالي.
 * 2. عمل WorkManager دوري كل 24 ساعة يبدأ ~04:00 (N2 + N3، القابلتان
 *    للتأجيل) — اسم عمل ثابت واحد + ExistingPeriodicWorkPolicy.KEEP
 *    فلا يتضاعف بعد كل تحديث للتطبيق.
 *
 * كل الدوال هنا عديمة الأثر إن أُعيد استدعاؤها (نفس الـ PendingIntent /
 * نفس اسم العمل) — لذلك تستدعيها بأمان: المفتاح، والإقلاع، وبدء التطبيق.
 * لا عمل ليلي دون تفعيل: كل مسار جدولة يتحقق من NightPreferences أولاً،
 * وNightAlarmReceiver وNightWorker يتحققان مجدداً قبل التنفيذ.
 */
object NightScheduler {

    /** اسم العمل الدوري الثابت الوحيد (KEEP يمنع التضاعف بعد التحديث). */
    const val WORK_NAME = "wakeel_night_work"

    /** ساعة فحص التذكيرات الفائتة الليلي (N1). */
    const val NIGHT_CHECK_HOUR = 3

    /** ساعة بدء العمل الليلي (N2 + N3). */
    const val NIGHT_WORK_HOUR = 4

    /** رمز طلب منبه 03:00 الثابت. */
    const val NIGHT_ALARM_REQUEST_CODE = 90300

    /** فعل منبه 03:00 — يستقبله NightAlarmReceiver. */
    const val ACTION_NIGHT_03_CHECK = "com.example.night.ACTION_NIGHT_03_CHECK"

    /**
     * يفعّل الوكيل الليلي أو يوقفه: يحفظ التفضيل، ثم يجدول العمل
     * والمنبه أو يلغيهما. نقطة الدخول الوحيدة من الواجهة (المفتاح).
     */
    fun setEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        NightPreferences(appContext).setNightAgentEnabled(enabled)
        if (enabled) {
            ensureScheduled(appContext)
        } else {
            cancelNightWork(appContext)
            cancel03Check(appContext)
        }
    }

    /** يجدول العمل الليلي والمنبه إن كان الوكيل مفعّلاً — عديم الأثر إن أُعيد. */
    fun ensureScheduled(context: Context) {
        val appContext = context.applicationContext
        if (!NightPreferences(appContext).isNightAgentEnabled()) return
        scheduleNightWork(appContext)
        schedule03Check(appContext)
    }

    /** العمل الدوري (N2 + N3): كل 24 ساعة، أول تشغيل عند 04:00 القادمة. */
    fun scheduleNightWork(context: Context) {
        val now = System.currentTimeMillis()
        val initialDelay = NightDates.nextAtHourMillis(now, NIGHT_WORK_HOUR) - now
        val request = PeriodicWorkRequestBuilder<NightWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        Log.d(TAG, "Night work scheduled (first run in ${initialDelay / 60_000} min)")
    }

    fun cancelNightWork(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        Log.d(TAG, "Night work cancelled")
    }

    /** منبه 03:00 الدقيق (N1): دقيق عند توفر الإذن، وإلا غير دقيق مع لوغ صادق. */
    fun schedule03Check(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: run {
                Log.w(TAG, "03:00 check not scheduled: AlarmManager is null")
                return
            }
        val triggerAt = NightDates.nextAtHourMillis(nowMillis, NIGHT_CHECK_HOUR)
        val pendingIntent = nightCheckPendingIntent(appContext)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent
            )
        } else {
            Log.w(TAG, "03:00 check scheduled inexact: exact-alarm permission missing")
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent
            )
        }
        Log.d(TAG, "03:00 check scheduled")
    }

    fun cancel03Check(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return
        alarmManager.cancel(nightCheckPendingIntent(appContext))
        Log.d(TAG, "03:00 check cancelled")
    }

    private fun nightCheckPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, NightAlarmReceiver::class.java).apply {
            action = ACTION_NIGHT_03_CHECK
        }
        return PendingIntent.getBroadcast(
            context,
            NIGHT_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private const val TAG = "NightScheduler"
}
