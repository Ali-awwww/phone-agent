package com.example.ui.viewmodel

import com.example.data.local.AgentTaskEntity
import com.example.executor.InstallConsentRequest
import com.example.files.FileCleanupBatch
import com.example.files.FileScanReport
import com.example.files.TrashItemRecord
import com.example.habits.PredictiveSuggestion
import com.example.modes.AgentMode
import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.network.NetworkTier
import com.example.security.DisconnectionCategory

// Slice 5: screen state extracted from CommandsViewModel (same package,
// no behavior change) so the ViewModel file holds logic, not declarations.

/**
 * 1.1.0 (تصليب ضد التعطل): حدث نتيجة تنفيذ مهيكل بأعداد
 * فقط — بديل الكشف النصي عن أول نجاح (اختصار مصرّح سابقًا
 * في 1.0.95). لا نص تقرير ولا محتوى مهمة هنا.
 */
data class ExecutionOutcome(
    val succeededCount: Int,
    val unverifiedCount: Int,
    val failedCount: Int,
    val rolledBackCount: Int
) {
    /** نجاح فعلي صادق: مؤكد واحد على الأقل وبلا فشل/تراجع. */
    val isCleanSuccess: Boolean
        get() = succeededCount > 0 && failedCount == 0 &&
            rolledBackCount == 0

    companion object {
        fun fromLists(
            succeeded: List<*>,
            unverified: List<*>,
            failed: List<*>,
            rolledBack: List<*>
        ): ExecutionOutcome = ExecutionOutcome(
            succeededCount = succeeded.size,
            unverifiedCount = unverified.size,
            failedCount = failed.size,
            rolledBackCount = rolledBack.size
        )
    }
}

enum class ErrorRetryType {
    CONNECTION_CHECK,
    COMMAND,
    VOICE,
    GAMEPLAY,
    MINI_CHAT
}

data class CompactErrorState(
    val titleAr: String,
    val summaryAr: String,
    val technicalDetails: String,
    val isAppCheckDebugError: Boolean = false,
    val retryCommand: String? = null,
    val retryType: ErrorRetryType = ErrorRetryType.CONNECTION_CHECK
)

sealed interface ModelConnectionStatus {
    data object NotChecked : ModelConnectionStatus
    data object Checking : ModelConnectionStatus
    data class Connected(val latencyMs: Long, val detailsAr: String) : ModelConnectionStatus
    data class Disconnected(
        val category: DisconnectionCategory,
        val exactError: String,
        val explanationAr: String
    ) : ModelConnectionStatus
}

sealed interface CommandsUiState {
    data object Idle : CommandsUiState
    data object Planning : CommandsUiState
    data class PlanActive(val plan: AgentPlan) : CommandsUiState
    data class Error(val message: String) : CommandsUiState
}

