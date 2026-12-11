package com.example.ui.viewmodel

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.ChatMessageType
import com.example.data.local.QueuedCommandDao
import com.example.data.local.QueuedCommandEntity
import com.example.data.local.QueuedCommandStatus
import com.example.executor.QueuePolicy
import com.example.executor.ReminderReceiver
import com.example.model.AgentPlan
import com.example.network.NetworkConnectivityMonitor
import com.example.network.NetworkTier
import com.example.organizer.InstalledAppInfo
import com.example.policy.AgentPolicy
import com.example.security.PrivacyPreferences
import com.example.verifier.ScreenVerifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pure wording/decisions for the task coordinator — no Android, unit
 * tested in CommandsTaskCoordinatorTest. Strings are byte-identical to
 * the ones CommandsViewModel used before the extraction.
 */
internal object CommandsTaskCoordinatorLogic {

    fun queuedOfflineMessage(commandText: String, reasonAr: String): String =
        "أنت غير متصل بالإنترنت حالياً. أضفت الأمر «$commandText» إلى طابور الانتظار في القاعدة وسأنفّذه تلقائياً مع إشعارك فور عودة الشبكة.\n($reasonAr)"

    /** Chat message for a stale queued command, or null to execute it. */
    fun staleQueuedMessage(commandText: String, decision: QueuePolicy.Decision): String? =
        when (decision) {
            QueuePolicy.Decision.EXPIRED ->
                "انتهت صلاحية الأمر المعلّق «$commandText» فلم أنفّذه. أعد إرساله إن ما زلت تريده."
            QueuePolicy.Decision.NEEDS_RECONFIRM ->
                "الأمر المعلّق «$commandText» قديم (أكثر من ساعتين) فلم أنفّذه تلقائياً. أعد إرساله لتأكيده."
            QueuePolicy.Decision.EXECUTE -> null
        }

    /** Stored failure reason for a stale queued command. */
    fun staleQueuedError(decision: QueuePolicy.Decision): String? =
        when (decision) {
            QueuePolicy.Decision.EXPIRED -> "انتهت صلاحية الأمر المعلّق (أكثر من يوم)"
            QueuePolicy.Decision.NEEDS_RECONFIRM -> "يحتاج إعادة تأكيد لقدمه"
            QueuePolicy.Decision.EXECUTE -> null
        }

    fun queuedDoneMessage(commandText: String): String =
        "✅ عاد الاتصال بالشبكة: نُفّذ الأمر المجدول «$commandText» بنجاح."

    fun queuedNotificationTitle(success: Boolean): String =
        if (success) "اكتمل تنفيذ أمر من الطابور" else "تعذّر تنفيذ أمر من الطابور"

    fun queuedNotificationBody(commandText: String, success: Boolean): String =
        if (success) {
            "عاد الاتصال وتم تنفيذ: $commandText"
        } else {
            "عاد الاتصال لكن تعذّر إكمال: $commandText"
        }

    fun planChatSummary(plan: AgentPlan): String = buildString {
        appendLine("جهّزت خطة من ${plan.steps.size} خطوات: ${plan.understandingSummaryAr}")
        plan.steps.forEach { step ->
            val tag = if (step.requiresApproval) " [يتطلب موافقتك]" else ""
            appendLine("${step.stepNumber}. ${step.titleAr}$tag")
        }
        if (plan.spokenReplyAr.isNotBlank()) {
            appendLine()
            append(plan.spokenReplyAr)
        }
    }.trim()
}

/**
 * Task coordinator extracted from CommandsViewModel (deeper
 * decomposition round): offline queue drain + pending-command
 * handling, and plan presentation. The ViewModel keeps thin wrappers
 * with the same names/signatures; behavior is unchanged — same state
 * flow, same DAO rows, same messages, same drain mutex semantics
 * (one drain at a time, now owned here). Execution itself stays in
 * the ViewModel and is reached through [executeCommand], so no second
 * execution path exists.
 */
