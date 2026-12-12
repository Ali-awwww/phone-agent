package com.example.ui.viewmodel

import androidx.core.content.edit
import androidx.core.net.toUri

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.GeminiRepository
import com.example.data.ai.ModelUsageCounter
import com.example.data.ai.ModelResponseMetadata
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.data.local.AgentTaskEntity
import com.example.data.local.AgentTaskType
import com.example.data.local.alarmRequestCodeForRowId
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatMessageType
import com.example.data.local.ChatSender
import com.example.data.local.HabitLogEntity
import com.example.data.local.NightSummaryDao
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.UserMemoryEntity
import com.example.data.local.UserMemoryRepository
import com.example.habits.HabitLearningEngine
import com.example.habits.PredictiveSuggestion
import com.example.night.NightDates
import com.example.night.NightPreferences
import com.example.night.NightRunLog
import com.example.night.NightRunLogStore
import com.example.night.NightScheduler
import com.example.security.MemoryAndHabitPreferences
import java.util.Calendar
import com.example.executor.ChatIntentRouter
import com.example.executor.ChatRouteIntent
import com.example.executor.CommandExecutor
import com.example.executor.GameTaskDriver
import com.example.executor.GenericTaskConfig
import com.example.executor.GenericTaskRunner
import com.example.executor.InstallConsentRequest
import com.example.executor.InstallTarget
import com.example.executor.LocalPlanBuilder
import com.example.executor.PlayStoreDriver
import com.example.executor.StopRule
import com.example.executor.buildInstallPlan
import com.example.executor.isBlockedGameButtonLabel
import com.example.executor.ReminderReceiver
import com.example.executor.TaskCancelResolution
import com.example.executor.TaskCancellationResolver
import com.example.files.FileCleanupBatch
import com.example.files.FileScanReport
import com.example.files.PhoneFileManager
import com.example.files.TrashItemRecord
import com.example.files.formatFileSize
import com.example.game.GameAccessGate
import com.example.game.GeneralGameEngine
import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.ScreenSnapshot
import com.example.model.AppFolder
import com.example.model.StepActionType
import com.example.model.StepStatus
import com.example.model.StepVerificationStatus
import com.example.model.brightnessPercentToSystem
import com.example.model.brightnessSystemToPercent
import com.example.model.clampBrightnessPercent
import com.example.model.ringerModeLabelAr
import com.example.modes.AgentMode
import com.example.organizer.AppOrganizer
import com.example.organizer.InstalledAppInfo
import com.example.overlay.AgentExecutionController
import com.example.overlay.AgentFloatingControlManager
import com.example.overlay.FloatingControlCallbacks
import com.example.policy.AgentPolicy
import com.example.policy.AgentPromptRules
import com.example.policy.ApprovalScope
import com.example.policy.GraduationPersistence
import com.example.policy.SensitiveActionGate
import com.example.policy.SensitiveActionRequest
import com.example.policy.SensitiveActionSource
import com.example.service.ScreenStateBridge
import com.example.verifier.ScreenVerifier
import com.example.voice.VoiceAssistantManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.chat.ChatTurn
import com.example.chat.ConversationMemory
import com.example.data.local.QueuedCommandDao
import com.example.executor.ModelRouteTier
import com.example.game.ForegroundAppPolicy
import com.example.network.NetworkConnectivityMonitor
import com.example.network.NetworkTier
import com.example.organizer.AppMatchResult
import com.example.organizer.AppNameMatcher
import com.example.security.DisconnectionCategory
import com.example.security.classifyModelError
import com.example.security.getActiveProjectId
import com.example.security.getEffectiveDebugSecret
import com.example.tools.ToolCallDecision
import com.example.tools.blockedScreenMessage
import com.example.tools.buildScreenshotTreeStats
import com.example.tools.isMiniChatParseFailure
import com.example.tools.isOwnPackageObservation
import com.example.tools.resolveMiniChatReplyLine
import com.example.tools.shouldCaptureScreenshot
import com.example.tools.toolCallToStep
import com.example.tools.validateToolCall
import com.example.verifier.LocalScreenSummarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val TAG = "CommandsViewModel"

@OptIn(ExperimentalCoroutinesApi::class)
class CommandsViewModel(
    private val geminiRepository: GeminiRepository,
    private val commandExecutor: CommandExecutor,
    private val actionLogRepository: ActionLogRepository,
    private val appOrganizer: AppOrganizer,
    private val screenVerifier: ScreenVerifier,
    private val voiceManager: VoiceAssistantManager,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val generalGameEngine: GeneralGameEngine,
    private val executionController: AgentExecutionController,
    private val floatingControlManager: AgentFloatingControlManager,
    private val appContext: Context,
    private val agentPolicy: AgentPolicy = AgentPolicy(),
    private val sensitiveActionGate: SensitiveActionGate = SensitiveActionGate(agentPolicy),
    private val phoneFileManager: PhoneFileManager = PhoneFileManager(
        context = appContext,
        actionLogRepository = actionLogRepository,
        agentPolicy = agentPolicy
    ),
    private val privacyPreferences: com.example.security.PrivacyPreferences = com.example.security.PrivacyPreferences(appContext),
    private val userMemoryRepository: UserMemoryRepository = PhoneAgentDatabase.getInstance(appContext).let { db ->
        UserMemoryRepository(
            memoryDao = db.userMemoryDao(),
            habitDao = db.habitLogDao(),
            summaryDao = db.conversationSummaryDao(),
            privacyPreferences = privacyPreferences
        )
    },
    private val memoryAndHabitPreferences: MemoryAndHabitPreferences = MemoryAndHabitPreferences(appContext),
    // v1.0.21 (N1): سجل آخر تشغيل لإعادة الجدولة بعد الإقلاع — يُبنى داخلياً
    // كـ MemoryAndHabitPreferences تماماً، بلا تغيير في منشئ ViewModel.
    private val nightRunLogStore: NightRunLogStore = NightRunLogStore(appContext),
    // v1.0.22 (N2/N3): مفتاح الوكيل الليلي + جدول الملخص المجهز — يُبنيان
    // داخلياً بالنمط نفسه؛ Factory يستدعي بالأسماء فلا ينكسر.
    private val nightPreferences: NightPreferences = NightPreferences(appContext),
    private val nightSummaryDao: NightSummaryDao = PhoneAgentDatabase.getInstance(appContext).nightSummaryDao(),
    // v1.0.29 (arrow): مفتاح السهم المرئي — يُبنى داخلياً بالنمط
    // نفسه (NightPreferences)، بلا تغيير في منشئ ViewModel.
    private val executionArrowPreferences: com.example.overlay.ExecutionArrowPreferences =
        com.example.overlay.ExecutionArrowPreferences(appContext),
    // v1.0.31 (§7.1.2): علم «ظهر تحذير الأمان مرة واحدة» — يُبنى
    // داخلياً بالنمط نفسه، بلا تغيير في منشئ ViewModel.
    private val chatUiPreferences: com.example.ui.ChatUiPreferences =
        com.example.ui.ChatUiPreferences(appContext),
    // v1.0.31 (N2): تفضيلات وضع اللعب الفرعي — تُبنى داخلياً
    // بالنمط نفسه، بلا تغيير في منشئ ViewModel.
    private val playSubModePreferences: com.example.game.PlaySubModePreferences =
        com.example.game.PlaySubModePreferences(appContext),
    private val habitLearningEngine: HabitLearningEngine = HabitLearningEngine(
        appContext = appContext,
        userMemoryRepository = userMemoryRepository,
        actionLogDao = PhoneAgentDatabase.getInstance(appContext).actionLogDao(),
        memoryPrefs = memoryAndHabitPreferences,
        privacyPreferences = privacyPreferences,
        agentPolicy = agentPolicy
    ),
    private val networkConnectivityMonitor: NetworkConnectivityMonitor = NetworkConnectivityMonitor(appContext),
    private val queuedCommandDao: QueuedCommandDao = PhoneAgentDatabase.getInstance(appContext).queuedCommandDao(),
    private val taskSurvivalStore: com.example.executor.TaskSurvivalStore =
        com.example.executor.TaskSurvivalStore(appContext),
    // 1.0.98 خطة القمة ٤: أزمنة مراحل الخطوة محليًا فقط
    // (مرحلة + مدة، بلا محتوى) لملخص سرعة صادق في الاستهلاك.
    private val stepTimingStore: com.example.executor.StepTimingStore =
        com.example.executor.StepTimingStore(appContext),
    // 1.0.66: ساعات الهدوء — تكتم سرد الخطوات فقط أثناء
    // النافذة؛ الموافقات والتنفيذ وردود أوامر علي لا تُكتم.
    private val quietHoursStore: com.example.quiet.QuietHoursStore =
        com.example.quiet.QuietHoursStore(appContext),
    val appUpdateManager: com.example.update.AppUpdateManager = com.example.update.AppUpdateManager(appContext),
    // v1.0.29 (133): the session usage counter — AppContainer owns ONE
    // instance and passes it here (via Factory) so executor/organizer
    // calls land in the same total the chat screen displays. Default
    // keeps every existing construction compiling.
    private val modelUsageCounter: ModelUsageCounter = ModelUsageCounter(),
    // v1.0.29 (159): app-report store (Room `app_reports` + crawler).
    // Nullable + default null so every existing construction keeps
    // compiling; AppContainer owns the one instance (via Factory).
    private val appReportStore: com.example.reports.AppReportStore? = null,
    // Slice 4: taught procedures matched by name before planning.
    private val learnedProcedureDao: com.example.data.local.LearnedProcedureDao =
        PhoneAgentDatabase.getInstance(appContext).learnedProcedureDao()
) : ViewModel() {

    // Slice 4: low-confidence voice transcript awaiting «نعم» confirmation.
    @Volatile private var pendingVoiceTranscript: String? = null
    @Volatile private var lastVoiceConfidence: Float = -1f

    private val _state = MutableStateFlow(CommandsScreenState())
    val state: StateFlow<CommandsScreenState> = _state.asStateFlow()

    @Volatile
    private var previousObservedNetworkTier: NetworkTier = networkConnectivityMonitor.currentTier

    val memories: StateFlow<List<UserMemoryEntity>> = userMemoryRepository.allMemories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val habits: StateFlow<List<HabitLogEntity>> = userMemoryRepository.allHabits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val isAccessibilityConnected: StateFlow<Boolean> = ScreenStateBridge.isServiceConnected

    private val chatPageLimit = MutableStateFlow(ChatHistoryRepository.DEFAULT_CHAT_PAGE_SIZE)

    val messages: StateFlow<List<ChatMessageEntity>> = chatPageLimit
        .flatMapLatest { limit -> chatHistoryRepository.observeRecentMessages(limit) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val hasOlderMessages: StateFlow<Boolean> = combine(
        chatHistoryRepository.messagesCountFlow,
        chatPageLimit
    ) { count, limit -> count > limit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    fun loadOlderMessages() {
        chatPageLimit.value += ChatHistoryRepository.DEFAULT_CHAT_PAGE_SIZE
    }

    val activeTasks: StateFlow<List<AgentTaskEntity>> = chatHistoryRepository.activeTasksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // v1.0.21 (N1): آخر تشغيل لإعادة الجدولة بعد الإقلاع (يعرضه صف الحالة).
    val nightRunLog: StateFlow<NightRunLog> = nightRunLogStore.lastRunFlow

    // 1.1.5: سجل تشغيلات مجدولة صادق (انطلق/حُجب/تأجل).
    val scheduledRunLog: StateFlow<List<com.example.executor.ScheduledRunEntry>> =
        com.example.executor.ScheduledRunLogStore(appContext).entriesFlow

    // v1.0.22 (N2/N3): مفتاح الوكيل الليلي (متوقف افتراضياً حتى يفعّله علي).
    val nightAgentEnabled: StateFlow<Boolean> = nightPreferences.nightAgentEnabled

    // v1.0.29 (36): حوار حديث اليوم — يُفتح من إشعار الصباح (عبر
    // AppContainer.pendingShowHadith) أو من بطاقة حديث اليوم في
    // تبويب الإعدادات (عبر PermissionsViewModel). null = مغلق.
    private val _hadithDialog = MutableStateFlow<com.example.hadith.HadithOfDay?>(null)
    val hadithDialog: StateFlow<com.example.hadith.HadithOfDay?> = _hadithDialog.asStateFlow()

    /** يعرض حوار حديث اليوم (يجهّزه إن لم يكن مجهَّزاً بعد). */
    fun showTodayHadith() {
        viewModelScope.launch(Dispatchers.IO) {
            val todayStart = NightDates.startOfDayMillis(System.currentTimeMillis())
            val prefs = com.example.hadith.HadithPreferences(appContext)
            val prepared = prefs.preparedFor(todayStart)
                ?: com.example.hadith.HadithScheduler.prepareForDate(appContext, todayStart)
            _hadithDialog.value = prepared
        }
    }

    fun dismissHadithDialog() {
        _hadithDialog.value = null
    }

    /** يفعّل الوكيل الليلي أو يوقفه (يجدول العمل والمنبه أو يلغيهما). */
    fun setNightAgentEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { NightScheduler.setEnabled(appContext, enabled) }
        }
    }

    private val _installedAppsByPackage = MutableStateFlow<Map<String, InstalledAppInfo>>(emptyMap())
    val installedAppsByPackage: StateFlow<Map<String, InstalledAppInfo>> = _installedAppsByPackage.asStateFlow()

    private var activeTaskJob: Job? = null
    private var executionJob: Job? = null
    // 1.1.6: نوع إيقاف التنفيذ الجاري (إيقاف/إلغاء) ليقرر
    // تقرير الاسترداد إحياء الخطة للاستئناف أم تقريرًا فقط.
    @Volatile
    private var pendingExecutionStopKind:
        com.example.executor.ExecutionStopKind? = null
    private var lastNarrationAtMs: Long = 0L
    // v1.0.29 (146): عدد خطوات آخر خطة نُفذت — يُقرأ عند إرسال نتيجة
    // طلب وارد إلى متصله (0 إن لم تُنفَّذ خطة).
    private var lastPlanStepsExecuted: Int = 0
    private var gameLoopJob: Job? = null

    // v1.0.31 (P0-3): the mini-chat screenshot budget — the 5-shot cap
    // (ScreenshotPrep.MAX_SCREENSHOTS_PER_TASK) shared with the plan
    // loop in spirit, scoped here per foreground-package session: the
    // counter resets when the foreground package changes.
    private var miniChatScreenshotsUsed: Int = 0
    private var miniChatScreenshotPackage: String? = null
    private var geminiTimerJob: Job? = null
    private var approvalDeferred: CompletableDeferred<Boolean>? = null
    // v1.0.27 (117): the scope chosen on the approval dialog (ONCE by
    // default). Stashed here because the gate's handler contract is
    // Boolean-only — requestUserApprovalViaUi reads it right after
    // await() returns, then resets it.
    private var lastApprovalScope: ApprovalScope = ApprovalScope.ONCE
    // v1.0.27 (115/item 69, finding 125): display-only counter of
    // logical model requests in this session; incremented in
    // recordModelRouteUsage (once per logical call). Session-only by
    // construction — a new ViewModel starts at zero. The instance itself
    // is a constructor parameter (v1.0.29, 133) — AppContainer owns the
    // one shared instance.
    private var cachedInstalledApps: List<InstalledAppInfo> = emptyList()
    private var lastSubmittedCommand: String? = null
    private var lastRecordedAudio: Pair<ByteArray, String>? = null
    private var lastGameplayGoal: String? = null
    // v1.0.33: آخر لعبة أُطلقت بإطلاق موثّق ناجح — تُضبط فقط بعد تحقق
    // المقدمة (§7.4)، لا قبل. الشريحة/البطاقة/الحوار تطلقها مباشرة.
    private var lastLaunchedGame: InstalledAppInfo? = null
    private var fileBatchRunMovedCount: Int = 0
    private var fileBatchRunSkippedCount: Int = 0
    private var fileBatchRunFreedBytes: Long = 0L
    private val fileBatchSucceededList = mutableListOf<String>()
    private val fileBatchUnverifiedList = mutableListOf<String>()
    private val fileBatchFailedList = mutableListOf<String>()
    private val conversationTurns = mutableListOf<ChatTurn>()
    // 1.0.84: سياق متابعة المحادثة الحالية (آخر أمر/نتيجة) —
    // في الذاكرة فقط، حدّه ٣٠ دقيقة، يُمسح مع مسح الدردشة
    // ووضع الخصوصية. النموذج يقرر الربط، لا قواعد كلمات.
    @Volatile
    private var followUpContext: com.example.executor.FollowUpContext? = null

    private fun startGeminiProgressTimer(
        doingNowAr: String,
        nextStepAr: String
    ) {
        geminiTimerJob?.cancel()
        val timeoutSec = _state.value.geminiTimeoutSeconds
        _state.update {
            it.copy(
                liveDoingNowAr = doingNowAr,
                liveNextStepAr = nextStepAr,
                liveWaitingForUserAr = "",
                geminiElapsedSeconds = 1
            )
        }
        geminiTimerJob = viewModelScope.launch {
            var sec = 1
            while (isActive && sec < timeoutSec) {
                delay(1_000L)
                sec++
                _state.update { it.copy(geminiElapsedSeconds = sec) }
            }
        }
    }

    private fun stopGeminiProgressTimer() {
        geminiTimerJob?.cancel()
        geminiTimerJob = null
        _state.update { it.copy(geminiElapsedSeconds = 0) }
    }

    private fun recordConversationTurn(userMessage: String, agentReply: String) {
        if (privacyPreferences.isPrivacyModeEnabled()) {
            conversationTurns.clear()
            followUpContext = null
            return
        }
        // 1.0.84: كل دور مكتمل يحدّث سياق المتابعة (منقّى
        // ومقصوص في FollowUpContext) لأمر المتابعة التالي.
        com.example.executor.FollowUpContext.build(
            lastCommand = userMessage,
            lastResultAr = agentReply,
            nowMs = System.currentTimeMillis()
        )?.let { followUpContext = it }
        val cleanUser = userMessage.trim()
        val cleanReply = agentReply.trim()
        if (cleanUser.isNotEmpty()) {
            conversationTurns.add(ChatTurn("user", cleanUser))
        }
        if (cleanReply.isNotEmpty()) {
            conversationTurns.add(ChatTurn("model", cleanReply))
        }
        if (cleanUser.isEmpty() && cleanReply.isEmpty()) return

        viewModelScope.launch {
            processConversationWindowAndMilestones()
        }
    }

    internal suspend fun processConversationWindowAndMilestones(
        turnsToPeriodicThreshold: Int = UserMemoryRepository.PERIODIC_SUMMARY_INTERVAL_TURNS
    ) {
        if (privacyPreferences.isPrivacyModeEnabled()) {
            conversationTurns.clear()
            return
        }

        // 1) F18: الاقتطاع دائماً من الأقدم + تلخيص الأدوار القديمة في Room بدل حذفها صامتة
        if (conversationTurns.size > MAX_ACTIVE_CONVERSATION_TURNS) {
            val evictCount = (conversationTurns.size - KEEP_AFTER_TRUNCATION_TURNS).coerceAtLeast(2)
            val evicted = synchronized(conversationTurns) {
                if (conversationTurns.size > MAX_ACTIVE_CONVERSATION_TURNS) {
                    val slice = conversationTurns.take(evictCount)
                    repeat(evictCount) { conversationTurns.removeAt(0) }
                    slice
                } else {
                    emptyList()
                }
            }
            if (evicted.isNotEmpty()) {
                val evictedText = ConversationMemory.formatHistory(
                    turns = evicted,
                    maxTurns = evicted.size,
                    maxTotalChars = 3000
                )
                // v1.0.29 (133): the metadata was discarded here (.value
                // only) — count the call like every other model route.
                val truncationMeta = runCatching {
                    geminiRepository.summarizeConversationWithLite(
                        turnsText = evictedText,
                        isPeriodicMilestone = false
                    )
                }.getOrNull()
                truncationMeta?.let { recordModelRouteUsage(it, "تلخيص محادثة (اقتطاع)") }
                val summary = truncationMeta?.value?.takeIf { it.isNotBlank() }
                    ?: ConversationMemory.buildDeterministicTurnSummary(evicted)

                userMemoryRepository.saveConversationSummary(
                    summaryText = summary,
                    turnsCount = evicted.size,
                    summaryType = UserMemoryRepository.SUMMARY_TYPE_TRUNCATION,
                    alsoSaveAsMemoryFact = false
                )
            }
        }

        // 2) S2-1: ملخص دوري بالنموذج الخفيف (Lite) كل 20 دور محادثة، يُحفظ ويُحقن كسياق مختصر
        val turnsSinceSummary = memoryAndHabitPreferences.incrementTurnsSinceLastSummary()
        if (turnsSinceSummary >= turnsToPeriodicThreshold) {
            val snapshotTurns = synchronized(conversationTurns) { conversationTurns.toList() }
            if (snapshotTurns.isNotEmpty()) {
                val turnsText = ConversationMemory.formatHistory(
                    turns = snapshotTurns,
                    maxTurns = 20,
                    maxTotalChars = 3800
                )
                // v1.0.29 (133): count the periodic summary call too.
                val periodicMeta = runCatching {
                    geminiRepository.summarizeConversationWithLite(
                        turnsText = turnsText,
                        isPeriodicMilestone = true
                    )
                }.getOrNull()
                periodicMeta?.let { recordModelRouteUsage(it, "تلخيص محادثة (دوري)") }
                val periodicSummary = periodicMeta?.value?.takeIf { it.isNotBlank() }
                    ?: ConversationMemory.buildDeterministicTurnSummary(snapshotTurns)

                userMemoryRepository.saveConversationSummary(
                    summaryText = periodicSummary,
                    turnsCount = snapshotTurns.size,
                    summaryType = UserMemoryRepository.SUMMARY_TYPE_PERIODIC_20,
                    alsoSaveAsMemoryFact = true
                )
                memoryAndHabitPreferences.setTurnsSinceLastSummary(0)
            }
        }
    }

    // 1.0.78 (إصلاح انهيار الإقلاع): المفوّضان قبل كتلة init حتمًا —
    // init يطلق collect على StateFlow فيصل emit متزامنًا أثناء الإنشاء
    // ويلمس refreshPredictiveSuggestion/taskCoordinator؛ وترتيب تهيئة
    // Kotlin بترتيب الظهور، فإعلان by lazy بعد init يعني مفوّضًا null
    // عند أول لمس (NPE على Lazy.getValue في سجل هاتف علي).

    // Task coordination (offline queue + plan presentation) lives in
    // CommandsTaskCoordinator; execution stays here via the callback.
    private val taskCoordinator by lazy {
        CommandsTaskCoordinator(
            state = _state,
            appContext = appContext,
            queuedCommandDao = queuedCommandDao,
            chatHistoryRepository = chatHistoryRepository,
            actionLogRepository = actionLogRepository,
            networkConnectivityMonitor = networkConnectivityMonitor,
            agentPolicy = agentPolicy,
            privacyPreferences = privacyPreferences,
            screenVerifier = screenVerifier,
            recordConversationTurn = { u, a -> recordConversationTurn(u, a) },
            speakIfEnabled = { speakIfEnabled(it) },
            executeCommand = { command, addUserBubble, allowQueueWhenOffline ->
                executeCommandInternal(command, addUserBubble, allowQueueWhenOffline)
            }
        )
    }

    // Slice 5: side domains live in CommandsSideFeatures; thin wrappers
    // keep the public API the UI and router already call.
    private val sideFeatures by lazy {
        CommandsSideFeatures(
            state = _state,
            scope = viewModelScope,
            appContext = appContext,
            geminiRepository = geminiRepository,
            chatHistoryRepository = chatHistoryRepository,
            actionLogRepository = actionLogRepository,
            userMemoryRepository = userMemoryRepository,
            memoryAndHabitPreferences = memoryAndHabitPreferences,
            privacyPreferences = privacyPreferences,
            habitLearningEngine = habitLearningEngine,
            agentPolicy = agentPolicy,
            floatingControlManager = floatingControlManager,
            playSubModePreferences = playSubModePreferences,
            recordConversationTurn = { u, a -> recordConversationTurn(u, a) },
            speakIfEnabled = { speakIfEnabled(it) },
            ensureInstalledAppsLoaded = { ensureInstalledAppsLoaded() },
            clearConversationTurns = { synchronized(conversationTurns) { conversationTurns.clear() } },
            nightSummaryDao = nightSummaryDao,
            networkConnectivityMonitor = networkConnectivityMonitor,
            startGeminiProgressTimer = { d, n -> startGeminiProgressTimer(d, n) },
            stopGeminiProgressTimer = { stopGeminiProgressTimer() },
            recordModelRouteUsage = { meta, cmd -> recordModelRouteUsage(meta, cmd) }
        )
    }

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == Intent.ACTION_PACKAGE_ADDED ||
                action == Intent.ACTION_PACKAGE_REMOVED ||
                action == Intent.ACTION_PACKAGE_REPLACED
            ) {
                refreshInstalledAppsCache(forceRefresh = true)
                // v1.0.29 (159): استُبدلت حزمة — تقريرها قديم (يُحتفظ به
                // احتياطاً) ويُعاد بناؤه كسولاً عند الدخول التالي.
                if (action == Intent.ACTION_PACKAGE_REPLACED) {
                    val pkg = intent.data?.schemeSpecificPart.orEmpty()
                    if (pkg.isNotBlank()) {
                        viewModelScope.launch { appReportStore?.markStale(pkg) }
                    }
                }
            }
        }
    }

    init {
        // إيقاف من إشعار التنفيذ يمر بمسار الإلغاء نفسه هنا.
        com.example.service.TaskExecutionService.onStopRequested = {
            cancelCurrentTask()
        }
        // 1.1.5: فحص الفائت عند فتح التطبيق كان ميتًا (لا مستدعٍ) —
        // هاتف أُغلق أو إذن إشعارات غائب يعني تأجيلًا معلَنًا هنا
        // وفي سجل التشغيلات، لا اختفاء صامتًا. علم isMissed يمنع التكرار.
        viewModelScope.launch {
            val missed = runCatching {
                com.example.executor.ReminderPolicyManager
                    .checkAndProcessMissedReminders(appContext)
            }.getOrDefault(emptyList())
            if (missed.isNotEmpty()) {
                chatHistoryRepository.addAgentMessage(
                    text = "فات وقت ${missed.size} من مهامك المجدولة أثناء إغلاق " +
                        "الهاتف أو غياب الإذن، وعرضتها متأخرة: " +
                        missed.joinToString("، ") { "«${it.title}»" } +
                        ". سجلّها في «آخر تشغيلات مجدولة».",
                    type = ChatMessageType.TEXT
                )
            }
        }
        val debugToken = if (BuildConfig.DEBUG) {
            getEffectiveDebugSecret(appContext)
        } else ""
        val projId = getActiveProjectId(appContext)
        val initialTier = networkConnectivityMonitor.currentTier
        previousObservedNetworkTier = initialTier
        _state.update {
            it.copy(
                appCheckDebugToken = debugToken,
                activeProjectId = projId,
                isPrivacyModeEnabled = privacyPreferences.isPrivacyModeEnabled(),
                predictiveLearningEnabled = memoryAndHabitPreferences.isPredictiveLearningEnabled(),
                morningRoutineApproved = memoryAndHabitPreferences.isMorningRoutineApproved(),
                activeAgentMode = memoryAndHabitPreferences.getActiveAgentMode(),
                networkTier = initialTier,
                geminiTimeoutSeconds = resolveTimeoutSeconds(initialTier),
                modelConnectionStatus = if (initialTier == NetworkTier.OFFLINE) {
                    ModelConnectionStatus.Disconnected(
                        category = DisconnectionCategory.NETWORK_ERROR,
                        exactError = "Offline (ConnectivityManager)",
                        explanationAr = "لا يوجد اتصال بالإنترنت حالياً — الأوامر المحلية تعمل فوراً، وأوامر Gemini تُحفظ في الطابور."
                    )
                } else {
                    it.modelConnectionStatus
                }
            )
        }
        // Slice 3 survival: surface a task interrupted by process
        // death, reset stuck RUNNING queue rows, load narration pref.
        _state.update { it.copy(narrationEnabled = taskSurvivalStore.isNarrationEnabled()) }
        viewModelScope.launch {
            runCatching {
                taskCoordinator.resetStuckRunningQueuedCommands()
                taskSurvivalStore.loadInterrupted()?.let { interrupted ->
                    _state.update { it.copy(interruptedTaskAr = interrupted.describeAr()) }
                    chatHistoryRepository.addAgentMessage(
                        interrupted.describeAr() +
                            " لن أستأنف تلقائيًا — اختر «استئناف آمن» أو «إلغاء المهمة» في البطاقة.",
                        ChatMessageType.TEXT
                    )
                }
            }
        }
        viewModelScope.launch {
            networkConnectivityMonitor.networkTierFlow.collect { tier ->
                val wasOffline = previousObservedNetworkTier == NetworkTier.OFFLINE
                previousObservedNetworkTier = tier
                _state.update { current ->
                    val nextStatus = when {
                        tier == NetworkTier.OFFLINE -> ModelConnectionStatus.Disconnected(
                            category = DisconnectionCategory.NETWORK_ERROR,
                            exactError = "Offline (ConnectivityManager)",
                            explanationAr = "لا يوجد اتصال بالإنترنت حالياً — الأوامر المحلية تعمل فوراً، وأوامر Gemini تُحفظ في الطابور."
                        )
                        current.modelConnectionStatus is ModelConnectionStatus.Disconnected &&
                            current.modelConnectionStatus.category == DisconnectionCategory.NETWORK_ERROR ->
                            ModelConnectionStatus.NotChecked
                        else -> current.modelConnectionStatus
                    }
                    current.copy(
                        networkTier = tier,
                        geminiTimeoutSeconds = resolveTimeoutSeconds(tier),
                        modelConnectionStatus = nextStatus
                    )
                }
                if (wasOffline && tier != NetworkTier.OFFLINE) {
                    drainPendingQueuedCommands()
                }
            }
        }
        viewModelScope.launch {
            runCatching {
                taskCoordinator.observePendingCount()
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
        }
        viewModelScope.launch {
            privacyPreferences.privacyModeEnabled.collect { isEnabled ->
                _state.update {
                    it.copy(
                        isPrivacyModeEnabled = isEnabled,
                        activePredictiveSuggestion = if (isEnabled) null else it.activePredictiveSuggestion
                    )
                }
                if (isEnabled) {
                    conversationTurns.clear()
                    followUpContext = null
                    ScreenStateBridge.clearSnapshot()
                }
            }
        }
        viewModelScope.launch {
            memoryAndHabitPreferences.predictiveLearningEnabled.collect { enabled ->
                _state.update {
                    it.copy(
                        predictiveLearningEnabled = enabled,
                        activePredictiveSuggestion = if (!enabled) null else it.activePredictiveSuggestion
                    )
                }
                if (enabled) {
                    refreshPredictiveSuggestion()
                }
            }
        }
        viewModelScope.launch {
            memoryAndHabitPreferences.morningRoutineApproved.collect { approved ->
                _state.update { it.copy(morningRoutineApproved = approved) }
            }
        }
        viewModelScope.launch {
            memoryAndHabitPreferences.activeAgentMode.collect { mode ->
                _state.update { it.copy(activeAgentMode = mode) }
            }
        }
        viewModelScope.launch {
            playSubModePreferences.playSubMode.collect { mode ->
                _state.update { it.copy(playSubMode = mode) }
            }
        }
        // v1.0.31 (§7.1.2): التحذير كرسالة دردشة مرة واحدة عند أول
        // فتح للمحادثة وهي فارغة. يُقرأ العدد من Room (first() ينتظر
        // القيمة الحقيقية — لا من قائمة الشاشة التي تبدأ فارغة).
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val count = chatHistoryRepository.messagesCountFlow.first()
                if (com.example.ui.ChatUiPolicy.shouldPostSafetyWarningOnce(
                        alreadyShown = chatUiPreferences.isSafetyWarningShown(),
                        existingMessageCount = count
                    )
                ) {
                    chatHistoryRepository.addAgentMessage(
                        com.example.ui.ChatUiPolicy.SAFETY_WARNING_TEXT_AR,
                        ChatMessageType.TEXT
                    )
                    chatUiPreferences.markSafetyWarningShown()
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            hydrateConversationWindowFromRoom()
            runCatching { phoneFileManager.purgeExpiredTrash() }
            val activeTrash = runCatching { phoneFileManager.listTrashItems() }.getOrDefault(emptyList())
            _state.update { it.copy(trashItems = activeTrash) }
            val installed = runCatching { ensureInstalledAppsLoaded() }.getOrDefault(emptyList())
            runCatching { habitLearningEngine.syncHabits(installed) }
            runCatching { refreshPredictiveSuggestion() }
            if (networkConnectivityMonitor.currentTier != NetworkTier.OFFLINE) {
                runCatching { drainPendingQueuedCommands() }
            }
        }
        observeInstalledApps()
        registerPackageChangeReceiver()
        observeExecutionPauseState()
        observeActiveTaskBridge()
        sensitiveActionGate.setApprovalHandler { request ->
            requestUserApprovalViaUi(request)
        }
        // v1.0.27 (117): «دائماً» grants persist in SharedPreferences;
        // session grants stay in memory only. The gate rehydrates the
        // stored ALWAYS grants when the delegate is set.
        sensitiveActionGate.setGraduationPersistence(object : GraduationPersistence {
            private val prefs = appContext.getSharedPreferences(
                "graduated_approvals",
                Context.MODE_PRIVATE
            )

            override fun loadAlwaysFingerprints(): Set<String> =
                prefs.getStringSet("always_fingerprints", emptySet()) ?: emptySet()

            override fun saveAlwaysFingerprints(fingerprints: Set<String>) {
                prefs.edit {
                    putStringSet("always_fingerprints", fingerprints)
                }
            }

            // 1.0.87: تاريخ منح كل بصمة بجانبها (مفتاح d:<بصمة>).
            override fun loadAlwaysGrants(): Map<String, Long> =
                loadAlwaysFingerprints().associateWith {
                    prefs.getLong("d:$it", 0L)
                }

            override fun saveAlwaysGrants(grants: Map<String, Long>) {
                prefs.edit {
                    putStringSet("always_fingerprints", grants.keys)
                    val stale = prefs.all.keys.filter {
                        it.startsWith("d:") &&
                            it.removePrefix("d:") !in grants
                    }
                    stale.forEach { remove(it) }
                    grants.forEach { (fp, atMs) -> putLong("d:$fp", atMs) }
                }
            }
        })
        // 1.0.87: كل تنفيذ بسماح دائم/جلسة بلا سؤال يُسجَّل في
        // تاريخ المهام — شفافية كاملة لما نُفّذ دون موافقة لحظية.
        sensitiveActionGate.onGrantUsed = { fingerprint, step ->
            viewModelScope.launch {
                actionLogRepository.logAction(
                    title = "نُفّذ بسماح دائم بلا سؤال: ${step.titleAr}",
                    details = "النطاق: " +
                        com.example.policy.GraduatedApprovalStore
                            .scopeDescriptionAr(fingerprint) +
                        ". يمكنك إلغاء السماح من «السماح الدائم» " +
                        "في الإعدادات.",
                    status = ActionStatus.SUCCESS,
                    actionType = "PERMANENT_GRANT_USED"
                )
            }
        }
        if (BuildConfig.DEBUG && initialTier != NetworkTier.OFFLINE) {
            checkModelConnection(isInitialSelfCheck = true)
        }
        viewModelScope.launch {
            appUpdateManager.updateCardInfo.collect { info ->
                _state.update { it.copy(updateInfo = info) }
            }
        }
        viewModelScope.launch {
            appUpdateManager.isCardDismissedThisSession.collect { dismissed ->
                _state.update { it.copy(isUpdateCardDismissed = dismissed) }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            appUpdateManager.checkSilentOnStartup()
        }
        // v1.0.22: إعادة تأكيد جدولة العمل الليلي عند بدء التطبيق إن كان
        // مفعّلاً (المنبه الدقيق لا ينجو من إيقاف قسري؛ العمل الدوري يعيد
        // نفسه بـ KEEP — الاستدعاء عديم الأثر إن كان مجدولاً أصلاً).
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { NightScheduler.ensureScheduled(appContext) }
        }
        // v1.0.29 (36): إعادة تأكيد جدولة حديث اليوم عند بدء التطبيق
        // إن كان مفعّلاً + تجهيز حديث اليوم (اختياره وحفظ نصه) حتى
        // لا يقرأ المستقبِل ملف 8MB عند الإطلاق. عديم الأثر إن كان
        // مجدولاً ومجهَّزاً أصلاً.
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                com.example.hadith.HadithScheduler.ensureScheduled(appContext)
                val todayStart = NightDates.startOfDayMillis(System.currentTimeMillis())
                com.example.hadith.HadithScheduler.prepareForDate(appContext, todayStart)
            }
        }
    }

    private suspend fun hydrateConversationWindowFromRoom() {
        if (privacyPreferences.isPrivacyModeEnabled()) return
        val recentStored = runCatching {
            chatHistoryRepository.observeRecentMessages(MAX_ACTIVE_CONVERSATION_TURNS).first()
        }.getOrDefault(emptyList())
        if (recentStored.isEmpty()) return
        synchronized(conversationTurns) {
            if (conversationTurns.isEmpty()) {
                recentStored.forEach { msg ->
                    val role = if (msg.sender == ChatSender.USER.name) "user" else "model"
                    if (msg.text.isNotBlank()) {
                        conversationTurns.add(ChatTurn(role, msg.text))
                    }
                }
            }
        }
    }

    fun toggleModelStatusExpanded() {
        _state.update { it.copy(isModelStatusExpanded = !it.isModelStatusExpanded) }
    }

    fun toggleErrorDetailsExpanded() {
        _state.update { it.copy(isErrorDetailsExpanded = !it.isErrorDetailsExpanded) }
    }

    fun dismissActiveError() {
        clearCachedRecordedAudio()
        _state.update {
            it.copy(
                activeError = null,
                isErrorDetailsExpanded = false,
                uiState = if (it.uiState is CommandsUiState.Error) CommandsUiState.Idle else it.uiState
            )
        }
    }

    fun dismissUpdateCard() {
        appUpdateManager.dismissCardForSession()
        _state.update { it.copy(isUpdateCardDismissed = true) }
    }

    fun muteUpdateForToday() {
        appUpdateManager.muteForToday()
        _state.update { it.copy(isUpdateCardDismissed = true, updateInfo = null) }
    }

    fun dismissAccessibilityAlert() {
        _state.update { it.copy(isAccessibilityAlertDismissed = true) }
    }

    fun retryActiveError() {
        val error = _state.value.activeError
        _state.update {
            it.copy(
                activeError = null,
                isErrorDetailsExpanded = false,
                uiState = if (it.uiState is CommandsUiState.Error) CommandsUiState.Idle else it.uiState
            )
        }
        when (error?.retryType) {
            ErrorRetryType.COMMAND -> {
                clearCachedRecordedAudio()
                val cmd = error.retryCommand ?: lastSubmittedCommand
                if (!cmd.isNullOrBlank()) {
                    analyzeAndPlanCommand(cmd, addUserBubble = false)
                } else {
                    checkModelConnection()
                }
            }
            ErrorRetryType.VOICE -> {
                val audio = lastRecordedAudio
                if (audio != null) {
                    processRecordedAudio(audio.first, audio.second)
                } else {
                    checkModelConnection()
                }
            }
            ErrorRetryType.GAMEPLAY -> {
                clearCachedRecordedAudio()
                analyzeAndPlanCommand(lastGameplayGoal ?: "العب لعبة", addUserBubble = false)
            }
            ErrorRetryType.MINI_CHAT -> {
                clearCachedRecordedAudio()
                val cmd = error.retryCommand
                if (!cmd.isNullOrBlank()) {
                    submitMiniChatCommand(cmd)
                }
            }
            ErrorRetryType.CONNECTION_CHECK, null -> {
                clearCachedRecordedAudio()
                checkModelConnection()
            }
        }
    }

    fun checkModelConnection(isInitialSelfCheck: Boolean = false) {
        viewModelScope.launch {
            val currentTier = networkConnectivityMonitor.refreshNow()
            if (currentTier == NetworkTier.OFFLINE) {
                val offlineMsg = "لا يوجد اتصال بالإنترنت حالياً — الأوامر المحلية تعمل فوراً، وأوامر Gemini تُحفظ في الطابور."
                _state.update {
                    it.copy(
                        networkTier = NetworkTier.OFFLINE,
                        geminiTimeoutSeconds = resolveTimeoutSeconds(NetworkTier.OFFLINE),
                        statusNoticeAr = "",
                        modelConnectionStatus = ModelConnectionStatus.Disconnected(
                            category = DisconnectionCategory.NETWORK_ERROR,
                            exactError = "Offline (ConnectivityManager)",
                            explanationAr = offlineMsg
                        ),
                        activeError = if (!isInitialSelfCheck) {
                            CompactErrorState(
                                titleAr = DisconnectionCategory.NETWORK_ERROR.titleAr,
                                summaryAr = offlineMsg,
                                technicalDetails = "ConnectivityManager reports OFFLINE",
                                retryType = ErrorRetryType.CONNECTION_CHECK
                            )
                        } else {
                            it.activeError
                        }
                    )
                }
                return@launch
            }
            _state.update {
                it.copy(
                    networkTier = currentTier,
                    geminiTimeoutSeconds = resolveTimeoutSeconds(currentTier),
                    modelConnectionStatus = ModelConnectionStatus.Checking,
                    activeError = if (!isInitialSelfCheck) null else it.activeError,
                    isErrorDetailsExpanded = false
                )
            }
            val startTime = System.currentTimeMillis()
            try {
                // v1.0.29 (133): count the self-check via the WithMeta
                // variant (the old Pair return carried no metadata).
                val (pingMeta, details) = geminiRepository.pingModelTestWithMeta(
                    onStatusUpdate = { statusMsg ->
                        _state.update { it.copy(statusNoticeAr = statusMsg) }
                    }
                )
                recordModelRouteUsage(pingMeta, "فحص اتصال النموذج")
                val latency = System.currentTimeMillis() - startTime
                Log.i("ModelConnection", "Self-check SUCCEEDED in ${latency}ms: $details (initial=$isInitialSelfCheck)")
                _state.update {
                    it.copy(
                        modelConnectionStatus = ModelConnectionStatus.Connected(latency, details),
                        statusNoticeAr = "",
                        activeError = null,
                        isErrorDetailsExpanded = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val classification = classifyModelError(e)
                Log.e(
                    "ModelConnection",
                    "Self-check FAILED: category=${classification.category.name}, exactMsg=${classification.exactErrorMessage}, explanation=${classification.explanationAr}, initial=$isInitialSelfCheck",
                    e
                )
                val errorCard = if (!isInitialSelfCheck) {
                    CompactErrorState(
                        titleAr = classification.category.titleAr,
                        summaryAr = classification.explanationAr,
                        technicalDetails = classification.exactErrorMessage,
                        isAppCheckDebugError = classification.category == DisconnectionCategory.APP_CHECK_INVALID,
                        retryType = ErrorRetryType.CONNECTION_CHECK
                    )
                } else {
                    null
                }
                _state.update {
                    it.copy(
                        statusNoticeAr = "",
                        modelConnectionStatus = ModelConnectionStatus.Disconnected(
                            category = classification.category,
                            exactError = classification.exactErrorMessage,
                            explanationAr = classification.explanationAr
                        ),
                        activeError = errorCard ?: it.activeError,
                        isErrorDetailsExpanded = false
                    )
                }
            }
        }
    }

    private fun handleGeminiFailure(
        contextTag: String,
        e: Exception,
        retryType: ErrorRetryType = ErrorRetryType.CONNECTION_CHECK,
        retryCommand: String? = null,
        // 1.1.6: عطل وسط تنفيذ خطة — الخطة تبقى للاستئناف
        // الباقي فقط بدل مسحها وإعادة الأمر كاملًا.
        keepCurrentPlan: Boolean = false,
        recoverySummaryAr: String? = null
    ) {
        Log.e(TAG, "$contextTag failed", e)
        val classification = classifyModelError(e)
        val compactError = CompactErrorState(
            titleAr = classification.category.titleAr,
            summaryAr = recoverySummaryAr ?: classification.explanationAr,
            technicalDetails = classification.exactErrorMessage,
            isAppCheckDebugError = classification.category == DisconnectionCategory.APP_CHECK_INVALID,
            retryCommand = retryCommand,
            retryType = retryType
        )
        _state.update {
            it.copy(
                isBusyWorking = false,
                statusNoticeAr = "",
                uiState = if (keepCurrentPlan) {
                    it.uiState
                } else {
                    CommandsUiState.Idle
                },
                activeError = compactError,
                isErrorDetailsExpanded = false,
                modelConnectionStatus = ModelConnectionStatus.Disconnected(
                    category = classification.category,
                    exactError = classification.exactErrorMessage,
                    explanationAr = classification.explanationAr
                )
            )
        }
        speakIfEnabled(classification.category.titleAr)
    }

    private fun observeExecutionPauseState() {
        viewModelScope.launch {
            executionController.isPaused.collect { paused ->
                _state.update { it.copy(isPaused = paused) }
            }
        }
        viewModelScope.launch {
            executionController.isHandedOver.collect { handedOver ->
                _state.update { it.copy(isHandedOver = handedOver) }
            }
        }
    }

    private fun observeActiveTaskBridge() {
        viewModelScope.launch {
            // 1.1.1: المسح عند انتقال مهمة جارية إلى خاملة فقط —
            // أول انبعاث false عند الإقلاع كان يمسح لقطة شاشة
            // قائمة أصلًا (من خدمة الوصول) قبل أن يقرأها أمر
            // «ماذا في شاشتي؟»، فيرد الوكيل «لم تُلتقط شاشة بعد»
            // رغم وجودها. الخصوصية محفوظة: انتهاء مهمة حقيقية
            // ما زال يمسح اللقطة.
            var wasActive = false
            _state
                .map { it.isAnyTaskRunning }
                .distinctUntilChanged()
                .collect { active ->
                    if (active || wasActive) {
                        ScreenStateBridge.setTaskActive(active)
                    }
                    wasActive = active
                }
        }
    }

    private fun observeInstalledApps() {
        viewModelScope.launch {
            runCatching {
                appOrganizer.installedAppsFlow.collect { loaded ->
                    cachedInstalledApps = loaded
                    _installedAppsByPackage.value = loaded.associateBy { it.packageName }
                }
            }
        }
    }

    private fun registerPackageChangeReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                packageChangeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }
    }

    fun refreshInstalledAppsCache(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            runCatching {
                if (forceRefresh) {
                    val refreshed = appOrganizer.refreshInstalledPackagesCache()
                    cachedInstalledApps = refreshed
                    _installedAppsByPackage.value = refreshed.associateBy { it.packageName }
                } else {
                    ensureInstalledAppsLoaded()
                }
            }
        }
    }

    private suspend fun ensureInstalledAppsLoaded(): List<InstalledAppInfo> {
        if (cachedInstalledApps.isEmpty()) {
            // 1.1.1: انتظار محدود لتحميل قائمة التطبيقات — استعلام
            // الحزم وفكّ الأيقونات قد يطول على جهاز مثقل، وأمر
            // «افتح كذا» يجب ألا يعلّق بلا نهاية ولا يفشل صامتًا:
            // عند تجاوز الحد نكمل بما في الذاكرة (قد يكون فارغًا
            // فيُصرَّح «لم أجد أي تطبيق» بدل انتظار لا ينتهي)،
            // والتحميل الخلفي يكمل فيملأ الذاكرة للأمر التالي.
            val loaded = withTimeoutOrNull(INSTALLED_APPS_LOAD_TIMEOUT_MS) {
                appOrganizer.installedAppsFlow.first()
            }
            if (loaded != null) {
                cachedInstalledApps = loaded
                _installedAppsByPackage.value = loaded.associateBy { it.packageName }
            }
        }
        return cachedInstalledApps
    }

    fun updateInputText(text: String) {
        _state.update { it.copy(inputText = text) }
    }

    // v1.0.29 (146): طلب وكيل وارد (رابط عميق / مشاركة نص / إجراء
    // صريح) — يُنفَّذ كأمر عادي تماماً (نفس البوابات والموافقات)، ثم
    // تُرسَل النتيجة إلى PendingIntent المتصل إن أُرفق (best-effort:
    // لا نتيجة إن قُتل التطبيق قبل الانتهاء).
    private var pendingInboundResultTarget: PendingIntent? = null

    fun handleInboundRequest(
        request: com.example.intents.InboundAgentRequest,
        resultTarget: PendingIntent?
    ) {
        pendingInboundResultTarget = resultTarget
        when (request) {
            is com.example.intents.InboundAgentRequest.Command ->
                analyzeAndPlanCommand(commandOverride = request.text)
            is com.example.intents.InboundAgentRequest.OpenApp ->
                analyzeAndPlanCommand(commandOverride = "افتح ${request.query}")
            // مسودة مشاركة: حقل الإدخال فقط، لا تنفيذ تلقائي أبدًا
            // (المسار الطبيعي يستهلكها CommandsScreen مع التركيز).
            is com.example.intents.InboundAgentRequest.SharedDraft -> {
                updateInputText(request.text)
                return
            }
            is com.example.intents.InboundAgentRequest.None -> return
        }
        if (resultTarget == null) return
        viewModelScope.launch {
            val finished = waitForInboundExecution()
            sendInboundResult(resultTarget, finished)
        }
    }

    /**
     * انتظار انتهاء تنفيذ الطلب الوارد: بدء التنفيذ أولاً (الخطة تُبنى
     * بشكل غير متزامن — حتى 30 ثانية)، ثم انتهاؤه (حتى 10 دقائق، أفق
     * سقف الخطوات نفسه). false تعني لم يبدأ أو لم ينتهِ في المهلة.
     */
    private suspend fun waitForInboundExecution(): Boolean {
        val started = withTimeoutOrNull(30_000L) {
            while (!_state.value.isExecuting) delay(200L)
            true
        } ?: return false
        return withTimeoutOrNull(10 * 60_000L) {
            while (_state.value.isExecuting) delay(500L)
            true
        } ?: false
    }

    /**
     * إرسال النتيجة إلى المتصل. التصنيف: لم يبدأ التنفيذ وظهر خطأ =
     * «refused» (رُفض الطلب قبل أي تنفيذ — غالباً سياسة)؛ بدأ وانتهى
     * بخطأ = «failed»؛ غير ذلك = «ok». الخطوات من آخر خطة نُفذت.
     */
    private fun sendInboundResult(target: PendingIntent, finished: Boolean) {
        val state = _state.value
        val error = state.activeError
        val status = when {
            !finished && error != null -> com.example.intents.AgentIntents.RESULT_REFUSED
            !finished || error != null -> com.example.intents.AgentIntents.RESULT_FAILED
            else -> com.example.intents.AgentIntents.RESULT_OK
        }
        val summary = state.executionTruthReportAr?.takeIf { it.isNotBlank() }
            ?: state.lastSpokenReply.takeIf { it.isNotBlank() }
            ?: error?.summaryAr?.takeIf { it.isNotBlank() }
            ?: if (finished) "تم التنفيذ." else "تعذّر التنفيذ — انتهت المهلة."
        val resultIntent = Intent().apply {
            com.example.intents.AgentIntents.buildResultExtras(status, summary, lastPlanStepsExecuted)
                .forEach { (key, value) ->
                    when (value) {
                        is String -> putExtra(key, value)
                        is Int -> putExtra(key, value)
                    }
                }
        }
        try {
            target.send(appContext, 0, resultIntent)
        } catch (e: Exception) {
            Log.w("CommandsViewModel", "Inbound result send failed", e)
        } finally {
            pendingInboundResultTarget = null
        }
    }

    fun toggleVoiceConversationMode() {
        val next = !_state.value.voiceConversationMode
        _state.update { it.copy(voiceConversationMode = next) }
        if (!next) {
            voiceManager.stopSpeaking()
        }
    }

    fun startVoiceCapture() {
        if (_state.value.isListening) {
            stopVoiceCapture()
            return
        }
        _state.update { it.copy(isListening = true, partialTranscript = "", voicePhaseAr = "جارٍ تجهيز الميكروفون…") }
        voiceManager.startListening(
            onPartialResult = { partial ->
                _state.update { it.copy(partialTranscript = partial, inputText = partial) }
            },
            onFinalConfidence = { confidence -> lastVoiceConfidence = confidence },
            onListeningPhase = { phase ->
                _state.update { it.copy(voicePhaseAr = phase) }
            },
            onFinalTranscript = { transcript ->
                val confidence = lastVoiceConfidence
                lastVoiceConfidence = -1f
                _state.update {
                    it.copy(
                        isListening = false,
                        partialTranscript = "",
                        voicePhaseAr = "",
                        inputText = transcript
                    )
                }
                if (confidence in 0f..0.45f) {
                    // Slice 4: misheard commands are confirmed, not executed.
                    pendingVoiceTranscript = transcript
                    val ask = "سمعتك تقول: «$transcript» — صح؟ قل «نعم» للتنفيذ أو أعد الأمر."
                    _state.update { it.copy(statusNoticeAr = ask, lastSpokenReply = ask) }
                    speakIfEnabled(ask)
                } else {
                    analyzeAndPlanCommand(transcript, treatAsClarificationAnswer = true)
                }
            },
            onAudioRecordedFallback = { bytes, mime ->
                processRecordedAudio(bytes, mime)
            },
            onError = { err ->
                _state.update {
                    it.copy(
                        isListening = false,
                        partialTranscript = "",
                        voicePhaseAr = "",
                        uiState = CommandsUiState.Idle,
                        activeError = CompactErrorState(
                            titleAr = "تعذر الاستماع الصوتي",
                            summaryAr = err,
                            technicalDetails = "",
                            retryType = ErrorRetryType.VOICE
                        )
                    )
                }
            }
        )
    }

    fun stopVoiceCapture() {
        voiceManager.stopListening(
            onAudioRecordedFallback = { bytes, mime ->
                processRecordedAudio(bytes, mime)
            },
            onError = { err ->
                _state.update {
                    it.copy(
                        isListening = false,
                        uiState = CommandsUiState.Idle,
                        activeError = CompactErrorState(
                            titleAr = "تعذر إكمال التسجيل الصوتي",
                            summaryAr = err,
                            technicalDetails = "",
                            retryType = ErrorRetryType.VOICE
                        )
                    )
                }
            }
        )
        _state.update { it.copy(isListening = false) }
    }

    private fun clearCachedRecordedAudio() {
        lastRecordedAudio?.first?.fill(0)
        lastRecordedAudio = null
    }

    internal fun hasCachedRecordedAudioForTest(): Boolean = lastRecordedAudio != null

    internal fun processRecordedAudio(
        bytes: ByteArray,
        mimeType: String,
        fromMiniChat: Boolean = false
    ) {
        lastRecordedAudio = bytes to mimeType
        activeTaskJob?.cancel()
        activeTaskJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    isListening = false,
                    isBusyWorking = true,
                    uiState = CommandsUiState.Planning,
                    activeError = null,
                    isErrorDetailsExpanded = false,
                    statusNoticeAr = "جارٍ تحليل التسجيل الصوتي...",
                    executionTruthReportAr = null,
                    lastExecutionOutcome = null
                )
            }
            try {
                if (networkConnectivityMonitor.refreshNow() == NetworkTier.OFFLINE) {
                    // v1.0.29 (144): دون شبكة، جرّب التفريغ المحلي أولاً
                    // (Vosk — بعد تنزيل نموذجه في البند 33) قبل إعلان
                    // تعذّر التفريغ. بلا محرك مسجَّل يبقى السلوك القديم.
                    val localText = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        voiceManager.transcribeAudioLocally(bytes, mimeType)
                    }
                    if (!localText.isNullOrBlank()) {
                        clearCachedRecordedAudio()
                        _state.update {
                            it.copy(
                                isListening = false,
                                partialTranscript = "",
                                inputText = localText
                            )
                        }
                        analyzeAndPlanCommand(localText, treatAsClarificationAnswer = true)
                        return@launch
                    }
                    clearCachedRecordedAudio()
                    val offlineAudioMsg = "أنت غير متصل بالإنترنت حالياً، لذلك تعذّر تفريغ التسجيل الصوتي عبر Gemini. استخدم أوامر مثل «افتح واتساب» أو «شغل الواي فاي» أو «اضبط السطوع» أو «امسح كاش تطبيق» عبر الكتابة أو بعد عودة الشبكة."
                    chatHistoryRepository.addAgentMessage(offlineAudioMsg, ChatMessageType.TEXT)
                    if (fromMiniChat) {
                        floatingControlManager.showMiniChatReply(offlineAudioMsg)
                    }
                    _state.update {
                        it.copy(
                            isBusyWorking = false,
                            statusNoticeAr = "",
                            lastSpokenReply = offlineAudioMsg,
                            uiState = CommandsUiState.Idle
                        )
                    }
                    speakIfEnabled(offlineAudioMsg)
                    return@launch
                }

                startGeminiProgressTimer(
                    doingNowAr = "أحلّل التسجيل الصوتي وأحوّله إلى خطة واضحة...",
                    nextStepAr = "عرض نص الأمر وخطة التنفيذ لمراجعتك",
                )
                val installed = ensureInstalledAppsLoaded()
                val appLabels = installed.map { it.label }
                val audioMeta = geminiRepository.transcribeAndPlanAudioWithMeta(
                    audioBytes = bytes,
                    mimeType = mimeType,
                    installedAppNames = appLabels,
                    onStatusUpdate = { statusMsg ->
                        _state.update { it.copy(statusNoticeAr = statusMsg, liveDoingNowAr = statusMsg) }
                    }
                )
                clearCachedRecordedAudio()
                stopGeminiProgressTimer()
                val (transcript, rawPlan) = audioMeta.value
                recordModelRouteUsage(audioMeta, transcript)
                if (transcript.isNotBlank()) {
                    chatHistoryRepository.addUserMessage(transcript)
                }

                val commandPolicy = agentPolicy.evaluateCommand(transcript, appLabels)
                if (!commandPolicy.allowed) {
                    val logDetails = if (privacyPreferences.isPrivacyModeEnabled()) {
                        "السبب: ${commandPolicy.reasonAr}"
                    } else {
                        "${com.example.security.SensitiveDataScrubber.scrub(transcript)} | السبب: ${commandPolicy.reasonAr}"
                    }
                    actionLogRepository.logAction(
                        title = "رفض أمر صوتي وفق سياسة الوكيل",
                        details = logDetails,
                        status = ActionStatus.CANCELLED,
                        actionType = "POLICY_REJECTED_AUDIO"
                    )
                    recordConversationTurn(transcript, commandPolicy.reasonAr)
                    chatHistoryRepository.addAgentMessage(commandPolicy.reasonAr, ChatMessageType.TEXT)
                    if (fromMiniChat) {
                        floatingControlManager.showMiniChatReply(commandPolicy.reasonAr)
                    }
                    _state.update {
                        it.copy(
                            inputText = "",
                            isBusyWorking = false,
                            statusNoticeAr = "",
                            lastSpokenReply = commandPolicy.reasonAr,
                            uiState = CommandsUiState.Idle
                        )
                    }
                    speakIfEnabled(commandPolicy.reasonAr)
                    return@launch
                }

                val route = ChatIntentRouter.classifyIntent(transcript, appLabels)
                if (route !is ChatRouteIntent.ExecuteCommandPlan) {
                    handleNonPlanIntent(route, installed, transcript)
                    if (fromMiniChat) {
                        floatingControlManager.showMiniChatReply(_state.value.lastSpokenReply.ifBlank { "تم تنفيذ الأمر الصوتي." })
                    }
                    _state.update { it.copy(inputText = "", isBusyWorking = false, statusNoticeAr = "") }
                    return@launch
                }

                val planPolicy = agentPolicy.validatePlan(rawPlan)
                if (!planPolicy.allowed) {
                    val logDetails = if (privacyPreferences.isPrivacyModeEnabled()) {
                        "السبب: ${planPolicy.reasonAr}"
                    } else {
                        "${com.example.security.SensitiveDataScrubber.scrub(transcript)} | السبب: ${planPolicy.reasonAr}"
                    }
                    actionLogRepository.logAction(
                        title = "رفض خطة صوتية غير مطابقة للسياسة",
                        details = logDetails,
                        status = ActionStatus.CANCELLED,
                        actionType = "POLICY_REJECTED_PLAN"
                    )
                    recordConversationTurn(transcript, planPolicy.reasonAr)
                    chatHistoryRepository.addAgentMessage(planPolicy.reasonAr, ChatMessageType.TEXT)
                    if (fromMiniChat) {
                        floatingControlManager.showMiniChatReply(planPolicy.reasonAr)
                    }
                    _state.update {
                        it.copy(
                            inputText = "",
                            isBusyWorking = false,
                            statusNoticeAr = "",
                            lastSpokenReply = planPolicy.reasonAr,
                            uiState = CommandsUiState.Idle
                        )
                    }
                    speakIfEnabled(planPolicy.reasonAr)
                    return@launch
                }

                val groundedPlan = screenVerifier.groundPlanAgainstReality(rawPlan, installed)
                val planSummaryMsg = buildPlanChatSummary(groundedPlan)
                recordConversationTurn(transcript, planSummaryMsg)
                chatHistoryRepository.addAgentMessage(planSummaryMsg, ChatMessageType.PLAN)
                if (fromMiniChat) {
                    floatingControlManager.showMiniChatReply(groundedPlan.spokenReplyAr.ifBlank { planSummaryMsg })
                }

                _state.update {
                    it.copy(
                        inputText = "",
                        isBusyWorking = false,
                        statusNoticeAr = "",
                        lastSpokenReply = groundedPlan.spokenReplyAr,
                        uiState = CommandsUiState.PlanActive(groundedPlan)
                    )
                }
                speakIfEnabled(groundedPlan.spokenReplyAr)
            } catch (e: TimeoutCancellationException) {
                stopGeminiProgressTimer()
                _state.update {
                    it.copy(
                        isBusyWorking = false,
                        statusNoticeAr = "",
                        liveDoingNowAr = "",
                        liveNextStepAr = "",
                        liveWaitingForUserAr = "",
                        uiState = CommandsUiState.Idle,
                        activeError = CompactErrorState(
                            titleAr = "انتهت مهلة تحليل الصوت",
                            summaryAr = "استغرق تحليل الصوت وقتاً أطول من المهلة الإجمالية (${it.geminiTimeoutSeconds} ثانية). اضغط إعادة المحاولة.",
                            technicalDetails = e.message ?: "TimeoutCancellationException",
                            retryType = ErrorRetryType.VOICE
                        )
                    )
                }
            } catch (e: CancellationException) {
                clearCachedRecordedAudio()
                stopGeminiProgressTimer()
                throw e
            } catch (e: Exception) {
                stopGeminiProgressTimer()
                if (fromMiniChat) {
                    floatingControlManager.showMiniChatReply("تعذر تحليل الصوت حالياً، حاول مجدداً.")
                }
                handleGeminiFailure("Audio planning", e, retryType = ErrorRetryType.VOICE)
            }
        }
    }

    /**
     * v1.0.29 («شرح ذكي» — Gemini v1.1): يرسل الموضوع إلى Gemini
     * كطلب شرح عبر مسار المحادثة نفسه (تُلحَق به تعليمة الشرح في
     * handleConversationalChat). موضوع فارغ = لا شيء.
     */
    fun explainSmart(topic: String) {
        if (topic.isBlank()) return
        analyzeAndPlanCommand(com.example.explain.AiExplainer.buildRequest(topic))
    }

    fun analyzeAndPlanCommand(
        commandOverride: String? = null,
        addUserBubble: Boolean = true,
        // 1.0.83: إدخال علي اليدوي/الصوتي أثناء سؤال توضيحي
        // معلّق هو جوابه الحر، لا أمر جديد منفصل.
        treatAsClarificationAnswer: Boolean = commandOverride == null
    ) {
        val command = (commandOverride ?: _state.value.inputText).trim()
        if (command.isEmpty()) {
            _state.update {
                it.copy(
                    activeError = CompactErrorState(
                        titleAr = "أدخل أمراً أولاً",
                        summaryAr = "اكتب رسالتك أو اضغط زر الميكروفون للتحدث.",
                        technicalDetails = "",
                        retryType = ErrorRetryType.CONNECTION_CHECK
                    )
                )
            }
            return
        }

        if (treatAsClarificationAnswer && _state.value.pendingClarification != null) {
            answerClarification(command)
            return
        }

        lastSubmittedCommand = command
        activeTaskJob?.cancel()
        executionJob?.cancel()
        gameLoopJob?.cancel()
        executionController.reset()

        activeTaskJob = viewModelScope.launch {
            if (commandOverride == null) {
                _state.update { it.copy(inputText = "") }
            }
            executeCommandInternal(
                command = command,
                addUserBubble = addUserBubble,
                allowQueueWhenOffline = true
            )
        }
    }

    /**
     * 1.0.83: جواب علي على السؤال التوضيحي (خيار مضغوط أو
     * نص حر أو صوت) يكمل المهمة الأصلية عبر مسار الأوامر
     * الكامل — سياسة وخطة وموافقات حساسة كما هي، فلا تجاوز
     * موافقة عبر سؤال. سؤال واحد فقط: إعادة التخطيط بعلم
     * clarificationAlreadyAsked فيقرر النموذج بعدها.
     */
    fun answerClarification(answerAr: String) {
        val pending = _state.value.pendingClarification ?: return
        val answer = answerAr.trim()
        if (answer.isEmpty()) return
        _state.update { it.copy(pendingClarification = null, inputText = "") }
        activeTaskJob?.cancel()
        executionJob?.cancel()
        gameLoopJob?.cancel()
        executionController.reset()
        val combined = com.example.executor.ClarificationPolicy
            .combinedCommand(pending.originalCommand, answer)
        lastSubmittedCommand = combined
        activeTaskJob = viewModelScope.launch {
            chatHistoryRepository.addUserMessage(answer)
            executeCommandInternal(
                command = combined,
                addUserBubble = false,
                allowQueueWhenOffline = true,
                clarificationAlreadyAsked = true
            )
        }
    }

    /** إلغاء السؤال المعلّق صراحة — بلا تنفيذ وبلا تخمين. */
    fun dismissClarification() {
        if (_state.value.pendingClarification == null) return
        _state.update { it.copy(pendingClarification = null) }
        val reply = "حسنًا، ألغيت السؤال ولم أنفّذ شيئًا. اكتب أمرك متى شئت."
        viewModelScope.launch {
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
        }
        _state.update { it.copy(lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    /**
     * 1.0.84: تجاهل سطر الشفافية يمسح سياق المتابعة أيضًا،
     * فالأمر التالي يبدأ مستقلًا بلا ربط قسري.
     */
    fun dismissFollowUpNotice() {
        followUpContext = null
        _state.update { it.copy(followUpNoticeAr = null) }
    }

    fun dismissPlanReviewNotice() {
        _state.update { it.copy(planReviewNoticeAr = null) }
    }

    /** زر فتح وجهة الخريطة: ضغطة علي تنقّل داخليًا فقط. */
    fun openAppMapAction() {
        val action = _state.value.appMapOpenAction ?: return
        _state.update {
            it.copy(
                appMapOpenAction = null,
                appMapNavigationRequest = action
            )
        }
    }

    fun dismissAppMapAction() {
        _state.update { it.copy(appMapOpenAction = null) }
    }

    /** استهلكت شاشة الأوامر طلب التنقّل — لا يتكرر. */
    fun clearAppMapNavigationRequest() {
        _state.update { it.copy(appMapNavigationRequest = null) }
    }

    /**
     * 1.0.89 خريطة التطبيق: النموذج اختار وجهة من الخريطة
     * المحقونة — نتحقق منها ضد السجل وضد موصّلات علي
     * الفعلية، ثم نعرض بحسب شكل طلبه: «أظهر» تنقّل فوري
     * بمسارات التطبيق القائمة مع إبراز العنصر المسمى،
     * و«وين» جواب بالمكان وزر فتح، و«شو فيك تعمل» ملخص
     * من الخريطة. وجهة مجهولة أو موصّل غير موجود يُصرَّح
     * بهما — لا تخمين ولا اختراع. التنقّل الداخلي لا ينفّذ
     * إجراءً حساسًا بذاته والموافقات كما هي.
     * يرجع true إن عولج الطلب هنا (لا خطة تنفيذ خارجية).
     */
    private suspend fun handleAppMapPlan(
        command: String,
        kind: com.example.appmap.AppMapKind,
        plan: AgentPlan
    ): Boolean {
        val entry = com.example.appmap.AppMap
            .byId(plan.appMapEntryId)
        if (entry == null &&
            kind != com.example.appmap.AppMapKind.CAPABILITIES
        ) {
            val closest = com.example.appmap.AppMap
                .search(command, limit = 3)
            val reply = buildString {
                append(
                    "ما لقيت هالشي بخريطة التطبيق، وما رح " +
                        "خمّن مكانًا غير موجود."
                )
                if (closest.isNotEmpty()) {
                    append(" أقرب ما عندي: ")
                    append(
                        closest.joinToString("، ") {
                            "«${it.titleAr}» (${it.locationAr})"
                        }
                    )
                    append(". قل «افتح» واسم واحد منها.")
                }
            }
            recordConversationTurn(command, reply)
            chatHistoryRepository.addAgentMessage(
                reply, ChatMessageType.TEXT
            )
            _state.update {
                it.copy(
                    isBusyWorking = false,
                    statusNoticeAr = "",
                    liveDoingNowAr = "",
                    liveNextStepAr = "",
                    liveWaitingForUserAr = "",
                    lastSpokenReply = reply,
                    uiState = CommandsUiState.Idle,
                    appMapOpenAction = closest.firstOrNull()?.let {
                        AppMapOpenAction(
                            entryId = it.id,
                            labelAr = "افتح «${it.titleAr}»"
                        )
                    }
                )
            }
            speakIfEnabled(reply)
            return true
        }
        // موصّل مسمّى: تحقق ضد موصّلات علي الفعلية بالاسم
        // فقط — لا رمز ولا عنوان يخرج في الرد.
        var highlightAr = plan.appMapHighlightAr.trim()
        if (entry?.id == "connectors" && highlightAr.isNotBlank()) {
            val names = runCatching {
                com.example.connectors.ConnectorStore(appContext)
                    .configs().map { it.nameAr }
            }.getOrDefault(emptyList())
            val resolved = com.example.appmap.AppMap
                .resolveConnectorName(highlightAr, names)
            if (resolved == null) {
                val reply = if (names.isEmpty()) {
                    "لا موصّل باسم «$highlightAr» — ما عندك " +
                        "موصّلات بعد أصلًا. افتح «الموصّلات» " +
                        "لإضافة واحد."
                } else {
                    "لا موصّل باسم «$highlightAr» عندك. " +
                        "موصّلاتك: " +
                        names.joinToString("، ") { "«$it»" } +
                        ". قل «أظهر موصّل» واسمه كما هو."
                }
                recordConversationTurn(command, reply)
                chatHistoryRepository.addAgentMessage(
                    reply, ChatMessageType.TEXT
                )
                _state.update {
                    it.copy(
                        isBusyWorking = false,
                        statusNoticeAr = "",
                        liveDoingNowAr = "",
                        liveNextStepAr = "",
                        liveWaitingForUserAr = "",
                        lastSpokenReply = reply,
                        uiState = CommandsUiState.Idle,
                        appMapOpenAction = AppMapOpenAction(
                            entryId = "connectors",
                            labelAr = "افتح «الموصّلات»"
                        )
                    )
                }
                speakIfEnabled(reply)
                return true
            }
            highlightAr = resolved
        }
        val reply = plan.spokenReplyAr.trim().ifBlank {
            when {
                entry == null -> com.example.appmap.AppMap
                    .capabilitiesSummaryAr()
                kind == com.example.appmap.AppMapKind.WHERE ->
                    "«${entry.titleAr}» بتلاقيها: " +
                        "${entry.locationAr}. " +
                        entry.descriptionAr
                highlightAr.isNotBlank() ->
                    "هي «$highlightAr» في «${entry.titleAr}» — " +
                        "فتحتها وبرّزتها لك."
                else -> "فتحت «${entry.titleAr}» — " +
                    entry.descriptionAr
            }
        }
        val action = entry?.let {
            AppMapOpenAction(
                entryId = it.id,
                labelAr = "افتح «${it.titleAr}»",
                highlightAr = highlightAr
            )
        }
        actionLogRepository.logAction(
            title = if (kind ==
                com.example.appmap.AppMapKind.SHOW
            ) {
                "فتح من خريطة التطبيق: " +
                    (entry?.titleAr ?: "قدرات الوكيل")
            } else {
                "جواب من خريطة التطبيق: " +
                    (entry?.titleAr ?: "قدرات الوكيل")
            },
            details = "الأمر: " + com.example.security
                .SensitiveDataScrubber.scrub(command) +
                (entry?.let { " — الوجهة: ${it.locationAr}" }
                    ?: ""),
            status = ActionStatus.SUCCESS,
            actionType = "APP_MAP"
        )
        recordConversationTurn(command, reply)
        chatHistoryRepository.addAgentMessage(
            reply, ChatMessageType.TEXT
        )
        _state.update {
            it.copy(
                isBusyWorking = false,
                statusNoticeAr = "",
                liveDoingNowAr = "",
                liveNextStepAr = "",
                liveWaitingForUserAr = "",
                lastSpokenReply = reply,
                uiState = CommandsUiState.Idle,
                appMapOpenAction = if (kind ==
                    com.example.appmap.AppMapKind.SHOW
                ) {
                    null
                } else {
                    action
                },
                appMapNavigationRequest = if (kind ==
                    com.example.appmap.AppMapKind.SHOW
                ) {
                    action
                } else {
                    null
                }
            )
        }
        speakIfEnabled(reply)
        return true
    }

    // Plan presentation lives in CommandsTaskCoordinator; thin wrapper,
    // same signature and behavior.
    private suspend fun presentPlan(
        rawPlan: AgentPlan,
        installed: List<InstalledAppInfo>,
        command: String,
        planSourceAr: String
    ): Boolean = taskCoordinator.presentPlan(rawPlan, installed, command, planSourceAr)

    internal suspend fun executeCommandInternal(
        command: String,
        addUserBubble: Boolean = true,
        allowQueueWhenOffline: Boolean = true,
        clarificationAlreadyAsked: Boolean = false
    ): Boolean {
            // لعب-3: أوامر تسليم صوتية/نصية أثناء اللعب تسبق كل تخطيط.
            if (_state.value.isGameplayRunning || _state.value.isHandedOver) {
                when (com.example.game.PlayHandoverCommands.parse(command)) {
                    com.example.game.PlayHandoverCommand.TAKE_OVER -> {
                        if (addUserBubble) chatHistoryRepository.addUserMessage(command)
                        handOverControlToUser()
                        _state.update { it.copy(isBusyWorking = false) }
                        return true
                    }
                    com.example.game.PlayHandoverCommand.RESUME -> {
                        if (addUserBubble) chatHistoryRepository.addUserMessage(command)
                        resumeFromHandOver()
                        _state.update { it.copy(isBusyWorking = false) }
                        return true
                    }
                    com.example.game.PlayHandoverCommand.STOP -> {
                        if (addUserBubble) chatHistoryRepository.addUserMessage(command)
                        stopCurrentTask()
                        _state.update { it.copy(isBusyWorking = false) }
                        return true
                    }
                    null -> Unit
                }
            }
        _state.update {
            it.copy(
                uiState = CommandsUiState.Idle,
                pendingApprovalStep = null,
                pendingApprovalPlan = null,
                isExecuting = false,
                isGameplayRunning = false,
                isBusyWorking = true,
                activeError = null,
                isErrorDetailsExpanded = false,
                statusNoticeAr = "يفكر الوكيل ويتحقق من الشاشة الحقيقية...",
                executionTruthReportAr = null,
                    lastExecutionOutcome = null
            )
        }

        return try {
            if (addUserBubble) {
                chatHistoryRepository.addUserMessage(command)
            }
            val installed = ensureInstalledAppsLoaded()
            val appLabels = installed.map { it.label }

            // 1. فحص الممنوعات الصارمة (كلمات مرور، بصمة، دفع، حذف بيانات، تحويل أموال...)
            val initialPolicy = agentPolicy.evaluateCommand(command, appLabels)
            if (!initialPolicy.allowed) {
                val reason = initialPolicy.reasonAr
                val logDetails = if (privacyPreferences.isPrivacyModeEnabled()) {
                    "السبب: $reason"
                } else {
                    "${com.example.security.SensitiveDataScrubber.scrub(command)} | السبب: $reason"
                }
                actionLogRepository.logAction(
                    title = "رفض أمر وفق سياسة الوكيل",
                    details = logDetails,
                    status = ActionStatus.CANCELLED,
                    actionType = "POLICY_REJECTED"
                )
                recordConversationTurn(command, reason)
                chatHistoryRepository.addAgentMessage(reason, ChatMessageType.TEXT)
                _state.update {
                    it.copy(
                        isBusyWorking = false,
                        statusNoticeAr = "",
                        lastSpokenReply = reason,
                        uiState = CommandsUiState.Idle
                    )
                }
                speakIfEnabled(reason)
                return false
            }

            // Slice 4: connected memory — explicit remember/forget/recall,
            // voice confirmation, and taught-procedure invocation by name,
            // all before planning (voice recall included: same path).
            val pendingVoice = pendingVoiceTranscript
            if (pendingVoice != null &&
                com.example.teach.normalizeArabicForMatch(command) in setOf("نعم", "اي", "أي", "نفذ", "صح")
            ) {
                pendingVoiceTranscript = null
                return executeCommandInternal(pendingVoice, addUserBubble = false, allowQueueWhenOffline)
            }
            when (val memoryIntent = com.example.data.local.MemoryIntents.parse(command)) {
                is com.example.data.local.MemoryIntent.Remember -> {
                    val id = userMemoryRepository.rememberFact(memoryIntent.fact)
                    val reply = if (id >= 0) "حفظتها في ذاكرتي: «${memoryIntent.fact}»"
                        else "وضع الخصوصية مفعّل — لم أحفظ شيئاً."
                    chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                    _state.update { it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = reply, uiState = CommandsUiState.Idle) }
                    speakIfEnabled(reply)
                    return true
                }
                is com.example.data.local.MemoryIntent.Forget -> {
                    val matches = userMemoryRepository.getAllMemories().filter {
                        com.example.data.local.MemoryIntents.relevance(memoryIntent.query, it.fact) > 0
                    }
                    matches.forEach { userMemoryRepository.forgetFact(it.id) }
                    val reply = if (matches.isEmpty()) "لا أجد في ذاكرتي شيئاً عن «${memoryIntent.query}»."
                        else "نسيت ${matches.size} معلومة عن «${memoryIntent.query}»."
                    chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                    _state.update { it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = reply, uiState = CommandsUiState.Idle) }
                    speakIfEnabled(reply)
                    return true
                }
                is com.example.data.local.MemoryIntent.Recall -> {
                    val facts = com.example.data.local.MemoryIntents.relevantFacts(
                        memoryIntent.query, userMemoryRepository.getAllMemories(), 1200
                    ).filter {
                        memoryIntent.query.isBlank() ||
                            com.example.data.local.MemoryIntents.relevance(memoryIntent.query, it.fact) > 0
                    }
                    val reply = if (facts.isEmpty()) "لا أتذكر شيئاً محفوظاً عن ذلك بعد. قل «تذكّر أن…» لأحفظ."
                        else "أتذكّر:\n" + facts.joinToString("\n") { "- ${it.fact}" }
                    chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                    _state.update { it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = reply, uiState = CommandsUiState.Idle) }
                    speakIfEnabled(reply)
                    return true
                }
                null -> Unit
            }
            val procedureMatch = runCatching {
                val normalizedCommand = com.example.teach.normalizeArabicForMatch(command)
                learnedProcedureDao.getAll().firstOrNull { entity ->
                    val name = com.example.teach.normalizeArabicForMatch(entity.name)
                    name.isNotBlank() && entity.status == "ACTIVE" &&
                        (normalizedCommand == name || normalizedCommand.contains(name))
                }
            }.getOrNull()
            if (procedureMatch != null) {
                val procedure = com.example.teach.LearnedProcedure.fromJson(procedureMatch.stepsJson)
                val service = ScreenStateBridge.getService()
                if (procedure != null && procedure.steps.isNotEmpty() && service != null) {
                    _state.update { it.copy(statusNoticeAr = "أشغّل الإجراء المعلَّم «${procedureMatch.name}»…") }
                    val result = com.example.teach.LearnedProcedureRunner().run(
                        procedure = procedure,
                        service = service,
                        onProgress = { stepAr ->
                            _state.update { it.copy(statusNoticeAr = "«${procedureMatch.name}» — $stepAr") }
                        },
                        onNeedsUserConfirmation = { questionAr ->
                            requestUserApprovalViaUi(
                                SensitiveActionRequest(
                                    source = com.example.policy.SensitiveActionSource.PLAN_STEP,
                                    actionType = null,
                                    titleAr = "تأكيد إجراء معلَّم",
                                    descriptionAr = questionAr,
                                    targetAppName = procedureMatch.name,
                                    safetyReasonAr = questionAr
                                )
                            )
                        }
                    )
                    if (result.stale) {
                        runCatching { learnedProcedureDao.updateStatus(procedureMatch.id, "STALE") }
                    }
                    val reply = if (result.success)
                        "اكتمل الإجراء المعلَّم «${procedureMatch.name}» — ${result.stepsExecuted} خطوة."
                    else "تعذّر الإجراء المعلَّم «${procedureMatch.name}»: ${result.failedStepAr}"
                    chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                    _state.update { it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = reply, uiState = CommandsUiState.Idle) }
                    speakIfEnabled(reply)
                    return result.success
                }
            }

            // v1.0.18 — المخطط المحلي دون إنترنت: قبل أي تصنيف أو Gemini، إن كان
            // الجهاز دون شبكة وكان الأمر قابلاً للتخطيط محلياً (سطوع، معلومات
            // تطبيق/مسح كاش، لوحة إعدادات محددة)، تُبنى خطة محلية كاملة وتُعرض
            // (عرض + تنفيذ + تحقق) بدل حفظ الأمر في طابور انتظار الشبكة.
            // ما لا يبنيه المخطط يسلك مساره المعتاد (أمر محلي مباشر، أو طابور).
            if (networkConnectivityMonitor.refreshNow() == NetworkTier.OFFLINE) {
                val localPlan = LocalPlanBuilder.buildLocalPlan(command)
                if (localPlan != null) {
                    actionLogRepository.logAction(
                        title = "بناء خطة محلية دون إنترنت",
                        details = "الأمر «${com.example.security.SensitiveDataScrubber.scrub(command)}» — خطة محلية من ${localPlan.steps.size} خطوات دون Gemini.",
                        status = ActionStatus.SUCCESS,
                        actionType = "LOCAL_PLAN_BUILT"
                    )
                    return presentPlan(localPlan, installed, command, planSourceAr = "محلية")
                }
            }

            // 1.0.89 خريطة التطبيق: بوابة الحقن فقط — أمر
            // عن Agent ai نفسه يذهب لمخطط النموذج مع الخريطة
            // المضغوطة والنموذج يختار الوجهة؛ مسار محلي
            // محدد قائم (عرض تطبيقات/فتح تطبيق) لا يُسرق،
            // وأمر خارجي عادي بلا حقن ولا كلفة.
            val appMapKind = com.example.appmap.AppMap
                .classify(command, appLabels)
            val classifiedRoute = ChatIntentRouter
                .classifyIntent(command, appLabels)
            val route = if (appMapKind != null &&
                (classifiedRoute is
                    ChatRouteIntent.ConversationalChat ||
                    classifiedRoute is
                    ChatRouteIntent.ExecuteCommandPlan)
            ) {
                ChatRouteIntent.ExecuteCommandPlan(command)
            } else {
                classifiedRoute
            }
            when (route) {
                is ChatRouteIntent.ExecuteCommandPlan -> {
                    val currentTier = networkConnectivityMonitor.refreshNow()
                    if (currentTier == NetworkTier.OFFLINE && allowQueueWhenOffline) {
                        enqueueOfflineCommand(
                            commandText = command,
                            reasonAr = "الأوامر المحلية مثل فتح التطبيقات والمنبه والتذكير والواي فاي والاتصال ووضع الرنين والسطوع ومعلومات التطبيق تعمل فوراً بدون شبكة."
                        )
                        _state.update {
                            it.copy(
                                isBusyWorking = false,
                                statusNoticeAr = "",
                                liveDoingNowAr = "",
                                liveNextStepAr = "",
                                liveWaitingForUserAr = "",
                                uiState = CommandsUiState.Idle
                            )
                        }
                        return true
                    }

                    _state.update {
                        it.copy(
                            uiState = CommandsUiState.Planning,
                            statusNoticeAr = "أجهّز لك خطة التنفيذ خطوة بخطوة..."
                        )
                    }
                    startGeminiProgressTimer(
                        doingNowAr = "أفحص طلبك وأجهّز خطة العمل عبر Gemini...",
                        nextStepAr = "عرض الخطوات المرقّمة ومراجعة أي إجراء حساس",
                            )
                    val foregroundPackage: String? =
                        ScreenStateBridge.getService()?.captureCurrentScreen()?.packageName
                            ?.takeIf { it.isNotBlank() }
                    val rawScreenSummary = if (foregroundPackage == appContext.packageName) {
                        // v1.0.31 (P0-4): the captured tree is the agent's
                        // own overlay — never send its labels to Gemini
                        // as "the screen".
                        "الشاشة الحالية هي شاشة Agent ai نفسه — لا عناصر تطبيق آخر ظاهرة."
                    } else if (privacyPreferences.isPrivacyModeEnabled()) {
                        ScreenStateBridge.getService()?.captureCurrentScreen()?.toMinimalPrivacyPromptText()
                            ?: "سياق مقتضب (وضع الخصوصية مفعّل)"
                    } else {
                        ScreenStateBridge.getService()?.captureCurrentScreen()
                            ?.toCompactPromptText()
                            ?: "داخل تطبيق Agent ai (خدمة إمكانية الوصول غير مفعلة حالياً)"
                    }

                    val memoryContext = if (privacyPreferences.isPrivacyModeEnabled()) {
                        ""
                    } else {
                        userMemoryRepository.buildRelevantMemoryContext(
                            query = command,
                            procedureNames = runCatching {
                                learnedProcedureDao.getAll().map { it.name }
                            }.getOrDefault(emptyList()),
                            maxChars = 900
                        )
                    }
                    val activeMode = _state.value.activeAgentMode
                    val enrichedScreenSummary = buildString {
                        append(AgentPromptRules.enrichPlanScreenSummary(rawScreenSummary))
                        if (memoryContext.isNotBlank()) {
                            appendLine()
                            append(memoryContext)
                        }
                        if (!privacyPreferences.isPrivacyModeEnabled() &&
                            activeMode != AgentMode.NORMAL &&
                            activeMode.promptInstructionAr.isNotBlank()
                        ) {
                            appendLine()
                            append(activeMode.promptInstructionAr)
                        }
                    }.trim()

                    // v1.0.29 (159) + v1.0.30 (159 تلقائياً): تقرير التطبيق
                    // المستهدف يُضمَّن في الموجّه حتى يخطط Gemini من معرفة
                    // بالشاشات لا من تخمين. عندما يكون التطبيق المستهدف
                    // في المقدمة أصلاً، يُبنى التقرير قبل التخطيط إن لم
                    // يكن طازجاً (`ensureReportBeforeEntry`)؛ وإلا يُستخدم
                    // المخزَّن من دخول سابق، أو تعمل الخطة بلا تقرير
                    // ويُبنى التقرير بعد فتح التطبيق ليُستخدم في إعادة
                    // التخطيط.
                    val targetReportText: String? = runCatching {
                        val match = AppNameMatcher.match(command, installed)
                        val target = (match as? AppMatchResult.SingleMatch)?.app
                        val targetPkg = target?.packageName
                        if (targetPkg.isNullOrBlank() || targetPkg == appContext.packageName) null
                        else appReportStore?.ensureReportBeforeEntry(
                            targetPkg,
                            target.label,
                            foregroundPackage
                        )?.let { report ->
                            appReportStore.reportPromptText(report, target.label)
                        }
                    }.getOrNull()

                    // 1.0.84: لقطة سياق المتابعة قبل التخطيط —
                    // طازجة فقط، لا خصوصية، ولا ربط الأمر بنفسه
                    // (إعادة محاولة الأمر نفسه ليست متابعة).
                    val followUpSnapshot = if (
                        privacyPreferences.isPrivacyModeEnabled()
                    ) null else followUpContext
                        ?.freshOrNull(System.currentTimeMillis())
                        ?.takeIf { it.lastCommandAr != command.trim() }
                    val planMeta = geminiRepository.generateCommandPlanWithMeta(
                        userCommand = command,
                        installedAppNames = appLabels,
                        currentScreenSummary = enrichedScreenSummary,
                        onStatusUpdate = { statusMsg ->
                            _state.update { it.copy(statusNoticeAr = statusMsg, liveDoingNowAr = statusMsg) }
                        },
                        appReportText = targetReportText,
                        allowClarification = !clarificationAlreadyAsked,
                        followUpContextAr = followUpSnapshot?.promptAr(),
                        appMapContextAr = appMapKind?.let {
                            com.example.appmap.AppMap
                                .promptContextAr(it)
                        }
                    )
                    stopGeminiProgressTimer()
                    recordModelRouteUsage(planMeta, command)
                    val rawPlan = planMeta.value
                    // 1.0.84: شفافية الربط — فقط إن أُرسل سياق
                    // وصرّح النموذج أنه اعتمد عليه.
                    if (followUpSnapshot != null &&
                        rawPlan.followUpContextUsedAr.isNotBlank()
                    ) {
                        _state.update {
                            it.copy(
                                followUpNoticeAr =
                                    "اعتمدت على: ${rawPlan.followUpContextUsedAr}"
                            )
                        }
                    }

                    // 1.0.83: النموذج قرر الغموض — سؤال واحد
                    // بخيارات بدل تنفيذ تخميني. يبقى معروضًا
                    // بلا تجميد؛ الجواب يكمل المهمة الأصلية.
                    if (com.example.executor.ClarificationPolicy
                            .shouldAsk(rawPlan, clarificationAlreadyAsked)
                    ) {
                        val clarification = rawPlan.clarification!!
                        val question = clarification.questionAr
                        recordConversationTurn(command, question)
                        chatHistoryRepository.addAgentMessage(
                            question, ChatMessageType.TEXT
                        )
                        _state.update {
                            it.copy(
                                isBusyWorking = false,
                                statusNoticeAr = "",
                                liveDoingNowAr = "",
                                liveNextStepAr = "",
                                liveWaitingForUserAr = question,
                                lastSpokenReply = question,
                                uiState = CommandsUiState.Idle,
                                pendingClarification = PendingClarification(
                                    originalCommand = command,
                                    questionAr = question,
                                    optionsAr = clarification.optionsAr
                                )
                            )
                        }
                        speakIfEnabled(question)
                        return true
                    }

                    // 1.0.85 بساطة: ضغط حشو الخطة فقط
                    // (تكرار حرفي/انتظار مكرر) — لا فعل ولا
                    // موافقة يُحذفان، والنموذج صاحب القرار.
                    val lean = com.example.executor.LeanPlanPolicy
                        .compact(rawPlan)
                    val leanPlan = lean.plan
                    // 1.0.85 مراجعة بعين جديدة للمعقد/الحساس
                    // فقط بسياق نظيف؛ فشلها لا يحجب التنفيذ
                    // ولا يخفي نفسه، وملاحظاتها تنبيه لعلي
                    // بلا تعديل تلقائي وبلا مساس بالموافقات.
                    if (com.example.executor.PlanReviewPolicy
                            .shouldReview(leanPlan)
                    ) {
                        runCatching {
                            val reviewMeta = geminiRepository
                                .reviewPlanFreshWithMeta(
                                    command = command,
                                    plan = leanPlan
                                )
                            recordModelRouteUsage(
                                reviewMeta, command
                            )
                            reviewMeta.value.noticeAr()
                        }.onSuccess { notice ->
                            if (notice.isNotBlank()) {
                                _state.update {
                                    it.copy(
                                        planReviewNoticeAr = notice
                                    )
                                }
                            }
                        }.onFailure { error ->
                            if (error is
                                kotlinx.coroutines
                                    .CancellationException
                            ) {
                                throw error
                            }
                            _state.update {
                                it.copy(
                                    planReviewNoticeAr =
                                        "تعذّرت مراجعة الخطة بعين " +
                                            "جديدة هذه المرة — " +
                                            "الخطة والموافقات " +
                                            "كما هي، راجعها بنفسك."
                                )
                            }
                        }
                    }
                    // 1.0.89: خطة داخلية صافية (وجهة خريطة
                    // بلا خطوات تنفيذ خارجية) تُعالج هنا
                    // بتنقّل/جواب/زر — خطة مختلطة بخطوات
                    // حقيقية تسلك عرض الخطة المعتاد وموافقاتها.
                    if (appMapKind != null &&
                        leanPlan.steps.all {
                            it.actionType ==
                                com.example.model.StepActionType
                                    .SPEAK_ANSWER
                        } &&
                        (leanPlan.appMapEntryId.isNotBlank() ||
                            appMapKind ==
                            com.example.appmap.AppMapKind
                                .CAPABILITIES ||
                            appMapKind ==
                            com.example.appmap.AppMapKind.WHERE ||
                            appMapKind ==
                            com.example.appmap.AppMapKind.SHOW)
                    ) {
                        return handleAppMapPlan(
                            command, appMapKind, leanPlan
                        )
                    }
                    return presentPlan(leanPlan, installed, command, planSourceAr = "Gemini")
                }

                else -> {
                    handleNonPlanIntent(route, installed, command, allowQueueWhenOffline = allowQueueWhenOffline)
                    _state.update {
                        it.copy(
                            isBusyWorking = false,
                            statusNoticeAr = "",
                            liveDoingNowAr = "",
                            liveNextStepAr = "",
                            liveWaitingForUserAr = ""
                        )
                    }
                    true
                }
            }
        } catch (e: TimeoutCancellationException) {
            stopGeminiProgressTimer()
            _state.update {
                it.copy(
                    isBusyWorking = false,
                    statusNoticeAr = "",
                    liveDoingNowAr = "",
                    liveNextStepAr = "",
                    liveWaitingForUserAr = "",
                    uiState = CommandsUiState.Idle,
                    activeError = CompactErrorState(
                        titleAr = "انتهت مهلة الاتصال",
                        summaryAr = "استغرقت الاستجابة وقتاً أطول من المهلة الإجمالية (${it.geminiTimeoutSeconds} ثانية). أعد المحاولة الآن.",
                        technicalDetails = e.message ?: "TimeoutCancellationException",
                        retryCommand = command,
                        retryType = ErrorRetryType.COMMAND
                    )
                )
            }
            false
        } catch (e: CancellationException) {
            stopGeminiProgressTimer()
            throw e
        } catch (e: Exception) {
            stopGeminiProgressTimer()
            handleGeminiFailure(
                contextTag = "Chat command",
                e = e,
                retryType = ErrorRetryType.COMMAND,
                retryCommand = command
            )
            false
        }
    }

    private suspend fun handleNonPlanIntent(
        route: ChatRouteIntent,
        installedApps: List<InstalledAppInfo>,
        rawCommand: String? = null,
        allowQueueWhenOffline: Boolean = true
    ) {
        val cmdText = rawCommand.orEmpty()
        when (route) {
            is ChatRouteIntent.ShowApps -> handleShowApps(route, installedApps, cmdText)
            ChatRouteIntent.ReadScreen -> handleReadScreen(installedApps, cmdText)
            ChatRouteIntent.ShowActionHistory -> handleShowActionHistory(cmdText)
            ChatRouteIntent.MorningRoutine -> handleMorningRoutine(installedApps, cmdText)
            ChatRouteIntent.SummarizeMyDay -> handleSummarizeMyDay(installedApps, cmdText)
            ChatRouteIntent.PromptReminderDetails -> handlePromptReminderDetails(cmdText)
            is ChatRouteIntent.CreateTaskOrReminder -> handleCreateTaskOrReminder(route, cmdText)
            is ChatRouteIntent.CreateMultipleTasksOrReminders -> handleCreateMultipleTasksOrReminders(route, cmdText)
            ChatRouteIntent.ListTasksAndReminders -> handleListTasks(cmdText)
            is ChatRouteIntent.CancelTaskOrReminder -> handleCancelTaskByQuery(route.queryText, cmdText)
            is ChatRouteIntent.StartGameplay -> startGameplayGoal(route.goalText, route.gameQuery, installedApps)
            is ChatRouteIntent.FileManagement -> handleFileManagement(route.queryText, cmdText)
            is ChatRouteIntent.LocalOpenApp -> handleLocalOpenApp(route, installedApps)
            is ChatRouteIntent.LocalDialPhone -> handleLocalDialPhone(route, cmdText)
            is ChatRouteIntent.LocalToggleWifi -> handleLocalToggleWifi(route, cmdText)
            is ChatRouteIntent.LocalSetRingerMode -> handleLocalSetRingerMode(route, cmdText)
            is ChatRouteIntent.LocalSetBrightness -> handleLocalSetBrightness(route, cmdText)
            is ChatRouteIntent.LocalOpenAppInfo -> handleLocalOpenAppInfo(route, installedApps, cmdText)
            is ChatRouteIntent.LocalInstallApp -> handleLocalInstallApp(route)
            is ChatRouteIntent.LocalGameTask -> handleLocalGameTask(route, installedApps)
            is ChatRouteIntent.ActivateAgentMode -> handleActivateAgentMode(route, installedApps)
            is ChatRouteIntent.SelectPlaySubMode -> selectPlaySubMode(route.mode, announceInMiniChat = false)
            is ChatRouteIntent.ConversationalChat -> handleConversationalChat(
                userMessage = route.message,
                retryCommand = rawCommand ?: route.message,
                allowQueueWhenOffline = allowQueueWhenOffline
            )
            is ChatRouteIntent.ExecuteCommandPlan -> Unit
        }
    }

    // Offline queue drain + pending-command handling live in
    // CommandsTaskCoordinator; thin wrappers, same signatures/behavior.
    private suspend fun enqueueOfflineCommand(commandText: String, reasonAr: String) =
        taskCoordinator.enqueueOfflineCommand(commandText, reasonAr)

    internal suspend fun drainPendingQueuedCommands(): Int =
        taskCoordinator.drainPendingQueuedCommands()

    private suspend fun handleLocalOpenApp(
        route: ChatRouteIntent.LocalOpenApp,
        installedApps: List<InstalledAppInfo>
    ) {
        when (val match = AppNameMatcher.match(route.appQuery, installedApps)) {
            is AppMatchResult.SingleMatch -> {
                val app = match.app
                val gate = GameAccessGate.checkBeforeOpeningApp(
                    context = appContext,
                    packageName = app.packageName,
                    label = app.label,
                    knownFolder = app.folder
                )
                if (!gate.allowed) {
                    handleBlockedGameLaunch(
                        appLabel = gate.appLabel,
                        packageName = app.packageName,
                        explanationAr = gate.explanationAr,
                        userCommand = route.rawCommand
                    )
                    return
                }
                val launchIntent = AppOrganizer.createLaunchIntent(appContext, app.packageName)
                if (launchIntent == null) {
                    val reply = "تطبيق «${app.label}» مثبّت لكن لا يملك واجهة تشغيل مباشرة."
                    actionLogRepository.logAction(
                        title = "تعذر فتح ${app.label}",
                        details = reply,
                        status = ActionStatus.FAILED,
                        actionType = "LOCAL_OPEN_APP_NO_LAUNCHER"
                    )
                    recordConversationTurn(route.rawCommand, reply)
                    chatHistoryRepository.addAgentMessage(reply, ChatMessageType.ERROR)
                    _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
                    speakIfEnabled(reply)
                    return
                }
                val launched = runCatching { appContext.startActivity(launchIntent) }.isSuccess
                val reply = if (launched) {
                    "تم فتح «${app.label}»."
                } else {
                    "تعذّر فتح «${app.label}» من النظام حالياً."
                }
                if (launched) {
                    val cal = Calendar.getInstance()
                    runCatching {
                        userMemoryRepository.recordHabit(
                            actionName = "فتح ${app.label}",
                            hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                            dayOfWeek = HabitLearningEngine.calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
                        )
                    }
                }
                actionLogRepository.logAction(
                    title = if (launched) "فتح محلي لتطبيق: ${app.label}" else "فشل فتح: ${app.label}",
                    details = "${app.packageName} (${match.matchReason})",
                    status = if (launched) ActionStatus.SUCCESS else ActionStatus.FAILED,
                    actionType = "LOCAL_OPEN_APP"
                )
                recordConversationTurn(route.rawCommand, reply)
                chatHistoryRepository.addAgentMessage(
                    reply,
                    if (launched) ChatMessageType.TEXT else ChatMessageType.ERROR
                )
                _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
                speakIfEnabled(reply)
            }

            is AppMatchResult.MultipleMatches -> {
                val jsonArr = JSONArray()
                match.candidates.forEach { app ->
                    jsonArr.put(
                        JSONObject().apply {
                            put("packageName", app.packageName)
                            put("label", app.label)
                            put("folderAr", app.folder.titleAr)
                        }
                    )
                }
                val names = match.candidates.joinToString("، ") { it.label }
                val reply = "وجدت ${match.candidates.size} تطبيقات مطابقة لـ «${route.appQuery}» ($names) — أيها تريد فتحه؟ اضغط على التطبيق المطلوب:"
                recordConversationTurn(route.rawCommand, reply)
                chatHistoryRepository.addAgentMessage(
                    text = reply,
                    type = ChatMessageType.APPS_LIST,
                    payloadJson = jsonArr.toString()
                )
                _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
                speakIfEnabled("وجدت عدة تطبيقات مطابقة لـ ${route.appQuery}، اختر التطبيق الذي تريده.")
            }

            is AppMatchResult.NoMatch -> {
                val normQ = AppNameMatcher.normalize(route.appQuery)
                if (normQ.contains("اعدادات") || normQ.contains("ضبط") || normQ.contains("settings")) {
                    val settingsIntent = Intent(Settings.ACTION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val opened = runCatching { appContext.startActivity(settingsIntent) }.isSuccess
                    val reply = if (opened) {
                        "تم فتح إعدادات الجهاز."
                    } else {
                        "تعذر فتح إعدادات الجهاز حالياً."
                    }
                    actionLogRepository.logAction(
                        title = "فتح الإعدادات محلياً",
                        details = reply,
                        status = if (opened) ActionStatus.SUCCESS else ActionStatus.FAILED,
                        actionType = "LOCAL_OPEN_SETTINGS"
                    )
                    recordConversationTurn(route.rawCommand, reply)
                    chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                    _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
                    speakIfEnabled(reply)
                    return
                }

                val notFoundMsg = "لم أجد أي تطبيق مثبّت يطابق «${route.appQuery}» على جهازك. تأكّد من الاسم أو قل «اعرض تطبيقاتي»."
                actionLogRepository.logAction(
                    title = "تعذر العثور على تطبيق: ${route.appQuery}",
                    details = notFoundMsg,
                    status = ActionStatus.FAILED,
                    actionType = "LOCAL_OPEN_APP_NOT_FOUND"
                )
                recordConversationTurn(route.rawCommand, notFoundMsg)
                chatHistoryRepository.addAgentMessage(notFoundMsg, ChatMessageType.ERROR)
                _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = notFoundMsg) }
                speakIfEnabled(notFoundMsg)
            }
        }
    }

    private suspend fun handleLocalDialPhone(
        route: ChatRouteIntent.LocalDialPhone,
        rawCommand: String
    ) {
        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            if (!route.phoneNumber.isNullOrBlank()) {
                data = "tel:${route.phoneNumber}".toUri()
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { appContext.startActivity(dialIntent) }.isSuccess
        val reply = when {
            !opened -> "تعذر فتح تطبيق الهاتف أو شاشة الاتصال على هذا الجهاز."
            !route.phoneNumber.isNullOrBlank() ->
                "فتحت لك شاشة الاتصال بالرقم ${route.phoneNumber} محلياً (دون شبكة) — اضغط اتصال للتأكيد."
            route.targetQuery.isNotBlank() ->
                "فتحت شاشة الاتصال للطلب «${route.targetQuery}» محلياً — اختر جهة الاتصال لإتمام المكالمة."
            else -> "تم فتح شاشة الاتصال محلياً."
        }
        actionLogRepository.logAction(
            title = "فتح شاشة الاتصال محلياً",
            details = com.example.security.SensitiveDataScrubber.scrub(reply),
            status = if (opened) ActionStatus.SUCCESS else ActionStatus.FAILED,
            actionType = "LOCAL_DIAL_PHONE"
        )
        recordConversationTurn(rawCommand, reply)
        chatHistoryRepository.addAgentMessage(
            reply,
            if (opened) ChatMessageType.TEXT else ChatMessageType.ERROR
        )
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    private suspend fun handleLocalToggleWifi(
        route: ChatRouteIntent.LocalToggleWifi,
        rawCommand: String
    ) {
        val primaryIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedPrimary = runCatching { appContext.startActivity(primaryIntent) }.isSuccess
        val openedFallback = if (!openedPrimary) {
            runCatching {
                appContext.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.isSuccess
        } else {
            true
        }
        val actionLabel = when (route.enableHint) {
            true -> "تشغيل الواي فاي"
            false -> "إيقاف الواي فاي"
            null -> "إعدادات الواي فاي"
        }
        val reply = if (openedFallback) {
            "فتحت لك لوحة $actionLabel لتبديله مباشرة."
        } else {
            "تعذر فتح لوحة إعدادات الواي فاي على هذا الجهاز."
        }
        actionLogRepository.logAction(
            title = "فتح لوحة الواي فاي محلياً",
            details = reply,
            status = if (openedFallback) ActionStatus.SUCCESS else ActionStatus.FAILED,
            actionType = "LOCAL_WIFI_PANEL"
        )
        recordConversationTurn(rawCommand, reply)
        chatHistoryRepository.addAgentMessage(
            reply,
            if (openedFallback) ChatMessageType.TEXT else ChatMessageType.ERROR
        )
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    /**
     * ضبط وضع الرنين محلياً (v1.0.17): نفس نمط handleLocalToggleWifi —
     * تنفيذ مباشر بلا Gemini وبلا شبكة، مع قراءة إرجاع من الجهاز للتأكد.
     */
    private suspend fun handleLocalSetRingerMode(
        route: ChatRouteIntent.LocalSetRingerMode,
        rawCommand: String
    ) {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val applied = audioManager?.let {
            runCatching { it.setRingerMode(route.mode); it.ringerMode }.getOrNull()
        }
        val label = ringerModeLabelAr(route.mode)
        val reply = when {
            audioManager == null -> "تعذّر الوصول إلى خدمة الصوت على هذا الجهاز."
            applied == route.mode -> "تم ضبط وضع الرنين على «$label»."
            applied != null -> "حاولت ضبط وضع الرنين على «$label» لكن الجهاز أعاد «${ringerModeLabelAr(applied)}» — قد يمنع وضع «عدم الإزعاج» التغيير."
            else -> "تعذّر تغيير وضع الرنين على هذا الجهاز."
        }
        actionLogRepository.logAction(
            title = "ضبط وضع الرنين محلياً",
            details = reply,
            status = if (applied == route.mode) ActionStatus.SUCCESS else ActionStatus.FAILED,
            actionType = "LOCAL_SET_RINGER_MODE"
        )
        recordConversationTurn(rawCommand, reply)
        chatHistoryRepository.addAgentMessage(
            reply,
            if (applied == route.mode) ChatMessageType.TEXT else ChatMessageType.ERROR
        )
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    /**
     * ضبط السطوع محلياً (v1.0.18): نفس نمط handleLocalSetRingerMode —
     * تنفيذ مباشر بلا Gemini وبلا شبكة، مع قراءة إرجاع من النظام للتأكد.
     * بلا إذن «تعديل إعدادات النظام» يُفتح شاشة منحه للمستخدم بدل الفشل
     * الصامت. للنسبة المطلقة تُقرأ القيمة المطبقة وتُقارن؛ وللرفع/الخفض
     * النسبي تُحسب النسبة المتوقعة من القيمة السابقة وتُقارن بها.
     */
    private suspend fun handleLocalSetBrightness(
        route: ChatRouteIntent.LocalSetBrightness,
        rawCommand: String
    ) {
        val resolver = appContext.contentResolver
        if (!Settings.System.canWrite(appContext)) {
            val grantIntent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.fromParts("package", appContext.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val opened = runCatching { appContext.startActivity(grantIntent) }.isSuccess
            val reply = if (opened) {
                "لضبط السطوع مباشرة أحتاج إذن «تعديل إعدادات النظام». فتحت لك شاشة منحه — فعّله لـ Agent ai ثم أعد الأمر."
            } else {
                "لضبط السطوع مباشرة أحتاج إذن «تعديل إعدادات النظام» — افتح الإعدادات ← التطبيقات ← وصول خاص ← تعديل إعدادات النظام، وفعّله لـ Agent ai ثم أعد الأمر."
            }
            actionLogRepository.logAction(
                title = "ضبط السطوع محلياً — الإذن غير ممنوح",
                details = reply,
                status = ActionStatus.FAILED,
                actionType = "LOCAL_SET_BRIGHTNESS_NO_PERMISSION"
            )
            recordConversationTurn(rawCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.ERROR)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
            speakIfEnabled(reply)
            return
        }
        val currentSystem = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        }.getOrDefault(128)
        val requestedPercent = route.targetPercent
            ?: (brightnessSystemToPercent(currentSystem) + (route.deltaPercent ?: 0))
        val targetPercent = clampBrightnessPercent(requestedPercent)
        val targetSystem = brightnessPercentToSystem(targetPercent)
        val appliedSystem = runCatching {
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, targetSystem)
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, -1)
        }.getOrNull() ?: -1
        val appliedPercent = if (appliedSystem >= 0) brightnessSystemToPercent(appliedSystem) else -1
        val clampedNote = if (targetPercent != requestedPercent) {
            " (طُبّق الحد الأدنى 5% حتى تبقى الشاشة مقروءة)"
        } else {
            ""
        }
        val reply = when {
            appliedPercent >= 0 && kotlin.math.abs(appliedPercent - targetPercent) <= 3 ->
                "تم ضبط سطوع الشاشة على $targetPercent%.$clampedNote"
            appliedPercent >= 0 ->
                "حاولت ضبط السطوع على $targetPercent% لكن الجهاز أعاد $appliedPercent% — قد يمنع وضع السطوع التلقائي التغيير."
            else -> "تعذّر تغيير السطوع على هذا الجهاز."
        }
        actionLogRepository.logAction(
            title = "ضبط السطوع محلياً",
            details = reply,
            status = if (appliedPercent >= 0 && kotlin.math.abs(appliedPercent - targetPercent) <= 3) ActionStatus.SUCCESS else ActionStatus.FAILED,
            actionType = "LOCAL_SET_BRIGHTNESS"
        )
        recordConversationTurn(rawCommand, reply)
        chatHistoryRepository.addAgentMessage(
            reply,
            if (appliedPercent >= 0 && kotlin.math.abs(appliedPercent - targetPercent) <= 3) ChatMessageType.TEXT else ChatMessageType.ERROR
        )
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    /**
     * فتح صفحة معلومات تطبيق محلياً (v1.0.18): نفس نمط handleLocalOpenApp —
     * مطابقة الاسم مع المثبتات أولاً، ثم فتح صفحة النظام. المسح نفسه يدوي:
     * المستخدم ينقر «التخزين» ثم «مسح ذاكرة التخزين المؤقت» في الصفحة.
     */
    private suspend fun handleLocalOpenAppInfo(
        route: ChatRouteIntent.LocalOpenAppInfo,
        installedApps: List<InstalledAppInfo>,
        rawCommand: String
    ) {
        val targetApp = screenVerifier.matchRealInstalledApp(route.appQuery, installedApps)
        if (targetApp == null) {
            val reply = "لم أجد أي تطبيق مثبّت يطابق «${route.appQuery}» على جهازك. تأكّد من الاسم أو قل «اعرض تطبيقاتي»."
            actionLogRepository.logAction(
                title = "تعذر العثور على تطبيق: ${route.appQuery}",
                details = reply,
                status = ActionStatus.FAILED,
                actionType = "LOCAL_OPEN_APP_INFO_NOT_FOUND"
            )
            recordConversationTurn(rawCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.ERROR)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
            speakIfEnabled(reply)
            return
        }
        val infoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", targetApp.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { appContext.startActivity(infoIntent) }.isSuccess
        val reply = if (opened) {
            "فتحت لك صفحة معلومات «${targetApp.label}» — انقر «التخزين» ثم «مسح ذاكرة التخزين المؤقت» لمسح الكاش."
        } else {
            "تعذّر فتح صفحة معلومات «${targetApp.label}» على هذا الجهاز."
        }
        actionLogRepository.logAction(
            title = "فتح صفحة معلومات تطبيق محلياً: ${targetApp.label}",
            details = reply,
            status = if (opened) ActionStatus.SUCCESS else ActionStatus.FAILED,
            actionType = "LOCAL_OPEN_APP_INFO"
        )
        recordConversationTurn(rawCommand, reply)
        chatHistoryRepository.addAgentMessage(
            reply,
            if (opened) ChatMessageType.TEXT else ChatMessageType.ERROR
        )
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    /**
     * أمر «نزّل وثبّت تطبيق X» (v1.0.23 — المنفّذ العام، بحث §5 الخيار أ).
     *
     * ثلاث نقاط دخول، كلها بلا تثبيت صامت وبلا نقر «أول نتيجة»:
     * 1. حزمة صريحة (com.…‎): فحص «مثبّت أصلاً» أولاً، ثم خطة + حوار موافقة.
     * 2. اسم فقط: بحث المتجر + عرض أول 3 نتائج على علي ليختار (ثم يرسل
     *    الحزمة أو يفتح الصفحة ويقول «ثبّت هذا التطبيق»).
     * 3. «ثبّت هذا التطبيق»: من صفحة المتجر المفتوحة أمامه (بلا حزمة).
     * التنفيذ نفسه بعد الموافقة في GenericTaskRunner (المسار اليدوي
     * افتراضياً — Q1 بلا إجابة).
     */
    private suspend fun handleLocalInstallApp(route: ChatRouteIntent.LocalInstallApp) {
        val playStoreDriver = PlayStoreDriver(appContext)
        if (route.installThisOpenApp) {
            val target = InstallTarget(appName = "هذا التطبيق", packageName = null)
            presentInstallPlanAndAskConsent(
                target = target,
                rawCommand = route.rawCommand,
                sourceAr = "صفحة المتجر المفتوحة أمامك"
            )
            return
        }
        val packageName = route.packageName
        if (!packageName.isNullOrBlank()) {
            if (playStoreDriver.isInstalled(packageName)) {
                val reply = storeAlreadyInstalledReply(route.appQuery)
                actionLogRepository.logAction(
                    title = "تثبيت «${route.appQuery}» — مثبّت أصلاً",
                    details = "$packageName — لا حاجة لتنزيله.",
                    status = ActionStatus.SUCCESS,
                    actionType = "INSTALL_APP"
                )
                recordConversationTurn(route.rawCommand, reply)
                chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
                speakIfEnabled(reply)
                return
            }
            presentInstallPlanAndAskConsent(
                target = InstallTarget(appName = route.appQuery, packageName = packageName),
                rawCommand = route.rawCommand,
                sourceAr = "حزمة صريحة"
            )
            return
        }
        // اسم فقط — بلا حزمة: بحث المتجر وعرض النتائج للاختيار.
        if (!playStoreDriver.openSearch(route.appQuery)) {
            val reply = storeSearchFailedReply(route.appQuery)
            actionLogRepository.logAction(
                title = "تعذر فتح بحث المتجر: ${route.appQuery}",
                details = reply,
                status = ActionStatus.FAILED,
                actionType = "INSTALL_APP"
            )
            recordConversationTurn(route.rawCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.ERROR)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
            speakIfEnabled(reply)
            return
        }
        val service = ScreenStateBridge.getService()
        val results = if (service != null) {
            playStoreDriver.readSearchResults(service)
        } else {
            emptyList()
        }
        if (results.isEmpty()) {
            val reply = storeResultsUnreadableReply(route.appQuery)
            actionLogRepository.logAction(
                title = "بحث المتجر لـ «${route.appQuery}» — نتائج غير مقروءة",
                details = reply,
                status = ActionStatus.UNVERIFIED,
                actionType = "INSTALL_APP"
            )
            recordConversationTurn(route.rawCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
            speakIfEnabled(reply)
            return
        }
        val listed = results.mapIndexed { index, name -> "${index + 1}. $name" }.joinToString("\n")
        val reply = storeResultsFoundReply(route.appQuery, listed)
        actionLogRepository.logAction(
            title = "عرض نتائج بحث المتجر لـ «${route.appQuery}»",
            details = "النتائج: ${results.joinToString("، ")} — بانتظار اختيار علي.",
            status = ActionStatus.SUCCESS,
            actionType = "INSTALL_APP"
        )
        recordConversationTurn(route.rawCommand, reply)
        chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled("وجدت عدة نتائج في المتجر، اختر التطبيق الصحيح منها.")
    }

    /** يعرض خطة التثبيت الحتمية نصاً في المحادثة ويرفع حوار الموافقة الصريح. */
    private suspend fun presentInstallPlanAndAskConsent(
        target: InstallTarget,
        rawCommand: String,
        sourceAr: String
    ) {
        val plan = buildInstallPlan(target)
        val consent = InstallConsentRequest(
            target = target,
            rawCommand = rawCommand,
            sourceAr = sourceAr
        )
        val planText = plan.toDisplayTextAr() + "\n\n" + consent.consentTextAr
        recordConversationTurn(rawCommand, planText)
        chatHistoryRepository.addAgentMessage(planText, ChatMessageType.TEXT)
        _state.update {
            it.copy(
                uiState = CommandsUiState.Idle,
                pendingInstallConsent = consent,
                lastSpokenReply = consent.consentTextAr
            )
        }
        speakIfEnabled(consent.consentTextAr)
    }

    /** موافقة علي على التثبيت في الحوار → بدء التنفيذ عبر المنسّق (بلا حوار لا تنفيذ). */
    fun confirmInstallConsent() {
        val consent = _state.value.pendingInstallConsent ?: return
        _state.update {
            it.copy(
                pendingInstallConsent = null,
                isExecuting = true,
                statusNoticeAr = "بدأ تثبيت «${consent.target.appName}» من Play Store…",
                liveDoingNowAr = "أفتح صفحة التطبيق في المتجر…"
            )
        }
        viewModelScope.launch {
            val runner = GenericTaskRunner(appContext, actionLogRepository)
            val report = runner.runInstall(
                target = consent.target,
                onProgress = { progressAr ->
                    _state.update {
                        it.copy(
                            statusNoticeAr = progressAr,
                            liveDoingNowAr = progressAr
                        )
                    }
                },
                // v1.0.29 (arrow): السهم إلى زر «تثبيت» قبل النقر عليه.
                onBeforeInstallTap = { installButtonRect ->
                    if (executionArrowPreferences.isEnabled()) {
                        floatingControlManager.pointExecutionArrowAt(
                            target = installButtonRect,
                            stepAr = "يضغط «تثبيت»…"
                        )
                        delay(400L)
                    }
                }
            )
            val packageName = report.target.packageName
            if (report.success && !packageName.isNullOrBlank()) {
                // زر «افتح التطبيق»: رسالة APPS_LIST بالتطبيق المثبّت (نمط
                // MultipleMatches نفسه — الضغط عليها يفتح التطبيق).
                val jsonArr = JSONArray()
                jsonArr.put(
                    JSONObject().apply {
                        put("packageName", packageName)
                        put("label", report.target.appName)
                        put("folderAr", AppFolder.TOOLS.titleAr)
                    }
                )
                recordConversationTurn(consent.rawCommand, report.reportAr)
                chatHistoryRepository.addAgentMessage(
                    text = report.reportAr,
                    type = ChatMessageType.APPS_LIST,
                    payloadJson = jsonArr.toString()
                )
            } else {
                recordConversationTurn(consent.rawCommand, report.reportAr)
                chatHistoryRepository.addAgentMessage(
                    report.reportAr,
                    if (report.success) ChatMessageType.TEXT else ChatMessageType.ERROR
                )
            }
            _state.update {
                it.copy(
                    uiState = CommandsUiState.Idle,
                    isExecuting = false,
                    statusNoticeAr = "",
                    liveDoingNowAr = "",
                    liveNextStepAr = "",
                    liveWaitingForUserAr = "",
                    lastSpokenReply = report.reportAr
                )
            }
            speakIfEnabled(report.reportAr)
            // v1.0.29 (arrow): إخفاء السهم بانتهاء التثبيت.
            floatingControlManager.hideExecutionArrow()
                floatingControlManager.hideTapTrace()
        }
    }

    /** رفض علي التثبيت في الحوار → إلغاء قبل أي خطوة، مع سجل. */
    fun declineInstallConsent() {
        val consent = _state.value.pendingInstallConsent ?: return
        _state.update { it.copy(pendingInstallConsent = null) }
        viewModelScope.launch {
            val reply = "ألغيت تثبيت «${consent.target.appName}» — لم أثبّت شيئاً."
            actionLogRepository.logAction(
                title = "تثبيت «${consent.target.appName}» — رفضه المستخدم",
                details = reply,
                status = ActionStatus.CANCELLED,
                actionType = "INSTALL_APP"
            )
            recordConversationTurn(consent.rawCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
            speakIfEnabled(reply)
        }
    }

    /**
     * أمر «اضغط زر X في لعبة Y» (v1.0.23 — الشريحة الصادقة، بحث §4).
     * اللعبة تُطابق ضد المثبتات (بلا تخمين حزمة)؛ الأمر المسمّى نفسه هو
     * الموافقة على الهدف المحدد، والتنفيذ في GameTaskDriver (فتح + قراءة
     * + نقر زر ظاهر واحد + تحقق، حد 10 خطوات).
     */
    private suspend fun handleLocalGameTask(
        route: ChatRouteIntent.LocalGameTask,
        installedApps: List<InstalledAppInfo>
    ) {
        // FIX ROUND 1 (D8 — سلامة حرجة): زر شراء/دفع/اشتراك لا يُنقر أبداً.
        // حاجز ثانٍ هنا (الأول في GameTaskDriver قبل الفتح): يُرفض الأمر
        // قبل مطابقة اللعبة وقبل فتحها — بلا إطلاق وبلا نقر.
        // v1.0.26 (تصحيح تعليق قديم): ما كان مكتوباً هنا — «حارس الخدمة
        // وحده لا يكفي (قائمته الحساسة لا تحوي «شراء»/«اشترِ»/«ادفع»)» —
        // صار خطأً منذ v1.0.25 (البند 73) حين أُضيفت كلمات الشراء إلى
        // قائمة الخدمة فعلاً. هذا الحاجز يبقى مع ذلك ضرورياً لسببين:
        // (1) يُفحص قبل فتح اللعبة أصلاً، بينما حارس الخدمة لا يعمل إلا
        // بعد فتحها؛ (2) حارس الخدمة منذ v1.0.26 (F1) يمنع كلمات الشراء
        // فقط حين تحويها تسمية الهدف نفسه، فلا يغني عن رفض مبكر بالاسم.
        if (isBlockedGameButtonLabel(route.buttonLabel)) {
            val reply = "زر «${route.buttonLabel}» زر شراء أو دفع — الوكيل لا يشتري أبداً، فلم أنقر شيئاً ولم أفتح اللعبة."
            actionLogRepository.logAction(
                title = "مهمة في لعبة — زر شراء محظور: ${route.buttonLabel}",
                details = reply,
                status = ActionStatus.FAILED,
                actionType = "GENERIC_TASK"
            )
            recordConversationTurn(route.rawCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.ERROR)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
            speakIfEnabled(reply)
            return
        }
        when (val match = AppNameMatcher.match(route.gameQuery, installedApps)) {
            is AppMatchResult.SingleMatch -> {
                val app = match.app
                _state.update {
                    it.copy(
                        isBusyWorking = true,
                        statusNoticeAr = "أنفّذ مهمة في لعبة «${app.label}»…"
                    )
                }
                val service = ScreenStateBridge.getService()
                if (service == null) {
                    val reply = StopRule.SERVICE_NOT_ENABLED.messageAr
                    actionLogRepository.logAction(
                        title = "مهمة في لعبة «${app.label}» — الخدمة متوقفة",
                        details = reply,
                        status = ActionStatus.FAILED,
                        actionType = "GENERIC_TASK"
                    )
                    recordConversationTurn(route.rawCommand, reply)
                    chatHistoryRepository.addAgentMessage(reply, ChatMessageType.ERROR)
                    _state.update {
                        it.copy(
                            uiState = CommandsUiState.Idle,
                            isBusyWorking = false,
                            statusNoticeAr = "",
                            lastSpokenReply = reply
                        )
                    }
                    speakIfEnabled(reply)
                    return
                }
                val driver = GameTaskDriver(appContext)
                val result = driver.runGameTask(
                    service = service,
                    packageName = app.packageName,
                    gameLabel = app.label,
                    buttonLabel = route.buttonLabel,
                    onProgress = { progressAr ->
                        _state.update {
                            it.copy(
                                statusNoticeAr = progressAr,
                                liveDoingNowAr = progressAr
                            )
                        }
                    },
                    // v1.0.31 (A4): السهم إلى الزر قبل النقر عليه.
                    onBeforeTap = { label ->
                        if (executionArrowPreferences.isEnabled()) {
                            val rect = service.findTargetBounds(label)
                            floatingControlManager.pointExecutionArrowAt(
                                target = rect,
                                stepAr = "يضغط «$label»…"
                            )
                            delay(400L)
                        }
                    }
                )
                actionLogRepository.logAction(
                    title = if (result.success) "مهمة في لعبة «${app.label}» — نجحت" else "مهمة في لعبة «${app.label}» — لم تكتمل",
                    details = result.reportAr,
                    status = if (result.success) ActionStatus.SUCCESS else ActionStatus.FAILED,
                    actionType = "GENERIC_TASK"
                )
                recordConversationTurn(route.rawCommand, result.reportAr)
                chatHistoryRepository.addAgentMessage(
                    result.reportAr,
                    if (result.success) ChatMessageType.TEXT else ChatMessageType.ERROR
                )
                _state.update {
                    it.copy(
                        uiState = CommandsUiState.Idle,
                        isBusyWorking = false,
                        statusNoticeAr = "",
                        liveDoingNowAr = "",
                        lastSpokenReply = result.reportAr
                    )
                }
                speakIfEnabled(result.reportAr)
            }

            is AppMatchResult.MultipleMatches -> {
                val jsonArr = JSONArray()
                match.candidates.forEach { app ->
                    jsonArr.put(
                        JSONObject().apply {
                            put("packageName", app.packageName)
                            put("label", app.label)
                            put("folderAr", app.folder.titleAr)
                        }
                    )
                }
                val names = match.candidates.joinToString("، ") { it.label }
                val reply = "وجدت ${match.candidates.size} لعبات مطابقة لـ «${route.gameQuery}» ($names) — أيها تقصد؟ اضغط على اللعبة المطلوبة ثم أعد الأمر: «اضغط زر ${route.buttonLabel} في لعبة …»."
                recordConversationTurn(route.rawCommand, reply)
                chatHistoryRepository.addAgentMessage(
                    text = reply,
                    type = ChatMessageType.APPS_LIST,
                    payloadJson = jsonArr.toString()
                )
                _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
                speakIfEnabled("وجدت عدة لعبات مطابقة، اختر اللعبة التي تقصدها.")
            }

            is AppMatchResult.NoMatch -> {
                val reply = "لم أجد أي لعبة مثبّتة تطابق «${route.gameQuery}» على جهازك. تأكّد من الاسم أو قل «اعرض ألعابي»."
                actionLogRepository.logAction(
                    title = "تعذر العثور على لعبة: ${route.gameQuery}",
                    details = reply,
                    status = ActionStatus.FAILED,
                    actionType = "GENERIC_TASK"
                )
                recordConversationTurn(route.rawCommand, reply)
                chatHistoryRepository.addAgentMessage(reply, ChatMessageType.ERROR)
                _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
                speakIfEnabled(reply)
            }
        }
    }

    private suspend fun handleFileManagement(queryText: String, userCommand: String) {
        if (phoneFileManager.isTrashQuery(queryText)) {
            val activeTrash = phoneFileManager.listTrashItems()
            val reply = if (activeTrash.isEmpty()) {
                "سلة المهملات فارغة حالياً. تُحفظ العناصر المنقولة إليها لمدة 7 أيام قبل الحذف النهائي التلقائي."
            } else {
                "يوجد ${activeTrash.size} عنصر في سلة المهملات (تُحفظ 7 أيام). يمكنك استعادتها أو حذفها نهائياً الآن."
            }
            recordConversationTurn(userCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
            _state.update {
                it.copy(
                    uiState = CommandsUiState.Idle,
                    lastSpokenReply = reply,
                    trashItems = activeTrash,
                    showTrashDialog = true
                )
            }
            speakIfEnabled(reply)
            return
        }

        if (!phoneFileManager.hasAllFilesPermission()) {
            // نسخة Play بلا إذن كل الملفات أصلًا: الرسالة
            // والحوار يعرضان اختيار مجلد SAF أو فحصًا محدودًا،
            // لا طلب إذن مستحيل (1.0.99).
            val explainMsg = com.example.distribution.DistributionFlavor
                .fileScanIntroAr()
            recordConversationTurn(userCommand, explainMsg)
            chatHistoryRepository.addAgentMessage(explainMsg, ChatMessageType.TEXT)
            _state.update {
                it.copy(
                    uiState = CommandsUiState.Idle,
                    lastSpokenReply = explainMsg,
                    pendingFileQuery = queryText,
                    showFilePermissionDialog = true
                )
            }
            speakIfEnabled(explainMsg)
            return
        }

        runFileScanAndPromptBatches(queryText = queryText, useScopedFallback = false)
    }

    fun onFilePermissionSettingsReturned() {
        val pendingQuery = _state.value.pendingFileQuery ?: return
        val hasAllFiles = phoneFileManager.hasAllFilesPermission()
        _state.update { it.copy(showFilePermissionDialog = false, pendingFileQuery = null) }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isBusyWorking = true,
                    statusNoticeAr = if (hasAllFiles) {
                        "تم تفعيل صلاحية كل الملفات — جارٍ فحص التخزين..."
                    } else {
                        "لم تُمنح صلاحية كل الملفات — جارٍ الفحص بالتخزين المحدود..."
                    }
                )
            }
            try {
                runFileScanAndPromptBatches(
                    queryText = pendingQuery,
                    useScopedFallback = !hasAllFiles
                )
            } finally {
                _state.update { it.copy(isBusyWorking = false, statusNoticeAr = "") }
            }
        }
    }

    fun continueFileScanWithScopedFallback() {
        val pendingQuery = _state.value.pendingFileQuery ?: "فحص الملفات"
        _state.update { it.copy(showFilePermissionDialog = false, pendingFileQuery = null) }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isBusyWorking = true,
                    statusNoticeAr = "جارٍ الفحص بالتخزين المحدود (مع استبعاد نظام Android)..."
                )
            }
            try {
                runFileScanAndPromptBatches(queryText = pendingQuery, useScopedFallback = true)
            } finally {
                _state.update { it.copy(isBusyWorking = false, statusNoticeAr = "") }
            }
        }
    }

    /** فحص مجلد SAF اختاره المستخدم (نسخة Play): تقرير فقط بلا حذف. */
    fun scanSafFolder(treeUri: android.net.Uri) {
        val pendingQuery = _state.value.pendingFileQuery ?: "فحص الملفات"
        _state.update { it.copy(showFilePermissionDialog = false, pendingFileQuery = null) }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isBusyWorking = true,
                    statusNoticeAr = "جارٍ فحص المجلد الذي اخترته (قراءة فقط)..."
                )
            }
            try {
                val report = kotlinx.coroutines.withContext(
                    kotlinx.coroutines.Dispatchers.IO
                ) {
                    com.example.files.SafTreeScanner.scan(appContext, treeUri)
                }
                val summary = report.toArabicSummaryText()
                recordConversationTurn(pendingQuery, summary)
                chatHistoryRepository.addAgentMessage(summary, ChatMessageType.TEXT)
                _state.update {
                    it.copy(
                        uiState = CommandsUiState.Idle,
                        lastSpokenReply = "انتهى فحص المجلد المختار: " +
                            "${report.emptyFolders.size} مجلد فارغ و" +
                            "${report.largeFiles.size} ملف كبير، " +
                            "ولم يُحذف أي عنصر."
                    )
                }
            } catch (e: Exception) {
                val reply = "تعذّر فحص المجلد المختار: " +
                    (e.message ?: "خطأ غير معروف") +
                    ". جرّب مجلدًا آخر أو الفحص المحدود."
                chatHistoryRepository.addAgentMessage(reply, ChatMessageType.ERROR)
                _state.update {
                    it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply)
                }
            } finally {
                _state.update { it.copy(isBusyWorking = false, statusNoticeAr = "") }
            }
        }
    }

    fun dismissFilePermissionDialog() {
        _state.update { it.copy(showFilePermissionDialog = false, pendingFileQuery = null) }
    }

    private suspend fun runFileScanAndPromptBatches(
        queryText: String,
        useScopedFallback: Boolean
    ) {
        _state.update {
            it.copy(
                statusNoticeAr = "جارٍ فحص ملفات الهاتف واستبعاد Android/ ومجلدات النظام...",
                liveDoingNowAr = "أفحص تخزين الهاتف مع استبعاد مجلدات النظام والملفات الخاصة...",
                liveNextStepAr = "تجهيز تقرير مفصّل بالملفات والمجلدات الفارغة",
                liveWaitingForUserAr = "انتظار انتهاء الفحص"
            )
        }
        val report = phoneFileManager.scanDeviceFiles(useScopedFallback = useScopedFallback)
        val (focusCategory, focusOnly) = phoneFileManager.detectRequestedFocus(queryText)
        val batches = phoneFileManager.buildApprovalBatches(
            report = report,
            focusCategory = focusCategory,
            focusOnly = focusOnly
        )
        val summaryText = report.toArabicSummaryText()

        fileBatchRunMovedCount = 0
        fileBatchRunSkippedCount = 0
        fileBatchRunFreedBytes = 0L
        fileBatchSucceededList.clear()
        fileBatchUnverifiedList.clear()
        fileBatchFailedList.clear()

        recordConversationTurn(queryText, summaryText)
        chatHistoryRepository.addAgentMessage(summaryText, ChatMessageType.TEXT)

        val spokenSummary = if (batches.isEmpty()) {
            "انتهى فحص الهاتف. لم يُعثر على عناصر مطابقة للحذف في النطاق المفحوص."
        } else {
            "انتهى الفحص؛ عثرت على ${report.emptyFoldersCount} مجلد فارغ و${report.items.size} عنصر إجمالاً. راجع الدفعة الأولى للموافقة قبل نقل أي عنصر للسلة."
        }
        val firstBatch = batches.firstOrNull()
        _state.update {
            it.copy(
                uiState = CommandsUiState.Idle,
                latestFileReport = report,
                pendingFileBatches = batches,
                currentFileBatchIndex = 0,
                liveDoingNowAr = if (firstBatch != null) "اكتمل الفحص (${report.items.size} عنصر)" else "",
                liveNextStepAr = firstBatch?.titleAr ?: "",
                liveWaitingForUserAr = if (firstBatch != null) "موافقتك أو تخطّي الدفعة الأولى" else "",
                lastSpokenReply = spokenSummary
            )
        }
        speakIfEnabled(spokenSummary)
    }

    fun approveCurrentFileBatch() {
        val currentState = _state.value
        val batch = currentState.currentPendingFileBatch ?: return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isBusyWorking = true,
                    statusNoticeAr = "جارٍ نقل ${batch.titleAr} إلى سلة المهملات (7 أيام)...",
                    liveDoingNowAr = "أنقل عناصر ${batch.titleAr} إلى سلة المهملات الآمنة...",
                    liveNextStepAr = "تحديث حالة الدفعة وعرض الدفعة التالية",
                    liveWaitingForUserAr = ""
                )
            }
            try {
                val outcome = phoneFileManager.executeApprovedBatch(batch, approvedByUser = true)
                fileBatchRunMovedCount += outcome.movedToTrashCount
                fileBatchRunSkippedCount += outcome.skippedNonEmptyCount + outcome.skippedExcludedOrMissingCount
                fileBatchRunFreedBytes += outcome.freedBytes

                if (outcome.movedToTrashCount > 0) {
                    fileBatchSucceededList.add(
                        "${batch.titleAr}: نقل ${outcome.movedToTrashCount} عنصر للسلة (${formatFileSize(outcome.freedBytes)})"
                    )
                }
                val skippedTotal = outcome.skippedNonEmptyCount + outcome.skippedExcludedOrMissingCount
                if (skippedTotal > 0) {
                    fileBatchUnverifiedList.add(
                        "${batch.titleAr}: تم تخطي $skippedTotal عنصر (غير فارغ أو محمي أو مفقود)"
                    )
                }
                if (outcome.failedCount > 0) {
                    fileBatchFailedList.add(
                        "${batch.titleAr}: تعذّر نقل ${outcome.failedCount} عنصر"
                    )
                }

                val batchMsg = buildString {
                    append("تم تنفيذ ${batch.titleAr}: نُقل ${outcome.movedToTrashCount} عنصر إلى سلة المهملات (تُحفظ 7 أيام)")
                    if (outcome.freedBytes > 0L) {
                        append("، بمساحة ${formatFileSize(outcome.freedBytes)}")
                    }
                    if (outcome.skippedNonEmptyCount > 0) {
                        append("، وتُخطّي ${outcome.skippedNonEmptyCount} مجلد لأنها لم تعد فارغة لحظة الحذف")
                    }
                    if (outcome.failedCount > 0) {
                        append("، وتعذّر نقل ${outcome.failedCount} عنصر")
                    }
                    if (outcome.movedToTrashCount > 0) {
                        append(". يمكنك التراجع والاستعادة فوراً من الشريط بالأسفل أو من سلة المهملات.")
                    } else {
                        append(".")
                    }
                }
                val refreshedTrash = phoneFileManager.listTrashItems()
                _state.update { current ->
                    current.copy(
                        trashItems = refreshedTrash,
                        lastUndoableTrashRecords = (current.lastUndoableTrashRecords + outcome.trashedRecords).distinctBy { it.id }
                    )
                }
                chatHistoryRepository.addAgentMessage(batchMsg, ChatMessageType.TEXT)
                advanceOrFinishFileBatches(currentState.pendingFileBatches, currentState.currentFileBatchIndex)
            } finally {
                _state.update { it.copy(isBusyWorking = false, statusNoticeAr = "") }
            }
        }
    }

    fun skipOrCancelCurrentFileBatch() {
        val currentState = _state.value
        val batch = currentState.currentPendingFileBatch ?: return
        viewModelScope.launch {
            fileBatchFailedList.add("${batch.titleAr}: أُلغيت بناءً على طلبك")
            actionLogRepository.logAction(
                title = "إلغاء دفعة تنظيف ملفات",
                details = "${batch.titleAr} (${batch.items.size} عناصر)",
                status = ActionStatus.CANCELLED,
                actionType = "FILE_BATCH_CANCELLED"
            )
            chatHistoryRepository.addAgentMessage(
                "أُلغيت ${batch.titleAr} بناءً على طلبك ولم يُحذف أي عنصر منها.",
                ChatMessageType.TEXT
            )
            advanceOrFinishFileBatches(currentState.pendingFileBatches, currentState.currentFileBatchIndex)
        }
    }

    private suspend fun advanceOrFinishFileBatches(
        batches: List<FileCleanupBatch>,
        completedIndex: Int
    ) {
        val nextIndex = completedIndex + 1
        if (nextIndex < batches.size) {
            val nextBatch = batches[nextIndex]
            _state.update {
                it.copy(
                    currentFileBatchIndex = nextIndex,
                    liveDoingNowAr = "بانتظار مراجعتك لدفعة تنظيف الملفات",
                    liveNextStepAr = nextBatch.titleAr,
                    liveWaitingForUserAr = "موافقتك أو تخطّي الدفعة"
                )
            }
        } else {
            val activeTrash = phoneFileManager.listTrashItems()
            val finalMsg = "اكتملت مراجعة الدفعات: نُقل $fileBatchRunMovedCount عنصر إلى سلة المهملات (المساحة المحررة المؤقتة: ${formatFileSize(fileBatchRunFreedBytes)}، المتخطى: $fileBatchRunSkippedCount). يمكنك الضغط على «تراجع / استعادة» أو فتح «سلة المهملات» خلال 7 أيام."
            chatHistoryRepository.addAgentMessage(finalMsg, ChatMessageType.TEXT)
            val truthReport = buildTruthReport(
                succeeded = fileBatchSucceededList,
                unverified = fileBatchUnverifiedList,
                failed = fileBatchFailedList,
                rolledBack = emptyList()
            )
            if (!truthReport.isNullOrBlank()) {
                chatHistoryRepository.addAgentMessage(truthReport, ChatMessageType.TEXT)
                recordConversationTurn("تقرير تنظيف الملفات", truthReport)
            } else {
                recordConversationTurn("تنظيف الملفات", finalMsg)
            }
            _state.update {
                it.copy(
                    pendingFileBatches = emptyList(),
                    currentFileBatchIndex = 0,
                    trashItems = activeTrash,
                    liveDoingNowAr = "",
                    liveNextStepAr = "",
                    liveWaitingForUserAr = "",
                    executionTruthReportAr = truthReport,
                    lastExecutionOutcome = ExecutionOutcome.fromLists(
                        fileBatchSucceededList, fileBatchUnverifiedList,
                        fileBatchFailedList, emptyList<String>()
                    ),
                    lastSpokenReply = finalMsg
                )
            }
            speakIfEnabled(finalMsg)
        }
    }

    fun openTrashDialog() {
        viewModelScope.launch {
            runCatching { phoneFileManager.purgeExpiredTrash() }
            val active = phoneFileManager.listTrashItems()
            _state.update { it.copy(trashItems = active, showTrashDialog = true) }
        }
    }

    fun undoLastTrashedBatch() {
        val records = _state.value.lastUndoableTrashRecords
        if (records.isEmpty()) return
        viewModelScope.launch {
            val outcome = phoneFileManager.restoreTrashItems(records.map { it.id })
            val updated = phoneFileManager.listTrashItems()
            chatHistoryRepository.addAgentMessage(outcome.messageAr, ChatMessageType.TEXT)
            _state.update {
                it.copy(
                    trashItems = updated,
                    lastUndoableTrashRecords = emptyList(),
                    lastSpokenReply = outcome.messageAr
                )
            }
            speakIfEnabled(outcome.messageAr)
        }
    }

    fun restoreTrashItem(id: String) {
        viewModelScope.launch {
            val outcome = phoneFileManager.restoreTrashItem(id)
            val updated = phoneFileManager.listTrashItems()
            chatHistoryRepository.addAgentMessage(outcome.messageAr, ChatMessageType.TEXT)
            _state.update { current ->
                current.copy(
                    trashItems = updated,
                    lastUndoableTrashRecords = current.lastUndoableTrashRecords.filterNot { it.id == id },
                    lastSpokenReply = outcome.messageAr
                )
            }
        }
    }

    fun restoreAllTrashItems() {
        viewModelScope.launch {
            val outcome = phoneFileManager.restoreAllTrashItems()
            val updated = phoneFileManager.listTrashItems()
            chatHistoryRepository.addAgentMessage(outcome.messageAr, ChatMessageType.TEXT)
            _state.update {
                it.copy(
                    trashItems = updated,
                    lastUndoableTrashRecords = emptyList(),
                    lastSpokenReply = outcome.messageAr
                )
            }
            speakIfEnabled(outcome.messageAr)
        }
    }

    fun permanentlyDeleteTrashItem(id: String) {
        viewModelScope.launch {
            val deleted = phoneFileManager.permanentlyDeleteTrashItem(id)
            val updated = phoneFileManager.listTrashItems()
            if (deleted) {
                chatHistoryRepository.addAgentMessage("تم الحذف النهائي للعنصر من سلة المهملات.", ChatMessageType.TEXT)
            }
            _state.update { current ->
                current.copy(
                    trashItems = updated,
                    lastUndoableTrashRecords = current.lastUndoableTrashRecords.filterNot { it.id == id }
                )
            }
        }
    }

    fun emptyTrashPermanently() {
        viewModelScope.launch {
            val outcome = phoneFileManager.emptyTrash()
            val updated = phoneFileManager.listTrashItems()
            val msg = if (outcome.purgedCount > 0) {
                "تم إفراغ سلة المهملات وحذف ${outcome.purgedCount} عنصر نهائياً."
            } else {
                "سلة المهملات فارغة بالفعل."
            }
            chatHistoryRepository.addAgentMessage(msg, ChatMessageType.TEXT)
            _state.update {
                it.copy(
                    trashItems = updated,
                    lastUndoableTrashRecords = emptyList(),
                    lastSpokenReply = msg
                )
            }
        }
    }

    fun dismissTrashDialog() {
        _state.update { it.copy(showTrashDialog = false) }
    }

    private suspend fun handleShowActionHistory(userCommand: String) {
        val recentLogs = actionLogRepository.allLogs.first().take(8)
        if (recentLogs.isEmpty()) {
            val reply = "لم أنفذ أي إجراءات مسجلة بعد. جرّب إعطائي أمراً مثل «اعرض ألعابي» أو «افتح الإعدادات»."
            recordConversationTurn(userCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
            speakIfEnabled(reply)
            return
        }

        val timeFmt = SimpleDateFormat("hh:mm a", Locale("ar"))
        val summary = buildString {
            appendLine("آخر ${recentLogs.size} إجراءات في سجل الوكيل:")
            recentLogs.forEach { log ->
                val status = ActionStatus.fromName(log.status)
                val badge = when (status) {
                    ActionStatus.SUCCESS -> "✅"
                    ActionStatus.UNVERIFIED -> "⚠️"
                    ActionStatus.PENDING_APPROVAL -> "⏳"
                    ActionStatus.CANCELLED -> "⏹"
                    ActionStatus.FAILED -> "❌"
                    ActionStatus.UNDONE -> "↩"
                }
                appendLine("$badge ${log.title} (${timeFmt.format(Date(log.timestamp))})")
            }
        }.trim()
        recordConversationTurn(userCommand, summary)
        chatHistoryRepository.addAgentMessage(summary, ChatMessageType.TEXT)
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = summary) }
        speakIfEnabled("عرضت لك آخر ${recentLogs.size} إجراءات قمت بها.")
    }

    private suspend fun handlePromptReminderDetails(userCommand: String) {
        val reply = "بماذا تريدني أن أذكّرك ومتى؟"
        recordConversationTurn(userCommand, reply)
        chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
        _state.update {
            it.copy(
                uiState = CommandsUiState.Idle,
                lastSpokenReply = reply
            )
        }
        speakIfEnabled("بماذا تريدني أن أذكّرك ومتى؟")
    }

    private suspend fun handleShowApps(
        intent: ChatRouteIntent.ShowApps,
        installedApps: List<InstalledAppInfo>,
        userCommand: String
    ) {
        val visibleApps = installedApps.filter { !it.isHidden }
        val allMatched = visibleApps.filter { app ->
            val folderOk = intent.folderFilter == null || app.folder == intent.folderFilter
            val searchOk = intent.searchQuery.isBlank() ||
                app.label.contains(intent.searchQuery, ignoreCase = true)
            folderOk && searchOk
        }
        val filtered = allMatched.take(40)

        if (filtered.isEmpty()) {
            val reply = if (intent.folderFilter != null) {
                "لم أجد تطبيقات مصنّفة ضمن مجلد «${intent.folderFilter.titleAr}» حالياً. يمكنك تجربة «اعرض تطبيقاتي» أو استخدام التصنيف التلقائي في تبويب «التطبيقات»."
            } else {
                "لم أجد تطبيقات مطابقة للعرض حالياً."
            }
            recordConversationTurn(userCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
            speakIfEnabled(reply)
            return
        }

        val jsonArr = JSONArray()
        filtered.forEach { app ->
            jsonArr.put(
                JSONObject().apply {
                    put("packageName", app.packageName)
                    put("label", app.label)
                    put("folderAr", app.folder.titleAr)
                }
            )
        }

        val countNote = if (allMatched.size > filtered.size) {
            " (عرض ${filtered.size} من أصل ${allMatched.size})"
        } else {
            " (${filtered.size})"
        }
        val reply = "${intent.titleAr}$countNote: اضغط على أي بطاقة لتشغيله فوراً."
        val labelsPreview = filtered.take(12).joinToString("، ") { it.label }
        recordConversationTurn(userCommand, "$reply ($labelsPreview)")
        chatHistoryRepository.addAgentMessage(
            text = reply,
            type = ChatMessageType.APPS_LIST,
            payloadJson = jsonArr.toString()
        )
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    private suspend fun handleReadScreen(
        installedApps: List<InstalledAppInfo>,
        userCommand: String
    ) {
        val service = ScreenStateBridge.getService()
        val snapshot = if (service != null) {
            ScreenStateBridge.setScreenReadActive(true)
            try {
                service.captureCurrentScreen()
            } finally {
                ScreenStateBridge.setScreenReadActive(false)
            }
        } else {
            ScreenStateBridge.latestSnapshot.value
        }

        if (snapshot == null) {
            val msg = "لا يمكنني قراءة الشاشة الآن لأن خدمة إمكانية الوصول غير مفعّلة أو لم تُلتقط شاشة بعد. فعّلها من تبويب «الأذونات» ثم أعد المحاولة."
            recordConversationTurn(userCommand, msg)
            chatHistoryRepository.addAgentMessage(msg, ChatMessageType.SCREEN_READ)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = msg) }
            speakIfEnabled(msg)
            return
        }

        if (snapshot.hasSensitiveSecurityField) {
            val msg = "رصدت حقلاً حساساً (كلمة مرور أو دفع أو بصمة) على الشاشة الحالية؛ لذلك أمتنع عن قراءة محتواها حفاظاً على خصوصيتك."
            recordConversationTurn(userCommand, msg)
            chatHistoryRepository.addAgentMessage(msg, ChatMessageType.SCREEN_READ)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = msg) }
            speakIfEnabled(msg)
            return
        }

        val appLabel = installedApps.firstOrNull { it.packageName == snapshot.packageName }?.label
            ?: snapshot.packageName.ifBlank { "الشاشة الحالية" }

        val isPrivacyOn = privacyPreferences.isPrivacyModeEnabled()
        val isOffline = networkConnectivityMonitor.refreshNow() == NetworkTier.OFFLINE

        val groundedReply = if (isPrivacyOn || isOffline) {
            LocalScreenSummarizer.summarizeSnapshot(
                snapshot = snapshot,
                appLabel = appLabel,
                privacyMode = isPrivacyOn
            )
        } else {
            val factualElements = LocalScreenSummarizer.summarizeSnapshot(
                snapshot = snapshot,
                appLabel = appLabel,
                privacyMode = false
            )
            try {
                startGeminiProgressTimer(
                    doingNowAr = "أحلّل عناصر شاشة «$appLabel» وألخّصها...",
                    nextStepAr = "عرض ملخص العناصر الفعلية في الدردشة",
                )
                val capturedLines = AgentPromptRules.enrichScreenReadLines(snapshot.toCompactPromptText())
                val explainMeta = geminiRepository.summarizeAppScreensWithMeta(
                    appName = appLabel,
                    packageName = snapshot.packageName,
                    capturedScreenTexts = capturedLines,
                    onStatusUpdate = { statusMsg ->
                        _state.update { it.copy(statusNoticeAr = statusMsg, liveDoingNowAr = statusMsg) }
                    }
                )
                recordModelRouteUsage(explainMeta, "قراءة شاشة $appLabel")
                "${explainMeta.value}\n\n— العناصر المرصودة فعلياً في «$appLabel»:\n$factualElements"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Screen explanation fell back to LocalScreenSummarizer", e)
                val reason = classifyModelError(e).category.titleAr
                "تعذر التلخيص الذكي عبر Gemini ($reason)، إليك الملخص المحلي المرتّب (دون إرسال بيانات):\n\n$factualElements"
            } finally {
                stopGeminiProgressTimer()
            }
        }

        recordConversationTurn(userCommand, groundedReply)
        chatHistoryRepository.addAgentMessage(groundedReply, ChatMessageType.SCREEN_READ)
        _state.update {
            it.copy(
                uiState = CommandsUiState.Idle,
                liveDoingNowAr = "",
                liveNextStepAr = "",
                liveWaitingForUserAr = "",
                lastSpokenReply = groundedReply
            )
        }
        speakIfEnabled(groundedReply)
    }

    private suspend fun handleCreateTaskOrReminder(
        intent: ChatRouteIntent.CreateTaskOrReminder,
        userCommand: String
    ) {
        // v1.0.29 (135): mirror the batch path — the insert is wrapped
        // in runCatching and the `created` flag is checked, so a failed
        // insert (or a throw, e.g. closed DB) is NEVER reported as
        // «تم حفظ». The old code said «تم حفظ» + SUCCESS unconditionally.
        val creation = runCatching {
            createSingleTaskOrReminder(
                title = intent.title,
                taskType = intent.taskType,
                delayMinutes = intent.delayMinutes,
                hour = intent.hour,
                minute = intent.minute,
                dayOffset = intent.dayOffset
            )
        }.getOrNull()
        if (creation == null || !creation.created) {
            val failReply = "تعذّر الحفظ — لم يُحفظ التذكير «${intent.title}»."
            recordConversationTurn(userCommand, failReply)
            actionLogRepository.logAction(
                title = "تعذّر إنشاء ${intent.taskType.titleAr}: ${intent.title}",
                details = failReply,
                status = ActionStatus.FAILED,
                actionType = "CHAT_${intent.taskType.name}"
            )
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = failReply) }
            speakIfEnabled(failReply)
            return
        }
        val reply = "تم حفظ ${intent.taskType.titleAr} «${intent.title}»${creation.scheduleNoteAr}."
        recordConversationTurn(userCommand, reply)
        actionLogRepository.logAction(
            title = "إنشاء ${intent.taskType.titleAr}: ${intent.title}",
            details = reply,
            status = ActionStatus.SUCCESS,
            actionType = "CHAT_${intent.taskType.name}"
        )

        val active = chatHistoryRepository.getActiveTasks()
        chatHistoryRepository.addAgentMessage(
            text = reply,
            type = ChatMessageType.TASKS_LIST,
            payloadJson = encodeTasksJson(active)
        )
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    /**
     * v1.0.27 (116): the single-reminder creation core shared by the
     * single path above and the batch path below — insert first (75b),
     * schedule, store the code. The caller owns the reply, the log and
     * the message. Moved verbatim out of handleCreateTaskOrReminder:
     * the single path's behaviour (including its reply when the insert
     * fails — it still says «تم حفظ», pre-existing) is unchanged.
     */
    private data class SingleReminderCreation(
        val created: Boolean,
        val rowId: Long,
        val scheduleNoteAr: String,
        val alarmNeeded: Boolean,
        val alarmScheduled: Boolean
    )

    private suspend fun createSingleTaskOrReminder(
        title: String,
        taskType: AgentTaskType,
        delayMinutes: Int?,
        hour: Int?,
        minute: Int?,
        // v1.0.29 (153): إزاحة الأيام — 0 اليوم، 1 غداً.
        dayOffset: Int = 0
    ): SingleReminderCreation {
        val shouldScheduleAlarm = taskType == AgentTaskType.REMINDER ||
            taskType == AgentTaskType.ALARM ||
            delayMinutes != null ||
            (hour != null && minute != null)

        var dueMillis: Long? = null
        var scheduleNoteAr = ""
        var alarmNeeded = false
        var alarmScheduled = false

        if (shouldScheduleAlarm) {
            dueMillis = ChatIntentRouter.computeDueMillis(
                delayMinutes = delayMinutes,
                hour = hour,
                minute = minute,
                dayOffset = dayOffset
            )
        }

        // v1.0.26 (75b — unique alarm request code from the Room row id):
        // insert FIRST with a null code, derive the code from the returned
        // row id, schedule with it, then store it. The old order derived
        // the code from the due time in 100ms buckets
        // `((dueMillis / 100L) % Int.MAX_VALUE).toInt()`, so two reminders
        // created in the same bucket silently replaced each other via
        // FLAG_UPDATE_CURRENT. Row ids are unique, so the new codes are.
        val entity = AgentTaskEntity(
            title = title,
            taskType = taskType.name,
            dueAtMillis = dueMillis,
            hour = hour,
            minute = minute,
            alarmRequestCode = null
        )
        val rowId = chatHistoryRepository.createTask(entity)

        if (shouldScheduleAlarm) {
            val due = dueMillis
            if (due != null && rowId > 0) {
                alarmNeeded = true
                val generatedCode = alarmRequestCodeForRowId(rowId)
                // v1.0.27 fix round (NB-4/116): the Room insert above
                // already succeeded, so a throw while scheduling must
                // NOT propagate as «تعذّر الحفظ» — treat it like a
                // failed schedule instead (saved, alarm unscheduled,
                // «محفوظ بلا منبه»). A throw at/before the insert
                // still propagates, and the batch handler still
                // reports it as «تعذّر الحفظ».
                val (scheduledOk, wasExact) = runCatching {
                    scheduleExactAlarmInternal(
                        requestCode = generatedCode,
                        dueAtMillis = due,
                        title = "${taskType.titleAr}: $title",
                        message = title,
                        taskId = rowId
                    )
                }.getOrDefault(false to false)
                if (scheduledOk) {
                    alarmScheduled = true
                    // Store the code; if the DB closed between insert and
                    // this update, keep null semantics (no throw) — the
                    // boot fallback derives the same value from the row
                    // id, so the alarm is still rescheduled at boot and
                    // never duplicated.
                    runCatching {
                        chatHistoryRepository.setTaskAlarmRequestCode(rowId, generatedCode)
                    }
                    val formatted = SimpleDateFormat("hh:mm a", Locale("ar")).format(Date(due))
                    scheduleNoteAr = if (wasExact) {
                        " (مجدول بدقة عند الساعة $formatted)"
                    } else {
                        // v1.0.25 (75a): never claim exact scheduling when the
                        // exact-alarm permission is missing — the alarm is set
                        // with setAndAllowWhileIdle and may fire late. The
                        // re-grant path already exists in the permissions screen
                        // (PermissionHelper opens the exact-alarm settings).
                        " (مُجدول عند الساعة $formatted — قد يتأخر قليلاً لأن إذن المنبه الدقيق غير ممنوح)"
                    }
                } else {
                    scheduleNoteAr = " (محفوظ في قائمتك مع تعذر جدولة منبه النظام)"
                }
            } else {
                // No valid row id (insert failed) or no due time: the task
                // is saved, but there is no alarm to schedule with a
                // row-derived code — same honest note as a failed schedule.
                scheduleNoteAr = " (محفوظ في قائمتك مع تعذر جدولة منبه النظام)"
            }
        }
        return SingleReminderCreation(
            created = rowId > 0,
            rowId = rowId,
            scheduleNoteAr = scheduleNoteAr,
            alarmNeeded = alarmNeeded,
            alarmScheduled = alarmScheduled
        )
    }

    /**
     * v1.0.27 (116/item 108): create each batch item via the same
     * single-reminder core above, one after another (sequential — the
     * screen and the alarm state are single, so parallel creation
     * would race; this is the same serial model Gemini's own
     * multi-action path uses), and report per item in ONE reply:
     * «ضبطت 2 من 2» or «ضبطت 1 من 2؛ تعذّر: … — السبب», plus the
     * clauses the router could not parse. One log entry, one tasks
     * message, one spoken reply. A per-item failure (insert or
     * schedule throwing, e.g. a closed DB mid-batch) is isolated with
     * runCatching so the remaining items still run.
     */
    private suspend fun handleCreateMultipleTasksOrReminders(
        intent: ChatRouteIntent.CreateMultipleTasksOrReminders,
        userCommand: String
    ) {
        val createdTitles = mutableListOf<String>()
        val unscheduledTitles = mutableListOf<String>()
        val failedParts = mutableListOf<String>()
        for (item in intent.items) {
            val creation = runCatching {
                createSingleTaskOrReminder(
                    title = item.title,
                    taskType = item.taskType,
                    delayMinutes = item.delayMinutes,
                    hour = item.hour,
                    minute = item.minute,
                    dayOffset = item.dayOffset
                )
            }.getOrNull()
            when {
                creation == null || !creation.created ->
                    failedParts.add("«${item.title}» — تعذّر الحفظ")
                creation.alarmNeeded && !creation.alarmScheduled -> {
                    createdTitles.add(item.title)
                    unscheduledTitles.add(item.title)
                }
                else -> createdTitles.add(item.title)
            }
        }
        val total = intent.items.size
        val reply = buildString {
            append("ضبطت ${createdTitles.size} من $total")
            if (createdTitles.isNotEmpty()) {
                append(": ${createdTitles.joinToString("، ") { "«$it»" }}")
            }
            if (unscheduledTitles.isNotEmpty()) {
                append(" (محفوظ بلا منبه: ${unscheduledTitles.joinToString("، ") { "«$it»" }})")
            }
            if (failedParts.isNotEmpty()) {
                append("؛ تعذّر: ${failedParts.joinToString("، ")}")
            }
            // v1.0.27 fix round (NB-3/116): cap-overflow items were
            // UNDERSTOOD — only the cap of 5 stopped them — so they
            // get their own «تجاوز الحد:» section instead of being
            // mislabeled under «لم أفهم:». The cap reason is the
            // router's «أكثر من 5 تذكيرات في أمر واحد» (see
            // splitBatchReminder); unparsable clauses keep «لم أفهم:».
            val capFailures = intent.failed.filter { it.reasonAr.startsWith("أكثر من") }
            val unparsedFailures = intent.failed.filterNot { it.reasonAr.startsWith("أكثر من") }
            if (capFailures.isNotEmpty()) {
                append("؛ تجاوز الحد: ${capFailures.joinToString("، ") { "«${it.segmentText}» — ${it.reasonAr}" }}")
            }
            if (unparsedFailures.isNotEmpty()) {
                append("؛ لم أفهم: ${unparsedFailures.joinToString("، ") { "«${it.segmentText}» — ${it.reasonAr}" }}")
            }
            append(".")
        }
        recordConversationTurn(userCommand, reply)
        actionLogRepository.logAction(
            title = "إنشاء ${intent.items.size} تذكيرات دفعة واحدة",
            details = reply,
            status = if (failedParts.isEmpty() && intent.failed.isEmpty()) ActionStatus.SUCCESS else ActionStatus.UNVERIFIED,
            actionType = "CHAT_BATCH_REMINDERS"
        )
        val active = chatHistoryRepository.getActiveTasks()
        chatHistoryRepository.addAgentMessage(
            text = reply,
            type = ChatMessageType.TASKS_LIST,
            payloadJson = encodeTasksJson(active)
        )
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    private suspend fun handleListTasks(userCommand: String) {
        val active = chatHistoryRepository.getActiveTasks()
        if (active.isEmpty()) {
            val reply = "لا توجد لديك تذكيرات أو مهام أو منبهات نشطة حالياً."
            recordConversationTurn(userCommand, reply)
            chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
            _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
            speakIfEnabled(reply)
            return
        }

        val reply = "لديك ${active.size} عناصر في قائمة المهام والتذكيرات والمنبهات:"
        recordConversationTurn(userCommand, "$reply (${active.take(8).joinToString("، ") { it.title }})")
        chatHistoryRepository.addAgentMessage(
            text = reply,
            type = ChatMessageType.TASKS_LIST,
            payloadJson = encodeTasksJson(active)
        )
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
        speakIfEnabled(reply)
    }

    private suspend fun handleCancelTaskByQuery(queryText: String, userCommand: String) {
        val active = chatHistoryRepository.getActiveTasks()
        when (val resolution = TaskCancellationResolver.resolve(queryText, active)) {
            TaskCancelResolution.NoActiveTasks -> {
                val reply = "لا توجد تذكيرات أو مهام نشطة لإلغائها حالياً."
                recordConversationTurn(userCommand, reply)
                chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
                speakIfEnabled(reply)
            }
            is TaskCancelResolution.NeedsClarification -> {
                recordConversationTurn(userCommand, resolution.reasonAr)
                chatHistoryRepository.addAgentMessage(
                    text = resolution.reasonAr,
                    type = ChatMessageType.TASKS_LIST,
                    payloadJson = encodeTasksJson(resolution.candidateTasks)
                )
                _state.update {
                    it.copy(
                        uiState = CommandsUiState.Idle,
                        lastSpokenReply = resolution.reasonAr
                    )
                }
                speakIfEnabled(resolution.reasonAr)
            }
            is TaskCancelResolution.NeedsConfirmation -> {
                val target = resolution.targetTask
                val reply = "هل تريد بالتأكيد إلغاء «${target.title}»؟ أكّد الإلغاء من الحوار أو البطاقة."
                recordConversationTurn(userCommand, reply)
                chatHistoryRepository.addAgentMessage(
                    text = reply,
                    type = ChatMessageType.TASKS_LIST,
                    payloadJson = encodeTasksJson(listOf(target))
                )
                _state.update {
                    it.copy(
                        uiState = CommandsUiState.Idle,
                        pendingTaskCancelConfirmation = target,
                        lastSpokenReply = reply
                    )
                }
                speakIfEnabled(reply)
            }
        }
    }

    fun confirmTaskCancellation() {
        val task = _state.value.pendingTaskCancelConfirmation ?: return
        _state.update { it.copy(pendingTaskCancelConfirmation = null) }
        viewModelScope.launch {
            // v1.0.27 fix round (F-QA3/112): the same row-id fallback
            // as cancelTaskById — when the stored alarmRequestCode is
            // null, cancel with the code derived from the row id
            // instead of attempting nothing (the live orphan alarm
            // survived while the user was told it was cancelled).
            // Null semantics unchanged: no task → no attempt (the
            // early return above); the alarmNote mapping below
            // (true/false/null) is unchanged.
            val alarmStopped: Boolean? = task.let {
                val code = it.alarmRequestCode ?: alarmRequestCodeForRowId(task.id)
                commandExecutor.cancelScheduledReminder(code)
            }
            chatHistoryRepository.cancelTask(task.id)
            val alarmNote = when (alarmStopped) {
                true -> " وإيقاف المنبه المجدول فعلياً"
                false -> " (لم يُعثر على منبه نظام نشط لإيقافه)"
                null -> ""
            }
            val reply = "تم إلغاء «${task.title}»$alarmNote."
            recordConversationTurn("تأكيد إلغاء ${task.title}", reply)
            actionLogRepository.logAction(
                title = "إلغاء ${AgentTaskType.entries.firstOrNull { it.name == task.taskType }?.titleAr ?: "مهمة"}",
                details = reply,
                status = if (alarmStopped == false) ActionStatus.UNVERIFIED else ActionStatus.UNDONE,
                actionType = "CHAT_CANCEL_TASK"
            )
            val remaining = chatHistoryRepository.getActiveTasks()
            chatHistoryRepository.addAgentMessage(
                text = reply,
                type = if (remaining.isNotEmpty()) ChatMessageType.TASKS_LIST else ChatMessageType.TEXT,
                payloadJson = if (remaining.isNotEmpty()) encodeTasksJson(remaining) else null
            )
            _state.update { it.copy(lastSpokenReply = reply) }
            speakIfEnabled(reply)
        }
    }

    fun dismissTaskCancellationConfirmation() {
        val task = _state.value.pendingTaskCancelConfirmation
        _state.update { it.copy(pendingTaskCancelConfirmation = null) }
        if (task != null) {
            viewModelScope.launch {
                val reply = "تم الإبقاء على «${task.title}» دون إلغاء."
                chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                _state.update { it.copy(lastSpokenReply = reply) }
            }
        }
    }

    private suspend fun handleConversationalChat(
        userMessage: String,
        retryCommand: String = userMessage,
        allowQueueWhenOffline: Boolean = true
    ) {
        val installed = ensureInstalledAppsLoaded()
        val appLabels = installed.map { it.label }

        if (ConversationMemory.isInstalledAppQuestion(userMessage)) {
            val historyText = ConversationMemory.formatHistory(conversationTurns)
            val foundApp = ConversationMemory.findAppInHistory(historyText, appLabels)
            if (foundApp != null) {
                val isInstalled = installed.any { it.label.equals(foundApp, ignoreCase = true) }
                val reply = if (isInstalled) {
                    "نعم، «$foundApp» مثبّتة لديك."
                } else {
                    "لا، «$foundApp» غير مثبّتة على هاتفك."
                }
                recordConversationTurn(userMessage, reply)
                chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = reply) }
                speakIfEnabled(reply)
                return
            }
        }

        if (networkConnectivityMonitor.refreshNow() == NetworkTier.OFFLINE && allowQueueWhenOffline) {
            enqueueOfflineCommand(
                commandText = retryCommand,
                reasonAr = "تتطلب المحادثة الذكية اتصالاً بالإنترنت؛ أو يمكنك تجربة «افتح واتساب» أو «اعرض تطبيقاتي» أو «شغل الواي فاي» محلياً."
            )
            _state.update { it.copy(uiState = CommandsUiState.Idle) }
            return
        }

        val isPrivacyOn = privacyPreferences.isPrivacyModeEnabled()
        val recentSummaries = if (isPrivacyOn) {
            emptyList()
        } else {
            userMemoryRepository.getRecentConversationSummaries(limit = 3).map { it.summaryText }
        }
        val historyText = if (isPrivacyOn) {
            ""
        } else {
            ConversationMemory.formatHistoryWithSummaries(
                summaries = recentSummaries,
                turns = synchronized(conversationTurns) { conversationTurns.toList() }
            )
        }
        val persistentMemoryContext = if (isPrivacyOn) {
            ""
        } else {
            userMemoryRepository.buildConciseMemoryContext(800)
        }
        val activeMode = _state.value.activeAgentMode
        val baseContext = buildString {
            append("تطبيقات محملة: ${cachedInstalledApps.size}. ")
            append(
                if (ScreenStateBridge.isServiceConnected.value) "إمكانية الوصول مفعلة."
                else "إمكانية الوصول غير مفعلة."
            )
            if (persistentMemoryContext.isNotBlank()) {
                appendLine()
                append(persistentMemoryContext)
            }
            if (!isPrivacyOn && activeMode != AgentMode.NORMAL && activeMode.promptInstructionAr.isNotBlank()) {
                appendLine()
                append(activeMode.promptInstructionAr)
            }
        }
        try {
            startGeminiProgressTimer(
                doingNowAr = "أصيغ الرد المناسب لسؤالك...",
                nextStepAr = "عرض الرد في المحادثة",
            )
            val modelTier = ChatIntentRouter.classifyModelTier(userMessage, appLabels)
            // v1.0.29 (§9.1د/§9.2): Gemini used to receive the RAW text —
            // a diacriticised or one-letter-off question («بِالنِّيَّاتِ»)
            // failed while the normalised form matches. Send the
            // NORMALISED question; the chat still shows and records the
            // user's original wording (recordConversationTurn below uses
            // userMessage). For a religious-text lookup, ask explicitly
            // for the exact wording with its source — never a paraphrase.
            val normalizedQuestion = com.example.search.DhikrQueryNormalizer.normalize(userMessage)
            val modelQuestion = when {
                // v1.0.29 («شرح ذكي»): طلب شرح — يُلحَق به تعليم
                // الشرح الثابت (خلاصة + خطوات + مثال + خاتمة).
                com.example.explain.AiExplainer.isExplainRequest(normalizedQuestion) -> {
                    val topic = com.example.explain.AiExplainer.stripMarker(normalizedQuestion)
                    "$topic — ${com.example.explain.AiExplainer.EXPLAIN_INSTRUCTION_AR}"
                }
                com.example.search.DhikrQueryNormalizer.looksLikeReligiousTextQuery(normalizedQuestion) -> {
                    "$normalizedQuestion — أجب بالنص الدقيق حرفياً مع ذكر مصدره (الكتاب ورقم الحديث) ولا تعيد صياغة النص الشرعي."
                }
                else -> {
                    normalizedQuestion
                }
            }
            val meta = geminiRepository.conversationalReplyWithMeta(
                userMessage = modelQuestion,
                contextSummary = AgentPromptRules.enrichChatContextSummary(baseContext),
                history = historyText,
                onStatusUpdate = { statusMsg ->
                    _state.update { it.copy(statusNoticeAr = statusMsg, liveDoingNowAr = statusMsg) }
                },
                modelTier = modelTier
            )
            stopGeminiProgressTimer()
            recordModelRouteUsage(meta, userMessage)
            recordConversationTurn(userMessage, meta.value)

            chatHistoryRepository.addAgentMessage(meta.value, ChatMessageType.TEXT)
            _state.update {
                it.copy(
                    uiState = CommandsUiState.Idle,
                    liveDoingNowAr = "",
                    liveNextStepAr = "",
                    liveWaitingForUserAr = "",
                    lastSpokenReply = meta.value
                )
            }
            speakIfEnabled(meta.value)
        } catch (e: CancellationException) {
            stopGeminiProgressTimer()
            throw e
        } catch (e: Exception) {
            stopGeminiProgressTimer()
            handleGeminiFailure(
                contextTag = "Conversational chat",
                e = e,
                retryType = ErrorRetryType.COMMAND,
                retryCommand = retryCommand
            )
        }
    }

    private fun recordModelRouteUsage(
        meta: ModelResponseMetadata<*>,
        requestPreview: String
    ) {
        // v1.0.27 (115/item 69, RESEARCH-1.0.27.md finding 125): count
        // HERE — once per logical call — not at the
        // withModelChainResilience choke point, which
        // analyzeMiniChatDirective calls twice for one logical request
        // (first attempt + strict-JSON retry, GeminiRepository.kt:1347
        // + :1361), so a choke-point counter would double-count it.
        // 1.0.81: قرار الخطوة يُعلن طبقته صراحة في
        // الاستهلاك (خفيف/كبير) لا بتسمية عامة.
        val tierLabel = if (meta.purpose ==
            com.example.data.ai.ModelCallPurpose.DECISION
        ) {
            com.example.data.ai.DecisionSpeed.tierLabelAr(meta.tier)
        } else {
            meta.tier.labelAr
        }
        modelUsageCounter.recordCall(
            meta.modelUsed, tierLabel, meta.usedFallback,
            purpose = meta.purpose, tokens = meta.tokens
        )
        val fallbackNote = if (meta.usedFallback) " (تحويل احتياطي من ${meta.intendedModel})" else ""
        val traceText = "آخر استجابة: ${meta.modelUsed} • ${meta.tier.labelAr}$fallbackNote"
        Log.i(
            TAG,
            "ModelTrace: tier=${meta.tier.name}, intended=${meta.intendedModel}, actual=${meta.modelUsed}, fallback=${meta.usedFallback}"
        )
        _state.update {
            it.copy(
                lastModelTraceAr = traceText,
                modelUsageSummaryAr = modelUsageCounter.summaryAr(),
                modelUsageBreakdownAr = modelUsageCounter.breakdownAr()
            )
        }
    }

    fun openPlayFeatureDialog() {
        _state.update { it.copy(showPlayFeatureDialog = true) }
    }

    fun dismissPlayFeatureDialog() {
        _state.update { it.copy(showPlayFeatureDialog = false) }
    }

    /**
     * v1.0.33 (SPEC-1.0.33 §7): نقطة دخول تدفق اللعب الوحيدة — بلا منتقي
     * أبداً. المسار: بوابة إمكانية الوصول → سؤال الاسم الوحيد عند غيابه
     * → مطابقة الاسم ضد المثبتات فقط → تثبيت SLOW_PLAYER في الذاكرة
     * فقط → رفض اللعبة السريعة المعروفة → إطلاق موثّق بالمقدمة →
     * حلقة اللعب. كل رسالة وكيل في هذا التدفق تمر عبر postPlayReply
     * (§8) ولا شيء غيرها.
     *
     * @param launchTimeoutMs مهلة انتظار المقدمة؛ الافتراضي 10 ثوانٍ
     *   (GenericTaskConfig.GAME_LAUNCH_TIMEOUT_MS) — تُقصَّر في
     *   الاختبارات فقط لتسريعها، والسلوك الإنتاجي واحد.
     */
    fun startGameplayGoal(
        goal: String,
        gameQuery: String? = null,
        installedApps: List<InstalledAppInfo>? = null,
        launchTimeoutMs: Long = GenericTaskConfig.GAME_LAUNCH_TIMEOUT_MS
    ) {
        val resolvedGoal = goal.trim().ifBlank { return }
        val gate = GameAccessGate.checkBeforeGameplay(appContext)
        if (!gate.allowed) {
            viewModelScope.launch {
                handleBlockedGameLaunch(
                    appLabel = "الألعاب",
                    packageName = "",
                    explanationAr = gate.explanationAr,
                    userCommand = resolvedGoal
                )
            }
            return
        }
        val query = gameQuery?.trim().takeUnless { it.isNullOrBlank() }
        if (query == null) {
            lastGameplayGoal = resolvedGoal
            _state.update { it.copy(showPlayFeatureDialog = false, activeError = null) }
            postPlayReply(VerifiedPlayResult.NeedGameName, resolvedGoal)
            return
        }
        val installed = installedApps ?: _installedAppsByPackage.value.values.toList()
        when (val match = AppNameMatcher.match(query, installed)) {
            is AppMatchResult.NoMatch -> {
                lastGameplayGoal = resolvedGoal
                postPlayReply(VerifiedPlayResult.GameNotFound(query), resolvedGoal)
            }
            is AppMatchResult.MultipleMatches -> {
                lastGameplayGoal = resolvedGoal
                postPlayReply(
                    VerifiedPlayResult.MultipleMatches(
                        query = query,
                        candidates = match.candidates.map { it.label }
                    ),
                    resolvedGoal
                )
            }
            is AppMatchResult.SingleMatch -> {
                val app = match.app
                lastGameplayGoal = resolvedGoal
                // تثبيت الوضع SLOW_PLAYER في حالة الذاكرة فقط — دون
                // الكتابة فوق تفضيل علي المحفوظ (لا setPlaySubMode هنا).
                // فرع DECLINE_ASSISTANT_NO_LOOP يصبح غير قابل للوصول
                // عند الدخول؛ يبقى حارس الحلقة الداخلي دفاعاً ثانياً.
                _state.update {
                    it.copy(
                        playSubMode = com.example.game.PlaySubMode.SLOW_PLAYER,
                        showPlayFeatureDialog = false,
                        activeError = null
                    )
                }
                when (com.example.game.PlayModeGates.decideGameplayLoopEntry(
                    com.example.game.PlaySubMode.SLOW_PLAYER,
                    app.packageName
                )) {
                    com.example.game.GameplayLoopDecision.DECLINE_FAST_GAME -> {
                        postPlayReply(VerifiedPlayResult.FastGameDeclined(app.label), resolvedGoal)
                    }
                    com.example.game.GameplayLoopDecision.DECLINE_ASSISTANT_NO_LOOP -> {
                        // غير قابل للوصول: الوضع مثبّت SLOW_PLAYER أعلاه.
                    }
                    com.example.game.GameplayLoopDecision.ENTER -> {
                        viewModelScope.launch {
                            when (val result = launchGameVerified(app.packageName, app.label, launchTimeoutMs)) {
                                is VerifiedPlayResult.LaunchedVerified -> {
                                    lastLaunchedGame = app
                                    postPlayReply(result, resolvedGoal)
                                    delay(1200L)
                                    // وضع اللعب (لعب-0): تقرير كامل قبل أول ضغطة،
                                    // من الشاشة الفعلية فقط.
                                    runCatching {
                                        val obs = ScreenStateBridge.getService()
                                            ?.captureDetailedScreenForGame()
                                        // لعب-3/4: ذاكرة متعلمة + نوع/استراتيجية +
                                        // معرفة نموذج موسومة منفصلة عن حقائق الشاشة.
                                        val memory = com.example.game.GameMemoryStore(appContext)
                                            .load(app.packageName, app.label)
                                        val genre = com.example.game.GameGenreStrategy.detect(
                                            app.label, app.packageName,
                                            obs?.snapshot?.visibleTexts ?: emptyList(), resolvedGoal
                                        ).let { if (it == com.example.game.GameGenre.UNKNOWN) memory.genre else it }
                                        val modelKnowledge = runCatching {
                                            kotlinx.coroutines.withTimeoutOrNull(8000L) {
                                                geminiRepository.conversationalReply(
                                                    userMessage = "لعبة أندرويد اسمها «${app.label}». بثلاثة أسطر عربية فقط: نوعها، كيف تُلعب، وما أزرار تحكمها الشائعة؟ إن لم تعرفها قل «لا أعرف هذه اللعبة تحديدًا» ولا تخترع.",
                                                    contextSummary = ""
                                                )
                                            }.orEmpty()
                                        }.getOrDefault("")
                                        val report = com.example.game.PlaySession.preGameReportAr(
                                            gameLabel = app.label,
                                            goalAr = resolvedGoal,
                                            visibleTexts = obs?.snapshot?.visibleTexts ?: emptyList(),
                                            clickableLabels = obs?.snapshot?.clickableLabels ?: emptyList(),
                                            memorySummaryAr = memory.summaryAr(),
                                            genreStrategyAr = "نوع مقدّر: ${genre.titleAr}. " +
                                                com.example.game.GameGenreStrategy.strategyAr(genre),
                                            modelKnowledgeAr = modelKnowledge
                                        )
                                        chatHistoryRepository.addAgentMessage(report, ChatMessageType.TEXT)
                                        speakIfEnabled("جهّزت تقرير اللعبة قبل اللعب.")
                                    }
                                    startGameplayLoop("$resolvedGoal — التطبيق المختار: ${app.label}")
                                }
                                is VerifiedPlayResult.GateBlocked -> {
                                    handleBlockedGameLaunch(
                                        appLabel = app.label,
                                        packageName = app.packageName,
                                        explanationAr = result.explanationAr,
                                        userCommand = resolvedGoal
                                    )
                                }
                                else -> postPlayReply(result, resolvedGoal)
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * v1.0.33 (§7.3): مدخل الشريحة/البطاقة/الحوار — آخر لعبة أُطلقت
     * بإطلاق موثّق تُطلق مباشرة، وإلا السؤال الوحيد عن اسم اللعبة.
     * لا ترسل «العب لعبة» كنص بعد اليوم.
     */
    fun playLastGameOrAsk() {
        val last = lastLaunchedGame
        if (last != null) {
            startGameplayGoal("العب معي في لعبة ${last.label}", last.label)
        } else {
            postPlayReply(VerifiedPlayResult.NeedGameName, null)
        }
    }

    /**
     * v1.0.33 (§7.4): إطلاق لعبة موثّق بالمقدمة — القلب. الخطوات:
     * بوابة الفتح → بناء الـ Intent → startActivity → خدمة إمكانية
     * الوصول → انتظار المقدمة (نمط GameTaskDriver المشترك). النجاح =
     * حزمة اللعبة في المقدمة فعلاً؛ أي فشل يعود LaunchFailed صريحاً
     * ولا يُضبط isGameplayRunning ولا تُرسل أي رسالة نجاح. لا نية
     * متجر هنا أبداً: الإطلاق من المثبتات فقط عبر createLaunchIntent،
     * وإن ظهر المتجر في المقدمة بدل اللعبة فذلك فشل صريح (التعديل
     * §17: حالة إعادة توجيه المتجر).
     *
     * @param foregroundProvider مزوّد المقدمة للاختبار فقط؛ الافتراضي
     *   يقرأ خدمة إمكانية الوصول الحقيقية.
     */
    suspend fun launchGameVerified(
        packageName: String,
        label: String,
        timeoutMs: Long = GenericTaskConfig.GAME_LAUNCH_TIMEOUT_MS,
        foregroundProvider: (() -> String)? = null
    ): VerifiedPlayResult {
        val knownFolder = _installedAppsByPackage.value[packageName]?.folder
        val gate = GameAccessGate.checkBeforeOpeningApp(
            context = appContext,
            packageName = packageName,
            label = label,
            knownFolder = knownFolder
        )
        if (!gate.allowed) {
            return VerifiedPlayResult.GateBlocked(gate.explanationAr)
        }
        val launchIntent = AppOrganizer.createLaunchIntent(appContext, packageName)
        if (launchIntent == null) {
            val reason = "لعبة «$label» مثبّتة لكن لا تملك واجهة تشغيل مباشرة."
            actionLogRepository.logAction(
                title = "إطلاق موثّق للعبة «$label» — بلا واجهة تشغيل",
                details = reason,
                status = ActionStatus.FAILED,
                actionType = "VERIFIED_GAME_LAUNCH"
            )
            return VerifiedPlayResult.LaunchFailed(label, reason)
        }
        runCatching { appContext.startActivity(launchIntent) }.onFailure {
            val reason = "تعذّر فتح لعبة «$label» من النظام حالياً."
            actionLogRepository.logAction(
                title = "إطلاق موثّق للعبة «$label» — تعذّر الفتح",
                details = reason,
                status = ActionStatus.FAILED,
                actionType = "VERIFIED_GAME_LAUNCH"
            )
            return VerifiedPlayResult.LaunchFailed(label, reason)
        }
        val service = ScreenStateBridge.getService()
        if (service == null) {
            val reason = StopRule.SERVICE_NOT_ENABLED.messageAr
            actionLogRepository.logAction(
                title = "إطلاق موثّق للعبة «$label» — الخدمة متوقفة",
                details = reason,
                status = ActionStatus.FAILED,
                actionType = "VERIFIED_GAME_LAUNCH"
            )
            return VerifiedPlayResult.LaunchFailed(label, reason)
        }
        val provider = foregroundProvider
            ?: { runCatching { service.getActivePackageName() }.getOrDefault("") }
        val observed = com.example.executor.waitForForegroundPackage(provider, packageName, timeoutMs)
        if (observed == packageName) {
            actionLogRepository.logAction(
                title = "تشغيل لعبة «$label» موثّق بالمقدمة",
                details = "package=$packageName",
                status = ActionStatus.SUCCESS,
                actionType = "VERIFIED_GAME_LAUNCH"
            )
            return VerifiedPlayResult.LaunchedVerified(label)
        }
        val reason = if (observed == GenericTaskConfig.PLAY_STORE_PACKAGE) {
            "فتحت لعبة «$label» لكن متجر Google Play ظهر أمامك بدل اللعبة — اللعبة لم تُفتح."
        } else {
            "فتحت لعبة «$label» لكنها لم تظهر في المقدمة خلال 10 ثوانٍ — توقفت بدل الاستمرار أعمى."
        }
        actionLogRepository.logAction(
            title = "إطلاق موثّق للعبة «$label» — لم تظهر في المقدمة",
            details = "observed=$observed | $reason",
            status = ActionStatus.FAILED,
            actionType = "VERIFIED_GAME_LAUNCH"
        )
        return VerifiedPlayResult.LaunchFailed(label, reason)
    }

    /**
     * v1.0.33 (§8): نقطة الاختناق الواحدة لردود تدفق اللعب. كل نص
     * يراه علي في هذا التدفق يُنتَج هنا فقط، من نتيجة تحقق فعلية،
     * بنص واحد ملزم لكل نتيجة — لا نص جاهز ولا رد Gemini محادثة.
     */
    private fun postPlayReply(result: VerifiedPlayResult, userCommand: String? = null) {
        val (text, type) = when (result) {
            is VerifiedPlayResult.LaunchedVerified ->
                "فتحت لعبة «${result.label}» وهي الآن في المقدمة — ألعب معك الآن." to ChatMessageType.TEXT
            is VerifiedPlayResult.LaunchFailed ->
                result.reasonAr to ChatMessageType.ERROR
            is VerifiedPlayResult.GameNotFound ->
                "لم أجد أي لعبة مثبّتة تطابق «${result.query}» على جهازك. تأكّد من الاسم أو قل «اعرض ألعابي»." to ChatMessageType.ERROR
            is VerifiedPlayResult.MultipleMatches ->
                "وجدت ${result.candidates.size} لعبات مطابقة لـ «${result.query}» (${result.candidates.joinToString("، ")}) — أيها تقصد؟ اكتب اسم اللعبة." to ChatMessageType.TEXT
            VerifiedPlayResult.NeedGameName ->
                "أي لعبة تريد أن ألعب معك؟ اذكر اسمها." to ChatMessageType.TEXT
            is VerifiedPlayResult.FastGameDeclined ->
                com.example.game.PlayModeGates.fastGameDeclineAr(result.label) to ChatMessageType.TEXT
            is VerifiedPlayResult.GateBlocked ->
                result.explanationAr to ChatMessageType.ERROR
            is VerifiedPlayResult.LoopStopped ->
                result.reasonAr to ChatMessageType.TEXT
        }
        viewModelScope.launch {
            if (!userCommand.isNullOrBlank()) {
                recordConversationTurn(userCommand, text)
            }
            chatHistoryRepository.addAgentMessage(text, type)
            _state.update { it.copy(lastSpokenReply = text) }
            speakIfEnabled(text)
        }
    }

    fun dismissGameGateDialog() {
        _state.update { it.copy(gameGateBlockedState = null) }
    }

    private fun startGameplayLoop(goalText: String) {
        // v1.0.33 (§7.6): «مساعد اللعبة» لا يدخل حلقة اللعب أبداً
        // (المحرك يرفضه أيضاً عند بدء الحلقة — دفاع مزدوج). إن بدّل
        // علي إليه أثناء حلقة جارية تتوقف الحلقة برسالة حالة حقيقية.
        if (_state.value.playSubMode == com.example.game.PlaySubMode.GAME_ASSISTANT) {
            postPlayReply(
                VerifiedPlayResult.LoopStopped("توقفت عن اللعب — بدّلت إلى «مساعد اللعبة»."),
                goalText
            )
            return
        }
        activeTaskJob?.cancel()
        executionJob?.cancel()
        gameLoopJob?.cancel()
        executionController.reset()
        lastGameplayGoal = goalText

        // لعب-3: لمس علي داخل اللعبة يسلّمه التحكم فورًا.
        ScreenStateBridge.getService()?.let { svc ->
            svc.onUserTouchDuringPlay = {
                if (_state.value.isGameplayRunning && !_state.value.isHandedOver) {
                    handOverControlToUser()
                }
            }
            svc.playTouchTakeoverEnabled = true
        }
        gameLoopJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    isGameplayRunning = true,
                    isPaused = false,
                    isHandedOver = false,
                    statusNoticeAr = "يتولّى الوكيل اللعب الآن...",
                    liveDoingNowAr = "أراقب شاشة اللعب وأحلّل الخطوة التالية...",
                    liveNextStepAr = "تحديد الحركة المناسبة على الشاشة",
                    liveWaitingForUserAr = "يمكنك الإيقاف أو تولّي اللعب بنفسك في أي لحظة",
                    uiState = CommandsUiState.Idle
                )
            }
            // v1.0.33 (§7.5): رسالة البدء الجاهزة «تولّيت اللعب الآن»
            // محذوفة — رسالة الإطلاق الموثّق في §7.4 قالت ذلك أصلاً
            // بعد تحقق المقدمة.
            try {
                val result = generalGameEngine.runObserveAndActLoop(
                    goalAr = goalText,
                    maxCycles = 10,
                    onCycleUpdate = { updateMsg ->
                        _state.update {
                            it.copy(
                                statusNoticeAr = updateMsg,
                                liveDoingNowAr = updateMsg
                            )
                        }
                        chatHistoryRepository.addAgentMessage(updateMsg, ChatMessageType.GAME_STATUS)
                    },
                    callbacks = buildFloatingControlCallbacks(),
                    // v1.0.31 (N6): الوضع الفرعي يُقرأ حياً في كل دورة؛
                    // والسهم مفعّل حسب تفضيل علي (افتراضياً مفعّل).
                    subModeProvider = { _state.value.playSubMode },
                    arrowEnabledProvider = { executionArrowPreferences.isEnabled() },
                    // 1.1.3: ملخص الجلسة حتى عند الإيقاف الفوري.
                    onStoppedSummary = { summary ->
                        viewModelScope.launch {
                            chatHistoryRepository.addAgentMessage(
                                summary, ChatMessageType.GAME_STATUS
                            )
                        }
                    }
                )
                val truthReport = buildTruthReport(
                    succeeded = if (result.stepsExecuted > 0) {
                        listOf("تم تنفيذ ${result.stepsExecuted} خطوة لعب: ${result.summaryAr}")
                    } else emptyList(),
                    unverified = if (result.stepsExecuted == 0 && !result.completedNaturally) {
                        listOf(result.summaryAr)
                    } else emptyList(),
                    failed = emptyList(),
                    rolledBack = emptyList()
                )
                recordConversationTurn(goalText, truthReport ?: result.summaryAr)
                chatHistoryRepository.addAgentMessage(result.summaryAr, ChatMessageType.GAME_STATUS)
                if (!truthReport.isNullOrBlank()) {
                    chatHistoryRepository.addAgentMessage(truthReport, ChatMessageType.TEXT)
                }
                _state.update {
                    it.copy(
                        lastSpokenReply = result.summaryAr,
                        executionTruthReportAr = truthReport,
                        lastExecutionOutcome = ExecutionOutcome(
                            succeededCount =
                                if (result.stepsExecuted > 0) 1 else 0,
                            unverifiedCount =
                                if (result.stepsExecuted == 0 &&
                                    !result.completedNaturally
                                ) 1 else 0,
                            failedCount = 0,
                            rolledBackCount = 0
                        )
                    )
                }
                speakIfEnabled(result.summaryAr)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleGeminiFailure(
                    contextTag = "Gameplay loop",
                    e = e,
                    retryType = ErrorRetryType.GAMEPLAY
                )
            } finally {
                ScreenStateBridge.getService()?.let { svc ->
                    svc.playTouchTakeoverEnabled = false
                    svc.onUserTouchDuringPlay = null
                }
                executionController.reset()
                _state.update {
                    it.copy(
                        isGameplayRunning = false,
                        isPaused = false,
                        isHandedOver = false,
                        statusNoticeAr = "",
                        liveDoingNowAr = "",
                        liveNextStepAr = "",
                        liveWaitingForUserAr = ""
                    )
                }
            }
        }
    }

    private suspend fun handleBlockedGameLaunch(
        appLabel: String,
        packageName: String,
        explanationAr: String,
        userCommand: String? = null
    ) {
        actionLogRepository.logAction(
            title = "منع فتح لعبة «$appLabel» — إمكانية الوصول معطّلة",
            details = if (packageName.isNotBlank()) "$packageName | $explanationAr" else explanationAr,
            status = ActionStatus.CANCELLED,
            actionType = "GAME_GATE_BLOCKED_ACCESSIBILITY"
        )
        // v1.0.33 (§8): رسالة المنع تمر عبر نقطة الاختناق الواحدة
        // (GateBlocked) بصيغتها الحالية — دون تغيير سلوكها.
        postPlayReply(VerifiedPlayResult.GateBlocked(explanationAr), userCommand)
        _state.update {
            it.copy(
                uiState = CommandsUiState.Idle,
                showPlayFeatureDialog = false,
                gameGateBlockedState = appLabel to explanationAr,
                lastSpokenReply = explanationAr
            )
        }
    }

    fun launchAppFromChat(packageName: String, label: String): Boolean {
        val knownFolder = _installedAppsByPackage.value[packageName]?.folder
        val gate = GameAccessGate.checkBeforeOpeningApp(
            context = appContext,
            packageName = packageName,
            label = label,
            knownFolder = knownFolder
        )
        if (!gate.allowed) {
            viewModelScope.launch {
                handleBlockedGameLaunch(
                    appLabel = gate.appLabel,
                    packageName = packageName,
                    explanationAr = gate.explanationAr
                )
            }
            return false
        }

        val launchIntent = AppOrganizer.createLaunchIntent(appContext, packageName)

        if (launchIntent == null) {
            viewModelScope.launch {
                val msg = "تعذر تشغيل «$label» مباشرة من الجهاز."
                chatHistoryRepository.addAgentMessage(msg, ChatMessageType.TEXT)
            }
            return false
        }

        return runCatching {
            appContext.startActivity(launchIntent)
        }.onSuccess {
            viewModelScope.launch {
                actionLogRepository.logAction(
                    title = "تشغيل «$label» من الدردشة",
                    details = "package=$packageName",
                    status = ActionStatus.SUCCESS,
                    actionType = "CHAT_LAUNCH_APP"
                )
                chatHistoryRepository.addAgentMessage("تم تشغيل «$label» الآن.", ChatMessageType.TEXT)
            }
        }.onFailure { err ->
            viewModelScope.launch {
                chatHistoryRepository.addAgentMessage(
                    "تعذر فتح «$label»: ${err.localizedMessage}",
                    ChatMessageType.TEXT
                )
            }
        }.isSuccess
    }

    fun toggleTaskCompleted(taskId: Long, completed: Boolean) {
        viewModelScope.launch {
            val task = chatHistoryRepository.getTaskById(taskId)
            if (task == null) {
                chatHistoryRepository.setTaskCompleted(taskId, completed)
                return@launch
            }
            val code = task.alarmRequestCode ?: alarmRequestCodeForRowId(taskId)
            val policy = com.example.executor.ScheduledTaskPolicy
            if (completed && policy.isRecurring(task.recurrencePattern)) {
                // 1.1.7: إكمال المتكرر يكمل وقوعه الحالي فقط
                // ويتقدّم للتالي ويجدوله — لا يقتل السلسلة صامتًا.
                // إيقاف السلسلة بالإيقاف المؤقت أو الإلغاء.
                val now = System.currentTimeMillis()
                val next = policy.advanceDueMillis(
                    task.recurrencePattern, task.hour, task.minute,
                    task.dueAtMillis ?: now, now
                )
                if (next != null) {
                    val advanced = task.copy(
                        dueAtMillis = next, isMissed = false, isCompleted = false
                    )
                    chatHistoryRepository.createTask(advanced)
                    if (!task.isPaused) rescheduleTaskAlarm(advanced)
                    chatHistoryRepository.addAgentMessage(
                        text = "أكملت وقوع «${task.title}» الحالي، " +
                            "${policy.recurrenceLabelAr(task.recurrencePattern)} " +
                            "و${policy.nextRunLabelAr(next, false, false, false, now)}. " +
                            "لإيقاف السلسلة أوقفها مؤقتًا أو ألغها من بطاقتها.",
                        type = ChatMessageType.TEXT
                    )
                    return@launch
                }
            }
            chatHistoryRepository.setTaskCompleted(taskId, completed)
            if (completed) {
                // 1.1.5 إصلاح: الإكمال كان يترك المنبه حيًا فينطلق
                // تذكير «مكتمل». يُلغى الآن فعليًا.
                commandExecutor.cancelScheduledReminder(code)
            } else if (!task.isPaused) {
                // 1.1.7: فك إكمال متكرر فات استحقاقه يتقدّم لوقوع
                // مستقبلي بدل بقائه ماضيًا بلا منبه.
                val now = System.currentTimeMillis()
                val due = task.dueAtMillis
                if (due != null && due <= now &&
                    policy.isRecurring(task.recurrencePattern)
                ) {
                    val next = policy.advanceDueMillis(
                        task.recurrencePattern, task.hour, task.minute, due, now
                    )
                    if (next != null) {
                        val advanced = task.copy(
                            dueAtMillis = next, isMissed = false,
                            isCompleted = false
                        )
                        chatHistoryRepository.createTask(advanced)
                        rescheduleTaskAlarm(advanced)
                        return@launch
                    }
                }
                rescheduleTaskAlarm(task)
            }
        }
    }

    /**
     * 1.1.10: حفظ مسودة جدولة البطاقة (أيام + ساعة) دفعة
     * واحدة — تعديل يدوي من علي فقط (إنشاء الموعد والتكرار
     * بالأمر يبقى قرار النموذج). تحديث صف واحد، إلغاء المنبه
     * القديم وجدولة الجديد مرة واحدة، رسالة محادثة واحدة
     * وسجل إجراء واحد مهما عدّلت من أيام. الحفظ بلا تغيير
     * فعلي صامت، والموقوف يبقى موقوفًا لا يُجدول ولا يُوقظ
     * حتى الاستئناف، والنقل لغدٍ/بقاء الفائت معلنان في
     * معاينة اللوحة قبل الحفظ وفي الرسالة بعده.
     */
    fun setTaskSchedule(
        taskId: Long,
        days: Set<Int>,
        hour: Int,
        minute: Int
    ) {
        viewModelScope.launch {
            val task = chatHistoryRepository.getTaskById(taskId) ?: return@launch
            if (task.isCompleted || task.isCancelled) return@launch
            if (task.dueAtMillis == null) return@launch
            val policy = com.example.executor.ScheduledTaskPolicy
            val newPattern = policy.patternForDays(days)
            val oldPattern = policy.canonicalRecurrence(
                task.recurrencePattern
            )
            val dueCal = java.util.Calendar.getInstance().apply {
                timeInMillis = task.dueAtMillis
            }
            val patternChanged = newPattern != oldPattern
            val timeChanged = hour != dueCal.get(
                java.util.Calendar.HOUR_OF_DAY
            ) || minute != dueCal.get(java.util.Calendar.MINUTE)
            if (!patternChanged && !timeChanged) return@launch
            val now = System.currentTimeMillis()
            val result = policy.scheduleEditDueMillis(
                oldPattern, newPattern, hour, minute,
                task.dueAtMillis, now
            ) ?: return@launch
            val updated = task.copy(
                recurrencePattern = newPattern,
                dueAtMillis = result.dueMillis,
                hour = hour,
                minute = minute,
                isMissed = result.keptMissed
            )
            chatHistoryRepository.createTask(updated)
            // إلغاء صريح للمنبه القديم بمعرّف الصف مرة واحدة
            // قبل جدولة الجديد — لا منبه يتيم على الجدولة السابقة.
            val code = task.alarmRequestCode ?: alarmRequestCodeForRowId(taskId)
            commandExecutor.cancelScheduledReminder(code)
            if (!task.isPaused && !result.keptMissed) {
                rescheduleTaskAlarm(updated)
            }
            val parts = mutableListOf<String>()
            if (patternChanged) {
                parts += when {
                    newPattern == null ->
                        "أوقفت تكرار «${task.title}» — " +
                            "يبقى وقوعه التالي تذكير مرة واحدة"
                    else -> "صار «${task.title}» " +
                        policy.recurrenceLabelAr(newPattern)
                }
            }
            if (timeChanged) {
                parts += "غيّرت ساعة «${task.title}» إلى " +
                    policy.timeLabelAr(result.dueMillis)
            }
            val whatAr = parts.joinToString("، و")
            val nextAr = when {
                result.keptMissed ->
                    "ووقوعه فائت أصلًا فبقي فائتًا معلنًا بلا " +
                        "موعد مخترع — ألغه واطلب تذكيرًا جديدًا " +
                        "إن أردته قادمًا."
                task.isPaused ->
                    "ووقوعه المحسوب " +
                        "${policy.dayLabelAr(result.dueMillis, now)} " +
                        "${policy.timeLabelAr(result.dueMillis)}، " +
                        "لكنه موقوف مؤقتًا فلن يُجدول ولا يعمل " +
                        "حتى تستأنفه من بطاقته."
                result.movedToTomorrow ->
                    "الساعة الجديدة فاتت اليوم فنقلته لغدًا " +
                        "بنفس الساعة — " +
                        "${policy.nextRunLabelAr(result.dueMillis, false, false, false, now)}."
                else ->
                    "و${policy.nextRunLabelAr(result.dueMillis, false, false, false, now)}."
            }
            actionLogRepository.logAction(
                title = "تعديل جدولة «${task.title}»",
                details = "$whatAr، $nextAr",
                status = ActionStatus.SUCCESS,
                actionType = "SCHEDULED_SCHEDULE_EDIT"
            )
            chatHistoryRepository.addAgentMessage(
                text = "$whatAr، $nextAr",
                type = ChatMessageType.TEXT
            )
        }
    }

    /** 1.1.5: إيقاف/استئناف بضغطة من بطاقة المهمة المجدولة. */
    fun toggleTaskPaused(taskId: Long, paused: Boolean) {
        viewModelScope.launch {
            val task = chatHistoryRepository.getTaskById(taskId) ?: return@launch
            chatHistoryRepository.setTaskPaused(taskId, paused)
            val code = task.alarmRequestCode ?: alarmRequestCodeForRowId(taskId)
            if (paused) {
                commandExecutor.cancelScheduledReminder(code)
                actionLogRepository.logAction(
                    title = "إيقاف مؤقت «${task.title}»",
                    details = "أُلغي منبه النظام؛ لن يعمل حتى تستأنفه من بطاقته.",
                    status = ActionStatus.UNDONE,
                    actionType = "SCHEDULED_PAUSE"
                )
            } else {
                when (com.example.executor.ScheduledTaskPolicy
                    .resumeDecision(task.dueAtMillis, System.currentTimeMillis())) {
                    com.example.executor.ScheduledTaskPolicy.ResumeDecision.RESCHEDULE ->
                        rescheduleTaskAlarm(task)
                    com.example.executor.ScheduledTaskPolicy.ResumeDecision.DEFERRED_MISSED -> {
                        // فات وقته أثناء الإيقاف: تأجيل معلَن لا صمت.
                        com.example.executor.ScheduledRunLogStore(appContext).record(
                            task.title,
                            com.example.executor.ScheduledRunOutcome.DEFERRED_MISSED
                        )
                        val policy = com.example.executor.ScheduledTaskPolicy
                        val now = System.currentTimeMillis()
                        val next = if (policy.isRecurring(task.recurrencePattern)) {
                            policy.advanceDueMillis(
                                task.recurrencePattern, task.hour, task.minute,
                                task.dueAtMillis ?: now, now
                            )
                        } else {
                            null
                        }
                        if (next != null) {
                            // 1.1.7: متكرر فات أثناء الإيقاف — إعلان
                            // مرة، تقدّم للوقوع التالي وجدولته.
                            val advanced = task.copy(
                                isPaused = false, isMissed = false,
                                dueAtMillis = next
                            )
                            chatHistoryRepository.createTask(advanced)
                            rescheduleTaskAlarm(advanced)
                            chatHistoryRepository.addAgentMessage(
                                text = "استأنفت «${task.title}» لكن وقوعه فات " +
                                    "أثناء الإيقاف، فسجّلته فائتًا وجدولت " +
                                    "التالي — " +
                                    "${policy.nextRunLabelAr(next, false, false, false, now)}.",
                                type = ChatMessageType.TEXT
                            )
                        } else {
                            chatHistoryRepository.createTask(
                                task.copy(isPaused = false, isMissed = true)
                            )
                            chatHistoryRepository.addAgentMessage(
                                text = "استأنفت «${task.title}» لكن وقته فات أثناء " +
                                    "الإيقاف، فسجّلته فائتًا متأخرًا بدل إطلاقه صامتًا.",
                                type = ChatMessageType.TEXT
                            )
                        }
                    }
                    com.example.executor.ScheduledTaskPolicy.ResumeDecision.NO_TIME -> Unit
                }
            }
        }
    }

    private fun rescheduleTaskAlarm(task: AgentTaskEntity) {
        val due = task.dueAtMillis ?: return
        if (due < System.currentTimeMillis()) return
        val code = task.alarmRequestCode ?: alarmRequestCodeForRowId(task.id)
        scheduleExactAlarmInternal(
            requestCode = code,
            dueAtMillis = due,
            title = "${AgentTaskType.entries.firstOrNull { it.name == task.taskType }?.titleAr ?: "تذكير"}: ${task.title}",
            message = task.title,
            taskId = task.id
        )
    }

    fun cancelTaskById(taskId: Long) {
        viewModelScope.launch {
            val task = chatHistoryRepository.getTaskById(taskId)
            // v1.0.27 (112/NB-5): when the stored alarmRequestCode is
            // null — the 75(b) store failed after a successful schedule
            // — the live alarm's real code is rowId.toInt()
            // (alarmRequestCodeForRowId, the same value the boot
            // fallback derives), so cancel with the derived code
            // instead of leaving a live orphan alarm. The null
            // semantics are unchanged: no task → no cancel attempt.
            val alarmStopped = task?.let {
                val code = it.alarmRequestCode ?: alarmRequestCodeForRowId(taskId)
                commandExecutor.cancelScheduledReminder(code)
            }
            chatHistoryRepository.cancelTask(taskId)
            if (task != null) {
                val detail = when (alarmStopped) {
                    true -> "تم إلغاء المهمة/التذكير وإيقاف المنبه المجدول فعلياً."
                    false -> "أُلغيت من القائمة، ولم يُعثر على منبه نظام نشط لإيقافه."
                    null -> "تم إلغاء المهمة/التذكير من بطاقة الدردشة."
                }
                actionLogRepository.logAction(
                    title = "إلغاء «${task.title}»",
                    details = detail,
                    status = if (alarmStopped == false) ActionStatus.UNVERIFIED else ActionStatus.UNDONE,
                    actionType = "CHAT_CANCEL_TASK"
                )
            }
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            conversationTurns.clear()
            // 1.0.84: سياق المتابعة من المحادثة الحالية فقط.
            followUpContext = null
            _state.update { it.copy(followUpNoticeAr = null) }
            chatHistoryRepository.clearChatHistory()
            // v1.0.27 fix round (F-QA4/117): «لهذه المحادثة» grants
            // end with the conversation — clearing the chat clears
            // them, so a fresh conversation asks again. «دائماً»
            // grants (persisted) survive; ONCE grants are never
            // stored. This is the app's only "new conversation"
            // action (single call site: CommandsScreen.kt:950).
            sensitiveActionGate.clearSessionGrants()
            _state.update { it.copy(lastSpokenReply = "", executionTruthReportAr = null, lastExecutionOutcome = null) }
        }
    }

    /**
     * v1.0.30 (D1 — hybrid): tool-first replan after a failed or
     * unverified step — ONE function call decided from the live screen
     * (numbered tree + text-first screenshot only when the tree cannot
     * disambiguate, D2), before falling back to the JSON replan.
     *
     * Returns the step plus the updated screenshot count, or null (with
     * the count unchanged except for a screenshot already sent) to fall
     * through to the JSON replan. The returned step is an ORDINARY
     * step: the loop top runs it through the same `validateStep` +
     * `authorizeStep` + `ScreenVerifier` as any planned step — the tool
     * loop adds no bypass path. Guard refusals (R1 injection, R2/R7
     * policy, stale-tree same-tap) return null, never a guessed step.
     * The label the model saw is filled in (`targetLabelAr`) so the
     * executor refuses the tap when the fresh tree no longer matches
     * (R3). Tool turns count against the 3-replan cap in the caller.
     */
    /**
     * v1.0.31 (P0-2): is the foreground a game? Any one leg suffices —
     * GameAccessGate (system CATEGORY_GAME / FLAG_IS_GAME is the
     * catcher; the keyword list misses games like Bounty Rush), or the
     * foreground tree has zero named nodes (a graphics surface cannot
     * ground a text decision), or the stored report for this package
     * already recorded an EMPTY_TREE screen. The label is best-effort
     * (PackageManager, blank when unknown) — the category leg does not
     * need it.
     */
    private fun isGameForeground(
        observation: com.example.service.GameScreenObservation,
        appReportText: String = ""
    ): Boolean {
        val pkg = observation.snapshot.packageName
        if (pkg.isBlank()) return false
        if (GameAccessGate.isGameApp(appContext, pkg, labelForPackage(pkg))) return true
        if (observation.indexedElements().isEmpty()) return true
        if (appReportText.contains("EMPTY_TREE")) return true
        return false
    }

    private fun labelForPackage(packageName: String): String {
        return runCatching {
            appContext.packageManager.getApplicationInfo(packageName, 0)
                .loadLabel(appContext.packageManager)?.toString().orEmpty()
        }.getOrDefault("")
    }

    /** قياس مرحلة خطوة واحدة: مدة فقط، بلا أي محتوى. */
    private fun recordStepPhase(
        phase: com.example.executor.StepPhase,
        startedElapsedMs: Long
    ) {
        stepTimingStore.record(
            phase,
            android.os.SystemClock.elapsedRealtime() - startedElapsedMs
        )
    }

    private suspend fun tryToolStepAfterFailure(
        goal: String,
        completedStepsAr: List<String>,
        failedStep: AgentPlanStep,
        failureReasonAr: String,
        appReportText: String,
        nextStepNumber: Int,
        screenshotsUsed: Int,
        onStatusUpdate: (suspend (String) -> Unit)? = null,
        // Slice 2: primary per-step decision (not only rescue).
        taskState: com.example.executor.TaskLoopState? = null,
        primaryDecision: Boolean = false,
        // 1.0.98: ملاحظة التحقق الطازجة تُعاد للقرار بدل التقاط
        // الشجرة من جديد (بشرط العمر وعدم فتح تطبيق — يُفحص عند
        // النداء). null = التقاط جديد كالسابق.
        preCapturedObservation:
            com.example.service.GameScreenObservation? = null,
        // 1.1.12: إعادة قرار بعد إبطال حارس الرصد الحديث —
        // الشاشة تغيرت، فالقرار الجديد من الشاشة الحية ولو
        // طابق الفعل المُبطل، وفشله توقف صادق لا رجوع لخطة.
        staleRedecision: Boolean = false
    ): Pair<AgentPlanStep?, Int> {
        // رجوع صامت للخطة كان يخفي عن علي لماذا توقف قرار الشاشة
        // الحية؛ في المسار الأساسي نُعلمه بالسبب قبل الرجوع.
        suspend fun notifyFallback(reasonAr: String) {
            if (staleRedecision) {
                onStatusUpdate?.invoke(
                    "تعذّرت إعادة القرار بعد تغيّر الشاشة ($reasonAr) — أتوقف بتقرير صادق."
                )
            } else if (primaryDecision) {
                onStatusUpdate?.invoke(
                    "تعذّر قرار الخطوة التالية من الشاشة الحية ($reasonAr) — أكمل بالخطة الأصلية."
                )
            }
        }
        val service = ScreenStateBridge.getService()
        if (service == null) {
            notifyFallback("خدمة إمكانية الوصول غير متصلة")
            return null to screenshotsUsed
        }
        val observeStartedMs = android.os.SystemClock.elapsedRealtime()
        val observation = preCapturedObservation
            ?: service.captureDetailedScreenForGame()
        if (preCapturedObservation == null) {
            recordStepPhase(
                com.example.executor.StepPhase.OBSERVE, observeStartedMs
            )
        }
        if (observation == null) {
            notifyFallback("تعذّرت قراءة الشاشة الحالية")
            return null to screenshotsUsed
        }
        val snapshot = observation.snapshot
        // v1.0.31 (P0-4): an observation from the agent's own package is
        // the overlay, not the app — treat it as an EMPTY foreground:
        // drop its text from the prompt and score it as an empty tree,
        // so the screenshot / honest-stop path fires instead of Gemini
        // reading the chat bar as "the screen".
        val isOwnOverlay = isOwnPackageObservation(snapshot.packageName, appContext.packageName)
        val effectiveObservation = if (isOwnOverlay) {
            observation.copy(
                snapshot = snapshot.copy(visibleTexts = emptyList(), clickableLabels = emptyList()),
                elements = emptyList()
            )
        } else {
            observation
        }
        // 1.0.81 تجهيز متوازٍ: اللقطة (إن لزمت) تُطلب فورًا
        // بالتوازي مع بناء ملخص الشاشة النصي بدل بعده —
        // أقرب زمنيًا للملاحظة نفسها وبلا تغيير سلوك.
        val isGameEarly = isGameForeground(effectiveObservation, appReportText)
        val statsEarly = buildScreenshotTreeStats(effectiveObservation, isGameEarly)
        val screenshotDeferred = if (
            shouldCaptureScreenshot(
                statsEarly, screenshotsUsed,
                lastStepFailedVerification = !primaryDecision
            )
        ) {
            kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.currentCoroutineContext()
            ).async { service.captureScreenshotForModel() }
        } else {
            null
        }
        val indexedText = effectiveObservation.toIndexedPromptText()
        val liveSummary = buildString {
            if (isOwnOverlay) {
                appendLine("الشاشة الحالية هي شاشة Agent ai نفسه — لا عناصر تطبيق آخر ظاهرة.")
            } else {
                // 1.1.14: بلا تكرار تسميات المرقّمة في الملخص.
                appendLine(
                    snapshot.toDecisionPromptText(
                        effectiveObservation.indexedElements()
                            .map { it.label }.toSet()
                    )
                )
            }
            if (taskState != null) appendLine(taskState.toPromptText())
            if (staleRedecision) {
                appendLine("أُبطل القرار السابق «${failedStep.titleAr}» قبل تنفيذه: $failureReasonAr")
                appendLine("قرّر الخطوة التالية الواحدة من الشاشة الحية كما هي الآن، أو finish_task إن تحقق الهدف.")
            } else if (primaryDecision) {
                appendLine("الخطوة السابقة: ${failedStep.titleAr} — $failureReasonAr")
                appendLine("قرّر الخطوة التالية الواحدة من الشاشة الحية، أو finish_task إن تحقق الهدف.")
            } else {
                appendLine("الخطوة الفاشلة: ${failedStep.titleAr} — السبب: $failureReasonAr")
            }
            append(indexedText)
        }
        // v1.0.31 (P0-2): the game flag is computed, not hardcoded —
        // GameAccessGate (CATEGORY_GAME is the catcher for games the
        // keyword list misses), or a tree with zero named nodes, or a
        // stored report that already recorded an EMPTY_TREE screen.
        val isGame = isGameEarly
        val stats = statsEarly
        var used = screenshotsUsed
        val screenshot = screenshotDeferred?.await()?.also { used++ }
        // v1.0.31 (P0-4): when the screenshot was taken because the tree
        // is empty or the foreground is a game, the pixels ARE the
        // screen — the model must not defer to the (empty) tree.
        val screenshotIsPrimary = screenshot != null &&
            (stats.isWebViewOrGame || (stats.clickableCount == 0 && stats.namedNodeCount == 0))
        val modelStartedMs = android.os.SystemClock.elapsedRealtime()
        val meta = try {
            geminiRepository.decideNextToolCallWithMeta(
                goal = goal,
                completedStepsAr = completedStepsAr,
                liveScreenSummary = liveSummary,
                appReportText = appReportText,
                screenshot = screenshot,
                screenshotIsPrimary = screenshotIsPrimary,
                onStatusUpdate = onStatusUpdate
            )
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            notifyFallback("انتهت مهلة رد النموذج")
            return null to used
        } catch (e: CancellationException) {
            // إلغاء علي ليس فشل قرار — لا يُبتلع ولا يكمل التنفيذ.
            throw e
        } catch (e: Exception) {
            notifyFallback(classifyModelError(e).category.titleAr)
            return null to used
        } finally {
            recordStepPhase(
                com.example.executor.StepPhase.MODEL, modelStartedMs
            )
        }
        recordModelRouteUsage(meta, if (primaryDecision) "قرار لكل خطوة" else "أداة بعد فشل خطوة")
        val call = meta.value
        if (call == null) {
            notifyFallback("لم يرد النموذج بقرار قابل للتنفيذ")
            return null to used
        }
        val screenTexts = effectiveObservation.snapshot.visibleTexts +
            effectiveObservation.snapshot.clickableLabels
        // 1.0.79: أدوات موصّلات مفعّلة تمر الحارس نفسه —
        // حقن على الشاشة يرفض نداءها، وسياسة الوكيل فوقها.
        val connectorDecls = geminiRepository.connectorDeclarations()
        val decision = validateToolCall(
            call, screenTexts,
            { text -> agentPolicy.findForbiddenCategory(text) != null },
            connectorDecls.map { it.declarationName }.toSet()
        )
        if (decision != ToolCallDecision.ALLOW) {
            // R1/R2/R7: refused or blocked — never execute; fall back
            // to the JSON replan, which re-decides from the same live
            // screen.
            notifyFallback("رفضت بوابة الأمان قرار النموذج")
            return null to used
        }
        // Slice 1: coordinate tools are refused in CODE unless a
        // screenshot was actually sent this turn AND the tree is
        // sparse/empty — on a labelled screen coordinates are
        // guessing and tap_element is the only honest path.
        if (call.name == "tap_at" || call.name == "drag_at") {
            val sparse = com.example.tools.isSparseTree(
                clickableCount = stats.clickableCount,
                namedNodeCount = stats.namedNodeCount,
                isGame = isGame
            )
            if (screenshot == null || !sparse) {
                notifyFallback("قرار إحداثيات بلا لقطة أو على شاشة موسومة")
                return null to used
            }
        }
        val step = toolCallToStep(call, nextStepNumber, connectorDecls)
            ?: return null to used
        if (!primaryDecision && !staleRedecision && com.example.executor.isSameFailedTap(step, failedStep)) return null to used
        val label = when (call.name) {
            "tap_element", "long_press_element", "input_text" -> {
                val index = call.args["element_index"]?.toIntOrNull()
                index?.let { observation.indexedElements().getOrNull(it)?.label.orEmpty() }.orEmpty()
            }
            else -> ""
        }
        // 1.1.12 ختم رصد القرار: حزمة الشاشة ونصوصها ووقت
        // رصدها — حارس الرصد الحديث يقارنها بالشاشة الحية
        // قبل التنفيذ. شاشة الوكيل نفسه (تراكب) بلا ختم حزمة،
        // فيحكم العمر وحده على قرار اللقطة.
        return step.copy(
            targetLabelAr = label,
            decisionPackage = if (isOwnOverlay) "" else snapshot.packageName,
            decisionTexts = if (isOwnOverlay) {
                emptyList()
            } else {
                (snapshot.visibleTexts + snapshot.clickableLabels)
                    .take(60)
            },
            decisionObservedAtMs = snapshot.capturedAt
        ) to used
    }

    /**
     * 1.1.6: عناوين ما لم يُنجز من خطوات الخطة الحية —
     * كل ما ليس ناجحًا موثّقًا (بما فيه الفاشل القابل
     * لإعادة محاولة بضغطة علي وحده).
     */
    private fun notDoneStepTitles(
        steps: List<AgentPlanStep>
    ): List<String> = steps
        .filter { it.status != StepStatus.COMPLETED }
        .map { "الخطوة ${it.stepNumber}: ${it.titleAr}" }

    /** 1.1.6: عناوين حساسة مؤكدة من لقطة النجاة. */
    private fun sensitiveConfirmedTitles(
        confirmedStepsAr: List<String>
    ): List<String> = confirmedStepsAr
        .filter { it.startsWith("حساسة مؤكدة: ") }
        .map { it.removePrefix("حساسة مؤكدة: ") }

    /**
     * 1.1.6: ذيل استرداد يُلحق بتقرير صدق منتهٍ بفشل —
     * ما لم يُنجز والخطوة التالية، بلا لمس تقرير النجاح.
     */
    private fun appendRecoveryTail(
        report: String?,
        steps: List<AgentPlanStep>,
        succeededCount: Int,
        unverifiedCount: Int,
        confirmedStepsAr: List<String>
    ): String? {
        if (report.isNullOrBlank()) return report
        val tail = com.example.executor.ExecutionRecoveryPolicy
            .recoveryTailAr(
                notDoneTitlesAr = notDoneStepTitles(steps),
                succeededCount = succeededCount,
                unverifiedCount = unverifiedCount,
                sensitiveConfirmedTitlesAr =
                    sensitiveConfirmedTitles(confirmedStepsAr)
            ) ?: return report
        return report + "\n\n" + tail
    }

    fun executePlanStepByStep(singleStepOnly: Boolean = false) {
        val currentState = _state.value.uiState
        if (currentState !is CommandsUiState.PlanActive) return
        if (_state.value.isExecuting) return

        pendingExecutionStopKind = null
        executionController.reset()
        // 1.0.56: معرّف تشغيل واحد لهذه الخطة — تُربط به سجلات
        // خطواتها في action_logs لقياس متوسط خطوات المهمة بصدق.
        val taskRunId = java.util.UUID.randomUUID().toString()
        // 1.0.57: رأس المهمة (الأمر + وقت البدء) لسجل «المهام»
        // المجمّع — كتابة IO محروسة، فشلها لا يوقف التنفيذ.
        val taskRunJob = viewModelScope.launch(Dispatchers.IO) {
            actionLogRepository.recordTaskRun(
                taskId = taskRunId,
                commandAr = currentState.plan.originalCommand,
                startedAtMs = System.currentTimeMillis()
            )
        }
        // Slice 3: foreground service + persisted task snapshot so
        // the task survives / is surfaced after process death.
        com.example.service.TaskExecutionService.start(
            appContext, "ينفّذ: ${currentState.plan.originalCommand}"
        )
        val survivalStartedAtMs = System.currentTimeMillis()
        val confirmedStepsAr = mutableListOf<String>()
        taskSurvivalStore.saveRunning(
            com.example.executor.InterruptedTask(
                commandAr = currentState.plan.originalCommand,
                stepNumber = 1,
                totalSteps = currentState.plan.steps.size.coerceAtLeast(1),
                startedAtMs = survivalStartedAtMs,
                updatedAtMs = survivalStartedAtMs,
                unconfirmedStepAr = currentState.plan.steps
                    .firstOrNull()?.titleAr.orEmpty()
            )
        )
        executionJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    isExecuting = true,
                    isPaused = false,
                    isHandedOver = false,
                    statusNoticeAr = "بدأت تنفيذ الخطة خطوة بخطوة...",
                    liveDoingNowAr = "أجهّز تنفيذ الخطوة الأولى من الخطة...",
                    liveNextStepAr = currentState.plan.steps.firstOrNull()?.titleAr ?: "",
                    liveWaitingForUserAr = "",
                    executionTruthReportAr = null,
                    lastExecutionOutcome = null
                )
            }
            val succeededList = mutableListOf<String>()
            val unverifiedList = mutableListOf<String>()
            val failedList = mutableListOf<String>()
            val rolledBackList = mutableListOf<String>()
            var consecutiveEmpty = 0
            val overlayWatcherJob = launch {
                while (isActive) {
                    val service = ScreenStateBridge.getService()
                    if (service != null) {
                        val fgPkg = generalGameEngine.resolveForegroundPackage(service)
                        if (ForegroundAppPolicy.shouldShowFloatingOverlay(fgPkg, appContext.packageName)) {
                            consecutiveEmpty = 0
                            floatingControlManager.show(
                                initialStatusAr = _state.value.statusNoticeAr.ifBlank { "ينفّذ خطوات الخطة" },
                                isPaused = executionController.isPaused.value,
                                callbacks = buildFloatingControlCallbacks()
                            )
                            floatingControlManager.setHostVisible(true)
                        } else {
                            consecutiveEmpty++
                            if (consecutiveEmpty >= 3 && !floatingControlManager.isMiniChatOpen()) {
                                floatingControlManager.setHostVisible(false)
                            }
                        }
                    } else {
                        if (!floatingControlManager.isMiniChatOpen()) {
                            floatingControlManager.setHostVisible(false)
                        }
                    }
                    delay(350L)
                }
            }

            // v1.0.29 compile fix: stepsExecuted is read in the finally
            // below, so it must live outside the try block.
            var stepsExecuted = 0
            // 1.1.6: مرجع خطوات الخطة لتصل إليه كتلتا الإلغاء/
            // العطل في تقرير الاسترداد (نفس القائمة الحية).
            var recoverySteps: List<AgentPlanStep> = currentState.plan.steps
            // 1.1.17: سبب نهاية المهمة المصنّف — أول سبب
            // طرفي يختم، وآخر فشل خطوة احتياط إن انتهت
            // الحلقة بفشل بلا سبب طرفي (إعادة تخطيط مستنفدة).
            // يُكتب على رأس المهمة في finally فئات فقط.
            var terminalFailure:
                com.example.executor.TaskFailure? = null
            var lastStepFailure:
                com.example.executor.TaskFailure? = null
            try {
                var plan = if (currentState.plan.isComplete && !singleStepOnly) {
                    currentState.plan.copy(
                        isComplete = false,
                        isCancelled = false,
                        steps = currentState.plan.steps.map {
                            it.copy(
                                status = StepStatus.PENDING,
                                verificationStatus = StepVerificationStatus.AWAITING_VERIFICATION,
                                verificationResultAr = null
                            )
                        }
                    )
                } else {
                    currentState.plan
                }
                val steps = plan.steps.toMutableList()
                recoverySteps = steps
                val installed = ensureInstalledAppsLoaded()

                // v1.0.29 (160): observe-decide-act — حلقة while على قائمة
                // خطوات قابلة للتمديد: الخطوة التالية المُعاد تخطيطها
                // تُدرج بعد الفاشلة وتُنفَّذ في دورها (بنفس البوابة
                // والتحقق كأي خطوة). السقوف: إعادة تخطيط واحدة لكل خطوة،
                // 3 لكل مهمة، وحد 10 خطوات منفَّذة هو الأعلى ولا يُتجاوز.
                var index = 0
                var replanCount = 0
                var replansForCurrentStep = 0
                // v1.0.30 (D2): screenshots sent in this task — cap 5
                // (ScreenshotPrep.MAX_SCREENSHOTS_PER_TASK).
                var screenshotsUsed = 0
                val replannedStepNumbers = mutableSetOf<Int>()
                // Slice 2: structured task state for per-step decisions.
                var taskState = com.example.executor.TaskLoopState(
                    goalAr = plan.originalCommand,
                    subgoalsAr = steps.map { it.titleAr }
                )
                // 1.1.11 حارس الانتهاء: مفاتيح مدمر/متكرر نُفّذ فعلًا.
                val executedRepeatableKeys = mutableListOf<String>()
                // 1.1.12 حارس الرصد الحديث: إبطالات هذه المهمة.
                var freshInvalidations = 0
                var currentAppReportText: String? = null
                var currentAppReportPackage: String? = null
                while (index < steps.size) {
                    // حد الخطوات الأعلى (10): توقف بتقرير صادق بدل الاستمرار.
                    if (stepsExecuted >= MAX_LOOP_STEPS) {
                        terminalFailure = com.example.executor.TaskFailure(
                            com.example.executor.TaskFailureReason.STEP_CEILING,
                            com.example.executor.TaskFailureStage.EXECUTION
                        )
                        failedList.add(
                            "بلغت المهمة حد الخطوات ($MAX_LOOP_STEPS) دون اكتمال — توقفت. قل لي كيف أكمل أو أعد الأمر بخطوات أصغر."
                        )
                        break
                    }
                    executionController.awaitIfPaused()
                    val step = steps[index]
                    if (step.status == StepStatus.COMPLETED || step.status == StepStatus.CANCELLED) {
                        if (step.status == StepStatus.COMPLETED) {
                            succeededList.add("الخطوة ${step.stepNumber}: ${step.titleAr}")
                        }
                        index++
                        continue
                    }

                    val upcomingStep = steps.drop(index + 1).firstOrNull()
                    val stepNotice = "الخطوة ${step.stepNumber}/${steps.size}: ${step.titleAr} " +
                        "(منفذة $stepsExecuted/$MAX_LOOP_STEPS)"
                    _state.update {
                        it.copy(
                            statusNoticeAr = stepNotice,
                            liveDoingNowAr = "أنفّذ الخطوة ${step.stepNumber}/${steps.size}: ${step.titleAr}",
                            liveNextStepAr = upcomingStep?.let { next ->
                                "الخطوة ${next.stepNumber}: ${next.titleAr}"
                            } ?: "التحقق النهائي وإصدار تقرير الصدق",
                            liveWaitingForUserAr = if (step.requiresApproval) {
                                "ستُطلب موافقتك قبل التنفيذ"
                            } else ""
                        )
                    }
                    floatingControlManager.updateStatus(stepNotice, executionController.isPaused.value)
                    // إشعار التنفيذ يعرض الخطوة الحالية (مخنوق المعدل).
                    com.example.service.TaskExecutionService.update(appContext, stepNotice)
                    // Slice 3: persist progress + optional narration.
                    taskSurvivalStore.saveRunning(
                        com.example.executor.InterruptedTask(
                            commandAr = plan.originalCommand,
                            stepNumber = step.stepNumber,
                            totalSteps = steps.size,
                            startedAtMs = survivalStartedAtMs,
                            updatedAtMs = System.currentTimeMillis(),
                            confirmedStepsAr = confirmedStepsAr.toList(),
                            unconfirmedStepAr = step.titleAr
                        )
                    )
                    // 1.0.66: ساعات الهدوء تكتم سرد الخطوات
                    // أثناء النافذة فقط — لا الموافقات الحساسة
                    // ولا إشعار التنفيذ ولا ردود أوامر علي.
                    if (com.example.executor.NarrationPolicy.shouldNarrate(
                            _state.value.narrationEnabled, lastNarrationAtMs,
                            System.currentTimeMillis()
                        ) && !com.example.quiet.QuietHoursPolicy
                            .shouldSuppress(
                                com.example.quiet.QuietEffect
                                    .STEP_NARRATION,
                                quietHoursStore.isActiveNow()
                            )
                    ) {
                        lastNarrationAtMs = System.currentTimeMillis()
                        voiceManager.speakArabic(stepNotice)
                    }

                    val stepPolicy = agentPolicy.validateStep(step)
                    if (!stepPolicy.allowed) {
                        terminalFailure = com.example.executor.TaskFailure(
                            com.example.executor.TaskFailureReason.POLICY_BLOCKED,
                            com.example.executor.TaskFailureStage.GATE
                        )
                        actionLogRepository.logAction(
                            title = "إيقاف خطوة مخالفة للسياسة: ${step.titleAr}",
                            details = stepPolicy.reasonAr,
                            status = ActionStatus.CANCELLED,
                            actionType = "POLICY_BLOCKED",
                            taskId = taskRunId
                        )
                        steps[index] = step.copy(
                            status = StepStatus.CANCELLED,
                            verificationStatus = StepVerificationStatus.VERIFICATION_FAILED,
                            verificationResultAr = stepPolicy.reasonAr
                        )
                        failedList.add("الخطوة ${step.stepNumber} (${step.titleAr}): ${stepPolicy.reasonAr}")
                        plan = plan.copy(steps = steps.toList(), isCancelled = true)
                        val report = appendRecoveryTail(
                            buildTruthReport(succeededList, unverifiedList, failedList, rolledBackList),
                            steps, succeededList.size, unverifiedList.size,
                            confirmedStepsAr
                        )
                        chatHistoryRepository.addAgentMessage(stepPolicy.reasonAr, ChatMessageType.ERROR)
                        if (!report.isNullOrBlank()) {
                            chatHistoryRepository.addAgentMessage(report, ChatMessageType.TEXT)
                            recordConversationTurn("تقرير تنفيذ: ${plan.originalCommand}", report)
                        }
                        _state.update {
                            it.copy(
                                uiState = CommandsUiState.PlanActive(plan),
                                isExecuting = false,
                                statusNoticeAr = "",
                                liveDoingNowAr = "",
                                liveNextStepAr = "",
                                liveWaitingForUserAr = "",
                                executionTruthReportAr = report,
                                lastExecutionOutcome =
                                    ExecutionOutcome.fromLists(
                                        succeededList, unverifiedList,
                                        failedList, rolledBackList
                                    )
                            )
                        }
                        speakIfEnabled(stepPolicy.reasonAr)
                        return@launch
                    }

                    // 1.1.11 حارس الانتهاء: تكرار مدمر مشابه بلا
                    // تصريح تعدد في الهدف يوقف ويسأل علي قبل
                    // أي موافقة أو تنفيذ — لا حذف متتابع أعمى.
                    val guardDecision = com.example.executor
                        .CompletionGuard.decide(
                            goalAr = plan.originalCommand,
                            executedRepeatableKeys = executedRepeatableKeys,
                            nextStep = step
                        )
                    if (!guardDecision.allowed) {
                        terminalFailure = com.example.executor.TaskFailure(
                            com.example.executor.TaskFailureReason.COMPLETION_GUARD,
                            com.example.executor.TaskFailureStage.GATE
                        )
                        steps[index] = step.copy(
                            status = StepStatus.CANCELLED,
                            verificationStatus =
                                StepVerificationStatus.VERIFICATION_FAILED,
                            verificationResultAr = guardDecision.reasonAr
                        )
                        failedList.add(
                            "الخطوة ${step.stepNumber} (${step.titleAr}): " +
                                guardDecision.reasonAr
                        )
                        plan = plan.copy(steps = steps.toList())
                        _state.update {
                            it.copy(uiState = CommandsUiState.PlanActive(plan))
                        }
                        break
                    }

                    var stepApprovalToken: com.example.policy.GateApprovalToken? = null
                    if (sensitiveActionGate.requiresApprovalForStep(step)) {
                        steps[index] = step.copy(status = StepStatus.AWAITING_APPROVAL)
                        plan = plan.copy(steps = steps.toList())
                        _state.update {
                            it.copy(
                                uiState = CommandsUiState.PlanActive(plan),
                                liveDoingNowAr = "بانتظار مراجعتك للخطوة الحساسة ${step.stepNumber}",
                                liveWaitingForUserAr = "موافقتك الصريحة على: ${step.titleAr}"
                            )
                        }

                        val approvalWaitStartedMs =
                            android.os.SystemClock.elapsedRealtime()
                        val gateResult = sensitiveActionGate.authorizeStep(
                            step = steps[index],
                            plan = plan,
                            nextStep = upcomingStep
                        )
                        recordStepPhase(
                            com.example.executor.StepPhase.WAIT,
                            approvalWaitStartedMs
                        )
                        if (!gateResult.approved) {
                            terminalFailure = com.example.executor.TaskFailure(
                                if (gateResult.timedOut) {
                                    com.example.executor.TaskFailureReason.APPROVAL_TIMEOUT
                                } else {
                                    com.example.executor.TaskFailureReason.APPROVAL_REJECTED
                                },
                                com.example.executor.TaskFailureStage.APPROVAL
                            )
                            val cancelReason = gateResult.reasonAr.ifBlank {
                                if (gateResult.timedOut) {
                                    "انتهت مهلة الموافقة (120 ثانية) على «${step.titleAr}» وأُلغي الإجراء احترازياً."
                                } else {
                                    "أُلغيت الخطوة الحساسة «${step.titleAr}» بناءً على قرارك."
                                }
                            }
                            steps[index] = step.copy(
                                status = StepStatus.CANCELLED,
                                verificationStatus = StepVerificationStatus.VERIFICATION_FAILED,
                                verificationResultAr = cancelReason
                            )
                            failedList.add("الخطوة ${step.stepNumber} (${step.titleAr}): $cancelReason")
                            plan = plan.copy(steps = steps.toList(), isCancelled = true)
                            val report = appendRecoveryTail(
                                buildTruthReport(succeededList, unverifiedList, failedList, rolledBackList),
                                steps, succeededList.size, unverifiedList.size,
                                confirmedStepsAr
                            )
                            chatHistoryRepository.addAgentMessage(cancelReason, ChatMessageType.TEXT)
                            if (!report.isNullOrBlank()) {
                                chatHistoryRepository.addAgentMessage(report, ChatMessageType.TEXT)
                                recordConversationTurn("تقرير تنفيذ: ${plan.originalCommand}", report)
                            }
                            _state.update {
                                it.copy(
                                    uiState = CommandsUiState.PlanActive(plan),
                                    isExecuting = false,
                                    statusNoticeAr = "",
                                    liveDoingNowAr = "",
                                    liveNextStepAr = "",
                                    liveWaitingForUserAr = "",
                                    executionTruthReportAr = report,
                                lastExecutionOutcome =
                                    ExecutionOutcome.fromLists(
                                        succeededList, unverifiedList,
                                        failedList, rolledBackList
                                    )
                                )
                            }
                            speakIfEnabled(cancelReason)
                            return@launch
                        }
                        stepApprovalToken = gateResult.approvalToken
                    }

                    executionController.awaitIfPaused()
                    steps[index] = steps[index].copy(
                        status = StepStatus.VERIFYING,
                        verificationStatus = StepVerificationStatus.AWAITING_VERIFICATION
                    )
                    plan = plan.copy(steps = steps.toList())
                    _state.update {
                        it.copy(
                            uiState = CommandsUiState.PlanActive(plan),
                            liveDoingNowAr = "أنفّذ وأتحقق من الخطوة ${step.stepNumber}: ${step.titleAr}",
                            liveWaitingForUserAr = ""
                        )
                    }

                    // 1.1.12 حارس رصد حديث: قبل أي لمس للشاشة
                    // (وبعد موافقة علي إن لزمت) تُرصد الشاشة
                    // الحية وتُقارن بختم رصد القرار. تغيّرت أو
                    // قدم الرصد = إبطال وإعادة رصد وقرار نموذج
                    // من الشاشة الحية، بسقف إبطالات ثم تقرير
                    // استرداد صادق — لا تنفيذ أعمى أبدًا. رصد
                    // الحارس نفسه خط أساس التحقق قبل/بعد، فلا
                    // التقاط إضافي في المسار الطبيعي.
                    var guardBeforeSnapshot: ScreenSnapshot? = null
                    var guardObservationKept:
                        com.example.service.GameScreenObservation? =
                        null
                    if (com.example.executor.FreshObservationGuard
                            .isGuarded(step.actionType.name)
                    ) {
                        val guardObservation = ScreenStateBridge
                            .getService()
                            ?.captureDetailedScreenForGame()
                        guardBeforeSnapshot = guardObservation?.snapshot
                        guardObservationKept = guardObservation
                        val freshVerdict = com.example.executor
                            .FreshObservationGuard.decide(
                                actionName = step.actionType.name,
                                stampPackage = step.decisionPackage,
                                stampTexts = step.decisionTexts,
                                stampObservedAtMs =
                                    step.decisionObservedAtMs,
                                nowMs = System.currentTimeMillis(),
                                currentAvailable =
                                    guardObservation != null,
                                currentPackage = guardObservation
                                    ?.snapshot?.packageName.orEmpty(),
                                currentTexts = guardObservation
                                    ?.snapshot?.let {
                                        it.visibleTexts +
                                            it.clickableLabels
                                    }.orEmpty(),
                                ownPackage = appContext.packageName
                            )
                        if (!freshVerdict.allowed) {
                            freshInvalidations++
                            val staleNotice =
                                "حارس الرصد الحديث: أبطلت قرار " +
                                    "«${step.titleAr}» قبل تنفيذه — " +
                                    freshVerdict.reasonAr
                            _state.update {
                                it.copy(
                                    statusNoticeAr = staleNotice,
                                    liveDoingNowAr = staleNotice
                                )
                            }
                            floatingControlManager.updateStatus(
                                staleNotice,
                                executionController.isPaused.value
                            )
                            actionLogRepository.logAction(
                                title = "إبطال قرار لشاشة تغيّرت: " +
                                    step.titleAr,
                                details = freshVerdict.reasonAr +
                                    " (إبطال $freshInvalidations/" +
                                    com.example.executor
                                        .FreshObservationGuard
                                        .MAX_INVALIDATIONS_PER_TASK + ")",
                                status = ActionStatus.CANCELLED,
                                actionType =
                                    "STALE_OBSERVATION_INVALIDATED",
                                taskId = taskRunId
                            )
                            if (freshInvalidations >
                                com.example.executor
                                    .FreshObservationGuard
                                    .MAX_INVALIDATIONS_PER_TASK
                            ) {
                                terminalFailure =
                                    com.example.executor.TaskFailure(
                                        com.example.executor
                                            .TaskFailureReason.STALE_SCREEN,
                                        com.example.executor
                                            .TaskFailureStage.OBSERVATION
                                    )
                                steps[index] = step.copy(
                                    status = StepStatus.CANCELLED,
                                    verificationStatus =
                                        StepVerificationStatus
                                            .VERIFICATION_FAILED,
                                    verificationResultAr =
                                        freshVerdict.reasonAr
                                )
                                failedList.add(
                                    "حارس الرصد الحديث: تجاوزت " +
                                        "إبطالات الشاشة المتغيرة سقفها " +
                                        "(${com.example.executor.FreshObservationGuard.MAX_INVALIDATIONS_PER_TASK}) " +
                                        "في هذه المهمة — توقفت " +
                                        "بتقرير صادق بدل إعادة قرار " +
                                        "لا نهائية. ثبّت الشاشة " +
                                        "المستهدفة ثم أعد الأمر."
                                )
                                plan = plan.copy(
                                    steps = steps.toList()
                                )
                                _state.update {
                                    it.copy(
                                        uiState = CommandsUiState
                                            .PlanActive(plan)
                                    )
                                }
                                break
                            }
                            val (redecided, usedAfterRedecision) =
                                tryToolStepAfterFailure(
                                    goal = plan.originalCommand,
                                    completedStepsAr = succeededList,
                                    failedStep = step,
                                    failureReasonAr =
                                        freshVerdict.reasonAr,
                                    appReportText =
                                        currentAppReportText.orEmpty(),
                                    nextStepNumber = step.stepNumber,
                                    screenshotsUsed = screenshotsUsed,
                                    onStatusUpdate = { statusMsg ->
                                        _state.update {
                                            it.copy(
                                                statusNoticeAr = statusMsg,
                                                liveDoingNowAr = statusMsg
                                            )
                                        }
                                    },
                                    taskState = taskState,
                                    primaryDecision = true,
                                    preCapturedObservation =
                                        guardObservation,
                                    staleRedecision = true
                                )
                            screenshotsUsed = usedAfterRedecision
                            if (redecided == null) {
                                terminalFailure =
                                    com.example.executor.TaskFailure(
                                        com.example.executor
                                            .TaskFailureReason.STALE_SCREEN,
                                        com.example.executor
                                            .TaskFailureStage.OBSERVATION
                                    )
                                steps[index] = step.copy(
                                    status = StepStatus.CANCELLED,
                                    verificationStatus =
                                        StepVerificationStatus
                                            .VERIFICATION_FAILED,
                                    verificationResultAr =
                                        freshVerdict.reasonAr
                                )
                                failedList.add(
                                    "الخطوة ${step.stepNumber} " +
                                        "(${step.titleAr}): " +
                                        freshVerdict.reasonAr +
                                        " وتعذّرت إعادة القرار من " +
                                        "الشاشة الحية — توقفت " +
                                        "بتقرير صادق بدل تنفيذ أعمى."
                                )
                                plan = plan.copy(
                                    steps = steps.toList()
                                )
                                _state.update {
                                    it.copy(
                                        uiState = CommandsUiState
                                            .PlanActive(plan)
                                    )
                                }
                                break
                            }
                            if (redecided.actionType ==
                                StepActionType.SPEAK_ANSWER
                            ) {
                                succeededList.add(
                                    "إنهاء بقرار من الشاشة الحية " +
                                        "بعد تغيّرها: " +
                                        redecided.titleAr
                                )
                                val kept = steps.take(index)
                                steps.clear(); steps.addAll(kept)
                                plan = plan.copy(
                                    steps = steps.toList(),
                                    isComplete = true
                                )
                                _state.update {
                                    it.copy(
                                        uiState = CommandsUiState
                                            .PlanActive(plan)
                                    )
                                }
                                break
                            }
                            // القرار الجديد يحل محل المُبطل ويمر
                            // بالبوابات كلها من جديد (سياسة،
                            // حارس انتهاء، موافقة، رصد حديث).
                            steps[index] = redecided.copy(
                                stepNumber = step.stepNumber,
                                status = StepStatus.PENDING,
                                verificationStatus =
                                    StepVerificationStatus
                                        .AWAITING_VERIFICATION,
                                verificationResultAr = null
                            )
                            plan = plan.copy(steps = steps.toList())
                            _state.update {
                                it.copy(
                                    uiState = CommandsUiState
                                        .PlanActive(plan)
                                )
                            }
                            continue
                        }
                    }

                    // v1.0.29 (arrow): السهم المرئي — يشير إلى هدف
                    // الخطوة قبل التنفيذ حتى يرى علي ما سيفعله
                    // الوكيل (400ms ليراه قبل أن يتحرك). غياب الهدف
                    // أو غياب إذن التراكب لا يوقف التنفيذ أبداً.
                    if (executionArrowPreferences.isEnabled()) {
                        val service = ScreenStateBridge.getService()
                        // v1.0.31 (A1): خطوة «index:N» تُحلّ من لقطة
                        // طازجة (القائمة المرقّمة التي رآها النموذج)،
                        // لا من تسمية — فـ findTargetBounds لا يعرف
                        // «index:». عند F9 يجب أن يستدعي مسار النقر
                        // بالإحداثيات pointExecutionArrowAt أولاً.
                        val coordParts = step.targetQueryOrText.split(",")
                            .map { it.trim().toIntOrNull() }
                        val targetRect = if (
                            (step.actionType == StepActionType.TAP_AT ||
                                step.actionType == StepActionType.DRAG_AT) &&
                            coordParts.size >= 2 && coordParts[0] != null && coordParts[1] != null
                        ) {
                            // Slice 1 / play-mode: arrow precedes the
                            // coordinate tap; flash/trace show the finger.
                            val dm = appContext.resources.displayMetrics
                            val cx = (dm.widthPixels * coordParts[0]!! / 100f).toInt()
                            val cy = (dm.heightPixels * coordParts[1]!! / 100f).toInt()
                            android.graphics.Rect(cx - 24, cy - 24, cx + 24, cy + 24)
                        } else if (step.targetQueryOrText.trim().lowercase().startsWith("index:")) {
                            // 1.1.14: رصد الحارس للتو — لا التقاط مكرر.
                            val observation = guardObservationKept
                                ?: service?.captureDetailedScreenForGame()
                            val bound = com.example.game.PlayModeGates.resolveIndexElement(
                                observation, step.targetQueryOrText
                            )
                            if (bound != null) {
                                val dm = appContext.resources.displayMetrics
                                val r = com.example.game.PlayModeGates.coordinateRectForTap(
                                    bound.centerXRatio, bound.centerYRatio,
                                    dm.widthPixels, dm.heightPixels, 48
                                )
                                android.graphics.Rect(r.left, r.top, r.right, r.bottom)
                            } else {
                                null
                            }
                        } else {
                            service?.findTargetBounds(step.targetQueryOrText)
                        }
                        floatingControlManager.pointExecutionArrowAt(
                            target = targetRect,
                            stepAr = "الخطوة ${step.stepNumber}: ${step.titleAr}"
                        )
                        // سهم مرئي بقرار علي — يُقاس انتظارًا ولا
                        // يُختصر صامتًا؛ رقمه يظهر في الاستهلاك.
                        val arrowWaitStartedMs =
                            android.os.SystemClock.elapsedRealtime()
                        delay(400L)
                        recordStepPhase(
                            com.example.executor.StepPhase.WAIT,
                            arrowWaitStartedMs
                        )
                        // Slice 1 / play-mode لعب-1: ring flash at the
                        // tap point / line along the drag, synced with
                        // the gesture that follows immediately.
                        if (step.actionType == StepActionType.TAP_AT &&
                            coordParts.size >= 2 && coordParts[0] != null && coordParts[1] != null
                        ) {
                            floatingControlManager.flashTapAt(
                                coordParts[0]!! / 100f, coordParts[1]!! / 100f
                            )
                        } else if (step.actionType == StepActionType.DRAG_AT &&
                            coordParts.size >= 4 && coordParts.all { it != null }
                        ) {
                            floatingControlManager.traceSwipe(
                                coordParts[0]!! / 100f, coordParts[1]!! / 100f,
                                coordParts[2]!! / 100f, coordParts[3]!! / 100f
                            )
                        } else if (step.actionType == StepActionType.SWIPE) {
                            val dir = step.targetQueryOrText.trim().lowercase()
                            val (sx, sy, ex, ey) = when (dir) {
                                "down", "أسفل", "اسفل", "تحت" ->
                                    floatArrayOf(0.5f, 0.28f, 0.5f, 0.78f)
                                "left", "يسار" -> floatArrayOf(0.78f, 0.5f, 0.28f, 0.5f)
                                "right", "يمين" -> floatArrayOf(0.28f, 0.5f, 0.78f, 0.5f)
                                else -> floatArrayOf(0.5f, 0.78f, 0.5f, 0.28f)
                            }
                            floatingControlManager.traceSwipe(sx, sy, ex, ey)
                        }
                    }

                    val observeBeforeStartedMs =
                        android.os.SystemClock.elapsedRealtime()
                    val beforeSnapshot = guardBeforeSnapshot
                        ?: ScreenStateBridge.getService()
                            ?.captureCurrentScreen()
                    // 1.1.14: عينة ملاحظة عند التقاط فعلي فقط —
                    // إعادة الاستخدام ليست ملاحظة بصفر مللي.
                    if (guardBeforeSnapshot == null) {
                        recordStepPhase(
                            com.example.executor.StepPhase.OBSERVE,
                            observeBeforeStartedMs
                        )
                    }
                    val executeStartedMs =
                        android.os.SystemClock.elapsedRealtime()
                    val outcome = commandExecutor.executeStep(
                        step = steps[index],
                        installedApps = installed,
                        approvalToken = stepApprovalToken,
                        taskId = taskRunId,
                        preSnapshot = beforeSnapshot
                    )
                    recordStepPhase(
                        com.example.executor.StepPhase.EXECUTE,
                        executeStartedMs
                    )
                    stepsExecuted++
                    if (outcome.failure != null) {
                        lastStepFailure = outcome.failure
                    }

                    val resolvedStepStatus = when {
                        outcome.success -> StepStatus.COMPLETED
                        outcome.unableToVerify -> StepStatus.UNVERIFIED
                        else -> StepStatus.FAILED
                    }
                    steps[index] = steps[index].copy(
                        status = resolvedStepStatus,
                        verificationStatus = outcome.verification.status,
                        verificationResultAr = "${outcome.messageAr}\nحالة التحقق: ${outcome.verification.status.labelAr} — ${outcome.verification.explanationAr}"
                    )
                    plan = plan.copy(
                        steps = steps.toList(),
                        isComplete = steps.all { it.status == StepStatus.COMPLETED }
                    )
                    _state.update { it.copy(uiState = CommandsUiState.PlanActive(plan)) }

                    // 1.0.90 استئناف آمن: المؤكد فقط ما نجح
                    // وتحقّق؛ غيره يبقى غير مؤكد في اللقطة حتى
                    // لا يُكرَّر حساس مؤكد ولا يُفترض معلّق.
                    if (outcome.success && outcome.verification.verified) {
                        val confirmedTitle = if (
                            step.requiresApproval || stepApprovalToken != null
                        ) {
                            "حساسة مؤكدة: ${step.titleAr}"
                        } else {
                            step.titleAr
                        }
                        if (confirmedTitle !in confirmedStepsAr) {
                            confirmedStepsAr.add(confirmedTitle)
                        }
                    }
                    taskSurvivalStore.saveRunning(
                        com.example.executor.InterruptedTask(
                            commandAr = plan.originalCommand,
                            stepNumber = step.stepNumber,
                            totalSteps = steps.size,
                            startedAtMs = survivalStartedAtMs,
                            updatedAtMs = System.currentTimeMillis(),
                            confirmedStepsAr = confirmedStepsAr.toList(),
                            unconfirmedStepAr = if (
                                outcome.success && outcome.verification.verified
                            ) {
                                steps.drop(index + 1).firstOrNull {
                                    it.status == StepStatus.PENDING
                                }?.titleAr.orEmpty()
                            } else {
                                step.titleAr
                            }
                        )
                    )
                    when {
                        outcome.success -> {
                            succeededList.add("الخطوة ${step.stepNumber} (${step.titleAr}): ${outcome.messageAr}")
                            speakIfEnabled(outcome.messageAr)
                        }
                        outcome.unableToVerify -> {
                            unverifiedList.add(
                                "الخطوة ${step.stepNumber} (${step.titleAr}): ${outcome.messageAr} — ${outcome.verification.explanationAr}"
                            )
                            speakIfEnabled(outcome.messageAr)
                        }
                        else -> {
                            failedList.add("الخطوة ${step.stepNumber} (${step.titleAr}): ${outcome.messageAr}")
                            speakIfEnabled(outcome.verification.explanationAr)
                        }
                    }
                    // Slice 2: deterministic before/after verification
                    // (no model call) + task-state memory across steps.
                    // 1.0.98: ملاحظة مفصلة واحدة للتحقق، تُسلَّم
                    // طازجة لقرار الخطوة التالية بدل التقاط ثانٍ.
                    val verifyStartedMs =
                        android.os.SystemClock.elapsedRealtime()
                    // 1.1.14: رصد المنفّذ لما بعد الخطوة نفسه.
                    val afterObservation = outcome.afterObservation
                        ?: ScreenStateBridge.getService()
                            ?.captureDetailedScreenForGame()
                    val afterSnapshot = afterObservation?.snapshot
                    val afterObservedAtMs =
                        android.os.SystemClock.elapsedRealtime()
                    val deterministic = com.example.executor.verifyDeterministically(
                        beforeSnapshot, afterSnapshot, step.expectedScreenHint
                    )
                    recordStepPhase(
                        com.example.executor.StepPhase.VERIFY,
                        verifyStartedMs
                    )
                    // الطزاجة تُفحص لحظة النداء لا لحظة الالتقاط:
                    // تقرير تطبيق أو نداء بطيء يجعلها قديمة فتُلتقط
                    // من جديد كالسابق.
                    val reusableObservationNow = {
                        afterObservation?.takeIf {
                            com.example.executor.StepTiming
                                .canReuseObservation(
                                    ageMs = android.os.SystemClock
                                        .elapsedRealtime() -
                                        afterObservedAtMs,
                                    openedApp = step.actionType ==
                                        StepActionType.OPEN_APP
                                )
                        }
                    }
                    if (outcome.success) {
                        taskState = taskState.recordCompleted(
                            "${step.titleAr} [تحقق حتمي: ${deterministic.explanationAr}]"
                        )
                        // 1.1.11: مدمر نُفّذ — سجّل مفتاحه واطلب
                        // من قرار النموذج التالي إعادة تحقق صريحة
                        // من تحقق الهدف الأصلي قبل أي مشابه.
                        // نجاح أو تعذّر تحقق: المدمر قد يكون
                        // وقع فعلًا في الحالتين، فيُسجَّل.
                        if (outcome.success || outcome.unableToVerify) {
                            com.example.executor.CompletionGuard
                                .similarityKey(step)?.let { key ->
                                executedRepeatableKeys += key
                                taskState = taskState.copy(
                                    pendingGoalRecheckAr = com.example
                                        .executor.CompletionGuard
                                        .goalRecheckPromptAr(
                                            plan.originalCommand,
                                            step.titleAr
                                        )
                                )
                                }
                        }
                        if (step.actionType == StepActionType.READ_SCREEN_AND_SUMMARIZE ||
                            step.actionType == StepActionType.CONNECTOR_TOOL
                        ) {
                            // نتيجة الموصّل تدخل ذاكرة المهمة
                            // موسومة بيانات غير موثوقة في نصها.
                            taskState = taskState.recordRead(outcome.messageAr)
                        }
                    }
                    if (outcome.rolledBack) {
                        rolledBackList.add("الخطوة ${step.stepNumber} (${step.titleAr}): تم التراجع التلقائي الآمن")
                    }

                    // v1.0.29 (160): observe-decide-act — لا كسر عند أول
                    // خطوة فاشلة/غير موثقة؛ بل إعادة التقاط حي + سؤال
                    // Gemini عن الخطوة التالية الواحدة من الشاشة الحية.
                    if (singleStepOnly) break
                    if (outcome.success && outcome.verification.verified) {
                        // نجاح فتح تطبيق: التطبيق المستهدف في المقدمة
                        // الآن — ابنِ/اجلب تقريره (مخزَّن = فوري، مفقود =
                        // زحف محدود) ليُستخدم في إعادة التخطيط.
                        if (step.actionType == StepActionType.OPEN_APP) {
                            val fgPkg = ScreenStateBridge.getService()?.let {
                                runCatching { it.getActivePackageName() }.getOrNull()
                            }.orEmpty()
                            if (fgPkg.isNotBlank() && fgPkg != appContext.packageName) {
                                currentAppReportPackage = fgPkg
                                _state.update {
                                    it.copy(statusNoticeAr = "أستكشف «${step.targetAppName.ifBlank { fgPkg }}» لأفهم شاشاته قبل المتابعة…")
                                }
                                currentAppReportText = runCatching {
                                    appReportStore?.getReport(
                                        fgPkg,
                                        step.targetAppName.ifBlank { fgPkg }
                                    )?.let { report ->
                                        appReportStore?.reportPromptText(
                                            report,
                                            step.targetAppName.ifBlank { fgPkg }
                                        )
                                    }
                                }.getOrNull()
                            }
                        }
                        replansForCurrentStep = 0
                        // Slice 2 PRIMARY PATH: observe -> decide one
                        // tool call from the live screen -> act -> verify.
                        // The pre-written plan is checklist/fallback only.
                        val remainingPending = steps.drop(index + 1)
                            .any { it.status == StepStatus.PENDING }
                        // بعد نتيجة موصّل يقرر النموذج الخطوة
                        // التالية ولو لم تبقَ خطوات مخططة، حتى
                        // يلخّص أو يكمل — بحدود الحلقة نفسها.
                        val canDecideNext = remainingPending ||
                            step.actionType == StepActionType.CONNECTOR_TOOL
                        if (canDecideNext && !taskState.budgetExhausted &&
                            com.example.executor.isScreenLoopAction(step.actionType.name)
                        ) {
                            val decisionNumber =
                                (steps.maxOfOrNull { it.stepNumber } ?: 0) + 1
                            val (decided, usedAfterDecision) = tryToolStepAfterFailure(
                                goal = plan.originalCommand,
                                completedStepsAr = succeededList,
                                failedStep = step,
                                failureReasonAr = "نجحت وتحققت حتميًا: ${deterministic.explanationAr}",
                                appReportText = currentAppReportText.orEmpty(),
                                nextStepNumber = decisionNumber,
                                screenshotsUsed = screenshotsUsed,
                                onStatusUpdate = { statusMsg ->
                                    _state.update {
                                        it.copy(statusNoticeAr = statusMsg, liveDoingNowAr = statusMsg)
                                    }
                                },
                                taskState = taskState,
                                primaryDecision = true,
                                preCapturedObservation =
                                    reusableObservationNow()
                            )
                            screenshotsUsed = usedAfterDecision
                            if (decided != null) {
                                val fp = com.example.executor.actionFingerprint(
                                    decided.actionType.name + ":" + decided.targetQueryOrText,
                                    afterSnapshot
                                )
                                if (decided.actionType == StepActionType.SPEAK_ANSWER) {
                                    // finish_task: goal reached per live screen.
                                    succeededList.add(
                                        "إنهاء بقرار من الشاشة الحية: ${decided.titleAr}"
                                    )
                                    val kept = steps.take(index + 1)
                                    steps.clear(); steps.addAll(kept)
                                    plan = plan.copy(steps = steps.toList(), isComplete = true)
                                    _state.update {
                                        it.copy(uiState = CommandsUiState.PlanActive(plan))
                                    }
                                    break
                                }
                                if (!taskState.isLooping(fp)) {
                                    taskState = taskState.recordDecision(fp)
                                    // Decided step replaces the blind
                                    // remainder; checklist lives in state.
                                    val kept = steps.take(index + 1)
                                    steps.clear(); steps.addAll(kept)
                                    steps.add(decided)
                                    plan = plan.copy(steps = steps.toList())
                                    _state.update {
                                        it.copy(uiState = CommandsUiState.PlanActive(plan))
                                    }
                                    index++
                                    continue
                                }
                                // 1.1.11 كشف حلقة: نفس الإجراء على
                                // نفس الشاشة بلا تغير يوقف بتقرير
                                // صادق ويسأل علي — لا رجوع لخطة
                                // قد تكرر الفعل نفسه ولا دوران.
                                terminalFailure =
                                    com.example.executor.TaskFailure(
                                        com.example.executor
                                            .TaskFailureReason.LOOP_DETECTED,
                                        com.example.executor
                                            .TaskFailureStage.DECISION
                                    )
                                failedList.add(
                                    "كشف حلقة: قرار الشاشة الحية كرر " +
                                        "نفس الإجراء «${decided.titleAr}» على " +
                                        "نفس الشاشة بلا تغير — توقفت " +
                                        "وسألتك بدل الدوران أو التكرار."
                                )
                                break
                            }
                            // No/refused decision: fallback = planned next
                            // (سبب الرجوع أُعلن داخل tryToolStepAfterFailure).
                        } else if (canDecideNext && taskState.budgetExhausted &&
                            com.example.executor.isScreenLoopAction(step.actionType.name)
                        ) {
                            _state.update {
                                it.copy(
                                    statusNoticeAr = "بلغت حد قرارات الشاشة الحية (${taskState.maxDecisions}) — أكمل بالخطة الأصلية.",
                                    liveDoingNowAr = "أكمل بالخطة الأصلية بعد بلوغ حد القرارات."
                                )
                            }
                        }
                        index++
                        continue
                    }
                    // فشل أو عدم توثيق: محاولة إعادة تخطيط واحدة لهذه
                    // الخطوة (وبحد 3 لكل مهمة) — وإلا توقف بتقرير صادق.
                    if (replansForCurrentStep >= 1 || replanCount >= MAX_REPLANS_PER_TASK) {
                        // تناقض بنيوي: خطوة مُعاد تخطيطها فشلت أيضاً —
                        // تقرير التطبيق لا يطابق الواقع؛ علّمه قديماً
                        // ليُعاد بناؤه عند الدخول التالي (§1.3).
                        if (step.stepNumber in replannedStepNumbers) {
                            currentAppReportPackage?.let { pkg ->
                                appReportStore?.markStale(pkg)
                                failedList.add(
                                    "رُصد تناقض بنيوي في «$pkg» (الشاشة الحية لا تطابق التقرير) — علّمت تقريره قديماً وسيُعاد بناؤه عند الدخول التالي."
                                )
                            }
                        }
                        break
                    }
                    // v1.0.30 (D1): tool-first — one function call from
                    // the live screen; on any refusal or null, fall
                    // through to the JSON replan below. A tool step
                    // counts against the 3-replan cap and, once
                    // executed, against the 10-step cap like any step.
                    val toolStepNumber = (steps.maxOfOrNull { it.stepNumber } ?: 0) + 1
                    val (toolStep, usedAfterTool) = tryToolStepAfterFailure(
                        goal = plan.originalCommand,
                        completedStepsAr = succeededList,
                        failedStep = step,
                        failureReasonAr = outcome.verification.explanationAr,
                        appReportText = currentAppReportText.orEmpty(),
                        nextStepNumber = toolStepNumber,
                        screenshotsUsed = screenshotsUsed,
                        onStatusUpdate = { statusMsg ->
                            _state.update { it.copy(statusNoticeAr = statusMsg, liveDoingNowAr = statusMsg) }
                        },
                        preCapturedObservation = reusableObservationNow()
                    )
                    screenshotsUsed = usedAfterTool
                    if (toolStep != null) {
                        replanCount++
                        replansForCurrentStep++
                        replannedStepNumbers += toolStepNumber
                        steps.add(index + 1, toolStep)
                        plan = plan.copy(steps = steps.toList())
                        _state.update { it.copy(uiState = CommandsUiState.PlanActive(plan)) }
                        index++
                        continue
                    }
                    // 1.0.98: لقطة التحقق نفسها إن بقيت طازجة،
                    // وإلا التقاط جديد — لا ملخص من شاشة قديمة.
                    val liveSnapshot = reusableObservationNow()?.snapshot
                        ?: ScreenStateBridge.getService()
                            ?.captureCurrentScreen()
                    val liveSummary = when {
                        liveSnapshot == null -> "تعذّر قراءة الشاشة الحالية."
                        // v1.0.31 (P0-4): an own-package tree is the
                        // overlay, not the app — never quote its labels.
                        isOwnPackageObservation(liveSnapshot.packageName, appContext.packageName) ->
                            "الشاشة الحالية هي شاشة Agent ai نفسه — لا عناصر تطبيق آخر ظاهرة."
                        else -> liveSnapshot.toCompactPromptText()
                    }
                    val replanModelStartedMs =
                        android.os.SystemClock.elapsedRealtime()
                    val replanMeta = try {
                        geminiRepository.replanNextStepWithMeta(
                            goal = plan.originalCommand,
                            completedStepsAr = succeededList,
                            failedStepAr = "الخطوة ${step.stepNumber} (${step.titleAr})",
                            failureReasonAr = outcome.verification.explanationAr,
                            liveScreenSummary = liveSummary,
                            appReportText = currentAppReportText.orEmpty(),
                            onStatusUpdate = { statusMsg ->
                                _state.update { it.copy(statusNoticeAr = statusMsg, liveDoingNowAr = statusMsg) }
                            }
                        )
                    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                        // 1.1.17: مهلة إعادة التخطيط سببها
                        // شبكة/مهلة لا فشل الخطوة الأصلي.
                        terminalFailure = com.example.executor.TaskFailure(
                            com.example.executor.TaskFailureReason.NETWORK_TIMEOUT,
                            com.example.executor.TaskFailureStage.DECISION
                        )
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        terminalFailure = com.example.executor
                            .TaskFailurePolicy.fromThrowable(e)
                        null
                    } finally {
                        recordStepPhase(
                            com.example.executor.StepPhase.MODEL,
                            replanModelStartedMs
                        )
                    }
                    if (replanMeta == null) {
                        failedList.add(
                            "الخطوة ${step.stepNumber} (${step.titleAr}): تعذّرت إعادة التخطيط (${outcome.verification.explanationAr}) — توقفت بتقرير صادق. تحقق من الاتصال ثم أعد إرسال الأمر."
                        )
                        break
                    }
                    recordModelRouteUsage(replanMeta, "إعادة تخطيط بعد فشل خطوة")
                    replanCount++
                    replansForCurrentStep++
                    val nextStep = replanMeta.value
                    if (nextStep == null) {
                        terminalFailure = com.example.executor.TaskFailure(
                            com.example.executor.TaskFailureReason.MODEL_NO_NEXT_STEP,
                            com.example.executor.TaskFailureStage.DECISION
                        )
                        failedList.add(
                            "الخطوة ${step.stepNumber} (${step.titleAr}): لم يقترح Gemini خطوة تالية من الشاشة الحية — توقفت بتقرير صادق."
                        )
                        break
                    }
                    // لا إعادة لنقرة فاشلة نفسها أبداً: نفس الإجراء ونفس
                    // الهدف = تكرار أعمى — توقف بدل النقر مرتين (160).
                    if (com.example.executor.isSameFailedTap(nextStep, step)) {
                        terminalFailure = com.example.executor.TaskFailure(
                            com.example.executor.TaskFailureReason.LOOP_DETECTED,
                            com.example.executor.TaskFailureStage.DECISION
                        )
                        failedList.add(
                            "الخطوة ${step.stepNumber} (${step.titleAr}): أعاد Gemini الخطوة الفاشلة نفسها — توقفت بدل تكرار نقرة فاشلة."
                        )
                        break
                    }
                    val newStepNumber = (steps.maxOfOrNull { it.stepNumber } ?: 0) + 1
                    val appended = nextStep.copy(
                        stepNumber = newStepNumber,
                        status = StepStatus.PENDING,
                        verificationStatus = StepVerificationStatus.AWAITING_VERIFICATION,
                        verificationResultAr = null,
                        // 1.1.12 ختم رصد إعادة التخطيط من الشاشة
                        // الحية نفسها التي قرأها النموذج.
                        decisionPackage = liveSnapshot?.packageName
                            ?.takeIf {
                                !isOwnPackageObservation(
                                    it, appContext.packageName
                                )
                            }.orEmpty(),
                        decisionTexts = liveSnapshot
                            ?.takeIf {
                                !isOwnPackageObservation(
                                    it.packageName, appContext.packageName
                                )
                            }
                            ?.let {
                                (it.visibleTexts + it.clickableLabels)
                                    .take(60)
                            }.orEmpty(),
                        decisionObservedAtMs =
                            liveSnapshot?.capturedAt ?: 0L
                    )
                    replannedStepNumbers += newStepNumber
                    steps.add(index + 1, appended)
                    plan = plan.copy(steps = steps.toList())
                    _state.update { it.copy(uiState = CommandsUiState.PlanActive(plan)) }
                    index++
                }

                val baseReport = buildTruthReport(succeededList, unverifiedList, failedList, rolledBackList)
                // 1.1.6: انتهاء بفشل/حد خطوات/إعادة تخطيط
                // مستنفدة لا يترك الباقي صامتًا — ما لم يُنجز
                // والخطوة التالية يلحقان التقرير.
                val report = if (failedList.isNotEmpty()) {
                    appendRecoveryTail(
                        baseReport, steps, succeededList.size,
                        unverifiedList.size, confirmedStepsAr
                    )
                } else {
                    baseReport
                }
                if (!report.isNullOrBlank()) {
                    chatHistoryRepository.addAgentMessage(report, ChatMessageType.TEXT)
                    recordConversationTurn("تقرير تنفيذ: ${plan.originalCommand}", report)
                }
                _state.update {
                    it.copy(
                        executionTruthReportAr = report,
                        lastExecutionOutcome = ExecutionOutcome.fromLists(
                            succeededList, unverifiedList,
                            failedList, rolledBackList
                        )
                    )
                }
            } catch (e: CancellationException) {
                // 1.1.6: إيقاف علي/إلغاؤه/أمر جديد قاطع لا
                // يختفي بصمت — تقرير استرداد بما أُنجز فعلًا
                // وما لم يُنجز والخطوة التالية. الإيقاف وحده
                // يُبقي الخطة قابلة لاستئناف الباقي فقط؛
                // الإلغاء الصريح لا يُحييها.
                val stopKind = pendingExecutionStopKind
                    ?: com.example.executor.ExecutionStopKind.USER_CANCELLED
                pendingExecutionStopKind = null
                terminalFailure = com.example.executor.TaskFailure(
                    if (stopKind ==
                        com.example.executor.ExecutionStopKind.USER_STOPPED
                    ) {
                        com.example.executor.TaskFailureReason.USER_STOPPED
                    } else {
                        com.example.executor.TaskFailureReason.USER_CANCELLED
                    },
                    com.example.executor.TaskFailureStage.USER
                )
                val recoveryReport =
                    com.example.executor.ExecutionRecoveryPolicy
                        .buildRecoveryReportAr(
                            kind = stopKind,
                            reasonAr = "",
                            succeededAr = succeededList,
                            unverifiedAr = unverifiedList,
                            failedAr = failedList,
                            notDoneTitlesAr =
                                notDoneStepTitles(recoverySteps),
                            sensitiveConfirmedTitlesAr =
                                sensitiveConfirmedTitles(confirmedStepsAr)
                        )
                withContext(NonCancellable) {
                    chatHistoryRepository.addAgentMessage(
                        recoveryReport, ChatMessageType.TEXT
                    )
                }
                if (stopKind ==
                    com.example.executor.ExecutionStopKind.USER_STOPPED
                ) {
                    val resumableSteps = recoverySteps.map { step ->
                        if (step.status == StepStatus.PENDING ||
                            step.status == StepStatus.RUNNING ||
                            step.status == StepStatus.VERIFYING ||
                            step.status == StepStatus.AWAITING_APPROVAL ||
                            step.status == StepStatus.CANCELLED
                        ) {
                            step.copy(status = StepStatus.PENDING)
                        } else {
                            step
                        }
                    }
                    _state.update {
                        it.copy(
                            uiState = CommandsUiState.PlanActive(
                                currentState.plan.copy(
                                    steps = resumableSteps,
                                    isComplete = false,
                                    isCancelled = false
                                )
                            ),
                            executionTruthReportAr = recoveryReport,
                            lastExecutionOutcome =
                                ExecutionOutcome.fromLists(
                                    succeededList, unverifiedList,
                                    failedList, rolledBackList
                                )
                        )
                    }
                }
                throw e
            } catch (e: Exception) {
                // 1.1.6: عطل وسط التنفيذ (شبكة/حصة/غير
                // متوقع) لا يمسح الخطة ولا يعيد الأمر كاملًا
                // إن أُنجز شيء — تقرير استرداد، خطة باقية
                // لاستئناف الباقي، وإعادة كاملة فقط إن لم
                // يُنجز ولم يُحاول شيء.
                val classification = classifyModelError(e)
                terminalFailure = com.example.executor
                    .TaskFailurePolicy.fromThrowable(e)
                val recoveryReport =
                    com.example.executor.ExecutionRecoveryPolicy
                        .buildRecoveryReportAr(
                            kind = com.example.executor
                                .ExecutionStopKind.UNEXPECTED_ERROR,
                            reasonAr = classification.explanationAr,
                            succeededAr = succeededList,
                            unverifiedAr = unverifiedList,
                            failedAr = failedList,
                            notDoneTitlesAr =
                                notDoneStepTitles(recoverySteps),
                            sensitiveConfirmedTitlesAr =
                                sensitiveConfirmedTitles(confirmedStepsAr)
                        )
                chatHistoryRepository.addAgentMessage(
                    recoveryReport, ChatMessageType.TEXT
                )
                val resumableSteps = recoverySteps.map { step ->
                    if (step.status == StepStatus.RUNNING ||
                        step.status == StepStatus.VERIFYING ||
                        step.status == StepStatus.AWAITING_APPROVAL
                    ) {
                        step.copy(status = StepStatus.PENDING)
                    } else {
                        step
                    }
                }
                _state.update {
                    it.copy(
                        uiState = CommandsUiState.PlanActive(
                            currentState.plan.copy(
                                steps = resumableSteps,
                                isComplete = false,
                                isCancelled = false
                            )
                        ),
                        executionTruthReportAr = recoveryReport,
                        lastExecutionOutcome =
                            ExecutionOutcome.fromLists(
                                succeededList, unverifiedList,
                                failedList, rolledBackList
                            )
                    )
                }
                val canRetryWhole = com.example.executor
                    .ExecutionRecoveryPolicy.canRetryWholeCommand(
                        succeededList.size, unverifiedList.size
                    )
                handleGeminiFailure(
                    contextTag = "Step execution",
                    e = e,
                    retryType = if (canRetryWhole) {
                        ErrorRetryType.COMMAND
                    } else {
                        ErrorRetryType.CONNECTION_CHECK
                    },
                    retryCommand = if (canRetryWhole) {
                        lastSubmittedCommand
                    } else {
                        null
                    },
                    keepCurrentPlan = true,
                    recoverySummaryAr = classification.explanationAr +
                        " " + com.example.executor
                        .ExecutionRecoveryPolicy.nextStepAr(
                            kind = com.example.executor
                                .ExecutionStopKind.UNEXPECTED_ERROR,
                            succeededCount = succeededList.size,
                            unverifiedCount = unverifiedList.size,
                            sensitiveConfirmedTitlesAr =
                                sensitiveConfirmedTitles(confirmedStepsAr),
                            hasRemainingSteps =
                                notDoneStepTitles(recoverySteps)
                                    .isNotEmpty()
                        )
                )
            } finally {
                // 1.1.17: ختم سبب الفشل/التوقف على رأس
                // المهمة — السبب الطرفي أولًا، وإلا آخر فشل
                // خطوة إن انتهت بفشل/غير موثق. نجاح نظيف
                // بلا ختم. كتابة IO محروسة لا تكسر شيئًا،
                // وفي الإلغاء تحتاج NonCancellable لتصل.
                val failureToRecord = terminalFailure
                    ?: lastStepFailure?.takeIf {
                        failedList.isNotEmpty() ||
                            unverifiedList.isNotEmpty()
                    }
                if (failureToRecord != null) {
                    withContext(
                        kotlinx.coroutines.NonCancellable +
                            Dispatchers.IO
                    ) {
                        // رأس المهمة يُكتب غير متزامن عند
                        // البدء؛ الختم قبله تحديث بلا صف.
                        taskRunJob.join()
                        actionLogRepository.recordTaskFailure(
                            taskId = taskRunId,
                            reasonName = failureToRecord.reason.name,
                            stageName = failureToRecord.stage.name
                        )
                    }
                }
                // Slice 3: task ended (done/failed/cancelled in-process)
                // — clear snapshot and drop the foreground service.
                taskSurvivalStore.clear()
                com.example.service.TaskExecutionService.stop(appContext)
                overlayWatcherJob.cancel()
                executionController.reset()
                // v1.0.29 (146): خزّن عدد الخطوات لنتيجة الطلب الوارد.
                lastPlanStepsExecuted = stepsExecuted
                // v1.0.29 (arrow): إخفاء السهم بانتهاء التنفيذ.
                floatingControlManager.hideExecutionArrow()
                floatingControlManager.hideTapTrace()
                if (!floatingControlManager.isMiniChatOpen()) {
                    floatingControlManager.dismiss()
                }
                _state.update {
                    it.copy(
                        isExecuting = false,
                        isPaused = false,
                        isHandedOver = false,
                        statusNoticeAr = "",
                        liveDoingNowAr = "",
                        liveNextStepAr = "",
                        liveWaitingForUserAr = ""
                    )
                }
            }
        }
    }

    /** Slice 3: toggle spoken step narration (persisted). */
    fun toggleNarration() {
        val next = !_state.value.narrationEnabled
        taskSurvivalStore.setNarrationEnabled(next)
        _state.update { it.copy(narrationEnabled = next) }
    }

    /**
     * 1.0.90: استئناف آمن باختيار علي فقط — أمر للنموذج يعيد
     * ملاحظة الشاشة الحالية ويكمل المتبقي دون تكرار المؤكد،
     * لا إعادة تنفيذ من البداية. اللقطة تبقى حتى يُقبل الأمر
     * فلو ماتت العملية أثناء التخطيط عادت البطاقة.
     */
    fun resumeInterruptedTask() {
        val interrupted = taskSurvivalStore.loadInterrupted() ?: return
        _state.update { it.copy(interruptedTaskAr = null) }
        viewModelScope.launch {
            actionLogRepository.logAction(
                title = "استئناف آمن لمهمة منقطعة: ${interrupted.commandAr}",
                details = interrupted.describeAr(),
                status = ActionStatus.PENDING_APPROVAL,
                actionType = "TASK_RESUME_REQUESTED"
            )
            executeCommandInternal(
                interrupted.resumeCommandAr(), addUserBubble = false
            )
            // تنفيذ جديد يكتب لقطته بنفسه؛ إن لم يبدأ تنفيذ
            // (الهدف متحقق/رفض) لا تبقَ بطاقة قديمة.
            if (!_state.value.isExecuting &&
                _state.value.uiState !is CommandsUiState.PlanActive
            ) {
                taskSurvivalStore.clear()
            }
        }
    }

    fun dismissInterruptedTask() {
        val interrupted = taskSurvivalStore.loadInterrupted()
        taskSurvivalStore.clear()
        _state.update { it.copy(interruptedTaskAr = null) }
        if (interrupted != null) {
            viewModelScope.launch {
                actionLogRepository.logAction(
                    title = "إلغاء مهمة منقطعة: ${interrupted.commandAr}",
                    details = interrupted.describeAr(),
                    status = ActionStatus.CANCELLED,
                    actionType = "TASK_INTERRUPTED_DISMISSED"
                )
                chatHistoryRepository.addAgentMessage(
                    "أُلغيت المهمة المنقطعة «${interrupted.commandAr}» وسُجّل الإلغاء. لم يُستأنف أي إجراء.",
                    ChatMessageType.TEXT
                )
            }
        }
    }

    fun togglePauseResume() {
        // 1.1.3: استئناف من حالة تسليم يجب أن يعيد الحبّة من فقاعة
        // «أنت تتحكم» لا أن يتركها معلّقة بينما الوكيل يعمل.
        val wasHandedOver = _state.value.isHandedOver
        val paused = executionController.togglePaused()
        val statusText = if (paused) {
            "متوقف مؤقتاً — اضغط «استئناف» للمتابعة أو «أكمل بنفسي»"
        } else {
            "استئناف العمل..."
        }
        _state.update { it.copy(isPaused = paused, isHandedOver = false, statusNoticeAr = statusText) }
        viewModelScope.launch {
            if (wasHandedOver && !paused) {
                floatingControlManager.resumeFromHandOver()
            } else {
                floatingControlManager.updateStatus(statusText, paused)
            }
        }
    }

    /**
     * «أكمل بنفسي»: يوقف الوكيل مؤقتاً ويسلّم التحكم للمستخدم مع طي الحبّة إلى فقاعة 56dp وزر «استئناف الوكيل».
     * لا يستدعي dismiss() أبداً — الإغلاق الكامل مخصص لزر «إيقاف» فقط.
     */
    fun handOverControlToUser() {
        executionController.setHandedOver(true)
        voiceManager.stopSpeaking()
        val statusText = "تم تسليم التحكم لك — اضغط «استئناف الوكيل» متى أردت المتابعة."
        _state.update {
            it.copy(
                isPaused = true,
                isHandedOver = true,
                statusNoticeAr = statusText,
                lastSpokenReply = statusText
            )
        }
        viewModelScope.launch {
            floatingControlManager.collapseToHandOverBubble()
            chatHistoryRepository.addAgentMessage(statusText, ChatMessageType.TEXT)
            actionLogRepository.logAction(
                title = "تسليم التحكم للمستخدم (أكمل بنفسي)",
                details = statusText,
                status = ActionStatus.SUCCESS,
                actionType = "USER_TAKEOVER"
            )
        }
    }

    fun resumeFromHandOver() {
        executionController.setHandedOver(false)
        val statusText = "تم استئناف عمل الوكيل..."
        _state.update {
            it.copy(
                isPaused = false,
                isHandedOver = false,
                statusNoticeAr = statusText
            )
        }
        viewModelScope.launch {
            floatingControlManager.resumeFromHandOver()
            actionLogRepository.logAction(
                title = "استئناف عمل الوكيل بعد تسليم التحكم",
                details = statusText,
                status = ActionStatus.SUCCESS,
                actionType = "AGENT_RESUME"
            )
        }
    }

    /**
     * v1.0.31 (A3): السهم إلى هدف توجيه شريط الدردشة المصغّر قبل
     * النقر — تسمية (findTargetBounds) أو إحداثيات (مستطيل حول
     * النقطة) أو بلا هدف (تسمية فقط). غياب الهدف أو إذن التراكب
     * لا يوقف التنفيذ أبداً.
     */
    private suspend fun pointArrowAtMiniChatTarget(
        directive: com.example.data.ai.GeminiRepository.MiniChatDirectiveResult
    ) {
        if (!executionArrowPreferences.isEnabled()) return
        val service = ScreenStateBridge.getService() ?: return
        val targetRect: android.graphics.Rect? = when {
            directive.targetText.isNotBlank() -> service.findTargetBounds(directive.targetText)
            directive.x in 0f..1f && directive.y in 0f..1f &&
                (directive.x != 0f || directive.y != 0f) -> {
                val dm = appContext.resources.displayMetrics
                val r = com.example.game.PlayModeGates.coordinateRectForTap(
                    directive.x, directive.y, dm.widthPixels, dm.heightPixels, 48
                )
                android.graphics.Rect(r.left, r.top, r.right, r.bottom)
            }
            else -> null
        }
        floatingControlManager.pointExecutionArrowAt(
            target = targetRect,
            stepAr = directive.targetText.ifBlank { "الهدف" }
        )
        delay(400L)
    }

    fun submitMiniChatCommand(rawCommand: String) {
        val command = rawCommand.trim()
        if (command.isEmpty()) return

        val wasGameplay = _state.value.isGameplayRunning || _state.value.isHandedOver
        val previousGoal = lastGameplayGoal
        // لعب-3: تسليم صوتي/نصي من الشريط المصغّر دون قتل الحلقة.
        if (wasGameplay) {
            when (com.example.game.PlayHandoverCommands.parse(command)) {
                com.example.game.PlayHandoverCommand.TAKE_OVER -> { handOverControlToUser(); return }
                com.example.game.PlayHandoverCommand.RESUME -> { resumeFromHandOver(); return }
                com.example.game.PlayHandoverCommand.STOP -> { stopCurrentTask(); return }
                null -> Unit
            }
        }

        // مقاطعة الخطة أو حلقة اللعب الجارية دون إغلاق الشريط/الحبّة العائمة
        activeTaskJob?.cancel()
        executionJob?.cancel()
        gameLoopJob?.cancel()
        executionController.reset()
        approvalDeferred?.complete(false)
        approvalDeferred = null
        voiceManager.stopSpeaking()

        activeTaskJob = viewModelScope.launch {
            floatingControlManager.show(
                initialStatusAr = "ينفّذ توجيه شريط الدردشة المصغّر…",
                isPaused = false,
                callbacks = buildFloatingControlCallbacks()
            )
            floatingControlManager.showMiniChat()

            _state.update {
                it.copy(
                    isBusyWorking = true,
                    isExecuting = false,
                    isGameplayRunning = false,
                    isPaused = false,
                    isHandedOver = false,
                    statusNoticeAr = "ينفّذ توجيه شريط الدردشة المصغّر…"
                )
            }
            chatHistoryRepository.addUserMessage(command)
            floatingControlManager.updateStatus("يفكر في توجيهك", isPaused = false)

            try {
                val miniPolicy = agentPolicy.evaluateCommand(command)
                if (!miniPolicy.allowed) {
                    val reply = miniPolicy.reasonAr.ifBlank {
                        UserMemoryRepository.formatPlainPolicyRejection(
                            actionType = "POLICY_BLOCKED_${miniPolicy.violationCategory?.name ?: "MINI_CHAT"}",
                            category = miniPolicy.violationCategory
                        )
                    }
                    recordConversationTurn(command, reply)
                    chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                    _state.update {
                        it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = reply)
                    }
                    speakIfEnabled(reply)
                    floatingControlManager.showMiniChatReply(reply)
                    return@launch
                }

                val service = ScreenStateBridge.getService()
                if (service == null) {
                    val noAccMsg = "خدمة إمكانية الوصول غير مفعلة"
                    actionLogRepository.logAction(
                        title = "تعذّر تنفيذ توجيه الدردشة",
                        details = noAccMsg,
                        status = ActionStatus.FAILED,
                        actionType = "MINI_CHAT_NO_ACCESSIBILITY"
                    )
                    recordConversationTurn(command, noAccMsg)
                    chatHistoryRepository.addAgentMessage(noAccMsg, ChatMessageType.ERROR)
                    _state.update {
                        it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = noAccMsg)
                    }
                    speakIfEnabled(noAccMsg)
                    floatingControlManager.showMiniChatReply(noAccMsg)
                    return@launch
                }

                val observation = ScreenStateBridge.setScreenReadActive(true).let {
                    try {
                        withContext(Dispatchers.Main) {
                            service.captureDetailedScreenForGame()
                        }
                    } finally {
                        ScreenStateBridge.setScreenReadActive(false)
                    }
                }
                if (observation == null) {
                    val emptyTreeMsg = "لا أرى أزرار اللعبة — صف لي مكان الزر"
                    val scrubbedCmd = com.example.security.SensitiveDataScrubber.scrub(command)
                    val detailsMsg = if (privacyPreferences.isPrivacyModeEnabled()) {
                        emptyTreeMsg
                    } else {
                        "$scrubbedCmd | $emptyTreeMsg"
                    }
                    actionLogRepository.logAction(
                        title = "شاشة غير مقروءة في شريط الدردشة",
                        details = detailsMsg,
                        status = ActionStatus.FAILED,
                        actionType = "MINI_CHAT_NEAR_EMPTY_TREE"
                    )
                    recordConversationTurn(command, emptyTreeMsg)
                    chatHistoryRepository.addAgentMessage(emptyTreeMsg, ChatMessageType.TEXT)
                    _state.update {
                        it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = emptyTreeMsg)
                    }
                    speakIfEnabled(emptyTreeMsg)
                    floatingControlManager.showMiniChatReply(emptyTreeMsg)
                    return@launch
                }

                // v1.0.31 (P0-3/P0-4/P0-5): after P0-1 the observation is
                // the GAME's tree, so isNearEmptyTree() now fires honestly
                // for games — and an own-package tree is the overlay, so
                // it counts as empty too. First attempt ONE screenshot
                // (shared 5-shot budget, per foreground-package session)
                // and let Gemini read the pixels; only when the capture
                // itself comes back null is the screen honestly blocked.
                val isOwnOverlayMiniChat =
                    isOwnPackageObservation(observation.snapshot.packageName, appContext.packageName)
                val emptyForeground = observation.isNearEmptyTree() || isOwnOverlayMiniChat
                var miniChatScreenshot: android.graphics.Bitmap? = null
                var miniChatShotAttempted = false
                if (emptyForeground) {
                    if (observation.snapshot.packageName != miniChatScreenshotPackage) {
                        miniChatScreenshotsUsed = 0
                        miniChatScreenshotPackage = observation.snapshot.packageName
                    }
                    val emptyStatsObservation = if (isOwnOverlayMiniChat) {
                        observation.copy(
                            snapshot = observation.snapshot.copy(
                                visibleTexts = emptyList(),
                                clickableLabels = emptyList()
                            ),
                            elements = emptyList()
                        )
                    } else {
                        observation
                    }
                    val miniStats = buildScreenshotTreeStats(
                        emptyStatsObservation,
                        isGameForeground(observation)
                    )
                    if (shouldCaptureScreenshot(miniStats, miniChatScreenshotsUsed, lastStepFailedVerification = false)) {
                        miniChatShotAttempted = true
                        miniChatScreenshot = withContext(Dispatchers.Main) {
                            service.captureScreenshotForModel()
                        }
                        if (miniChatScreenshot != null) miniChatScreenshotsUsed++
                    }
                    if (miniChatScreenshot == null && miniChatShotAttempted) {
                        // P0-5: the capture was attempted and nothing came
                        // back — blocked screen (FLAG_SECURE black frame
                        // or capture failure). Stop: no loop, no second
                        // take of a black frame.
                        val blockedMsg = blockedScreenMessage(
                            labelForPackage(observation.snapshot.packageName)
                        )
                        val scrubbedCmd = com.example.security.SensitiveDataScrubber.scrub(command)
                        val blockedDetails = if (privacyPreferences.isPrivacyModeEnabled()) {
                            blockedMsg
                        } else {
                            "$scrubbedCmd | $blockedMsg"
                        }
                        actionLogRepository.logAction(
                            title = "شاشة محجوبة في شريط الدردشة",
                            details = blockedDetails,
                            status = ActionStatus.FAILED,
                            actionType = "SCREEN_BLOCKED_SECURE"
                        )
                        recordConversationTurn(command, blockedMsg)
                        chatHistoryRepository.addAgentMessage(blockedMsg, ChatMessageType.TEXT)
                        _state.update {
                            it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = blockedMsg)
                        }
                        speakIfEnabled(blockedMsg)
                        floatingControlManager.showMiniChatReply(blockedMsg)
                        return@launch
                    }
                    if (miniChatScreenshot == null) {
                        // No capture attempted (budget spent) — the old
                        // honest line: the agent cannot see buttons.
                        val emptyTreeMsg = "لا أرى أزرار اللعبة — صف لي مكان الزر"
                        val scrubbedCmd = com.example.security.SensitiveDataScrubber.scrub(command)
                        val detailsMsg = if (privacyPreferences.isPrivacyModeEnabled()) {
                            emptyTreeMsg
                        } else {
                            "$scrubbedCmd | $emptyTreeMsg"
                        }
                        actionLogRepository.logAction(
                            title = "شاشة غير مقروءة في شريط الدردشة",
                            details = detailsMsg,
                            status = ActionStatus.FAILED,
                            actionType = "MINI_CHAT_NEAR_EMPTY_TREE"
                        )
                        recordConversationTurn(command, emptyTreeMsg)
                        chatHistoryRepository.addAgentMessage(emptyTreeMsg, ChatMessageType.TEXT)
                        _state.update {
                            it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = emptyTreeMsg)
                        }
                        speakIfEnabled(emptyTreeMsg)
                        floatingControlManager.showMiniChatReply(emptyTreeMsg)
                        return@launch
                    }
                }

                // P0-4: when the tree is the overlay, its labels never
                // reach the model — the screenshot IS the screen.
                val screenSummary = if (isOwnOverlayMiniChat) {
                    ""
                } else {
                    observation.toPromptSummary()
                }
                val meta = geminiRepository.analyzeMiniChatDirective(
                    userCommand = command,
                    screenSummary = AgentPromptRules.enrichGameContextSummary(
                        screenSummary,
                        // v1.0.31 (N9): تعليم الوضع الفرعي في كل دورة.
                        subModeInstruction = _state.value.playSubMode.promptInstructionAr
                    ),
                    history = ConversationMemory.formatHistory(conversationTurns),
                    wasGameplayRunning = wasGameplay,
                    screenshot = miniChatScreenshot
                )
                recordModelRouteUsage(meta, command)
                val directive = meta.value

                // v1.0.31 (N5): «مدرب» لا يتصرّف أبداً — يُجبر التوجيه
                // على عدم الفعل حتى لو طلبه النموذج؛ الرد (النصيحة)
                // يُنشر كالعادة أدناه.
                val effectiveDirective = if (_state.value.playSubMode == com.example.game.PlaySubMode.COACH) {
                    directive.copy(shouldAct = false)
                } else {
                    directive
                }
                if (effectiveDirective.shouldAct) {
                    // v1.0.31 (A3): السهم إلى الهدف قبل النقر.
                    pointArrowAtMiniChatTarget(effectiveDirective)
                    val gateOutcome = generalGameEngine.executeMiniChatDirectiveWithGate(
                        service = service,
                        directive = effectiveDirective,
                        observation = observation
                    )
                    if (!gateOutcome.executed) {
                        val targetLabel = directive.targetText.ifBlank { command.take(30) }
                        val failMsg = if (gateOutcome.blockedByGate) {
                            gateOutcome.gateReasonAr.ifBlank {
                                "تم إيقاف الإجراء «$targetLabel» بانتظار موافقة صريحة."
                            }
                        } else {
                            "تعذّر الضغط على «$targetLabel» — هل ترى الزر على الشاشة؟"
                        }
                        if (!gateOutcome.blockedByGate) {
                            val scrubbedCmd = com.example.security.SensitiveDataScrubber.scrub(command)
                            val detailsMsg = if (privacyPreferences.isPrivacyModeEnabled()) {
                                failMsg
                            } else {
                                "$scrubbedCmd | $failMsg"
                            }
                            actionLogRepository.logAction(
                                title = "تعذّر تنفيذ الضغط من الدردشة",
                                details = detailsMsg,
                                status = ActionStatus.FAILED,
                                actionType = "MINI_CHAT_ACTION_FAILED"
                            )
                        }
                        recordConversationTurn(command, failMsg)
                        chatHistoryRepository.addAgentMessage(
                            failMsg,
                            if (gateOutcome.blockedByGate) ChatMessageType.TEXT else ChatMessageType.ERROR
                        )
                        _state.update {
                            it.copy(
                                isBusyWorking = false,
                                statusNoticeAr = "",
                                lastSpokenReply = failMsg,
                                activeError = if (gateOutcome.blockedByGate) {
                                    null
                                } else {
                                    CompactErrorState(
                                        titleAr = "تعذّر الضغط على «$targetLabel»",
                                        summaryAr = failMsg,
                                        technicalDetails = "action=${directive.action}, target=$targetLabel",
                                        retryCommand = command,
                                        retryType = ErrorRetryType.MINI_CHAT
                                    )
                                }
                            )
                        }
                        speakIfEnabled(failMsg)
                        if (gateOutcome.blockedByGate) {
                            floatingControlManager.showMiniChatReply(failMsg)
                        } else {
                            floatingControlManager.showMiniChatReply(failMsg) {
                                submitMiniChatCommand(command)
                            }
                        }
                        return@launch
                    }
                }

                // v1.0.31 fix round (QA B2): the reply fallback MUST use
                // the EFFECTIVE gate — in COACH mode the raw shouldAct is
                // true while the gate executed nothing; using it here
                // published a false «تم تنفيذ توجيهك على الشاشة.».
                // replyOneLineAr is identical on both (the effective
                // directive is a copy differing only in shouldAct).
                val replyLine = resolveMiniChatReplyLine(
                    directive.replyOneLineAr,
                    effectiveDirective.shouldAct
                )
                val isParseFailure = isMiniChatParseFailure(effectiveDirective.shouldAct, replyLine)
                if (isParseFailure) {
                    val scrubbedCmd = com.example.security.SensitiveDataScrubber.scrub(command)
                    val detailsMsg = if (privacyPreferences.isPrivacyModeEnabled()) {
                        replyLine
                    } else {
                        "$scrubbedCmd | $replyLine"
                    }
                    actionLogRepository.logAction(
                        title = "تعذّر فهم توجيه الدردشة",
                        details = detailsMsg,
                        status = ActionStatus.FAILED,
                        actionType = "MINI_CHAT_NON_JSON_REPLY"
                    )
                }
                recordConversationTurn(command, replyLine)
                chatHistoryRepository.addAgentMessage(
                    replyLine,
                    if (isParseFailure) ChatMessageType.ERROR else ChatMessageType.TEXT
                )
                _state.update {
                    it.copy(isBusyWorking = false, statusNoticeAr = "", lastSpokenReply = replyLine)
                }
                speakIfEnabled(replyLine)
                if (isParseFailure) {
                    floatingControlManager.showMiniChatReply(replyLine) {
                        submitMiniChatCommand(command)
                    }
                } else {
                    floatingControlManager.showMiniChatReply(replyLine)
                }

                if (directive.shouldAct && directive.continuePlaying) {
                    startGameplayLoop(
                        goalText = command.ifBlank { previousGoal ?: "تابع اللعب على الشاشة الحالية" }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val shortErr = classifyModelError(e).category.titleAr
                floatingControlManager.showMiniChatReply("تعذر التنفيذ: $shortErr") {
                    submitMiniChatCommand(command)
                }
                handleGeminiFailure(
                    contextTag = "Mini chat command",
                    e = e,
                    retryType = ErrorRetryType.MINI_CHAT,
                    retryCommand = command
                )
            }
        }
    }

    fun toggleMiniChatMic() {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            viewModelScope.launch {
                floatingControlManager.showMiniChatReply("فعّل إذن الميكروفون من تبويب الإعدادات أولاً.")
            }
            return
        }
        val fallbackHandler: (ByteArray, String) -> Unit = { bytes, mime ->
            viewModelScope.launch {
                floatingControlManager.setMiniChatVoiceState(isListening = false)
                floatingControlManager.showMiniChatReply("جارٍ تحليل صوتك الاحتياطي...")
            }
            processRecordedAudio(bytes, mime, fromMiniChat = true)
        }
        if (voiceManager.isCurrentlyListening()) {
            voiceManager.stopListening(
                onAudioRecordedFallback = fallbackHandler,
                onError = { err ->
                    viewModelScope.launch {
                        floatingControlManager.setMiniChatVoiceState(isListening = false)
                        floatingControlManager.showMiniChatReply(err.take(80))
                    }
                }
            )
            viewModelScope.launch {
                floatingControlManager.setMiniChatVoiceState(isListening = false)
            }
            return
        }
        viewModelScope.launch {
            floatingControlManager.setMiniChatVoiceState(isListening = true)
        }
        voiceManager.startListening(
            onPartialResult = { partial ->
                viewModelScope.launch {
                    floatingControlManager.setMiniChatVoiceState(isListening = true, partialText = partial)
                }
            },
            onFinalTranscript = { transcript ->
                viewModelScope.launch {
                    floatingControlManager.setMiniChatVoiceState(isListening = false, partialText = transcript)
                }
                submitMiniChatCommand(transcript)
            },
            onAudioRecordedFallback = fallbackHandler,
            onError = { err ->
                viewModelScope.launch {
                    floatingControlManager.setMiniChatVoiceState(isListening = false)
                    floatingControlManager.showMiniChatReply(err.take(80))
                }
            }
        )
    }

    /**
     * زر الإيقاف الفوري أثناء أي مهمة: يلغي مهمة Gemini والتنفيذ الجاري وحلقة اللعب والنطق فوراً.
     */
    fun stopCurrentTask() {
        terminateRunningJobs(
            clearPlan = false,
            chatMessage = "تم إيقاف المهمة",
            logTitle = "إيقاف فوري للمهمة",
            logActionType = "INSTANT_STOP"
        )
    }

    /**
     * إلغاء المهمة الحالية من شاشة الدردشة وإغلاق أي خطة معلقة.
     */
    fun cancelCurrentTask() {
        terminateRunningJobs(
            clearPlan = true,
            chatMessage = "تم إلغاء المهمة الحالية.",
            logTitle = "إلغاء المهمة الحالية",
            logActionType = "CANCEL_CURRENT_TASK"
        )
    }

    private fun terminateRunningJobs(
        clearPlan: Boolean,
        chatMessage: String,
        logTitle: String,
        logActionType: String
    ) {
        // 1.1.6: الإيقاف يُبقي الخطة لاستئناف الباقي،
        // والإلغاء الصريح تقرير فقط بلا إحياء.
        pendingExecutionStopKind = if (clearPlan) {
            com.example.executor.ExecutionStopKind.USER_CANCELLED
        } else {
            com.example.executor.ExecutionStopKind.USER_STOPPED
        }
        activeTaskJob?.cancel()
        executionJob?.cancel()
        gameLoopJob?.cancel()
        geminiTimerJob?.cancel()
        activeTaskJob = null
        executionJob = null
        gameLoopJob = null
        geminiTimerJob = null

        executionController.reset()
        approvalDeferred?.complete(false)
        approvalDeferred = null

        voiceManager.stopSpeaking()
        clearCachedRecordedAudio()
        if (_state.value.isListening) {
            runCatching {
                voiceManager.stopListening(onAudioRecordedFallback = { _, _ -> }, onError = {})
            }
        }

        val current = _state.value.uiState
        val nextUiState = if (!clearPlan && current is CommandsUiState.PlanActive) {
            val updatedSteps = current.plan.steps.map {
                if (it.status == StepStatus.PENDING || it.status == StepStatus.RUNNING ||
                    it.status == StepStatus.VERIFYING || it.status == StepStatus.AWAITING_APPROVAL
                ) {
                    it.copy(status = StepStatus.CANCELLED)
                } else it
            }
            CommandsUiState.PlanActive(current.plan.copy(steps = updatedSteps, isCancelled = true))
        } else {
            CommandsUiState.Idle
        }

        _state.update {
            it.copy(
                uiState = nextUiState,
                isBusyWorking = false,
                isExecuting = false,
                isGameplayRunning = false,
                isPaused = false,
                isHandedOver = false,
                isListening = false,
                statusNoticeAr = "",
                liveDoingNowAr = "",
                liveNextStepAr = "",
                liveWaitingForUserAr = "",
                geminiElapsedSeconds = 0,
                pendingApprovalStep = null,
                pendingApprovalPlan = null,
                pendingApprovalNextStep = null,
                pendingApprovalLogId = null,
                pendingTaskCancelConfirmation = null,
                lastSpokenReply = chatMessage
            )
        }

        viewModelScope.launch {
            floatingControlManager.dismiss()
            recordConversationTurn("إيقاف المهمة", chatMessage)
            chatHistoryRepository.addAgentMessage(chatMessage, ChatMessageType.STOPPED)
            actionLogRepository.logAction(
                title = logTitle,
                details = chatMessage,
                status = ActionStatus.CANCELLED,
                actionType = logActionType
            )
        }
    }

    private suspend fun requestUserApprovalViaUi(request: SensitiveActionRequest): Boolean {
        val displayStep = request.step ?: AgentPlanStep(
            stepNumber = 1,
            titleAr = request.titleAr,
            descriptionAr = request.descriptionAr,
            actionType = request.actionType ?: StepActionType.TAP_ELEMENT,
            targetAppName = request.targetAppName,
            targetQueryOrText = request.targetText,
            requiresApproval = true,
            safetyReasonAr = request.safetyReasonAr
        )
        val pendingLogId = actionLogRepository.logAction(
            title = "طلب موافقة على إجراء حساس: ${request.titleAr}",
            details = "المصدر: ${request.source.titleAr} | السبب: ${request.safetyReasonAr.ifBlank { request.descriptionAr }}",
            status = ActionStatus.PENDING_APPROVAL,
            actionType = (request.actionType ?: StepActionType.TAP_ELEMENT).name
        )
        val deferred = CompletableDeferred<Boolean>()
        approvalDeferred = deferred
        _state.update {
            it.copy(
                pendingApprovalStep = displayStep,
                pendingApprovalPlan = request.plan,
                pendingApprovalNextStep = request.nextStep,
                pendingApprovalLogId = pendingLogId,
                // v1.0.27 (117): the gate offered graduated consent for
                // this step (low-risk class only).
                pendingApprovalGraduatedOptions = request.graduatedOptionsAllowed,
                pendingApprovalGraduatedScopeAr = request.graduatedScopeAr,
                statusNoticeAr = "بانتظار موافقتك: ${request.titleAr}"
            )
        }
        val approvalNotice = "بانتظار موافقتك: ${request.titleAr}"
        floatingControlManager.updateStatus(approvalNotice, executionController.isPaused.value)
        // Slice 0: ALWAYS show the floating approval card. It used to
        // be skipped for plan steps, so during execution inside another
        // app the request sat invisibly in the agent's own background
        // screen — the user saw a freeze, then a 120s timeout failure.
        // showApprovalPrompt no-ops safely when no overlay is up; the
        // in-app dialog remains as the fallback.
        floatingControlManager.showApprovalPrompt(
            titleAr = request.titleAr,
            detailsAr = request.descriptionAr
        )
        speakIfEnabled("إجراء حساس: ${request.titleAr}. وافق أو ألغِ.")

        var approved = false
        var completed = false
        return try {
            approved = deferred.await()
            completed = true
            // v1.0.27 (117): the dialog's chosen scope — read and reset
            // here, before any branch, so a stale scope can never leak
            // into a later approval.
            val scope = lastApprovalScope
            lastApprovalScope = ApprovalScope.ONCE
            if (approved) {
                if (scope != ApprovalScope.ONCE && request.graduatedOptionsAllowed) {
                    // A SESSION/ALWAYS decision records a standing grant
                    // for this exact action fingerprint — only when the
                    // gate offered graduated options for this step
                    // (low-risk class only; sensitive actions never
                    // reach the graduated buttons).
                    val fingerprint = sensitiveActionGate.graduationFingerprint(displayStep)
                    if (fingerprint != null &&
                        sensitiveActionGate.recordGraduatedApproval(fingerprint, scope)
                    ) {
                        val scopeAr = if (scope == ApprovalScope.SESSION) "لهذه المحادثة" else "سماح دائم"
                        actionLogRepository.logAction(
                            title = "منح موافقة $scopeAr على: ${request.titleAr}",
                            details = "النطاق: ${request.graduatedScopeAr}. لن يُسأل عن هذا النوع مجدداً ($scopeAr). يمكن إلغاؤه من «السماح الدائم» في الإعدادات أو زر التراجع هنا.",
                            status = ActionStatus.SUCCESS,
                            actionType = "GRADUATED_APPROVAL_GRANTED",
                            canUndo = true,
                            undoPayload = """{"type":"REVOKE_GRANT","fingerprint":"${escapeJsonString(fingerprint)}"}"""
                        )
                    }
                }
                actionLogRepository.updateStatus(pendingLogId, ActionStatus.SUCCESS)
                actionLogRepository.logAction(
                    title = "موافقة صريحة من المستخدم على: ${request.titleAr}",
                    details = "وافق المستخدم بعد مراجعة تفاصيل الإجراء (${request.source.titleAr}).",
                    status = ActionStatus.SUCCESS,
                    actionType = "USER_APPROVED_SENSITIVE"
                )
            } else {
                actionLogRepository.updateStatus(pendingLogId, ActionStatus.CANCELLED)
                actionLogRepository.logAction(
                    title = "رفض المستخدم تنفيذ: ${request.titleAr}",
                    details = "أُلغي الإجراء الحساس بناءً على قرار المستخدم الصريح (${request.source.titleAr}).",
                    status = ActionStatus.CANCELLED,
                    actionType = "USER_REJECTED_SENSITIVE"
                )
            }
            approved
        } finally {
            withContext(NonCancellable) {
                if (!completed) {
                    actionLogRepository.updateStatus(pendingLogId, ActionStatus.CANCELLED)
                    actionLogRepository.logAction(
                        title = "انتهاء مهلة أو إلغاء الموافقة: ${request.titleAr}",
                        details = "انتهت مهلة الموافقة (120 ثانية) أو أُلغي الانتظار احترازياً.",
                        status = ActionStatus.CANCELLED,
                        actionType = "APPROVAL_TIMEOUT"
                    )
                }
                approvalDeferred = null
                // v1.0.29 (136): the scope was reset only on the normal
                // path after await — on timeout/cancellation the finally
                // ran WITHOUT resetting it, so a stale SESSION/ALWAYS
                // scope leaked into the NEXT approval. Reset here too.
                lastApprovalScope = ApprovalScope.ONCE
                _state.update {
                    it.copy(
                        pendingApprovalStep = null,
                        pendingApprovalPlan = null,
                        pendingApprovalNextStep = null,
                        pendingApprovalLogId = null,
                        pendingApprovalGraduatedOptions = false,
                        pendingApprovalGraduatedScopeAr = ""
                    )
                }
                floatingControlManager.hideApprovalPrompt()
            }
        }
    }

    private fun buildFloatingControlCallbacks(): FloatingControlCallbacks {
        return object : FloatingControlCallbacks {
            override fun onStopImmediately() {
                stopCurrentTask()
            }

            override fun onTogglePause() {
                togglePauseResume()
            }

            override fun onTakeOverByUser() {
                handOverControlToUser()
            }

            override fun onResumeAgent() {
                resumeFromHandOver()
            }

            override fun onMiniChatSubmit(command: String) {
                submitMiniChatCommand(command)
            }

            override fun onMiniChatMicClick() {
                toggleMiniChatMic()
            }

            override fun onApproveSensitiveAction(approved: Boolean) {
                resolveApproval(approved)
            }

            override fun onPlaySubModeSelected(mode: com.example.game.PlaySubMode) {
                selectPlaySubMode(mode, announceInMiniChat = true)
            }
        }
    }

    fun resolveApproval(approved: Boolean) {
        resolveApproval(approved, ApprovalScope.ONCE)
    }

    // v1.0.27 (117): the dialog's three approve buttons call this with
    // the chosen scope; the scope is stashed before completing the
    // deferred because the gate's handler contract is Boolean-only —
    // requestUserApprovalViaUi reads it right after await() returns.
    // The floating-control and voice paths call the one-argument
    // overload above, which is always ONCE.
    fun resolveApproval(approved: Boolean, scope: ApprovalScope) {
        lastApprovalScope = scope
        approvalDeferred?.complete(approved)
    }

    /**
     * v1.0.27 fix round (NB-7/117): minimal JSON string escape for the
     * REVOKE_GRANT undo payload — a fingerprint comes from an app name,
     * which may contain `"` or `\`; interpolating it raw would produce
     * malformed JSON and the undo parse would fail. Escapes `"`, `\`
     * and the control characters; anything else passes through as-is.
     */
    private fun escapeJsonString(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                // v1.0.28 (130): these branches used to append a RAW
                // newline/CR/tab instead of the escape sequences — the
                // JSON was broken for any fingerprint containing one.
                // (Unreachable today: fingerprints are whitespace-
                // collapsed first. The \" and \\ branches were correct.)
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }

    fun cancelActivePlan() {
        cancelCurrentTask()
    }

    fun resetToIdle() {
        pendingExecutionStopKind =
            com.example.executor.ExecutionStopKind.USER_CANCELLED
        executionJob?.cancel()
        geminiTimerJob?.cancel()
        geminiTimerJob = null
        clearCachedRecordedAudio()
        executionController.reset()
        _state.update {
            it.copy(
                inputText = "",
                uiState = CommandsUiState.Idle,
                pendingApprovalStep = null,
                pendingApprovalPlan = null,
                pendingApprovalNextStep = null,
                isExecuting = false,
                isPaused = false,
                statusNoticeAr = "",
                liveDoingNowAr = "",
                liveNextStepAr = "",
                liveWaitingForUserAr = "",
                geminiElapsedSeconds = 0,
                executionTruthReportAr = null,
                    lastExecutionOutcome = null
            )
        }
    }

    fun reportMicPermissionDenied() {
        val msg = "إذن الميكروفون غير مفعل. يمكنك تفعيله من تبويب «الأذونات» أو كتابة أمرك نصياً."
        _state.update {
            it.copy(
                isListening = false,
                uiState = CommandsUiState.Idle,
                activeError = CompactErrorState(
                    titleAr = "إذن الميكروفون مطلوب",
                    summaryAr = msg,
                    technicalDetails = "",
                    retryType = ErrorRetryType.VOICE
                )
            )
        }
    }

    private fun speakIfEnabled(text: String) {
        if (_state.value.voiceConversationMode && text.isNotBlank()) {
            val tier = _state.value.networkTier
            // v1.0.31 (D6): فرع السفر حُذف — بقي سقف الشبكة الضعيفة وحده.
            val maxChars = if (tier == NetworkTier.WEAK_E_2G || tier == NetworkTier.OFFLINE) {
                VoiceAssistantManager.WEAK_NETWORK_SPEECH_MAX_CHARS
            } else {
                VoiceAssistantManager.DEFAULT_SPEECH_MAX_CHARS
            }
            voiceManager.speakArabic(text, maxChars = maxChars)
        }
    }

    private fun buildPlanChatSummary(plan: AgentPlan): String =
        CommandsTaskCoordinatorLogic.planChatSummary(plan)

    // v1.0.25 (item 75a — honest scheduling): returns (scheduled, exact).
    // The old Boolean hid the inexact fallback: the caller said "مجدول
    // بدقة" whenever scheduling returned true, even when the exact-alarm
    // permission was missing and setAndAllowWhileIdle was used instead.
    private fun scheduleExactAlarmInternal(
        requestCode: Int,
        dueAtMillis: Long,
        title: String,
        message: String,
        taskId: Long = -1L
    ): Pair<Boolean, Boolean> {
        return try {
            ReminderReceiver.ensureReminderChannel(appContext)
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val receiverIntent = Intent(appContext, ReminderReceiver::class.java).apply {
                putExtra(ReminderReceiver.EXTRA_TITLE, title)
                putExtra(ReminderReceiver.EXTRA_MESSAGE, message)
                putExtra(ReminderReceiver.EXTRA_NOTIFICATION_ID, requestCode)
                // 1.1.7: المستقبِل يقدّم المتكرر بعد الإطلاق.
                if (taskId > 0) putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                requestCode,
                receiverIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAtMillis, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAtMillis, pendingIntent)
            }
            true to canExact
        } catch (e: Exception) {
            Log.e(TAG, "Exact alarm scheduling failed", e)
            false to false
        }
    }

    private fun encodeTasksJson(tasks: List<AgentTaskEntity>): String {
        val arr = JSONArray()
        tasks.forEach { task ->
            arr.put(
                JSONObject().apply {
                    put("id", task.id)
                    put("title", task.title)
                    put("taskType", task.taskType)
                    put("dueAtMillis", task.dueAtMillis ?: -1L)
                    put("isCompleted", task.isCompleted)
                    put("isPaused", task.isPaused)
                    put("isMissed", task.isMissed)
                    put("recurrencePattern", task.recurrencePattern ?: "")
                }
            )
        }
        return arr.toString()
    }

    override fun onCleared() {
        super.onCleared()
        com.example.service.TaskExecutionService.onStopRequested = null
        sensitiveActionGate.setApprovalHandler(null)
        ScreenStateBridge.setTaskActive(false)
        clearCachedRecordedAudio()
        networkConnectivityMonitor.unregister()
        runCatching { appContext.unregisterReceiver(packageChangeReceiver) }
        voiceManager.release()
    }

    fun openMemoryHabitsDialog() = sideFeatures.openMemoryHabitsDialog()
    fun dismissMemoryHabitsDialog() = sideFeatures.dismissMemoryHabitsDialog()
    fun forgetMemoryFact(id: Long) = sideFeatures.forgetMemoryFact(id)
    fun clearAllUserMemory() = sideFeatures.clearAllUserMemory()
    fun clearAllHabits() = sideFeatures.clearAllHabits()
    fun setPredictiveLearningEnabled(enabled: Boolean) = sideFeatures.setPredictiveLearningEnabled(enabled)
    fun resetMorningRoutineApproval() = sideFeatures.resetMorningRoutineApproval()
    fun dismissPredictiveSuggestion() = sideFeatures.dismissPredictiveSuggestion()
    fun applyPredictiveSuggestion() = sideFeatures.applyPredictiveSuggestion()
    suspend fun refreshPredictiveSuggestion(nowMillis: Long = System.currentTimeMillis()) =
        sideFeatures.refreshPredictiveSuggestion(nowMillis)
    private suspend fun handleMorningRoutine(installedApps: List<InstalledAppInfo>, userCommand: String) =
        sideFeatures.handleMorningRoutine(installedApps, userCommand)
    fun approveMorningRoutine() = sideFeatures.approveMorningRoutine()
    fun dismissMorningRoutineApproval() = sideFeatures.dismissMorningRoutineApproval()
    internal suspend fun executeMorningRoutineSteps(
        installedApps: List<InstalledAppInfo>,
        userCommand: String = "الروتين الصباحي"
    ) = sideFeatures.executeMorningRoutineSteps(installedApps, userCommand)
    internal suspend fun handleSummarizeMyDay(
        installedApps: List<InstalledAppInfo>,
        userCommand: String = "لخّص يومي"
    ) = sideFeatures.handleSummarizeMyDay(installedApps, userCommand)
    fun selectAgentMode(mode: AgentMode) = sideFeatures.selectAgentMode(mode)
    internal suspend fun handleActivateAgentMode(
        route: ChatRouteIntent.ActivateAgentMode,
        installedApps: List<InstalledAppInfo>
    ) = sideFeatures.handleActivateAgentMode(route, installedApps)
    fun selectPlaySubMode(mode: com.example.game.PlaySubMode, announceInMiniChat: Boolean = false) =
        sideFeatures.selectPlaySubMode(mode, announceInMiniChat)

    companion object {
        internal const val MAX_ACTIVE_CONVERSATION_TURNS = 30
        internal const val KEEP_AFTER_TRUNCATION_TURNS = 20
        /** v1.0.29 (160): أقصى إعادة تخطيط حي لكل مهمة (واحدة لكل خطوة). */
        internal const val MAX_REPLANS_PER_TASK = 3
        // 1.1.11: سقف خطوات معلن — مصدره حارس الانتهاء.
        internal const val MAX_LOOP_STEPS =
            com.example.executor.CompletionGuard.MAX_TASK_STEPS
        /** 1.1.1: حدّ انتظار تحميل قائمة التطبيقات قبل أمر فتح. */
        internal const val INSTALLED_APPS_LOAD_TIMEOUT_MS = 10_000L

        // Slice 5: wording lives in CommandsReplies; these wrappers keep
        // the companion API (and its tests) unchanged.
        internal fun morningRoutineApprovalPrompt(): String = CommandsReplies.morningRoutineApprovalPrompt()
        internal fun storeAlreadyInstalledReply(appQuery: String): String = CommandsReplies.storeAlreadyInstalledReply(appQuery)
        internal fun storeSearchFailedReply(appQuery: String): String = CommandsReplies.storeSearchFailedReply(appQuery)
        internal fun storeResultsUnreadableReply(appQuery: String): String = CommandsReplies.storeResultsUnreadableReply(appQuery)
        internal fun storeResultsFoundReply(appQuery: String, listed: String): String = CommandsReplies.storeResultsFoundReply(appQuery, listed)
        internal fun resolveTimeoutSeconds(tier: NetworkTier): Int = CommandsReplies.resolveTimeoutSeconds(tier)
        internal fun buildTruthReport(
            succeeded: List<String>,
            unverified: List<String> = emptyList(),
            failed: List<String> = emptyList(),
            rolledBack: List<String> = emptyList()
        ): String? = CommandsReplies.buildTruthReport(succeeded, unverified, failed, rolledBack)
    }
}
