package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.data.ai.GeminiRepository
import com.example.data.ai.ModelUsageCounter
import com.example.data.local.ActionLogRepository
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.QueuedCommandDao
import com.example.data.local.UserMemoryRepository
import com.example.executor.CommandExecutor
import com.example.files.PhoneFileManager
import com.example.game.GeneralGameEngine
import com.example.habits.HabitLearningEngine
import com.example.network.NetworkConnectivityMonitor
import com.example.organizer.AppOrganizer
import com.example.overlay.AgentExecutionController
import com.example.overlay.AgentFloatingControlManager
import com.example.policy.AgentPolicy
import com.example.policy.SensitiveActionGate
import com.example.security.MemoryAndHabitPreferences
import com.example.verifier.ScreenVerifier
import com.example.voice.VoiceAssistantManager

// Slice 5: factory extracted from CommandsViewModel (was nested Factory).

class CommandsViewModelFactory(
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
    private val userMemoryRepository: UserMemoryRepository? = null,
    private val memoryAndHabitPreferences: MemoryAndHabitPreferences = MemoryAndHabitPreferences(appContext),
    private val habitLearningEngine: HabitLearningEngine? = null,
    private val networkConnectivityMonitor: NetworkConnectivityMonitor? = null,
    private val queuedCommandDao: QueuedCommandDao? = null,
    private val appUpdateManager: com.example.update.AppUpdateManager? = null,
    // v1.0.29 (133): the shared session counter (AppContainer owns it).
    private val modelUsageCounter: ModelUsageCounter = ModelUsageCounter(),
    // v1.0.29 (159): the app-report store (AppContainer owns it).
    private val appReportStore: com.example.reports.AppReportStore? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val db = PhoneAgentDatabase.getInstance(appContext)
        val resolvedMemoryRepo = userMemoryRepository ?: UserMemoryRepository(
            memoryDao = db.userMemoryDao(),
            habitDao = db.habitLogDao(),
            summaryDao = db.conversationSummaryDao(),
            privacyPreferences = privacyPreferences
        )
        val resolvedHabitEngine = habitLearningEngine ?: HabitLearningEngine(
            appContext = appContext,
            userMemoryRepository = resolvedMemoryRepo,
            actionLogDao = db.actionLogDao(),
            memoryPrefs = memoryAndHabitPreferences,
            privacyPreferences = privacyPreferences,
            agentPolicy = agentPolicy
        )
        val resolvedNetworkMonitor = networkConnectivityMonitor ?: NetworkConnectivityMonitor(appContext)
        val resolvedQueuedDao = queuedCommandDao ?: db.queuedCommandDao()
        val resolvedAppUpdateManager = appUpdateManager ?: com.example.update.AppUpdateManager(appContext)
        return CommandsViewModel(
            geminiRepository = geminiRepository,
            commandExecutor = commandExecutor,
            actionLogRepository = actionLogRepository,
            appOrganizer = appOrganizer,
            screenVerifier = screenVerifier,
            voiceManager = voiceManager,
            chatHistoryRepository = chatHistoryRepository,
            generalGameEngine = generalGameEngine,
            executionController = executionController,
            floatingControlManager = floatingControlManager,
            appContext = appContext,
            agentPolicy = agentPolicy,
            sensitiveActionGate = sensitiveActionGate,
            phoneFileManager = phoneFileManager,
            privacyPreferences = privacyPreferences,
            userMemoryRepository = resolvedMemoryRepo,
            memoryAndHabitPreferences = memoryAndHabitPreferences,
            habitLearningEngine = resolvedHabitEngine,
            networkConnectivityMonitor = resolvedNetworkMonitor,
            queuedCommandDao = resolvedQueuedDao,
            appUpdateManager = resolvedAppUpdateManager,
            modelUsageCounter = modelUsageCounter,
            appReportStore = appReportStore
        ) as T
    }
}
