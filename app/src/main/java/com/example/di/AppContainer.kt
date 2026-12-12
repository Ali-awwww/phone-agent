package com.example.di

import android.content.Context
import com.example.data.ai.GeminiRepository
import com.example.data.local.ActionLogRepository
import com.example.data.local.PhoneAgentDatabase
import com.example.executor.CommandExecutor
import com.example.files.PhoneFileManager
import com.example.organizer.AppOrganizer
import com.example.policy.AgentPolicy
import com.example.policy.SensitiveActionGate
import com.example.security.FirebaseAppCheckClient
import com.example.security.PrivacyPreferences
import com.example.testloop.TestLoopRunner
import com.example.verifier.ScreenVerifier
import com.example.voice.VoiceAssistantManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database by lazy { PhoneAgentDatabase.getInstance(appContext) }
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // v1.0.29 (146): inbound agent-intent slot. MainActivity stores a
    // parsed request (+ the caller's result PendingIntent, if any) here;
    // the chat tab consumes it once and clears both slots. Plain vars
    // (main thread only: set in onCreate/onNewIntent, read in Compose).
    @Volatile
    var pendingInboundRequest: com.example.intents.InboundAgentRequest? = null
    @Volatile
    var pendingInboundResultTarget: android.app.PendingIntent? = null

    val privacyPreferences by lazy {
        PrivacyPreferences(appContext)
    }

    // 1.0.56: مخزن التجميع اليومي الدائم لاستهلاك النموذج (Room) —
    // يبقى بعد موت العملية، آخر ٣٠ يومًا.
    val modelUsageDailyStore by lazy {
        com.example.data.local.ModelUsageDailyStore(database.modelUsageDailyDao())
    }

    // 1.0.98 خطة القمة ٤: أزمنة مراحل الخطوة (أرقام محلية فقط)
    // لملخص سرعة في الاستهلاك — القياس في CommandsViewModel
    // بمخزنه على ملف التفضيلات نفسه.
    val stepTimingStore by lazy {
        com.example.executor.StepTimingStore(appContext)
    }

    // v1.0.29 (133): ONE session usage counter for the whole app. The
    // ViewModel, the executor and the organizer all count into it (the
    // ViewModel owns the display strings and re-reads them from here on
    // every recordModelRouteUsage call). Since 1.0.56 each recorded
    // call is also forwarded once to the persistent daily store.
    val modelUsageCounter by lazy {
        com.example.data.ai.ModelUsageCounter(
            onRecorded = { purpose, usedFallback, tokens, modelUsed ->
                modelUsageDailyStore.record(purpose, usedFallback, tokens)
                // 1.1.13: نداء أكمله Gemini (اسم نموذجه بلا
                // فاصل «المزوّد · النموذج» الخاص بالاحتياطي،
                // الذي يعدّه موجّهه محاولاتٍ بنفسه) يدخل
                // عدّاد حصته اليومي مرة واحدة — لا عدّ مزدوج.
                if (!modelUsed.contains(" · ")) {
                    providerStore.recordGeminiLogicalCall(
                        System.currentTimeMillis()
                    )
                }
            }
        )
    }

    // v1.0.29 (133): the single callback handed to the executor and the
    // organizer — records one logical model call per metadata received.
    private val onModelRouteUsed: (com.example.data.ai.ModelResponseMetadata<*>) -> Unit =
        { meta ->
            modelUsageCounter.recordCall(
                modelUsed = meta.modelUsed,
                tierLabelAr = meta.tier.labelAr,
                usedFallback = meta.usedFallback,
                purpose = meta.purpose,
                tokens = meta.tokens
            )
        }

    val agentPolicy by lazy {
        AgentPolicy()
    }

    val sensitiveActionGate by lazy {
        SensitiveActionGate(agentPolicy = agentPolicy)
    }

    val networkConnectivityMonitor by lazy {
        com.example.network.NetworkConnectivityMonitor(appContext)
    }

    val queuedCommandDao by lazy {
        database.queuedCommandDao()
    }

    val actionLogRepository by lazy {
        ActionLogRepository(
            dao = database.actionLogDao(),
            privacyPreferences = privacyPreferences,
            taskRunDao = database.taskRunDao()
        )
    }

    /** 1.0.71: مزوّدات مجانية احتياطية بمفاتيح علي المشفرة. */
    val providerStore by lazy {
        com.example.providers.ProviderStore(appContext)
    }

    val providerRouter by lazy {
        com.example.providers.ProviderRouter(providerStore)
    }

    /** 1.0.79: موصّلات MCP خارجية برموز علي المشفرة. */
    val connectorStore by lazy {
        com.example.connectors.ConnectorStore(appContext)
    }

    val geminiRepository by lazy {
        GeminiRepository(
            appCheckClient = FirebaseAppCheckClient(appContext),
            privacyPreferences = privacyPreferences,
            networkTierProvider = { networkConnectivityMonitor.currentTier },
            providerRouter = providerRouter,
            connectorStore = connectorStore,
            // نداءات التحقق/التصنيف بلا بيانات وصفية في النتيجة:
            // تُحسب هنا في نفس عدّاد الجلسة (بقيّة الشريحة 0).
            onModelCall = onModelRouteUsed
        )
    }

    val screenVerifier by lazy {
        ScreenVerifier(
            context = appContext,
            geminiRepository = geminiRepository
        )
    }

    val commandExecutor by lazy {
        CommandExecutor(
            context = appContext,
            actionLogRepository = actionLogRepository,
            geminiRepository = geminiRepository,
            screenVerifier = screenVerifier,
            agentPolicy = agentPolicy,
            sensitiveActionGate = sensitiveActionGate,
            privacyPreferences = privacyPreferences,
            onModelRouteUsed = onModelRouteUsed,
            connectorStore = connectorStore
        )
    }

    val appOrganizer by lazy {
        AppOrganizer(
            context = appContext,
            appOrganizationDao = database.appOrganizationDao(),
            actionLogRepository = actionLogRepository,
            geminiRepository = geminiRepository,
            privacyPreferences = privacyPreferences,
            onModelRouteUsed = onModelRouteUsed
        )
    }

    val phoneFileManager by lazy {
        PhoneFileManager(
            context = appContext,
            actionLogRepository = actionLogRepository,
            agentPolicy = agentPolicy
        )
    }

    val voiceAssistantManager by lazy {
        VoiceAssistantManager(appContext, spokenIdeaTranscriber = voskTranscriber)
    }

    /** v1.0.29 (33 + 144): Vosk — التفريغ المحلي بعد الاستيقاظ فقط. */
    val voskTranscriber by lazy {
        com.example.wakeword.VoskTranscriber(
            modelDir = java.io.File(appContext.filesDir, "vosk/${com.example.wakeword.VoskTranscriber.MODEL_DIR_NAME}")
        )
    }

    /** v1.0.29 (33): تفضيلات كلمة التنبيه + إحصاءات القياس. */
    val wakeWordPreferences by lazy {
        com.example.wakeword.WakeWordPreferences(appContext)
    }

    /**
     * v1.0.29 (33): طلب استيقاظ معلَّق — تضعه MainActivity عندما يفتح
     * التطبيق من إشعار كلمة التنبيه، وتستهلكه CommandsScreen مرة واحدة
     * لتبدأ التقاط الصوت. (نفس نمط pendingInboundRequest أعلاه.)
     */
    var pendingWakeRequest: Boolean = false

    /**
     * v1.0.29 (36): طلب عرض حديث اليوم معلَّق — تضعه MainActivity
     * عندما يفتح التطبيق من إشعار حديث اليوم، وتستهلكه CommandsScreen
     * مرة واحدة لتعرض حوار حديث اليوم. (نفس نمط pendingWakeRequest
     * أعلاه.)
     */
    var pendingShowHadith: Boolean = false

    /**
     * v1.0.30: إجراء متعلَّم يُشغَّل من اختصار شاشة رئيسية — تضعه
     * MainActivity عندما يفتح التطبيق من اختصار «أزراري»، وتستهلكه
     * PhoneAgentApp مرة واحدة (ينتقل لتبويب الاختبار ويشغّل الإجراء).
     * (نفس نمط pendingWakeRequest أعلاه.)
     */
    var pendingRunProcedureId: Long? = null

    /**
     * وجهة دخول من النظام (ودجت/اختصار أيقونة): StateFlow لا خانة
     * عادية حتى يعمل الدخول والتطبيق مفتوح أصلًا (onNewIntent)
     * لا عند الإقلاع البارد فقط. تستهلكها PhoneAgentApp مرة واحدة.
     */
    val pendingEntryDestination =
        kotlinx.coroutines.flow.MutableStateFlow<com.example.system.EntryDestination?>(null)

    /** عدّاد طلب تركيز حقل أمر المحادثة (أمر سريع من الودجت). */
    val focusCommandInputRequests =
        kotlinx.coroutines.flow.MutableStateFlow(0)

    /** آخر طلب تركيز استُهلك فعلًا — حتى لا يتكرر عند العودة للتبويب. */
    var focusCommandInputConsumed: Int = 0

    val memoryAndHabitPreferences by lazy {
        com.example.security.MemoryAndHabitPreferences(appContext)
    }

    val userMemoryRepository by lazy {
        com.example.data.local.UserMemoryRepository(
            memoryDao = database.userMemoryDao(),
            habitDao = database.habitLogDao(),
            summaryDao = database.conversationSummaryDao(),
            privacyPreferences = privacyPreferences
        )
    }

    /** 1.0.59: إجراءات متعلمة لشاشة «ما تعلّمه الوكيل». */
    val learnedProcedureDao by lazy { database.learnedProcedureDao() }

    /** 1.0.59: ذاكرة ألعاب متعلمة لشاشة «ما تعلّمه الوكيل». */
    val gameMemoryStore by lazy {
        com.example.game.GameMemoryStore(appContext)
    }

    /** 1.0.60: احتفاظ بالبيانات — اختيار علي في «حول». */
    val dataRetentionStore by lazy {
        com.example.diagnostics.DataRetentionStore(appContext)
    }

    val habitLearningEngine by lazy {
        com.example.habits.HabitLearningEngine(
            appContext = appContext,
            userMemoryRepository = userMemoryRepository,
            actionLogDao = database.actionLogDao(),
            memoryPrefs = memoryAndHabitPreferences,
            privacyPreferences = privacyPreferences,
            agentPolicy = agentPolicy
        )
    }

    val appUpdateManager by lazy {
        com.example.update.AppUpdateManager(appContext)
    }

    /** v1.0.29 (159): مخزن تقارير التطبيقات (Room `app_reports`). */
    val appReportStore by lazy {
        com.example.reports.AppReportStore(
            context = appContext,
            dao = database.appReportDao()
        )
    }

    /** منسّق حلقة «اختبر وبلّغ» (v1.0.16). */
    val testLoopRunner by lazy {
        TestLoopRunner(
            context = appContext,
            actionLogRepository = actionLogRepository
        )
    }

    init {
        initScope.launch {
            runCatching { appOrganizer.seedInitialOrganizationsOnce() }
        }
        // 1.0.60: احتفاظ بالبيانات عند الإقلاع على IO فقط —
        // الحاوية تُبنى في MainActivity.onCreate. الافتراضي
        // «بلا حذف تلقائي» فلا يحدث شيء حتى يختار علي حدًّا.
        initScope.launch {
            runCatching {
                dataRetentionStore.runOnStartup(
                    actionLogDao = database.actionLogDao(),
                    taskRunDao = database.taskRunDao(),
                    diagnosticsStore =
                        com.example.diagnostics.DiagnosticsStore(appContext)
                )
            }
        }
        // 1.0.64: نسخ احتياطي تلقائي محلي عند الإقلاع على IO
        // فقط — نسخة أسبوعية في التخزين الخاص إن استحقت،
        // بلا شبكة ولا صلاحيات. الفشل يُسجَّل للعرض في «حول».
        initScope.launch {
            runCatching {
                com.example.backup.AutoBackupStore(appContext)
                    .runOnStartup(com.example.BuildConfig.VERSION_NAME)
            }
        }
    }
}
