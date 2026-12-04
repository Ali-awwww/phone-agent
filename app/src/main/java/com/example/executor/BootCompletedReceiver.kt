package com.example.executor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.hadith.HadithPreferences
import com.example.hadith.HadithScheduler
import com.example.night.NightPreferences
import com.example.night.NightRescheduleRunner
import com.example.night.NightScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * وكيل الهاتف v1.0.22 — الدفعة 2 (الوكيل الليلي): إعادة الجدولة بعد الإقلاع.
 *
 * v1.0.22: المنطق كله انتقل إلى [NightRescheduleRunner] المشترك (يستخدمه
 * فحص 03:00 الليلي أيضاً — تنفيذ واحد لا نسختين). هذا المستقبِل يطلقه
 * فقط، ثم يعيد تأكيد جدولة العمل الليلي (المنبهات والعمل الدوري لا
 * تنجو من إعادة التشغيل) إن كان الوكيل الليلي مفعّلاً.
 *
 * ما بقي من v1.0.21: الفائت لا يُسقط أبداً (يُطلق بعد الإقلاع بدقيقة
 * بعنوان «تذكير فائت: …» ويُعلَّم فائتاً)، وكل تشغيل يُسجَّل في
 * NightRunLogStore، ورمز الطلب المخزن أولاً (O6).
 *
 * لا تغيير في الـ Manifest (المستقبِل والإذن موجودان)، ولا ترقية DB هنا
 * (DB v7 في PhoneAgentDatabase.kt).
 */
class BootCompletedReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            val appContext = context.applicationContext
            val pendingResult = goAsync()
            scope.launch {
                try {
                    NightRescheduleRunner.run(appContext)
                    // المنبه الدقيق والعمل الدوري لا ينجوان من إعادة التشغيل —
                    // أعد تأكيدهما إن كان الوكيل الليلي مفعّلاً (عديم الأثر
                    // إن كانا مجدولين أصلاً).
                    if (NightPreferences(appContext).isNightAgentEnabled()) {
                        NightScheduler.ensureScheduled(appContext)
                    }
                    // v1.0.29 (36): منبه حديث اليوم لا ينجو من إعادة
                    // التشغيل أيضاً — أعد تأكيده إن كان مفعّلاً (عديم
                    // الأثر إن كان مجدولاً أصلاً). بلا تشغيل تلقائي
                    // أو باستثناء من البطارية قد لا يصل بث الإقلاع
                    // أصلاً — وهذا من أوضاع الفشل السبعة المُوثَّقة.
                    if (HadithPreferences(appContext).isEnabled()) {
                        HadithScheduler.ensureScheduled(appContext)
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Boot completed handling failed", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        private const val TAG = "BootCompletedReceiver"
    }
}
