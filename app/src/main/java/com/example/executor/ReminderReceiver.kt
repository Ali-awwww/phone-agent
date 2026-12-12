package com.example.executor

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "تذكير من Agent ai"
        val message = intent.getStringExtra(EXTRA_MESSAGE) ?: "حان موعد التذكير الذي طلبته."
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, System.currentTimeMillis().toInt())
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)

        ensureReminderChannel(context)

        // 1.1.7: المتكرر يتقدّم لوقوعه التالي ويُجدول مهما كان
        // مصير الإشعار (حتى محجوبًا) فلا يعلق فائتًا. التقدّم
        // آمن التكرار: استحقاق مستقبلي = لا فعل.
        if (taskId > 0) {
            val pending = goAsync()
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ReminderPolicyManager.advanceRecurringTask(appContext, taskId)
                } catch (_: Exception) {
                    // فحص الفائت/الإقلاع يعيدان التقدّم لاحقًا.
                } finally {
                    pending.finish()
                }
            }
        }

        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

        if (!canNotify) {
            // 1.1.5: حجب صريح في السجل بدل اختفاء صامت.
            ScheduledRunLogStore(context).record(
                title, ScheduledRunOutcome.BLOCKED_NO_PERMISSION
            )
            return
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
        ScheduledRunLogStore(context).record(title, ScheduledRunOutcome.FIRED)
    }

    companion object {
        const val CHANNEL_ID = "phone_agent_reminders"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        /** 1.1.7: صف المهمة في Room لتقدّم المتكرر بعد الإطلاق. */
        const val EXTRA_TASK_ID = "extra_task_id"

        fun ensureReminderChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val existing = manager.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.notification_channel_reminders_name),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = context.getString(R.string.notification_channel_reminders_desc)
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}
