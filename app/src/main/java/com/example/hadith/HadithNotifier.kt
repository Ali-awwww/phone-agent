package com.example.hadith

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * وكيل الهاتف v1.0.29 (36): ناشر إشعار حديث اليوم — المسار الوحيد
 * للنشر، يستعمله منبه الصباح وعامل WorkManager الاحتياطي معاً
 * (لا منطق نشر مكرراً).
 *
 * الإشعار: قناة IMPORTANCE_HIGH خاصة به، عنوانه «حديث اليوم —
 * صحيح البخاري»، ونصه الاستشهاد أولاً ثم النص العربي الكامل كما
 * في الملف (BigTextStyle — بلا اختصار، بلا إعادة صياغة). النقر
 * عليه يفتح الحديث كاملاً في التطبيق مع استشهاده (EXTRA_SHOW_HADITH).
 *
 * يعيد false دون نشر عند غياب إذن الإشعارات — والمستدعي يسجّل
 * ذلك في سجل آخر إشعار بدل الصمت (خلافاً لـ ReminderReceiver).
 */
object HadithNotifier {

    const val CHANNEL_ID = "phone_agent_hadith"

    /** يُضبط في Intent فتح التطبيق من الإشعار — يعرض حوار حديث اليوم. */
    const val EXTRA_SHOW_HADITH = "com.example.phoneagent.EXTRA_SHOW_HADITH"

    /** يتحقق من إذن الإشعارات (مطلوب في أندرويد 13+). */
    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    /**
     * ينشر حديث اليوم. يعيد true إن نُشر، false إن تعذّر (بلا إذن).
     * لا يرمي استثناءً أبداً — الفشل يُبلَّغ بالقيمة المرجَعة فقط.
     */
    // canNotify يفحص POST_NOTIFICATIONS قبل النشر أدناه.
    @android.annotation.SuppressLint("MissingPermission")
    fun publish(context: Context, hadith: HadithOfDay): Boolean {
        ensureChannel(context)
        if (!canNotify(context)) return false
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SHOW_HADITH, true)
        }
        val notificationId = notificationIdForToday()
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("حديث اليوم — ${hadith.book.titleAr}")
            .setContentText(hadith.citationAr())
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${hadith.citationAr()}\n\n${hadith.arabic}")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Hadith notification failed", e)
            false
        }
    }

    /** رقم الإشعار: واحد لكل يوم (UTC) — فيبقى إشعار اليوم واحداً ولا يتضاعف. */
    fun notificationIdForToday(): Int =
        (System.currentTimeMillis() / 86_400_000L).toInt()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_hadith_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_hadith_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private const val TAG = "HadithNotifier"
}
