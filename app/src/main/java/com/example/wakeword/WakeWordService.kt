// Wake-word foreground service — v1.0.29 (item 33).
//
// AlwaysOnHotwordDetector was removed in API 31, so the ONLY path for
// third-party wake-word detection is a foreground service holding the
// microphone + a software detector. That means:
//  - a permanent foreground-service notification (Android requires it),
//  - RECORD_AUDIO + FOREGROUND_SERVICE_MICROPHONE,
//  - XOS may still kill the service (restarts are counted in
//    WakeWordPreferences so QA can see it).
//
// The service NEVER starts the detector when the model is missing —
// it stays in NO_MODEL and stops itself, so it never holds the mic
// for a detector that cannot detect. On a real wake it posts a
// notification that opens the app and starts voice input (via
// AppContainer.pendingWakeRequest, consumed by CommandsScreen).
package com.example.wakeword

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import java.io.File

class WakeWordService : Service() {

    companion object {
        const val ACTION_START = "com.example.phoneagent.wakeword.START"
        const val ACTION_STOP = "com.example.phoneagent.wakeword.STOP"
        const val CHANNEL_ID = "wake_word_channel"
        const val NOTIFICATION_ID = 4001
        const val WAKE_NOTIFICATION_ID = 4002

        fun start(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }

        /** بدء الاستماع الجاري لقياس البطارية، أو null واقف. */
        @Volatile
        var listeningSinceMs: Long? = null
            private set
    }

    private lateinit var preferences: WakeWordPreferences
    private var detector: WakeWordDetector? = null

    /** جلسة استماع حقيقية جارية (كاشف بدأ فعلًا). */
    private var sessionActive = false

    override fun onCreate() {
        super.onCreate()
        preferences = WakeWordPreferences(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                preferences.setEnabled(false)
                stopDetector()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startForegroundCompat()
                if (!preferences.isEnabled()) {
                    // Toggle was switched off while the service was starting.
                    stopSelf()
                    return START_NOT_STICKY
                }
                startDetector()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopDetector()
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val notification = buildForegroundNotification()
        // FOREGROUND_SERVICE_TYPE_MICROPHONE أُضيف في API 30؛ قبلها الصيغة القديمة.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            @Suppress("DEPRECATION")
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startDetector() {
        // بوابة إذن الميكروفون هنا: الكاشف بلا Context ولا يفحص،
        // وبدون الإذن يفشل AudioRecord بصمت/استثناء داخل الخيط.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return
        }
        // إعادة بدء (تغيير حساسية مثلًا) تُغلق الكاشف القديم
        // أولًا: قبل 1.1.20 كان بدء ثانٍ يترك كاشفًا قديمًا
        // يمسك الميكروفون ويستهلك بلا مرجع يوقفه.
        stopDetector()
        val modelsDir = File(filesDir, "wakeword")
        val d = OpenWakeWordDetector(
            modelsDir,
            scoreThreshold = preferences.sensitivity().threshold
        )
        detector = d
        val started = d.start { onWakeDetected() }
        if (!started) {
            // NO_MODEL (or mic error): do NOT hold the microphone for a
            // detector that cannot detect. The UI shows the state.
            detector = null
            stopSelf()
            return
        }
        sessionActive = true
        listeningSinceMs = System.currentTimeMillis()
        preferences.recordStarted()
    }

    private fun stopDetector() {
        detector?.stop()
        detector = null
        if (!sessionActive) return
        sessionActive = false
        val since = listeningSinceMs
        listeningSinceMs = null
        if (since != null) {
            com.example.system.BatteryRuntimeStore(this)
                .recordCompleted(
                    com.example.system.BatterySource.WAKE_LISTENING,
                    since,
                    System.currentTimeMillis()
                )
        }
        preferences.recordStopped()
    }

    private fun onWakeDetected() {
        preferences.recordWakeDetected()
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_WAKE_WORD, true)
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("سمعت «يا وكيل»")
            .setContentText("اضغط للتحدث إلى الوكيل")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(WAKE_NOTIFICATION_ID, notification)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "كلمة التنبيه",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إشعار دائم أثناء الاستماع لكلمة «يا وكيل»"
        }
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    private fun buildForegroundNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // إيقاف بلمسة واحدة من الإشعار نفسه (1.1.15) — لا حاجة
        // لفتح التطبيق، والإشعار الدائم هو مؤشر الاستماع المرئي.
        val stopIntent = Intent(this, WakeWordService::class.java)
            .setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("الوكيل يستمع لكلمة «يا وكيل»")
            .setContentText(
                "الكشف على جهازك فقط بلا ويدجت — لا يُرسَل أي صوت " +
                    "إلى أي خادم. الاستماع الدائم يستهلك بطارية."
            )
            .setContentIntent(pending)
            .addAction(
                android.R.drawable.ic_media_pause,
                "إيقاف الاستماع",
                stopPending
            )
            .setOngoing(true)
            .build()
    }
}
