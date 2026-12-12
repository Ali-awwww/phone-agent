package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import com.example.di.AppContainer
import com.example.security.AppLockAuthenticator
import com.example.security.AppLockPolicy
import com.example.security.AppLockSession
import com.example.security.AppLockStore
import com.example.security.configureAppCheck
import com.example.ui.screens.AppLockScreen
import com.ali.theme.AliScreen
import com.ali.theme.AliSplash
import com.ali.theme.AliTheme
import com.ali.theme.rememberAliThemeController
import com.example.ui.navigation.PhoneAgentApp

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: AppContainer

    // قفل اختياري (1.0.62): حالة عرض شاشة القفل وعدّاد طلبات
    // التحقق التلقائية وآخر خطأ. الفتح لا يحدث إلا بنجاح
    // تحقق؛ onStart قد يُقفل ولا يفتح أبدًا (العودة من شاشة
    // رمز الجهاز نفسها تمرّ به قبل وصول نتيجة التحقق).
    private val appLocked = mutableStateOf(false)
    private val lockPromptRequests = mutableStateOf(0)
    private val lockErrorAr = mutableStateOf<String?>(null)
    private var lockAuthInFlight = false

    private fun appLockEnabled(): Boolean =
        AppLockStore(this).isEnabled()

    private fun refreshAppLock() {
        val shouldLock = AppLockPolicy.requiresUnlock(
            enabled = appLockEnabled(),
            sdkInt = android.os.Build.VERSION.SDK_INT,
            unlockedInThisProcess = AppLockSession.unlockedAtMs != null,
            backgroundedAtMs = AppLockSession.backgroundedAtMs,
            nowMs = System.currentTimeMillis()
        )
        if (shouldLock && !appLocked.value) {
            appLocked.value = true
            lockErrorAr.value = null
        }
        // طلب تحقق تلقائي مرة عند كل ظهور لشاشة القفل، لا
        // أثناء تحقق جارٍ (شاشة الرمز فوقنا).
        if (appLocked.value && !lockAuthInFlight) {
            lockPromptRequests.value += 1
        }
    }

    private fun requestAppUnlock() {
        if (!appLocked.value || lockAuthInFlight) return
        lockAuthInFlight = true
        AppLockAuthenticator.authenticate(
            activity = this,
            titleAr = "فتح Agent ai",
            subtitleAr = "بصمتك أو رمز جهازك",
            onSuccess = {
                lockAuthInFlight = false
                AppLockSession.markUnlocked(System.currentTimeMillis())
                lockErrorAr.value = null
                appLocked.value = false
            },
            onError = { _, messageAr ->
                lockAuthInFlight = false
                // تبقى شاشة القفل مع رسالة وزر إعادة محاولة —
                // بلا حلقة طلبات تلقائية بعد فشل/إلغاء.
                lockErrorAr.value = messageAr
            }
        )
    }

    override fun onStart() {
        super.onStart()
        refreshAppLock()
    }

    override fun onStop() {
        super.onStop()
        // غياب الواجهة المفتوحة يبدأ عدّ مهلة إعادة القفل.
        // إن كانت مقفلة أصلًا (أو شاشة الرمز فوقنا) لا نحدّث
        // الوقت حتى لا تُمدَّد المهلة من داخل القفل نفسه.
        if (!appLocked.value && appLockEnabled()) {
            AppLockSession.markBackgrounded(System.currentTimeMillis())
        }
    }

    companion object {
        /** v1.0.29 (33): يُضبط عندما يفتح التطبيق من إشعار كلمة التنبيه. */
        const val EXTRA_WAKE_WORD = "com.example.phoneagent.EXTRA_WAKE_WORD"

        /** 1.1.0: معالج التعطل يُثبَّت مرة واحدة في العملية. */
        @Volatile
        private var crashHandlerInstalled = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val processStartMs = android.os.SystemClock.elapsedRealtime()
        super.onCreate(savedInstanceState)
        // معالج تعطل: يسجّل محليًا (صنف الخطأ ومواضع الكود
        // فقط، اختياري من «صحة الوكيل») ثم يفوّض الأصلي —
        // لا يبتلع التعطل أبدًا. 1.1.0: يُثبَّت مرة واحدة في
        // العملية؛ إعادة إنشاء النشاط كانت تكدّس معالجات
        // فتسجّل العطل نفسه مرات.
        if (!crashHandlerInstalled) {
            crashHandlerInstalled = true
            val appContext = applicationContext
            val previousHandler =
                Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching {
                    com.example.diagnostics.DiagnosticsStore(appContext)
                        .recordCrash(error)
                }
                previousHandler?.uncaughtException(thread, error)
            }
        }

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

        // قياس إقلاع بارد صادق: من بدء onCreate حتى أول إطار مرسوم،
        // يُحفظ محليًا ويُعرض وسيطه في التشخيص. reportFullyDrawn
        // يعلن الجاهزية لأدوات قياس أندرويد القياسية.
        window.decorView.post {
            runCatching {
                com.example.diagnostics.DiagnosticsStore(this).recordStartup(
                    android.os.SystemClock.elapsedRealtime() - processStartMs
                )
            }
            runCatching { reportFullyDrawn() }
        }

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                // نظام ثيمات علي: متحكم الثيم (تبديل حي + معاينة قبل
                // التثبيت + التقاط أمر الثيم من تطبيق الثيمات) يغلّف
                // الواجهة كلها؛ AliScreen ترسم خلفية هوية الثيم تحت
                // أشرطة النظام وتبقي المحتوى داخل منطقة آمنة.
                val themeController = rememberAliThemeController()
                AliTheme(theme = themeController.effectiveTheme) {
                    AliScreen {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // الواجهة تبقى مركّبة تحت القفل حتى لا
                            // تنقطع مهمة جارية؛ أثناء القفل تُحجب
                            // دلاليًا عن قارئات الشاشة أيضًا.
                            Box(
                                modifier = Modifier.fillMaxSize().then(
                                    if (appLocked.value) {
                                        Modifier.clearAndSetSemantics { }
                                    } else {
                                        Modifier
                                    }
                                )
                            ) {
                                PhoneAgentApp(
                                    appContainer = appContainer,
                                    applicationContext = applicationContext,
                                    themeController = themeController
                                )
                            }
                            // سبلاش داخل التطبيق بهوية الثيم المثبّت
                            // (خلفية الإقلاع الثابتة من النظام لا تتغير
                            // بالثيم) — اللمس يتخطاه فورًا. لا يظهر
                            // فوق شاشة القفل.
                            var showSplash by rememberSaveable { mutableStateOf(true) }
                            if (showSplash && !appLocked.value) {
                                AliSplash(
                                    appName = "Agent ai",
                                    onFinished = { showSplash = false },
                                    durationMs = 500,
                                )
                            }
                            if (appLocked.value) {
                                AppLockScreen(
                                    promptRequestCount =
                                        lockPromptRequests.value,
                                    errorAr = lockErrorAr.value,
                                    onUnlockRequest = ::requestAppUnlock
                                )
                            }
                        }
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
        // ودجت/اختصار أيقونة: وجهة دخول محددة تستهلكها الواجهة مرة
        // واحدة (صوتي/لعب/ثيمات/أمر سريع) — تعمل باردًا ودافئًا.
        com.example.system.EntryDestination.fromExtra(
            intent.getStringExtra(
                com.example.system.EntryDestination.EXTRA_ENTRY_DESTINATION
            )
        )?.let { appContainer.pendingEntryDestination.value = it }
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
