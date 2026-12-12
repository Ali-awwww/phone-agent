package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Slice 3 — foreground service held only while a plan executes, so
 * the system does not kill the process mid-task when the user is in
 * another app. The service itself does no work: execution stays in
 * the ViewModel; this only raises process importance and shows a
 * persistent, honest notification («الوكيل ينفّذ: …»). Started and
 * stopped by CommandsViewModel around plan execution.
 */
class TaskExecutionService : Service() {

    private val idleHandler =
        android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * حارس خمول معلن (1.1.20): خدمة تنفيذ بلا أي نشاط
     * تقدم نصف ساعة علقة لا عمل، فتُوقَف الخدمة ويُعلَن
     * ذلك بإشعار وسجل — لا إيقاف صامت. التنفيذ نفسه في
     * الـ ViewModel ولا يُلغى من هنا.
     */
    private val idleCheck = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (!isRunning) return
            if (com.example.system.BatteryRuntimePolicy
                    .shouldStopIdleTaskService(lastActivityMs, now)
            ) {
                android.util.Log.w(
                    "TaskExecutionService",
                    "Idle stop: no progress activity for " +
                        "${now - lastActivityMs}ms"
                )
                notifyIdleStop()
                stop(applicationContext)
                return
            }
            idleHandler.postDelayed(this, IDLE_CHECK_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        idleHandler.removeCallbacks(idleCheck)
        super.onDestroy()
    }

    private fun notifyIdleStop() {
        ensureChannel()
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this, NOTIFICATION_ID + 2, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("أوقفت خدمة التنفيذ")
            .setContentText(
                "لا تقدم منذ نصف ساعة فأوقفت الخدمة الأمامية " +
                    "توفيرًا للبطارية — افتح الوكيل لترى حالة المهمة."
            )
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        getSystemService(NotificationManager::class.java)
            ?.notify(NOTIFICATION_ID + 2, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_USER_STOP) {
            // إيقاف علي من الإشعار: يمر بمسار الإلغاء نفسه في
            // الـ ViewModel (cancelCurrentTask) لا إيقاف شكلي —
            // وهو بدوره يوقف هذه الخدمة في finally. إن غاب الرد
            // (عملية أُعيدت) نوقف الخدمة على الأقل بصدق.
            val callback = onStopRequested
            if (callback != null) {
                callback()
            } else {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: "الوكيل ينفّذ مهمة"
        ensureChannel()
        idleHandler.removeCallbacks(idleCheck)
        idleHandler.postDelayed(idleCheck, IDLE_CHECK_MS)
        val notification = buildNotification(title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(title: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this, NOTIFICATION_ID, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, TaskExecutionService::class.java)
            .setAction(ACTION_USER_STOP)
        val stopPending = PendingIntent.getService(
            this, NOTIFICATION_ID + 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Agent ai يعمل")
            .setContentText(title)
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                R.drawable.ic_shortcut_command,
                getString(R.string.notification_stop),
                stopPending
            )
            .build()
    }

    private fun ensureChannel() {
        // NotificationChannel من API 26؛ قبلها لا قنوات أصلًا.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "تنفيذ المهام",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "يظهر أثناء تنفيذ الوكيل لمهمة" }
            )
        }
    }

    companion object {
        private const val CHANNEL_ID = "task_execution_channel"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_START = "com.example.phoneagent.task.START"
        private const val ACTION_STOP = "com.example.phoneagent.task.STOP"
        private const val ACTION_USER_STOP = "com.example.phoneagent.task.USER_STOP"
        private const val EXTRA_TITLE = "title"

        /**
         * رد إيقاف علي من الإشعار — يسجّله CommandsViewModel
         * (cancelCurrentTask) ويمسحه عند زواله.
         */
        @Volatile
        var onStopRequested: (() -> Unit)? = null

        @Volatile
        private var isRunning = false

        @Volatile
        private var lastUpdateMs = 0L

        @Volatile
        private var lastUpdateText: String? = null

        /** آخر نشاط تقدم فعلي (لا آخر نشر إشعار مخنوق). */
        @Volatile
        private var lastActivityMs = 0L

        /** بدء الفترة الجارية لقياس البطارية، أو null واقفة. */
        @Volatile
        var runningSinceMs: Long? = null
            private set

        private const val IDLE_CHECK_MS = 60_000L

        fun start(context: Context, titleAr: String) {
            val now = System.currentTimeMillis()
            if (!isRunning) runningSinceMs = now
            isRunning = true
            lastUpdateMs = now
            lastActivityMs = now
            lastUpdateText = titleAr
            runCatching {
                val intent = Intent(context, TaskExecutionService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_TITLE, titleAr)
                ContextCompat.startForegroundService(context, intent)
            }
            com.example.widget.AgentWidgetProvider.refresh(context)
        }

        /** نص الخطوة الحالية في الإشعار — مخنوق المعدل، ولا يبدأ خدمة واقفة. */
        fun update(context: Context, titleAr: String) {
            if (!isRunning) return
            val now = System.currentTimeMillis()
            lastActivityMs = now
            if (!com.example.system.NotificationUpdateThrottle.shouldUpdate(
                    lastUpdateMs, now, lastUpdateText, titleAr
                )
            ) return
            lastUpdateMs = now
            lastUpdateText = titleAr
            runCatching {
                val intent = Intent(context, TaskExecutionService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_TITLE, titleAr)
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val since = runningSinceMs
            if (since != null) {
                com.example.system.BatteryRuntimeStore(context)
                    .recordCompleted(
                        com.example.system.BatterySource.TASK_SERVICE,
                        since,
                        System.currentTimeMillis()
                    )
            }
            runningSinceMs = null
            isRunning = false
            lastUpdateText = null
            runCatching {
                val intent = Intent(context, TaskExecutionService::class.java)
                    .setAction(ACTION_STOP)
                context.startService(intent)
            }
            com.example.widget.AgentWidgetProvider.refresh(context)
        }
    }
}