data class CommandsScreenState(
    val inputText: String = "",
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    // 1.1.4: مرحلة الاستماع الحالية (تجهيز/أسمعك/أعالج) — حالة واضحة لا صمت.
    val voicePhaseAr: String = "",
    val voiceConversationMode: Boolean = true,
    val lastSpokenReply: String = "",
    val uiState: CommandsUiState = CommandsUiState.Idle,
    val pendingApprovalStep: AgentPlanStep? = null,
    val pendingApprovalPlan: AgentPlan? = null,
    val pendingApprovalNextStep: AgentPlanStep? = null,
    val pendingApprovalLogId: Long? = null,
    // v1.0.27 (117): the gate offered graduated consent for the pending
    // step (low-risk class only) — the dialog then shows the session /
    // always buttons next to the once-only confirm.
    val pendingApprovalGraduatedOptions: Boolean = false,
    val pendingApprovalGraduatedScopeAr: String = "",
    val pendingTaskCancelConfirmation: AgentTaskEntity? = null,
    // 1.0.83: سؤال توضيحي معلّق بانتظار جواب علي — يبقى
    // معروضًا بلا مهلة تجميد ولا تنفيذ تخميني إن تجاهله.
    val pendingClarification: PendingClarification? = null,
    // 1.0.84: سطر شفافية «اعتمدت على: …» حين صرّح النموذج
    // أنه ربط الأمر بسياق المحادثة — قابل للتجاهل (يمسح
    // السياق أيضًا فلا يُربط الأمر التالي قسرًا).
    val followUpNoticeAr: String? = null,
    // 1.0.85: تنبيه مراجعة العين الجديدة للخطة المعقدة/
    // الحساسة — الخطة لا تتغير تلقائيًا والقرار لعلي.
    val planReviewNoticeAr: String? = null,
    // 1.0.89: زر فتح وجهة خريطة التطبيق بعد جواب «وين
    // بلاقي كذا؟» — ضغطة علي تنقّل، وبلا ضغطة لا تنقّل.
    val appMapOpenAction: AppMapOpenAction? = null,
    // 1.0.89: طلب تنقّل داخلي فوري («أظهر كذا») تستهلكه
    // شاشة الأوامر مرة واحدة عبر مسارات التطبيق القائمة.
    val appMapNavigationRequest: AppMapOpenAction? = null,
    val isExecuting: Boolean = false,
    val isBusyWorking: Boolean = false,
    val isGameplayRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isHandedOver: Boolean = false,
    val statusNoticeAr: String = "",
    val showPlayFeatureDialog: Boolean = false,
    val executionTruthReportAr: String? = null,
    // 1.1.0: حدث النتيجة المهيكل المرافق للتقرير النصي.
    val lastExecutionOutcome: ExecutionOutcome? = null,
    val modelConnectionStatus: ModelConnectionStatus = ModelConnectionStatus.NotChecked,
    val appCheckDebugToken: String = "",
    val activeProjectId: String = "",
    val isModelStatusExpanded: Boolean = false,
    val activeError: CompactErrorState? = null,
    val isErrorDetailsExpanded: Boolean = false,
    val lastModelTraceAr: String = "",
    // v1.0.27 (115/item 69, finding 125): one-line session usage
    // summary («N طلبات هذه الجلسة • آخرها نموذج X • تحويل احتياطي M»),
    // shown next to lastModelTraceAr; blank until the first model call.
    val modelUsageSummaryAr: String = "",
    // v1.0.29 (142): per-model / per-tier breakdown lines, from the
    // counter's existing data (breakdownAr) — no new counting.
    val modelUsageBreakdownAr: String = "",
    val showFilePermissionDialog: Boolean = false,
    val pendingFileQuery: String? = null,
    val latestFileReport: FileScanReport? = null,
    val pendingFileBatches: List<FileCleanupBatch> = emptyList(),
    val currentFileBatchIndex: Int = 0,
    val showTrashDialog: Boolean = false,
    val trashItems: List<TrashItemRecord> = emptyList(),
    val liveDoingNowAr: String = "",
    val liveNextStepAr: String = "",
    val liveWaitingForUserAr: String = "",
    val isPrivacyModeEnabled: Boolean = false,
    val geminiElapsedSeconds: Int = 0,
    val geminiTimeoutSeconds: Int = (com.example.data.ai.TOTAL_GEMINI_COMMAND_TIMEOUT_MS / 1000L).toInt(),
    val pendingMorningRoutineApproval: Boolean = false,
    /**
     * طلب موافقة تثبيت معلّق (v1.0.23 — المنفّذ العام): يعرض CommandsScreen
     * حوار موافقة صريحاً (الاسم + الحزمة + «من Play Store»)؛ بلا موافقة لا
     * يبدأ التثبيت أبداً. يُمسح عند الموافقة أو الرفض.
     */
    val pendingInstallConsent: InstallConsentRequest? = null,
    val activePredictiveSuggestion: PredictiveSuggestion? = null,
    val showMemoryHabitsDialog: Boolean = false,
    val predictiveLearningEnabled: Boolean = false,
    val morningRoutineApproved: Boolean = false,
    val networkTier: NetworkTier = NetworkTier.NORMAL,
    val queuedCommandsCount: Int = 0,
    val activeAgentMode: AgentMode = AgentMode.NORMAL,
    // v1.0.31 (N3): الوضع الفرعي داخل وضع اللعب.
    val playSubMode: com.example.game.PlaySubMode = com.example.game.PlaySubMode.DEFAULT,
    val gameGateBlockedState: Pair<String, String>? = null,
    val lastUndoableTrashRecords: List<TrashItemRecord> = emptyList(),
    val updateInfo: com.example.update.AppUpdateInfo? = null,
    val isUpdateCardDismissed: Boolean = false,
    val isAccessibilityAlertDismissed: Boolean = false,
    // Slice 3: interrupted-task resume banner + step narration.
    val interruptedTaskAr: String? = null,
    val narrationEnabled: Boolean = false
) {
    val isAnyTaskRunning: Boolean
        get() = isBusyWorking || uiState is CommandsUiState.Planning || isExecuting || isGameplayRunning

    val currentPendingFileBatch: FileCleanupBatch?
        get() = pendingFileBatches.getOrNull(currentFileBatchIndex)
}

/**
 * v1.0.33 (SPEC-1.0.33 §8): نتائج تدفق اللعب الموثّقة — كل مسار في
 * تدفق اللعب ينتهي بواحدة منها ولا شيء غيرها، وكل نتيجة لها نص واحد
 * ملزم يُرسل عبر postPlayReply. لا نص جاهز ولا رد Gemini محادثة.
 */
sealed interface VerifiedPlayResult {
    data class LaunchedVerified(val label: String) : VerifiedPlayResult
    data class LaunchFailed(val label: String, val reasonAr: String) : VerifiedPlayResult
    data class GameNotFound(val query: String) : VerifiedPlayResult
    data class MultipleMatches(val query: String, val candidates: List<String>) : VerifiedPlayResult
    data object NeedGameName : VerifiedPlayResult
    data class FastGameDeclined(val label: String) : VerifiedPlayResult
    data class GateBlocked(val explanationAr: String) : VerifiedPlayResult
    data class LoopStopped(val reasonAr: String) : VerifiedPlayResult
}


/**
 * وجهة خريطة تطبيق اختارها النموذج (1.0.89): معرف مدخل
 * الخريطة وعنصر داخل شاشته يُبرز إن سمّاه علي (موصّل بعينه).
 */
data class AppMapOpenAction(
    val entryId: String,
    val labelAr: String,
    val highlightAr: String = ""
)

/** مهمة أصلية + سؤال النموذج التوضيحي وخياراته (1.0.83). */
data class PendingClarification(
    val originalCommand: String,
    val questionAr: String,
    val optionsAr: List<String>
)
