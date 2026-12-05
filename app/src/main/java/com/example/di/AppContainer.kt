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

    // v1.0.29 (133): ONE session usage counter for the whole app. The
    // ViewModel, the executor and the organizer all count into it (the
    // ViewModel owns the display strings and re-reads them from here on
    // every recordModelRouteUsage call). Session-only by construction.
    val modelUsageCounter by lazy {
        com.example.data.ai.ModelUsageCounter()
    }

    // v1.0.29 (133): the single callback handed to the executor and the
    // organizer — records one logical model call per metadata received.
    private val onModelRouteUsed: (com.example.data.ai.ModelResponseMetadata<*>) -> Unit =
        { meta ->
            modelUsageCounter.recordCall(
                modelUsed = meta.modelUsed,
                tierLabelAr = meta.tier.labelAr,
                usedFallback = meta.usedFallback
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
            privacyPreferences = privacyPreferences
        )
    }

    val geminiRepository by lazy {
        GeminiRepository(
            appCheckClient = FirebaseAppCheckClient(appContext),
            privacyPreferences = privacyPreferences,
            networkTierProvider = { networkConnectivityMonitor.currentTier }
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
            onModelRouteUsed = onModelRouteUsed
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
    }
}
