package com.example.ui.viewmodel

import android.content.Context
import com.example.data.ai.GeminiRepository
import com.example.executor.ChatRouteIntent
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.ChatMessageType
import com.example.data.local.UserMemoryRepository
import com.example.game.GameAccessGate
import com.example.game.PlaySubMode
import com.example.habits.HabitLearningEngine
import com.example.modes.AgentMode
import com.example.organizer.AppOrganizer
import com.example.organizer.InstalledAppInfo
import com.example.overlay.AgentFloatingControlManager
import com.example.policy.AgentPolicy
import com.example.security.MemoryAndHabitPreferences
import com.example.security.PrivacyPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.night.NightDates
import com.example.network.NetworkTier

/**
 * Slice 5: side domains (memory/habits, predictive suggestions, morning
 * routine, day summary, agent/play modes) extracted from
 * CommandsViewModel into a focused delegate. The ViewModel keeps thin
 * wrappers with the same public API; behavior is unchanged. State and
 * scope are the ViewModel's own, passed in — no second source of truth.
 */
internal class CommandsSideFeatures(
    private val state: MutableStateFlow<CommandsScreenState>,
    private val scope: CoroutineScope,
    private val appContext: Context,
    private val geminiRepository: GeminiRepository,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val actionLogRepository: ActionLogRepository,
    private val userMemoryRepository: UserMemoryRepository,
    private val memoryAndHabitPreferences: MemoryAndHabitPreferences,
    private val privacyPreferences: PrivacyPreferences,
    private val habitLearningEngine: HabitLearningEngine,
    private val agentPolicy: AgentPolicy,
    private val floatingControlManager: AgentFloatingControlManager,
    private val playSubModePreferences: com.example.game.PlaySubModePreferences,
    private val recordConversationTurn: (String, String) -> Unit,
    private val speakIfEnabled: (String) -> Unit,
    private val ensureInstalledAppsLoaded: suspend () -> List<InstalledAppInfo>,
    private val clearConversationTurns: () -> Unit,
    private val nightSummaryDao: com.example.data.local.NightSummaryDao,
    private val networkConnectivityMonitor: com.example.network.NetworkConnectivityMonitor,
    private val startGeminiProgressTimer: (String, String) -> Unit,
    private val stopGeminiProgressTimer: () -> Unit,
    private val recordModelRouteUsage: (com.example.data.ai.ModelResponseMetadata<*>, String) -> Unit
) {
    private val _state: MutableStateFlow<CommandsScreenState> get() = state

    // ==================== وظائف المرحلة 6 (الذاكرة، العادات، الروتين الصباحي، التلخيص اليومي، التنبؤ) ====================

    fun openMemoryHabitsDialog() {
        _state.update { it.copy(showMemoryHabitsDialog = true) }
    }

    fun dismissMemoryHabitsDialog() {
        _state.update { it.copy(showMemoryHabitsDialog = false) }
    }

    fun forgetMemoryFact(id: Long) {
        scope.launch {
            userMemoryRepository.forgetFact(id)
        }
    }

    fun clearAllUserMemory() {
        scope.launch {
            clearConversationTurns()
            userMemoryRepository.clearMemory()
            memoryAndHabitPreferences.setTurnsSinceLastSummary(0)
        }
    }

    fun clearAllHabits() {
        scope.launch {
            userMemoryRepository.clearHabits()
            memoryAndHabitPreferences.clearDismissedSuggestionKeys()
            _state.update { it.copy(activePredictiveSuggestion = null) }
        }
    }

    fun setPredictiveLearningEnabled(enabled: Boolean) {
        memoryAndHabitPreferences.setPredictiveLearningEnabled(enabled)
        _state.update {
            it.copy(
                predictiveLearningEnabled = enabled,
                activePredictiveSuggestion = if (!enabled) null else it.activePredictiveSuggestion
            )
        }
        if (enabled) {
            scope.launch { refreshPredictiveSuggestion() }
        }
    }

    fun resetMorningRoutineApproval() {
        memoryAndHabitPreferences.setMorningRoutineApproved(false)
        _state.update { it.copy(morningRoutineApproved = false) }
    }

    fun dismissPredictiveSuggestion() {
        val current = _state.value.activePredictiveSuggestion ?: return
        memoryAndHabitPreferences.addDismissedSuggestionKey(current.key)
        _state.update { it.copy(activePredictiveSuggestion = null) }
    }

    /**
     * التعلّم التنبؤي لا ينفّذ تلقائياً أبداً: عند ضغط المستخدم على زر التجهيز نضع الأمر المقترح في مربع الإدخال فقط ليراجعه ويرسله بنفسه.
     */
    fun applyPredictiveSuggestion() {
        val current = _state.value.activePredictiveSuggestion ?: return
        _state.update {
            it.copy(
                inputText = current.suggestedCommand,
                activePredictiveSuggestion = null
            )
        }
    }

    suspend fun refreshPredictiveSuggestion(nowMillis: Long = System.currentTimeMillis()) {
        if (privacyPreferences.isPrivacyModeEnabled() || !memoryAndHabitPreferences.isPredictiveLearningEnabled()) {
            _state.update { it.copy(activePredictiveSuggestion = null) }
            return
        }
        val localSuggestion = habitLearningEngine.detectLocalPredictiveSuggestion(nowMillis)
        if (localSuggestion == null) {
            _state.update { it.copy(activePredictiveSuggestion = null) }
            return
        }

        // v1.0.33 (§10.2): المصدر الوحيد لنص البطاقة هو القالب المحلي
        // (اسم العادة + عدد التكرار + الفترة) — كل كلمة فيه قابلة
        // للتتبع إلى سجل عادة مسجل. فرع تحسين Gemini محذوف: جمله
        // العامة عن «استراحة» لا علاقة لها بالأمر المقترح، والتركيب
        // من مصدرين هو التخربط نفسه.
        val finalSuggestion = localSuggestion

        _state.update { it.copy(activePredictiveSuggestion = finalSuggestion) }
    }

    suspend fun handleMorningRoutine(
        installedApps: List<InstalledAppInfo>,
        userCommand: String
    ) {
        if (!memoryAndHabitPreferences.isMorningRoutineApproved()) {
            val promptMsg = CommandsReplies.morningRoutineApprovalPrompt()
            recordConversationTurn(userCommand, promptMsg)
            chatHistoryRepository.addAgentMessage(promptMsg, ChatMessageType.TEXT)
            _state.update {
                it.copy(
                    uiState = CommandsUiState.Idle,
                    pendingMorningRoutineApproval = true,
                    lastSpokenReply = promptMsg
                )
            }
            speakIfEnabled(promptMsg)
            return
        }
        executeMorningRoutineSteps(installedApps, userCommand)
    }

    fun approveMorningRoutine() {
        memoryAndHabitPreferences.setMorningRoutineApproved(true)
        _state.update {
            it.copy(
                pendingMorningRoutineApproval = false,
                morningRoutineApproved = true
            )
        }
        scope.launch {
            actionLogRepository.logAction(
                title = "الموافقة الأولى على الروتين الصباحي",
                details = "اعتمد المستخدم اختصار الروتين الصباحي للتشغيل بأمر واحد مستقبلاً.",
                status = ActionStatus.SUCCESS,
                actionType = "MORNING_ROUTINE_APPROVED"
            )
            val installed = ensureInstalledAppsLoaded()
            executeMorningRoutineSteps(installed, "الروتين الصباحي")
        }
    }

    fun dismissMorningRoutineApproval() {
        _state.update { it.copy(pendingMorningRoutineApproval = false) }
        scope.launch {
            val msg = "تم إلغاء تفعيل الروتين الصباحي بناءً على طلبك."
            chatHistoryRepository.addAgentMessage(msg, ChatMessageType.TEXT)
            _state.update { it.copy(lastSpokenReply = msg) }
        }
    }

    suspend fun executeMorningRoutineSteps(
        installedApps: List<InstalledAppInfo>,
        userCommand: String = "الروتين الصباحي"
    ) {
        habitLearningEngine.syncHabits(installedApps)
        val activeTasks = chatHistoryRepository.getActiveTasks()
        val pendingTasks = activeTasks.filter { !it.isCompleted && !it.isCancelled }
        val habits = userMemoryRepository.getTopHabits()
        val favoriteMorningApp = HabitLearningEngine.selectMorningFavoriteApp(habits, installedApps)

        var openedAppNote = ""
        if (favoriteMorningApp != null && agentPolicy.evaluateCommand("افتح ${favoriteMorningApp.label}").allowed) {
            val morningGate = GameAccessGate.checkBeforeOpeningApp(
                context = appContext,
                packageName = favoriteMorningApp.packageName,
                label = favoriteMorningApp.label,
                knownFolder = favoriteMorningApp.folder
            )
            if (!morningGate.allowed) {
                openedAppNote = "• تم تجاوز فتح «${favoriteMorningApp.label}» لأن خدمة إمكانية الوصول غير مفعّلة للألعاب."
            } else {
                val launchIntent = AppOrganizer.createLaunchIntent(appContext, favoriteMorningApp.packageName)
                if (launchIntent != null) {
                    val started = runCatching { appContext.startActivity(launchIntent) }.isSuccess
                    if (started) {
                        openedAppNote = "• تم فتح تطبيقك الصباحي المعتاد: «${favoriteMorningApp.label}»."
                    }
                }
            }
        }

        val summary = buildString {
            appendLine("☀️ تم تنفيذ «الروتين الصباحي»:")
            // v1.0.22 (N2): ملخص مجهز ليلاً لهذا اليوم — يُعرض كما هو دون
            // إعادة حساب؛ إن لم يوجد (أو كان ليوم آخر) تُستخدم القائمة الحية.
            val preparedSummary = runCatching { nightSummaryDao.getLatest() }.getOrNull()
                ?.takeIf { NightDates.isSameLocalDay(it.targetDateMillis, System.currentTimeMillis()) }
            if (preparedSummary != null) {
                appendLine(preparedSummary.summaryText)
                val preparedTime = SimpleDateFormat("HH:mm", Locale("ar"))
                    .format(Date(preparedSummary.preparedAtMillis))
                appendLine("• (مُجهز ليلاً $preparedTime — أي مهمة أُضيفت بعده تظهر في قائمتك الحية.)")
            } else if (pendingTasks.isEmpty()) {
                appendLine("• لا توجد مهام أو منبهات معلّقة حالياً.")
            } else {
                appendLine("• لديك ${pendingTasks.size} مهام/تذكيرات نشطة: ${pendingTasks.take(4).joinToString("، ") { it.title }}.")
            }
            if (openedAppNote.isNotBlank()) {
                appendLine(openedAppNote)
            } else {
                appendLine("• يمكنك قول «ذكّرني بـ...» أو «لخّص يومي» لمتابعة يومك.")
            }
        }.trim()

        val cal = Calendar.getInstance()
        userMemoryRepository.recordHabit(
            actionName = "الروتين الصباحي",
            hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
            dayOfWeek = HabitLearningEngine.calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
        )
        actionLogRepository.logAction(
            title = "تنفيذ الروتين الصباحي",
            details = summary,
            status = ActionStatus.SUCCESS,
            actionType = "MORNING_ROUTINE"
        )
        recordConversationTurn(userCommand, summary)
        chatHistoryRepository.addAgentMessage(summary, ChatMessageType.TEXT)
        _state.update { it.copy(uiState = CommandsUiState.Idle, lastSpokenReply = summary) }
        speakIfEnabled(summary)
    }

    suspend fun handleSummarizeMyDay(
        installedApps: List<InstalledAppInfo>,
        userCommand: String = "لخّص يومي"
    ) {
        habitLearningEngine.syncHabits(installedApps)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfDayMillis = cal.timeInMillis
        val todayLogs = actionLogRepository.getLogsSince(startOfDayMillis)
        val tasks = chatHistoryRepository.getActiveTasks()
        val habits = userMemoryRepository.getTopHabits()
        val digest = HabitLearningEngine.buildDaySummaryDigest(todayLogs, tasks, habits)

        val isPrivacy = privacyPreferences.isPrivacyModeEnabled()
        val isOffline = networkConnectivityMonitor.refreshNow() == NetworkTier.OFFLINE
        val finalReply = if (isPrivacy || isOffline) {
            val label = if (isPrivacy) "📋 ملخص يومك المحلي (وضع الخصوصية مفعّل):" else "📋 ملخص يومك المحلي (دون اتصال بالشبكة):"
            "$label\n$digest"
        } else {
            runCatching {
                startGeminiProgressTimer("ألخّص إنجازات يومك ومهامك...", "عرض ملخص اليوم في المحادثة",
                )
                val meta = geminiRepository.summarizeDayWithLite(digest)
                recordModelRouteUsage(meta, userCommand)
                meta.value
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "📋 ملخص يومك:\n$digest"
        }
        stopGeminiProgressTimer()

        val nowCal = Calendar.getInstance()
        userMemoryRepository.recordHabit(
            actionName = "لخّص يومي",
            hourOfDay = nowCal.get(Calendar.HOUR_OF_DAY),
            dayOfWeek = HabitLearningEngine.calendarDayToIso(nowCal.get(Calendar.DAY_OF_WEEK))
        )
        actionLogRepository.logAction(
            title = "تلخيص اليوم (لخّص يومي)",
            details = "تم تلخيص ${todayLogs.size} إجراءات و${tasks.size} مهام.",
            status = ActionStatus.SUCCESS,
            actionType = "SUMMARIZE_MY_DAY"
        )
        recordConversationTurn(userCommand, finalReply)
        chatHistoryRepository.addAgentMessage(finalReply, ChatMessageType.TEXT)
        _state.update {
            it.copy(
                uiState = CommandsUiState.Idle,
                liveDoingNowAr = "",
                liveNextStepAr = "",
                liveWaitingForUserAr = "",
                lastSpokenReply = finalReply
            )
        }
        speakIfEnabled(finalReply)
    }

    // ==================== وظائف المرحلة 8 (الأوضاع كأدوات: التعلّم، التنظيف، السفر) ====================

    fun selectAgentMode(mode: AgentMode) {
        scope.launch {
            val installed = ensureInstalledAppsLoaded()
            handleActivateAgentMode(
                route = ChatRouteIntent.ActivateAgentMode(
                    mode = mode,
                    enable = mode != AgentMode.NORMAL,
                    rawCommand = if (mode == AgentMode.NORMAL) "الوضع العادي" else "فعّل ${mode.titleAr}"
                ),
                installedApps = installed
            )
        }
    }

    suspend fun handleActivateAgentMode(
        route: ChatRouteIntent.ActivateAgentMode,
        installedApps: List<InstalledAppInfo>
    ) {
        val targetMode = if (!route.enable) AgentMode.NORMAL else route.mode
        memoryAndHabitPreferences.setActiveAgentMode(targetMode)
        _state.update { it.copy(activeAgentMode = targetMode, uiState = CommandsUiState.Idle) }

        val cal = Calendar.getInstance()
        runCatching {
            userMemoryRepository.recordHabit(
                actionName = targetMode.titleAr,
                hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                dayOfWeek = HabitLearningEngine.calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
            )
        }

        // v1.0.31 (D5): بقي فرع الوضع العادي وحده — التعلّم والتنظيف
        // والسفر حُذفت. لا قدرة حُذفت معها: الشرح والتنظيف والسفر
        // تعيش في الوضع العادي (شرح ذكي، إدارة الملفات، المحادثة).
        when (targetMode) {
            AgentMode.NORMAL -> {
                val reply = "تم إيقاف الوضع الخاص والعودة إلى «${AgentMode.NORMAL.titleAr}»."
                actionLogRepository.logAction(
                    title = "العودة إلى الوضع العادي",
                    details = reply,
                    status = ActionStatus.SUCCESS,
                    actionType = "AGENT_MODE_NORMAL"
                )
                recordConversationTurn(route.rawCommand, reply)
                chatHistoryRepository.addAgentMessage(reply, ChatMessageType.TEXT)
                _state.update { it.copy(lastSpokenReply = reply) }
                speakIfEnabled(reply)
            }
        }
    }



    /**
     * v1.0.31 (N3): تبديل الوضع الفرعي داخل وضع اللعب.
     * يحفظ التفضيل ويحدّث الحالة؛ وعند الإعلان في شريط الدردشة
     * المصغّر يرسل سطر تأكيد قصيراً واحداً.
     */
    fun selectPlaySubMode(
        mode: com.example.game.PlaySubMode,
        announceInMiniChat: Boolean = false
    ) {
        playSubModePreferences.setPlaySubMode(mode)
        _state.update { it.copy(playSubMode = mode) }
        floatingControlManager.setPlaySubMode(mode)
        if (announceInMiniChat) {
            scope.launch {
                floatingControlManager.showMiniChatReply(
                    com.example.game.PlayModeGates.switchConfirmAr(mode)
                )
            }
        }
    }}
