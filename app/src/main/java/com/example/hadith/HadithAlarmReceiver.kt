package com.example.hadith

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.night.NightDates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * وكيل الهاتف v1.0.29 (36): مستقبِل منبه حديث اليوم الصباحي.
 *
 * يُطلق عبر PendingIntent صريح فقط من منبه دقيق واحد
 * (HadithScheduler) — لا WorkManager هنا، لأن Doze يؤجل العمل
 * الدوري ساعات، ووقت الصباح حساس.
 *
 * عند الإطلاق: ينشر الحديث المجهَّز لليوم (نص محفوظ في
 * HadithPreferences — لا قراءة لملف 8MB هنا)، ويسجّل النتيجة
 * في سجل آخر إشعار (وصل / تعذّر + السبب — الفشل لا يمرّ بصمت)،
 * ثم يجهّز حديث الغد ليلاً، ثم يعيد جدولة المنبه لليوم التالي
 * (المنبه ذاتي التجدد: إطلاق واحد → جدولة اليوم التالي). وإن لم
 * يكن هناك حديث مجهَّز (أول تثبيت مثلاً) يجهّزه هنا في نطاق
 * goAsync، وإن تعذّر يسجّل «تعذّر» بصدق في السجل.
 *
 * يستمع أيضاً لتغيّر حالة إذن المنبه الدقيق
 * (ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED — عبر
 * intent-filter في الـ Manifest): عند منح الإذن أو سحبه يعيد
 * تأكيد جدولة المنبه، فيصبح دقيقاً عند المنح. سحب الإذن يُسقط
 * المنبهات المعلّقة من النظام، فإعادة الجدولة هنا هي ما يعيدها
 * (غير دقيقة حينها، مع لوغ صادق).
 *
 * يُسجَّل في الـ Manifest (exported=false؛ intent-filter واحد
 * فقط لبثّ حالة الإذن — فعل الصباح يأتي عبر PendingIntent صريح).
 */
class HadithAlarmReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        when (intent.action) {
            HadithScheduler.ACTION_HADITH_MORNING -> {
                val pendingResult = goAsync()
                scope.launch {
                    try {
                        runMorning(appContext)
                    } catch (e: Exception) {
                        Log.w(TAG, "Hadith morning run failed", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                if (HadithPreferences(appContext).isEnabled()) {
                    HadithScheduler.ensureScheduled(appContext)
                    Log.d(TAG, "Exact-alarm permission state changed — rescheduled")
                }
            }
        }
    }

    private suspend fun runMorning(context: Context) {
        val prefs = HadithPreferences(context)
        val now = System.currentTimeMillis()
        val todayStart = NightDates.startOfDayMillis(now)
        try {
            if (!prefs.isEnabled()) {
                Log.d(TAG, "Hadith morning skipped — disabled")
                return
            }
            val hadith = prefs.preparedFor(todayStart)
                ?: HadithScheduler.prepareForDate(context, todayStart)
            if (hadith == null) {
                prefs.recordMissed(
                    todayStart,
                    now,
                    HadithDeliveryStatus.MISSED_NO_HADITH,
                    "تعذّر تحميل الحديث من الملف"
                )
                Log.w(TAG, "Hadith morning missed — no hadith loaded")
                return
            }
            if (!HadithNotifier.canNotify(context)) {
                prefs.recordMissed(
                    todayStart,
                    now,
                    HadithDeliveryStatus.MISSED_NO_PERMISSION,
                    "إذن الإشعارات غير ممنوح"
                )
                Log.w(TAG, "Hadith morning missed — POST_NOTIFICATIONS denied")
                return
            }
            if (HadithNotifier.publish(context, hadith)) {
                prefs.recordDelivered(todayStart, now)
                Log.d(TAG, "Hadith delivered: ${hadith.ref().key()}")
            } else {
                prefs.recordMissed(
                    todayStart,
                    now,
                    HadithDeliveryStatus.MISSED_NO_PERMISSION,
                    "تعذّر النشر — تحقق من إذن الإشعارات"
                )
            }
            // جهّز حديث الغد الليلة (لا قراءة 8MB عند إطلاق الغد).
            HadithScheduler.prepareForDate(
                context,
                NightDates.startOfDayMillis(now + 86_400_000L)
            )
        } finally {
            // المنبه ذاتي التجدد: جدولة الغد فور إنجاز اليوم — حتى عند الفشل.
            if (prefs.isEnabled()) {
                HadithScheduler.scheduleAlarm(context)
            }
        }
    }

    companion object {
        private const val TAG = "HadithAlarmReceiver"
    }
}
