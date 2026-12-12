package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.HabitLogEntity
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.UserMemoryEntity
import com.example.data.local.UserMemoryRepository
import com.example.permissions.AgentPermissionItem
import com.example.permissions.PermissionHelper
import com.example.security.MemoryAndHabitPreferences
import com.example.security.PrivacyPreferences
import com.example.mcp.McpBridgeHandler
import com.example.mcp.McpBridgeServer
import com.example.update.AppUpdateManager
import com.example.update.ManualUpdateStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PermissionsViewModel(
    private val appContext: Context,
    val privacyPreferences: PrivacyPreferences = PrivacyPreferences(appContext),
    private val userMemoryRepository: UserMemoryRepository = PhoneAgentDatabase.getInstance(appContext).let { db ->
        UserMemoryRepository(
            memoryDao = db.userMemoryDao(),
            habitDao = db.habitLogDao(),
            summaryDao = db.conversationSummaryDao(),
            privacyPreferences = privacyPreferences
        )
    },
    private val memoryAndHabitPreferences: MemoryAndHabitPreferences = MemoryAndHabitPreferences(appContext),
    val appUpdateManager: AppUpdateManager = AppUpdateManager(appContext),
    // v1.0.29 (161): بوابة الإجراءات الحساسة — مالكة منح التدرّج
    // (SESSION/ALWAYS). اختيارية فتبقى كل الإنشاءات القائمة صالحة.
    private val sensitiveActionGate: com.example.policy.SensitiveActionGate? = null
) : ViewModel() {

    private val _permissions = MutableStateFlow(PermissionHelper.getAllPermissionStatuses(appContext))
    val permissions: StateFlow<List<AgentPermissionItem>> = _permissions.asStateFlow()

    val manualUpdateStatus: StateFlow<ManualUpdateStatus> = appUpdateManager.manualStatus
    val currentAppVersion: String get() = AppUpdateManager.CURRENT_VERSION

    val isPrivacyModeEnabled: StateFlow<Boolean> = privacyPreferences.privacyModeEnabled

    val memories: StateFlow<List<UserMemoryEntity>> = userMemoryRepository.allMemories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val habits: StateFlow<List<HabitLogEntity>> = userMemoryRepository.allHabits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val predictiveLearningEnabled: StateFlow<Boolean> = memoryAndHabitPreferences.predictiveLearningEnabled
    val morningRoutineApproved: StateFlow<Boolean> = memoryAndHabitPreferences.morningRoutineApproved

    fun setPrivacyMode(enabled: Boolean) {
        privacyPreferences.setPrivacyModeEnabled(enabled)
    }

    fun forgetMemoryFact(id: Long) {
        viewModelScope.launch {
            userMemoryRepository.forgetFact(id)
        }
    }

    fun clearAllUserMemory() {
        viewModelScope.launch {
            userMemoryRepository.clearMemory()
            memoryAndHabitPreferences.setTurnsSinceLastSummary(0)
        }
    }

    fun clearAllHabits() {
        viewModelScope.launch {
            userMemoryRepository.clearHabits()
            memoryAndHabitPreferences.clearDismissedSuggestionKeys()
        }
    }

    fun setPredictiveLearningEnabled(enabled: Boolean) {
        memoryAndHabitPreferences.setPredictiveLearningEnabled(enabled)
    }

    fun resetMorningRoutineApproval() {
        memoryAndHabitPreferences.setMorningRoutineApproved(false)
    }

    fun checkForUpdatesManually() {
        viewModelScope.launch {
            appUpdateManager.checkForUpdatesManually()
        }
    }

    fun refresh() {
        _permissions.value = PermissionHelper.getAllPermissionStatuses(appContext)
        refreshGrants()
        refreshAssistantRole()
        refreshWakeWord()
        refreshHadith()
    }

    // v1.0.30 (145 — جسر MCP عند الطلب فقط): لا خادم دائم أبداً
    // («لا يُبنى» في BUILD-1.0.29 §13). الجسر يُشغَّل من هذه الشاشة
    // فقط، يستمع على 127.0.0.1 بمنفذ مؤقت، ويموت كلياً بالإيقاف.
    // الرمز يُولَّد لكل جلسة ويُعرض هنا — بدونه لا أدوات لأي عميل.
    data class McpBridgeState(
        val running: Boolean = false,
        val port: Int = -1,
        val token: String = ""
    )

    private val mcpServer: McpBridgeServer by lazy {
        McpBridgeServer(McpBridgeHandler(appContext))
    }
    private val _mcpBridgeState = MutableStateFlow(McpBridgeState())
    val mcpBridgeState: StateFlow<McpBridgeState> = _mcpBridgeState.asStateFlow()

    fun startMcpBridge() {
        val started = mcpServer.start()
        _mcpBridgeState.value = McpBridgeState(
            running = started && mcpServer.isRunning,
            port = mcpServer.port,
            token = mcpServer.token
        )
    }

    fun stopMcpBridge() {
        mcpServer.stop()
        _mcpBridgeState.value = McpBridgeState()
    }

    override fun onCleared() {
        mcpServer.stop()
        super.onCleared()
    }

    // v1.0.29 (32): المساعد الافتراضي — الحالة فقط (متاح / مفعّل).
    // التطبيق لا يمنح نفسه الدور أبداً؛ الشاشة تطلق طلب النظام
    // (RoleManager) أو تفتح إعدادات التطبيقات الافتراضية، وعلي
    // يختار بنفسه مرة واحدة. تُحدَّث عند كل refresh().
    private val _assistantRoleAvailable = MutableStateFlow(false)
    val assistantRoleAvailable: StateFlow<Boolean> = _assistantRoleAvailable.asStateFlow()

    private val _assistantRoleHeld = MutableStateFlow(false)
    val assistantRoleHeld: StateFlow<Boolean> = _assistantRoleHeld.asStateFlow()

    fun refreshAssistantRole() {
        _assistantRoleAvailable.value =
            com.example.assistant.AssistantRoleHelper.isRoleAvailable(appContext)
        _assistantRoleHeld.value =
            com.example.assistant.AssistantRoleHelper.isRoleHeld(appContext)
    }

    // v1.0.29 (33): كلمة التنبيه «يا وكيل» — مفتاح التشغيل + الحالة.
    // التشغيل يطلق الخدمة الأمامية؛ الخدمة نفسها تتوقف إن لم يوجد
    // نموذج مدرَّب (NO_MODEL) فلا تمسك الميكروفون أبداً بلا نموذج.
    private val wakeWordPreferences =
        com.example.wakeword.WakeWordPreferences(appContext)
    val wakeWordEnabled: StateFlow<Boolean> = wakeWordPreferences.enabled
    val wakeSensitivity: StateFlow<com.example.wakeword.WakeSensitivity> =
        wakeWordPreferences.sensitivity

    private val _wakeWordModelPresent = MutableStateFlow(false)
    val wakeWordModelPresent: StateFlow<Boolean> = _wakeWordModelPresent.asStateFlow()

    private val _wakeWordStatsAr = MutableStateFlow("")
    val wakeWordStatsAr: StateFlow<String> = _wakeWordStatsAr.asStateFlow()

    fun refreshWakeWord() {
        val modelsDir = java.io.File(appContext.filesDir, "wakeword")
        _wakeWordModelPresent.value =
            com.example.wakeword.OpenWakeWordDetector(modelsDir).isModelPresent()
        val hours = wakeWordPreferences.totalListeningMs() / 3_600_000L
        val minutes = (wakeWordPreferences.totalListeningMs() % 3_600_000L) / 60_000L
        _wakeWordStatsAr.value =
            "الاستماع: ${hours}س ${minutes}د • الكشف: ${wakeWordPreferences.totalDetections()} • إعادة التشغيل: ${wakeWordPreferences.totalRestarts()}"
    }

    fun setWakeSensitivity(sensitivity: com.example.wakeword.WakeSensitivity) {
        wakeWordPreferences.setSensitivity(sensitivity)
        // إن كانت الخدمة تستمع فعلًا، أعد تشغيلها بالعتبة الجديدة؛
        // وبلا نموذج تتوقف بنفسها كالمعتاد فلا ميكروفون ممسوك.
        if (wakeWordPreferences.isEnabled()) {
            com.example.wakeword.WakeWordService.start(appContext)
        }
        refreshWakeWord()
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        wakeWordPreferences.setEnabled(enabled)
        if (enabled) {
            com.example.wakeword.WakeWordService.start(appContext)
        } else {
            com.example.wakeword.WakeWordService.stop(appContext)
        }
        refreshWakeWord()
    }

    // v1.0.29 (arrow): السهم المرئي للتنفيذ — مفتاح الإظهار/الإخفاء
    // (مفعّل افتراضياً؛ يظهر السهم أثناء التنفيذ فقط).
    private val executionArrowPreferences =
        com.example.overlay.ExecutionArrowPreferences(appContext)
    val arrowEnabled: StateFlow<Boolean> = executionArrowPreferences.enabled

    fun setArrowEnabled(enabled: Boolean) {
        executionArrowPreferences.setEnabled(enabled)
    }

    // v1.0.29 (36): حديث اليوم — مفتاح الإشعار + ساعة الصباح +
    // سطر حالة آخر إشعار + حديث اليوم المجهَّز. التجهيز (قراءة ملف
    // 8MB) يتم مرة في اليوم على IO ويُحفظ نصه — البطاقة تعرضه فقط.
    private val hadithPreferences =
        com.example.hadith.HadithPreferences(appContext)
    val hadithEnabled: StateFlow<Boolean> = hadithPreferences.enabled

    private val _hadithMorningHour =
        MutableStateFlow(hadithPreferences.morningHour())
    val hadithMorningHour: StateFlow<Int> = _hadithMorningHour.asStateFlow()

    private val _hadithStatusAr = MutableStateFlow("")
    val hadithStatusAr: StateFlow<String> = _hadithStatusAr.asStateFlow()

    private val _todayHadith =
        MutableStateFlow<com.example.hadith.HadithOfDay?>(null)
    val todayHadith: StateFlow<com.example.hadith.HadithOfDay?> = _todayHadith.asStateFlow()

    fun refreshHadith() {
        _hadithMorningHour.value = hadithPreferences.morningHour()
        _hadithStatusAr.value =
            hadithPreferences.statusAr(System.currentTimeMillis())
        viewModelScope.launch {
            val todayStart = com.example.night.NightDates.startOfDayMillis(
                System.currentTimeMillis()
            )
            _todayHadith.value = hadithPreferences.preparedFor(todayStart)
                ?: com.example.hadith.HadithScheduler.prepareForDate(appContext, todayStart)
            _hadithStatusAr.value =
                hadithPreferences.statusAr(System.currentTimeMillis())
        }
    }

    fun setHadithEnabled(enabled: Boolean) {
        com.example.hadith.HadithScheduler.setEnabled(appContext, enabled)
        refreshHadith()
    }

    fun setHadithMorningHour(hour: Int) {
        com.example.hadith.HadithScheduler.setMorningHour(appContext, hour.coerceIn(0, 23))
        refreshHadith()
    }

    // v1.0.29 (161): منح التدرّج (SESSION + ALWAYS) — لإدارة الأذونات
    // على نمط Claude Code `/permissions`: القائمة + إبطال لكل منحة.
    // البصمة «OPEN_APP:<اسم التطبيق المطبَّع>»؛ العرض يجرّد البادئة.
    private val _grants =
        MutableStateFlow<List<com.example.policy.GraduatedApprovalStore.Grant>>(emptyList())
    val grants: StateFlow<List<com.example.policy.GraduatedApprovalStore.Grant>> = _grants.asStateFlow()

    fun refreshGrants() {
        _grants.value = sensitiveActionGate?.snapshotGrants().orEmpty()
    }

    fun revokeGrant(fingerprint: String) {
        sensitiveActionGate?.revokeGraduatedApproval(fingerprint)
        refreshGrants()
    }

    /** 1.0.87: إلغاء كل السماح الدائم دفعة واحدة (بعد تأكيد علي). */
    fun revokeAllGrants() {
        sensitiveActionGate?.revokeAllGraduatedApprovals()
        refreshGrants()
    }

    /** 1.0.87: وصف نطاق المنحة بالعربية من بصمتها. */
    fun grantDisplayName(fingerprint: String): String =
        com.example.policy.GraduatedApprovalStore.scopeDescriptionAr(fingerprint)

    class Factory(
        private val context: Context,
        private val privacyPreferences: PrivacyPreferences = PrivacyPreferences(context),
        private val userMemoryRepository: UserMemoryRepository? = null,
        private val memoryAndHabitPreferences: MemoryAndHabitPreferences = MemoryAndHabitPreferences(context),
        private val appUpdateManager: AppUpdateManager? = null,
        private val sensitiveActionGate: com.example.policy.SensitiveActionGate? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            val repo = userMemoryRepository ?: PhoneAgentDatabase.getInstance(appCtx).let { db ->
                UserMemoryRepository(
                    memoryDao = db.userMemoryDao(),
                    habitDao = db.habitLogDao(),
                    summaryDao = db.conversationSummaryDao(),
                    privacyPreferences = privacyPreferences
                )
            }
            val updater = appUpdateManager ?: AppUpdateManager(appCtx)
            return PermissionsViewModel(
                appContext = appCtx,
                privacyPreferences = privacyPreferences,
                userMemoryRepository = repo,
                memoryAndHabitPreferences = memoryAndHabitPreferences,
                appUpdateManager = updater,
                sensitiveActionGate = sensitiveActionGate
            ) as T
        }
    }
}