internal class CommandsTaskCoordinator(
    private val state: MutableStateFlow<CommandsScreenState>,
    private val appContext: Context,
    private val queuedCommandDao: QueuedCommandDao,
    private val chatHistoryRepository: ChatHistoryRepository,
    private val actionLogRepository: ActionLogRepository,
    private val networkConnectivityMonitor: NetworkConnectivityMonitor,
    private val agentPolicy: AgentPolicy,
    private val privacyPreferences: PrivacyPreferences,
    private val screenVerifier: ScreenVerifier,
    private val recordConversationTurn: (String, String) -> Unit,
    private val speakIfEnabled: (String) -> Unit,
    private val executeCommand: suspend (
        command: String,
        addUserBubble: Boolean,
        allowQueueWhenOffline: Boolean
    ) -> Boolean
) {
    private val _state: MutableStateFlow<CommandsScreenState> get() = state

    private val queueDrainMutex = Mutex()

    // ---- Pending-command handling (startup) ----

    /** Slice 3: rows left RUNNING by a process death go back to PENDING. */
    suspend fun resetStuckRunningQueuedCommands() {
        queuedCommandDao.getRecentCommands()
            .filter { it.status == QueuedCommandStatus.RUNNING.name }
            .forEach {
                queuedCommandDao.updateStatus(
                    it.id, QueuedCommandStatus.PENDING.name, null,
                    "أُعيد للطابور بعد توقف التطبيق أثناء التنفيذ"
                )
            }
    }

    /** Keeps the queued-count badge in sync with the pending rows. */
    suspend fun observePendingCount() {
        queuedCommandDao.observePendingCount().collect { count ->
            _state.update { it.copy(queuedCommandsCount = count) }
        }
    }

    // ---- Offline queue ----

    suspend fun enqueueOfflineCommand(commandText: String, reasonAr: String) {
        queuedCommandDao.enqueue(
            QueuedCommandEntity(
                commandText = commandText,
                status = QueuedCommandStatus.PENDING.name
            )
        )
        val queueMsg = CommandsTaskCoordinatorLogic.queuedOfflineMessage(commandText, reasonAr)
        actionLogRepository.logAction(
            title = "جدولة أمر في طابور انتظار الشبكة",
            details = com.example.security.SensitiveDataScrubber.scrub(commandText),
            status = ActionStatus.PENDING_APPROVAL,
            actionType = "OFFLINE_COMMAND_QUEUED"
        )
        recordConversationTurn(commandText, queueMsg)
        chatHistoryRepository.addAgentMessage(queueMsg, ChatMessageType.TEXT)
        val pendingCount = queuedCommandDao.getPendingCommands().size
        _state.update {
            it.copy(
                lastSpokenReply = queueMsg,
                queuedCommandsCount = pendingCount
            )
        }
        speakIfEnabled(queueMsg)
    }

    suspend fun drainPendingQueuedCommands(): Int = queueDrainMutex.withLock {
        if (networkConnectivityMonitor.refreshNow() == NetworkTier.OFFLINE) {
            return@withLock 0
        }
        val pending = queuedCommandDao.getPendingCommands()
        if (pending.isEmpty()) return@withLock 0

        var processedCount = 0
        for (item in pending) {
            if (networkConnectivityMonitor.refreshNow() == NetworkTier.OFFLINE) break
            // Slice 3: stale queued commands never execute silently.
            val decision = QueuePolicy.decide(item.createdAt, System.currentTimeMillis())
            val staleMessage =
                CommandsTaskCoordinatorLogic.staleQueuedMessage(item.commandText, decision)
            if (staleMessage != null) {
                queuedCommandDao.updateStatus(
                    item.id, QueuedCommandStatus.FAILED.name,
                    System.currentTimeMillis(),
                    CommandsTaskCoordinatorLogic.staleQueuedError(decision)
                )
                chatHistoryRepository.addAgentMessage(staleMessage, ChatMessageType.TEXT)
                continue
            }
            queuedCommandDao.updateStatus(
                id = item.id,
                status = QueuedCommandStatus.RUNNING.name,
                executedAt = null,
                errorMessage = null
            )
            val ok = runCatching {
                executeCommand(
                    item.commandText,
                    false,
                    false
                )
            }.getOrDefault(false)

            val now = System.currentTimeMillis()
            if (ok) {
                processedCount++
                val doneMsg = CommandsTaskCoordinatorLogic.queuedDoneMessage(item.commandText)
                chatHistoryRepository.addAgentMessage(doneMsg, ChatMessageType.TEXT)
                showQueuedCommandNotification(item.commandText, success = true)
                queuedCommandDao.updateStatus(
                    id = item.id,
                    status = QueuedCommandStatus.COMPLETED.name,
                    executedAt = now,
                    errorMessage = null
                )
            } else {
                showQueuedCommandNotification(item.commandText, success = false)
                queuedCommandDao.updateStatus(
                    id = item.id,
                    status = QueuedCommandStatus.FAILED.name,
                    executedAt = now,
                    errorMessage = "تعذر التنفيذ التلقائي بعد عودة الشبكة"
                )
            }
        }
        val remaining = queuedCommandDao.getPendingCommands().size
        _state.update { it.copy(queuedCommandsCount = remaining) }
        processedCount
    }

    private fun showQueuedCommandNotification(commandText: String, success: Boolean) {
        // 1.0.66: ساعات الهدوء تكتم إشعار اكتمال أمر الطابور
        // أثناء النافذة فقط — رسالة المحادثة تبقى، والموافقات
        // الحساسة وإشعار التنفيذ لا يُكتم أيٌّ منهما أبدًا.
        if (com.example.quiet.QuietHoursPolicy.shouldSuppress(
                com.example.quiet.QuietEffect.COMPLETION_NOTIFICATION,
                com.example.quiet.QuietHoursStore(appContext).isActiveNow()
            )
        ) {
            return
        }
        runCatching {
            ReminderReceiver.ensureReminderChannel(appContext)
            val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            if (!canNotify) return

            val openIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val notifId = ((System.currentTimeMillis() % 100_000L).toInt() + 8000)
            val pendingIntent = android.app.PendingIntent.getActivity(
                appContext,
                notifId,
                openIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(appContext, ReminderReceiver.CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(CommandsTaskCoordinatorLogic.queuedNotificationTitle(success))
                .setContentText(
                    CommandsTaskCoordinatorLogic.queuedNotificationBody(commandText, success)
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            NotificationManagerCompat.from(appContext).notify(notifId, notification)
        }.onFailure { error ->
            android.util.Log.w("CommandsViewModel", "Queued command notification failed", error)
        }
    }

    // ---- Plan presentation ----

    /**
     * عرض خطة (من Gemini أو محلية) في المحادثة وتفعيلها — المسار المشترك
     * (v1.0.18): فحص السياسة، ثم تأريض أسماء التطبيقات ضد المثبتات فعلاً،
     * ثم ملخص الخطة في فقاعة خطة وحالة PlanActive بانتظار تأكيد المستخدم
     * للتنفيذ. `planSourceAr` يظهر في سجل الرفض فقط («Gemini» / «محلية»).
     */
    suspend fun presentPlan(
        rawPlan: AgentPlan,
        installed: List<InstalledAppInfo>,
        command: String,
        planSourceAr: String
    ): Boolean {
        val planPolicy = agentPolicy.validatePlan(rawPlan)
        if (!planPolicy.allowed) {
            val logDetails = if (privacyPreferences.isPrivacyModeEnabled()) {
                "السبب: ${planPolicy.reasonAr}"
            } else {
                "${com.example.security.SensitiveDataScrubber.scrub(command)} | السبب: ${planPolicy.reasonAr}"
            }
            actionLogRepository.logAction(
                title = "رفض خطة $planSourceAr وفق سياسة الوكيل",
                details = logDetails,
                status = ActionStatus.CANCELLED,
                actionType = "POLICY_REJECTED_PLAN"
            )
            recordConversationTurn(command, planPolicy.reasonAr)
            chatHistoryRepository.addAgentMessage(planPolicy.reasonAr, ChatMessageType.TEXT)
            _state.update {
                it.copy(
                    isBusyWorking = false,
                    statusNoticeAr = "",
                    liveDoingNowAr = "",
                    liveNextStepAr = "",
                    liveWaitingForUserAr = "",
                    lastSpokenReply = planPolicy.reasonAr,
                    uiState = CommandsUiState.Idle
                )
            }
            speakIfEnabled(planPolicy.reasonAr)
            return false
        }

        val groundedPlan = screenVerifier.groundPlanAgainstReality(rawPlan, installed)
        val planSummary = CommandsTaskCoordinatorLogic.planChatSummary(groundedPlan)
        recordConversationTurn(command, planSummary)
        chatHistoryRepository.addAgentMessage(
            planSummary,
            ChatMessageType.PLAN
        )

        _state.update {
            it.copy(
                isBusyWorking = false,
                statusNoticeAr = "",
                liveDoingNowAr = "",
                liveNextStepAr = "",
                liveWaitingForUserAr = "",
                lastSpokenReply = groundedPlan.spokenReplyAr,
                uiState = CommandsUiState.PlanActive(groundedPlan)
            )
        }
        speakIfEnabled(groundedPlan.spokenReplyAr)
        return true
    }
}
