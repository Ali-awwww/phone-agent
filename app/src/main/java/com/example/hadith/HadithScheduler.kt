package com.example.hadith

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.night.NightDates
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/**
 * وكيل الهاتف v1.0.29 (36): جدولة حديث اليوم — طبقتان حرفياً على
 * نمط NightScheduler (v1.0.22)، لأن WorkManager وحده لا يضمن وقتاً
 * دقيقاً تحت Doze، وXOS يقتل الخلفية بقوة:
 * 1. منبه دقيق واحد في ساعة الصباح عبر setExactAndAllowWhileIdle —
 *    يعيد جدولة نفسه لليوم التالي (ذاتي التجدد).
 * 2. عمل WorkManager دوري كل 24 ساعة يبدأ بعد ساعة الصباح بساعة —
 *    اسم عمل ثابت واحد + ExistingPeriodicWorkPolicy.KEEP فلا يتضاعف
 *    بعد كل تحديث للتطبيق. ينشر فقط إن لم ينشر المنبه اليوم.
 *
 * كل الدوال عديمة الأثر إن أُعيد استدعاؤها (نفس الـ PendingIntent /
 * نفس اسم العمل) — لذلك تستدعيها بأمان: المفتاح، وتغيير الساعة،
 * والإقلاع، وبدء التطبيق.
 *
 * النقطة الإلزامية في التصميم: حديث الغد يُختار ليلاً ويُحفظ نصه
 * في HadithPreferences ([prepareForDate])؛ فالمستقبِل عند الإطلاق
 * لا يقرأ ملف 8MB — ينشر ما جُهّز فقط. وإن لم يوجد مجهَّز (أول
 * تثبيت مثلاً) يجهّزه المستقبِل نفسه في نطاق goAsync، ويسجّل
 * الفشل في سجل آخر إشعار بدل الصمت.
 */
object HadithScheduler {

    /** اسم العمل الدوري الثابت الوحيد (KEEP يمنع التضاعف بعد التحديث). */
    const val WORK_NAME = "wakeel_hadith_work"

    /** ساعة الصباح الافتراضية (07:00 بتوقيت الجهاز). */
    const val DEFAULT_MORNING_HOUR = 7

    /** الاحتياط يبدأ بعد ساعة الصباح بهذا القدر من الساعات. */
    const val BACKUP_HOUR_OFFSET = 1

    /** رمز طلب منبه الصباح الثابت. */
    const val HADITH_ALARM_REQUEST_CODE = 90700

    /** فعل منبه الصباح — يستقبله HadithAlarmReceiver. */
    const val ACTION_HADITH_MORNING = "com.example.hadith.ACTION_HADITH_MORNING"

    /**
     * يفعّل إشعار حديث اليوم أو يوقفه: يحفظ التفضيل، ثم يجدول
     * المنبه والعمل أو يلغيهما. نقطة الدخول الوحيدة من الواجهة
     * (المفتاح).
     */
    fun setEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        HadithPreferences(appContext).setEnabled(enabled)
        if (enabled) {
            ensureScheduled(appContext)
        } else {
            cancelAll(appContext)
        }
    }

    /** يغيّر ساعة الصباح ويعيد الجدولة عليها (إن كان مفعّلاً). */
    fun setMorningHour(context: Context, hour: Int) {
        val appContext = context.applicationContext
        HadithPreferences(appContext).setMorningHour(hour)
        if (HadithPreferences(appContext).isEnabled()) {
            ensureScheduled(appContext)
        }
    }

    /** يجدول المنبه والعمل الاحتياطي إن كان مفعّلاً — عديم الأثر إن أُعيد. */
    fun ensureScheduled(context: Context) {
        val appContext = context.applicationContext
        if (!HadithPreferences(appContext).isEnabled()) return
        scheduleAlarm(appContext)
        scheduleBackupWork(appContext)
    }

    /** يجهّز حديث ذلك التاريخ (بداية اليوم) إن لم يكن مجهَّزاً: يختار عشوائياً ويحفظ نصه. */
    suspend fun prepareForDate(context: Context, dateStartMillis: Long): HadithOfDay? {
        val appContext = context.applicationContext
        val prefs = HadithPreferences(appContext)
        prefs.preparedFor(dateStartMillis)?.let { return it }
        val ref = HadithPicker.pickRandom(prefs.shownKeys(), SecureRandom())
        val hadith = SahihHadithStore.getHadith(appContext, ref) ?: run {
            Log.w(TAG, "prepareForDate: could not load $ref")
            return null
        }
        prefs.storePrepared(dateStartMillis, hadith)
        return hadith
    }

    /** العمل الدوري الاحتياطي: كل 24 ساعة، أول تشغيل بعد ساعة الصباح بساعة. */
    fun scheduleBackupWork(context: Context) {
        val appContext = context.applicationContext
        val hour = HadithPreferences(appContext).morningHour()
        val now = System.currentTimeMillis()
        val backupHour = (hour + BACKUP_HOUR_OFFSET) % 24
        val initialDelay = NightDates.nextAtHourMillis(now, backupHour) - now
        val request = PeriodicWorkRequestBuilder<HadithWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        Log.d(TAG, "Hadith backup work scheduled (first run in ${initialDelay / 60_000} min)")
    }

    fun cancelBackupWork(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        Log.d(TAG, "Hadith backup work cancelled")
    }

    /** منبه الصباح الدقيق: دقيق عند توفر الإذن، وإلا غير دقيق مع لوغ صادق. */
    fun scheduleAlarm(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: run {
                Log.w(TAG, "Hadith alarm not scheduled: AlarmManager is null")
                return
            }
        val hour = HadithPreferences(appContext).morningHour()
        val triggerAt = NightDates.nextAtHourMillis(nowMillis, hour)
        val pendingIntent = morningPendingIntent(appContext)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent
            )
        } else {
            Log.w(TAG, "Hadith alarm scheduled inexact: exact-alarm permission missing")
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent
            )
        }
        Log.d(TAG, "Hadith alarm scheduled for hour $hour")
    }

    fun cancelAlarm(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return
        alarmManager.cancel(morningPendingIntent(appContext))
        Log.d(TAG, "Hadith alarm cancelled")
    }

    fun cancelAll(context: Context) {
        cancelAlarm(context)
        cancelBackupWork(context)
    }

    private fun morningPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, HadithAlarmReceiver::class.java).apply {
            action = ACTION_HADITH_MORNING
        }
        return PendingIntent.getBroadcast(
            context,
            HADITH_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private const val TAG = "HadithScheduler"
}
