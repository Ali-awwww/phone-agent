package com.example.hadith

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.night.NightDates
import java.util.Calendar

/**
 * وكيل الهاتف v1.0.29 (36): عامل حديث اليوم الاحتياطي (WorkManager).
 *
 * الطبقة الثانية بعد منبه الصباح الدقيق: يعمل بعد ساعة الصباح
 * بساعة، وينشر فقط إن لم ينشر المنبه اليوم (يتحقق من سجل آخر
 * إشعار أولاً). قبل ساعة الصباح لا يفعل شيئاً — المنبه الدقيق
 * يملك الوقت.
 *
 * يعيد دائماً Result.success() — حتى عند الفشل: الفشل يُسجَّل
 * بصدق في سجل آخر إشعار (يظهر في التطبيق)، وإعادة المحاولة
 * التلقائية من WorkManager قد تعمل في وقت عشوائي من النهار.
 * العمل الدوري التالي (24 ساعة) هو إعادة المحاولة الصحيحة.
 * (النمط نفسه في NightWorker.)
 */
class HadithWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val prefs = HadithPreferences(context)
        if (!prefs.isEnabled()) {
            Log.d(TAG, "HadithWorker: disabled, skipping")
            return Result.success()
        }
        val now = System.currentTimeMillis()
        val todayStart = NightDates.startOfDayMillis(now)
        // المنبه نشر اليوم أصلاً — لا نشر مكرر.
        if (prefs.lastStatusDateStartMillis() == todayStart &&
            prefs.lastStatus() == HadithDeliveryStatus.DELIVERED
        ) {
            return Result.success()
        }
        // قبل ساعة الصباح: المنبه الدقيق لم يحن بعد.
        val morningToday = Calendar.getInstance().apply {
            timeInMillis = todayStart
            set(Calendar.HOUR_OF_DAY, prefs.morningHour())
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        if (now < morningToday) {
            Log.d(TAG, "HadithWorker: before morning hour, skipping")
            return Result.success()
        }
        try {
            val hadith = prefs.preparedFor(todayStart)
                ?: HadithScheduler.prepareForDate(context, todayStart)
            if (hadith == null) {
                prefs.recordMissed(
                    todayStart,
                    now,
                    HadithDeliveryStatus.MISSED_NO_HADITH,
                    "تعذّر تحميل الحديث من الملف"
                )
                return Result.success()
            }
            if (!HadithNotifier.canNotify(context)) {
                prefs.recordMissed(
                    todayStart,
                    now,
                    HadithDeliveryStatus.MISSED_NO_PERMISSION,
                    "إذن الإشعارات غير ممنوح"
                )
                return Result.success()
            }
            if (HadithNotifier.publish(context, hadith)) {
                prefs.recordDelivered(todayStart, now)
                Log.d(TAG, "Hadith delivered by backup worker: ${hadith.ref().key()}")
            } else {
                prefs.recordMissed(
                    todayStart,
                    now,
                    HadithDeliveryStatus.MISSED_NO_PERMISSION,
                    "تعذّر النشر — تحقق من إذن الإشعارات"
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "HadithWorker failed", e)
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "HadithWorker"
    }
}
