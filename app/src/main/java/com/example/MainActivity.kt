package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.di.AppContainer
import com.example.security.configureAppCheck
import com.example.ui.navigation.PhoneAgentApp
import com.example.ui.theme.PhoneAgentTheme

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: AppContainer

    companion object {
        /** v1.0.29 (33): يُضبط عندما يفتح التطبيق من إشعار كلمة التنبيه. */
        const val EXTRA_WAKE_WORD = "com.example.phoneagent.EXTRA_WAKE_WORD"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // تهيئة App Check أولاً مع تمرير Intent الإطلاق قبل واجهة Compose أو ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            // السمة داكنة: أشرطة نظام داكنة بأيقونات فاتحة
            statusBarStyle = SystemBarStyle.dark(
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.dark(
                android.graphics.Color.TRANSPARENT
            )
        )
        appContainer = AppContainer(applicationContext)
        // v1.0.29 (146): طلب وارد (رابط عميق / مشاركة نص / إجراء صريح)
        // يُحلَّل ويُخزَّن — تبويب المحادثة يستهلكه مرة واحدة.
        handleInboundIntent(intent)

        // فحص عند بدء التشغيل البارد لكشف ما إذا كانت خدمة إمكانية الوصول متوقفة بعد التحديث
        if (!com.example.permissions.PermissionHelper.isAccessibilityEnabled(this)) {
            android.util.Log.w("MainActivity", "خدمة إمكانية الوصول متوقفة عند الإطلاق البارد — سيتم عرض رابط التفعيل المباشر بنقرة واحدة")
        }

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                PhoneAgentTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        PhoneAgentApp(
                            appContainer = appContainer,
                            applicationContext = applicationContext
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // v1.0.29 (146) — جولة الإصلاح (REVIEW §A بند 5): البيان
        // لا يعلن أي launchMode لـ MainActivity، فلا «singleTop
        // ضمني» هنا — الإطلاق الجديد يمرّ بـ onCreate ←
        // handleInboundIntent. onNewIntent لا يصله إلا إن كانت
        // النسخة قيد التشغيل في قمة المهمة أصلاً (مثلاً أُرسل
        // الـ Intent مع FLAG_ACTIVITY_SINGLE_TOP)، فيُخزَّن الطلب
        // الوارد الجديد كما في الإطلاق البارد.
        if (::appContainer.isInitialized) handleInboundIntent(intent)
    }

    /**
     * v1.0.29 (146): تحليل Intent الإطلاق/الوارد إلى طلب وكيل. ليس
     * طلباً → لا شيء (الإطلاق العادي من الأيقونة). الطلب + PendingIntent
     * النتيجة (إن أُرفق) يُخزَّنان في AppContainer لتبويب المحادثة.
     */
    private fun handleInboundIntent(intent: android.content.Intent?) {
        if (intent == null) return
        // v1.0.29 (33): فتح من إشعار كلمة التنبيه — تبويب المحادثة
        // يستهلكه مرة واحدة ويبدأ التقاط الصوت.
        if (intent.getBooleanExtra(EXTRA_WAKE_WORD, false)) {
            appContainer.pendingWakeRequest = true
        }
        // v1.0.29 (36): فتح من إشعار حديث اليوم — تبويب المحادثة
        // يستهلكه مرة واحدة ويعرض حوار حديث اليوم.
        if (intent.getBooleanExtra(
                com.example.hadith.HadithNotifier.EXTRA_SHOW_HADITH, false
            )
        ) {
            appContainer.pendingShowHadith = true
        }
        // v1.0.30: فتح من اختصار شاشة رئيسية لإجراء متعلَّم —
        // PhoneAgentApp تستهلكه مرة واحدة وتشغّل الإجراء.
        val runProcedureId = intent.getLongExtra(
            com.example.teach.LearnedProcedureShortcut.EXTRA_RUN_PROCEDURE_ID, -1L
        )
        if (runProcedureId > 0) {
            appContainer.pendingRunProcedureId = runProcedureId
        }
        val request = com.example.intents.AgentIntents.parse(
            action = intent.action,
            dataUri = intent.dataString,
            sharedText = intent.getStringExtra(android.content.Intent.EXTRA_TEXT)
        )
        if (request is com.example.intents.InboundAgentRequest.None) return
        appContainer.pendingInboundRequest = request
        @Suppress("DEPRECATION")
        appContainer.pendingInboundResultTarget =
            intent.getParcelableExtra(com.example.intents.AgentIntents.EXTRA_RESULT_PENDING_INTENT)
                as? android.app.PendingIntent
    }
}
