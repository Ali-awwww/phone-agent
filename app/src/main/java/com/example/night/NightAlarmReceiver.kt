package com.example.night

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * وكيل الهاتف v1.0.22 — الدفعة 2: مستقبِل منبه 03:00 الليلي (فحص N1).
 *
 * يطلقه منبه دقيق واحد (NightScheduler) — لا WorkManager هنا، لأن
 * Doze يؤجل العمل الدوري ساعات، والتذكير الفائت حساس للوقت.
 *
 * عند الإطلاق: إن كان الوكيل الليلي مفعّلاً يعيد جدولة التذكيرات عبر
 * المنفّذ المشترك نفسه المستخدم بعد الإقلاع (NightRescheduleRunner)،
 * ثم يعيد جدولة المنبه لليوم التالي (المنبه ذاتي التجدد: إطلاق واحد
 * → جدولة اليوم التالي). إن كان متوقفاً لا يفعل شيئاً ولا يعيد الجدولة.
 *
 * بلا إشعار ليلي وبلا صوت/اهتزاز: النتيجة تظهر في سجل «آخر تشغيل»
 * صباحاً فقط. يُسجَّل في الـ Manifest (exported=false، بلا intent-filter
 * — يُطلق عبر PendingIntent صريح فقط).
 */
class NightAlarmReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NightScheduler.ACTION_NIGHT_03_CHECK) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        scope.launch {
            try {
                if (!NightPreferences(appContext).isNightAgentEnabled()) {
                    Log.d(TAG, "Night 03:00 check skipped — night agent disabled")
                    return@launch
                }
                NightRescheduleRunner.run(appContext, NightRunLog.RUN_KIND_NIGHT_03)
                // المنبه ذاتي التجدد: جدولة الغد فور إنجاز فحص اليوم.
                NightScheduler.schedule03Check(appContext)
            } catch (e: Exception) {
                Log.w(TAG, "Night 03:00 check failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "NightAlarmReceiver"
    }
}
