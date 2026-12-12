package com.example.executor

import androidx.core.net.toUri

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import com.example.data.ai.GeminiRepository
import com.example.data.ai.ModelResponseMetadata
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.data.local.AgentTaskEntity
import com.example.data.local.AgentTaskType
import com.example.data.local.ChatHistoryRepository
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.alarmRequestCodeForRowId
import com.example.model.AgentPlanStep
import com.example.model.ScreenVerificationResult
import com.example.model.StepActionType
import com.example.model.StepVerificationStatus
import com.example.model.brightnessPercentToSystem
import com.example.model.brightnessSystemToPercent
import com.example.model.clampBrightnessPercent
import com.example.model.parseBrightnessDelta
import com.example.model.parseBrightnessPercent
import com.example.model.parseRingerMode
import com.example.model.ringerModeLabelAr
import com.example.organizer.AppOrganizer
import com.example.organizer.InstalledAppInfo
import com.example.policy.AgentPolicy
import com.example.policy.GateApprovalToken
import com.example.policy.SensitiveActionGate
import com.example.model.ScreenSnapshot
import com.example.service.GameScreenObservation
import com.example.service.ScreenStateBridge
import com.example.verifier.ScreenVerifier
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Calendar

data class StepExecutionOutcome(
    val success: Boolean,
    val messageAr: String,
    val verification: ScreenVerificationResult,
    val logId: Long,
    val canUndo: Boolean = false,
    val undoPayload: String? = null,
    val rolledBack: Boolean = false,
    val unableToVerify: Boolean = verification.status == StepVerificationStatus.UNABLE_TO_VERIFY,
    // 1.1.14: رصد ما بعد الخطوة المفصّل نفسه الذي تحقق به
    // المنفّذ — حلقة الخطة تعيد استخدامه لتحققها وقرار
    // التالية بدل التقاط شجرة ثانٍ. null عند رفض مبكر.
    val afterObservation: GameScreenObservation? = null,
    // 1.1.17: سبب فشل الخطوة المصنّف إن لم تنجح — حلقة
    // الخطة تختمه على رأس المهمة إن انتهت به. null عند
    // النجاح. فئات فقط، بلا محتوى.
    val failure: TaskFailure? = null
)

/**
 * v1.0.26 (75b — CommandExecutor half, session-only fallback): the
 * request code for a plan-step reminder when its Room row could NOT be
 * created (database unavailable — see executeSetReminder). AgentPlanStep
 * has NO stable id (only stepNumber, a position in the plan, not a
 * global id), so the row-id derivation used by CommandsViewModel cannot
 * apply to a row that does not exist. The old code for EVERY reminder
 * was `(System.currentTimeMillis() % Int.MAX_VALUE).toInt()`: any two
 * reminders created in the same millisecond collided and the second
 * silently replaced the first via FLAG_UPDATE_CURRENT.
 *
 * This fallback mixes a stable content hash (title + message, via the
 * specified deterministic String.hashCode) with the trigger time
 * (second bucket) and the creation time (millisecond). Collision now
 * requires the SAME content hash AND the SAME trigger second AND the
 * SAME creation millisecond — a strict subset of the old collision
 * condition (same millisecond alone, any content). Distinct reminders
 * created in the same millisecond get different codes; the same
 * reminder re-created at a different time gets a different code; only
 * an identical re-creation in the same millisecond still dedupes.
 *
 * Re-derivation is NOT needed: the only consumer of the code after
 * creation is undo, which reads the stored `reminderId` from the action
 * log (ActionLogViewModel CANCEL_REMINDER). The primary path now
 * persists a Room row and derives the code from its id (item 96) — this
 * function runs only when that save fails, and the reply then says so
 * honestly (session-only, lost on reboot).
 *
 * Pure function (no Android dependency) so the harness can test it.
 */
internal fun planStepReminderRequestCode(
    titleAr: String,
    message: String,
    triggerAtMillis: Long,
    nowMillis: Long
): Int {
    var h = 17
    h = 31 * h + titleAr.hashCode()
    h = 31 * h + message.hashCode()
    h = 31 * h + (triggerAtMillis / 1_000L).toInt()
    h = 31 * h + (nowMillis % Int.MAX_VALUE).toInt()
    return h
}

class CommandExecutor(
    private val context: Context,
    private val actionLogRepository: ActionLogRepository,
    private val geminiRepository: GeminiRepository,
    private val screenVerifier: ScreenVerifier,
    private val agentPolicy: AgentPolicy = AgentPolicy(),
    private val sensitiveActionGate: SensitiveActionGate = SensitiveActionGate(agentPolicy),
    private val privacyPreferences: com.example.security.PrivacyPreferences? = null,
    // v1.0.26 (96): the Room task repository for plan-step reminders.
    // Optional + trailing so every existing (named-arg) construction keeps
    // compiling; when null it is resolved lazily from the database
    // singleton below — the same database the ViewModel path uses.
    private val chatHistoryRepository: ChatHistoryRepository? = null,
    // v1.0.29 (133): shared usage counter callback. The counter itself
    // lives in AppContainer (ONE instance for the whole app) so executor
    // calls (read-and-summarize) are counted in the same session total
    // the chat screen displays. Optional + trailing; null = no counting
    // (tests / direct constructions). The callback receives the metadata
    // of each logical model call — never the model text.
    private val onModelRouteUsed: ((ModelResponseMetadata<*>) -> Unit)? = null,
    // 1.0.79: موصّلات MCP — مخزن وعميل قابلان للاستبدال في
    // الاختبارات؛ null يبني الحقيقيين من السياق عند أول نداء.
    private val connectorStore: com.example.connectors.ConnectorStore? = null,
    private val mcpClient: com.example.connectors.McpClient =
        com.example.connectors.McpClient()
) {
    // v1.0.26 (96): cached resolution of the task repository. Resolved at
    // most once; a database that cannot be opened resolves to null and the
    // reminder falls back to session-only scheduling with an honest note
    // (see executeSetReminder) instead of throwing.
    private var cachedTaskRepository: ChatHistoryRepository? = null
    private var taskRepositoryResolved = false

    private fun taskRepository(): ChatHistoryRepository? {
        if (taskRepositoryResolved) return cachedTaskRepository
        taskRepositoryResolved = true
        cachedTaskRepository = chatHistoryRepository ?: runCatching {
            val db = PhoneAgentDatabase.getInstance(context.applicationContext)
            ChatHistoryRepository(db.chatMessageDao(), db.agentTaskDao())
        }.getOrNull()
        return cachedTaskRepository
    }

    /**
     * v1.0.26 (96): cancel a plan-step reminder's Room row (used by the
     * automatic rollback in executeStep and by the action-log undo for
     * CANCEL_REMINDER). The AlarmManager alarm itself is cancelled
     * separately via cancelScheduledReminder — both halves must go, or
     * the boot rescheduler would resurrect an undone reminder from the
     * surviving row. Returns false for an unknown id or a closed DB.
     */
    suspend fun cancelReminderTask(taskId: Long): Boolean {
        if (taskId <= 0) return false
        val repo = taskRepository() ?: return false
        return runCatching {
            repo.cancelTask(taskId)
            true
        }.getOrDefault(false)
    }

    /**
     * v1.0.27 (117): revoke a graduated approval grant (used by the
     * action-log undo for REVOKE_GRANT). Delegates to the shared gate,
     * so it reaches the same store the ViewModel records grants in
     * (AppContainer passes one gate instance to both).
     */
    fun revokeGraduatedApproval(fingerprint: String): Boolean =
        sensitiveActionGate.revokeGraduatedApproval(fingerprint)

    fun findMatchingAppPackage(appNameOrPackage: String, installedApps: List<InstalledAppInfo>): InstalledAppInfo? {
        return screenVerifier.matchRealInstalledApp(appNameOrPackage, installedApps)
    }

    suspend fun executeStep(
        step: AgentPlanStep,
        installedApps: List<InstalledAppInfo>,
        approvalToken: GateApprovalToken? = null,
        // معرّف تشغيل المهمة (خطة واحدة) لربط سجل الخطوة بمهمتها
        // وقياس متوسط الخطوات — null خارج تنفيذ خطة.
        taskId: String? = null,
        // 1.1.14: لقطة قبل الخطوة التقطتها الحلقة للتو
        // (حارس الرصد الحديث) — إعادة استخدامها بدل التقاط
        // شجرة مكرر. null = التقاط جديد كالسابق.
        preSnapshot: ScreenSnapshot? = null
    ): StepExecutionOutcome {
        // 0. فحص بوابة الموافقة والسياسة الموحّدة في طبقة التنفيذ قبل أي خطوة
        val gateResult = sensitiveActionGate.authorizeStep(
            step = step,
            existingToken = approvalToken
        )
        if (!gateResult.approved) {
            val actionTypeTag = when {
                gateResult.blockedByPolicy -> "POLICY_BLOCKED_${step.actionType.name}"
                gateResult.timedOut -> "APPROVAL_TIMEOUT_${step.actionType.name}"
                else -> "USER_REJECTED_SENSITIVE_${step.actionType.name}"
            }
            val rawReason = gateResult.reasonAr
            val reason = when {
                gateResult.blockedByPolicy && !rawReason.contains("بدلاً من ذلك") ->
                    com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(actionTypeTag)
                rawReason.isNotBlank() -> rawReason
                else -> com.example.data.local.UserMemoryRepository.formatPlainPolicyRejection(actionTypeTag)
            }
            val logId = actionLogRepository.logAction(
                title = step.titleAr,
                details = reason,
                status = ActionStatus.CANCELLED,
                actionType = actionTypeTag,
                taskId = taskId
            )
            return StepExecutionOutcome(
                success = false,
                messageAr = reason,
                verification = ScreenVerificationResult(
                    verified = false,
                    status = StepVerificationStatus.VERIFICATION_FAILED,
                    explanationAr = reason,
                    sensitiveUiDetected = gateResult.blockedByPolicy || gateResult.requiresApproval
                ),
                logId = logId,
                failure = TaskFailure(
                    when {
                        gateResult.blockedByPolicy ->
                            TaskFailureReason.POLICY_BLOCKED
                        gateResult.timedOut ->
                            TaskFailureReason.APPROVAL_TIMEOUT
                        else ->
                            TaskFailureReason.APPROVAL_REJECTED
                    },
                    if (gateResult.blockedByPolicy) {
                        TaskFailureStage.GATE
                    } else {
                        TaskFailureStage.APPROVAL
                    }
                )
            )
        }

        val preSnapshot = preSnapshot
            ?: ScreenStateBridge.getService()?.captureCurrentScreen()
            ?: ScreenStateBridge.latestSnapshot.value

        // 1. طبقة التحقق الإجبارية قبل التنفيذ: عدم الثقة العمياء بـ Gemini
        val preCheck = screenVerifier.verifyBeforeStep(step, installedApps)
        if (!preCheck.allowed) {
            val logId = actionLogRepository.logAction(
                title = step.titleAr,
                details = "رُفضت الخطوة قبل التنفيذ: ${preCheck.reasonAr}",
                status = ActionStatus.FAILED,
                actionType = step.actionType.name,
                taskId = taskId
            )
            return StepExecutionOutcome(
                success = false,
                messageAr = preCheck.reasonAr,
                verification = ScreenVerificationResult(
                    verified = false,
                    status = preCheck.verificationStatus,
                    explanationAr = preCheck.reasonAr
                ),
                logId = logId,
                failure = TaskFailurePolicy.fromStepOutcome(
                    verificationStatus = preCheck.verificationStatus,
                    sensitiveUiDetected =
                        ScreenStateBridge.latestSnapshot.value
                            ?.hasSensitiveSecurityField == true,
                    unableToVerify = false,
                    screenReadable =
                        ScreenStateBridge.getService() != null
                )
            )
        }

        // 2. تنفيذ الخطوة
        var canUndo = false
        var undoPayload: String? = null
        var scheduledReminderId: Int? = null
        // v1.0.26 (96): the Room row id of a plan-step reminder, so the
        // automatic rollback below can cancel the row as well as the alarm.
        var scheduledReminderTaskId: Long? = null

        val (executed, messageAr) = when (step.actionType) {
            StepActionType.OPEN_APP -> executeOpenApp(step, installedApps)
            StepActionType.SEARCH_IN_APP -> executeSearchInApp(step, installedApps)
            StepActionType.SET_ALARM -> executeSetAlarm(step)
            StepActionType.SET_REMINDER -> {
                val res = executeSetReminder(step)
                canUndo = res.third != null
                undoPayload = res.third
                if (res.third != null) {
                    scheduledReminderId = runCatching {
                        JSONObject(res.third!!).optInt("reminderId", -1)
                    }.getOrNull()?.takeIf { it > 0 }
                    scheduledReminderTaskId = runCatching {
                        JSONObject(res.third!!).optLong("taskId", -1L)
                    }.getOrNull()?.takeIf { it > 0 }
                }
                res.first to res.second
            }
            StepActionType.SEND_MESSAGE -> executeSendMessage(step, installedApps)
            StepActionType.CHANGE_SETTING -> executeChangeSetting(step)
            StepActionType.SET_RINGER_MODE -> executeSetRingerMode(step)
            StepActionType.SET_BRIGHTNESS -> executeSetBrightness(step)
            StepActionType.OPEN_APP_INFO -> executeOpenAppInfo(step, installedApps)
            StepActionType.TAP_ELEMENT -> executeAccessibilityTap(step)
            StepActionType.LONG_PRESS -> executeAccessibilityLongPress(step)
            StepActionType.SWIPE -> executeAccessibilitySwipe(step)
            StepActionType.OPEN_NOTIFICATIONS -> executeOpenNotifications()
            StepActionType.PRESS_HOME -> executePressHome()
            StepActionType.PRESS_BACK -> executePressBack()
            StepActionType.TAP_AT -> executeTapAt(step)
            StepActionType.DRAG_AT -> executeDragAt(step)
            StepActionType.PRESS_ENTER -> executePressEnter()
            StepActionType.OPEN_RECENTS -> executeOpenRecents()
            StepActionType.SCROLL_SEARCH -> executeScrollSearch(step)
            StepActionType.INPUT_TEXT -> executeAccessibilityInput(step)
            StepActionType.SCROLL_SCREEN -> executeAccessibilityScroll()
            StepActionType.READ_SCREEN_AND_SUMMARIZE -> executeReadAndSummarize(step)
            StepActionType.WAIT_AND_VERIFY -> {
                // Slice 0: honour the requested wait (capped 30s);
                // planned steps without a number keep the old behaviour.
                val waitSeconds = step.targetQueryOrText.trim().toIntOrNull()
                    ?.coerceIn(0, 30) ?: 0
                if (waitSeconds > 0) delay(waitSeconds * 1000L)
                true to "انتظرت $waitSeconds ثوانٍ ثم قرأت الشاشة الفعلية للتحقق."
            }
            StepActionType.SPEAK_ANSWER -> true to step.descriptionAr
            StepActionType.CONNECTOR_TOOL -> executeConnectorTool(step)
        }

        // 3. Slice 1: wait for the screen to STOP changing instead
        // of a fixed 850ms sleep — fast apps verify sooner, slow
        // apps are no longer verified mid-load. Capped at 3s; on
        // timeout verification proceeds anyway (honest UNVERIFIED
        // beats hanging).
        if (executed && step.actionType != StepActionType.SPEAK_ANSWER &&
            step.actionType != StepActionType.CONNECTOR_TOOL
        ) {
            val service = ScreenStateBridge.getService()
            if (service != null) {
                service.awaitScreenStable(timeoutMs = 3_000L)
            } else {
                delay(850L)
            }
        }
        // 1.1.14: رصد مفصّل واحد لما بعد الخطوة يخدم تحقق
        // المنفّذ هنا وتحقق الحلقة وقرار التالية هناك.
        val afterObservation = ScreenStateBridge.getService()
            ?.captureDetailedScreenForGame()
        val postSnapshot = afterObservation?.snapshot
            ?: ScreenStateBridge.latestSnapshot.value

        val verification = screenVerifier.verifyAfterStep(
            step = step,
            executed = executed,
            executionMessageAr = messageAr,
            preSnapshot = preSnapshot,
            postSnapshot = postSnapshot
        )

        // 4. التراجع التلقائي الآمن فقط عند فشل التنفيذ أو فشل التحقق الصريح أو رصد واجهة حساسة
        var rolledBack = false
        var rollbackNote = ""
        val isExplicitFailure = !executed ||
            verification.sensitiveUiDetected ||
            verification.status == StepVerificationStatus.VERIFICATION_FAILED ||
            verification.status == StepVerificationStatus.NOT_FOUND_ON_SCREEN
        if (isExplicitFailure) {
            if (scheduledReminderId != null) {
                val alarmCancelled = cancelScheduledReminder(scheduledReminderId)
                // v1.0.26 (96): cancel the Room row too — otherwise the
                // boot rescheduler would resurrect the rolled-back
                // reminder from the surviving row. A session-only
                // reminder (no row) counts as row-cancelled. The rollback
                // only counts as done when BOTH halves are gone.
                val rowCancelled = scheduledReminderTaskId?.let { cancelReminderTask(it) } ?: true
                rolledBack = alarmCancelled && rowCancelled
                if (rolledBack) {
                    rollbackNote = " | تم التراجع التلقائي عن التذكير المجدول لعدم التحقق."
                    canUndo = false
                }
            } else if (executed && step.actionType in listOf(
                    StepActionType.TAP_ELEMENT,
                    StepActionType.TAP_AT,
                    StepActionType.DRAG_AT,
                    StepActionType.SCROLL_SEARCH,
                    StepActionType.LONG_PRESS,
                    StepActionType.SWIPE,
                    StepActionType.SCROLL_SCREEN
                ) && verification.sensitiveUiDetected
            ) {
                rolledBack = ScreenStateBridge.getService()?.navigateBack() == true
                if (rolledBack) {
                    rollbackNote = " | تم التراجع التلقائي للخلف فور رصد شاشة حساسة."
                }
            }
        }

        val isUnableToVerify = executed &&
            verification.status == StepVerificationStatus.UNABLE_TO_VERIFY &&
            !verification.sensitiveUiDetected
        val overallSuccess = executed && verification.verified && !verification.sensitiveUiDetected
        val finalStatus = when {
            rolledBack -> ActionStatus.UNDONE
            overallSuccess -> ActionStatus.SUCCESS
            verification.sensitiveUiDetected -> ActionStatus.CANCELLED
            isUnableToVerify -> ActionStatus.UNVERIFIED
            else -> ActionStatus.FAILED
        }

        val truthfulSummary = buildString {
            when {
                overallSuccess -> append("نجح: $messageAr")
                isUnableToVerify -> {
                    append("تم الإجراء: $messageAr")
                    append(" | تحذير التحقق: ${verification.explanationAr}")
                }
                else -> {
                    append("ما تم: $messageAr")
                    append(" | لماذا فشل: ${verification.explanationAr}")
                }
            }
            append(rollbackNote)
        }

        val logId = actionLogRepository.logAction(
            title = step.titleAr,
            details = truthfulSummary,
            status = finalStatus,
            actionType = step.actionType.name,
            canUndo = canUndo && (overallSuccess || isUnableToVerify),
            undoPayload = undoPayload,
            taskId = taskId
        )

        return StepExecutionOutcome(
            success = overallSuccess,
            messageAr = truthfulSummary,
            verification = verification,
            logId = logId,
            canUndo = canUndo && (overallSuccess || isUnableToVerify),
            undoPayload = undoPayload,
            rolledBack = rolledBack,
            unableToVerify = isUnableToVerify,
            afterObservation = afterObservation,
            failure = if (overallSuccess) {
                null
            } else {
                TaskFailurePolicy.fromStepOutcome(
                    verificationStatus = verification.status,
                    sensitiveUiDetected =
                        verification.sensitiveUiDetected,
                    unableToVerify = isUnableToVerify,
                    screenReadable =
                        ScreenStateBridge.getService() != null
                )
            }
        )
    }

    /**
     * 1.0.79: نداء أداة موصّل MCP بعد موافقة علي (بوابة
     * التنفيذ أعلاه فرضتها). يُعاد فحص التفعيل لحظة النداء:
     * موصّل أو أداة عطّلها علي أو حذفها بعد قرار النموذج لا
     * تُنادى. النتيجة تُفرك وتُقصّ وتُوسم بيانات غير موثوقة
     * قبل السجل والنموذج، والرمز لا يظهر في أي رسالة.
     */
    private suspend fun executeConnectorTool(
        step: AgentPlanStep
    ): Pair<Boolean, String> {
        val store = connectorStore
            ?: com.example.connectors.ConnectorStore(context)
        val config = store.config(step.connectorId)
            ?: return false to "الموصّل المطلوب لم يعد موجودًا — " +
                "حُذف بعد قرار النموذج فلم يُنادَ."
        if (!config.enabled) {
            return false to "موصّل «${config.nameAr}» معطّل الآن — لم يُنادَ."
        }
        val tool = store.tools(config.id)
            .firstOrNull { it.name == step.connectorToolName }
            ?: return false to "أداة «${step.connectorToolName}» لم تعد " +
                "مكتشفة على موصّل «${config.nameAr}» — لم تُنادَ."
        if (!tool.enabled) {
            return false to "أداة «${tool.name}» على موصّل " +
                "«${config.nameAr}» معطّلة الآن — لم تُنادَ."
        }
        val arguments = runCatching {
            JSONObject(step.connectorArgsJson.ifBlank { "{}" })
        }.getOrNull()
            ?: return false to "وسائط أداة الموصّل غير صالحة — لم تُنادَ."
        return try {
            val result = mcpClient.callTool(
                config = config,
                token = store.tokenFor(config.id),
                toolName = tool.name,
                arguments = arguments
            )
            val formatted = com.example.connectors.McpConnectors
                .formatResultForModel(
                    connectorNameAr = config.nameAr,
                    toolName = tool.name,
                    rawResultText = result.text,
                    isError = result.isError
                )
            if (result.isError) {
                store.recordError(config.id, formatted.take(300))
                false to formatted
            } else {
                true to formatted
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // إلغاء علي ليس فشل نداء — لا يُبتلع.
            throw e
        } catch (e: com.example.connectors.McpCallException) {
            val message = e.message.orEmpty()
            store.recordError(config.id, message)
            false to message
        } catch (e: Exception) {
            val message = "فشل نداء أداة «${tool.name}» على موصّل " +
                "«${config.nameAr}» لسبب غير متوقع — لم تصل نتيجة."
            store.recordError(config.id, message)
            false to message
        }
    }

    private fun executeOpenApp(
        step: AgentPlanStep,
        installedApps: List<InstalledAppInfo>
    ): Pair<Boolean, String> {
        val targetApp = findMatchingAppPackage(step.targetAppName, installedApps)
            ?: return false to "لم أجد التطبيق «${step.targetAppName}» مثبتاً على الجهاز — " +
                "تأكد من اسمه أو قل لي اسمًا آخر، أو اطلب تثبيته من المتجر."

        val gameGate = com.example.game.GameAccessGate.checkBeforeOpeningApp(
            context = context,
            packageName = targetApp.packageName,
            label = targetApp.label,
            knownFolder = targetApp.folder
        )
        if (!gameGate.allowed) {
            return false to gameGate.explanationAr
        }

        val launchIntent = AppOrganizer.createLaunchIntent(context, targetApp.packageName)
            ?: return false to "لا يمكن فتح التطبيق «${targetApp.label}» مباشرة."

        return try {
            context.startActivity(launchIntent)
            true to "تم فتح تطبيق «${targetApp.label}»."
        } catch (e: Exception) {
            false to "تعذر فتح «${targetApp.label}»: ${e.localizedMessage}"
        }
    }

    private suspend fun executeSearchInApp(
        step: AgentPlanStep,
        installedApps: List<InstalledAppInfo>
    ): Pair<Boolean, String> {
        val query = step.targetQueryOrText.ifBlank { step.descriptionAr }
        val targetApp = findMatchingAppPackage(step.targetAppName, installedApps)

        if (targetApp != null) {
            val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage(targetApp.packageName)
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (searchIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(searchIntent)
                return true to "تم إرسال البحث «$query» إلى تطبيق «${targetApp.label}» عبر واجهة النظام."
            }
        }

        val service = ScreenStateBridge.getService()
        if (service != null) {
            val typed = service.findAndInputText("بحث", query) ||
                service.findAndInputText("search", query)
            if (typed) {
                return true to "تم إدخال عبارة البحث «$query» داخل حقل البحث الفعلي."
            }
            val clickedSearch = service.findAndClickHumanLike("بحث") ||
                service.findAndClickHumanLike("Search")
            if (clickedSearch) {
                return true to "تم الضغط على زر البحث الفعلي داخل التطبيق."
            }
        }

        return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
    }

    private fun executeSetAlarm(step: AgentPlanStep): Pair<Boolean, String> {
        val calendar = Calendar.getInstance()
        val hour = step.hour ?: calendar.get(Calendar.HOUR_OF_DAY)
        val minute = step.minute ?: calendar.get(Calendar.MINUTE)
        val label = step.targetQueryOrText.ifBlank { "منبه Agent ai" }

        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            val timeStr = String.format(java.util.Locale.US, "%02d:%02d", hour, minute)
            true to "فُتحت واجهة المنبه على الساعة $timeStr ($label) — أكمل الإعداد والتأكيد."
        } catch (e: Exception) {
            false to "لا يوجد تطبيق ساعة متاح لفتح واجهة المنبه: ${e.localizedMessage}"
        }
    }

    private suspend fun executeSetReminder(step: AgentPlanStep): Triple<Boolean, String, String?> {
        ReminderReceiver.ensureReminderChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        // 1.1.7: تكرار قرره النموذج — صيغة مشوهة تُرفض صراحة
        // ولا تُنزَّل صامتًا لتذكير مرة واحدة، ومتكرر بلا ساعة
        // لا معنى له فيُطلب الوقت بدل اختراعه.
        val recurrenceRaw = step.recurrencePattern.trim()
        val recurrence = ScheduledTaskPolicy.canonicalRecurrence(recurrenceRaw)
        if (recurrenceRaw.isNotEmpty() && recurrence == null) {
            return Triple(
                false,
                "صيغة تكرار التذكير غير مفهومة («$recurrenceRaw») — " +
                    "لم يُجدول شيء. قل مثلًا: «ذكّرني كل يوم الساعة 8» " +
                    "أو «كل اثنين وأربعاء الساعة 8».",
                null
            )
        }
        if (recurrence != null && (step.hour == null || step.minute == null)) {
            return Triple(
                false,
                "التذكير المتكرر يحتاج ساعة محددة — لم يُجدول شيء. " +
                    "قل مثلًا: «ذكّرني كل يوم الساعة 8 بالدواء».",
                null
            )
        }

        val nowMillis = System.currentTimeMillis()
        val targetCal = Calendar.getInstance()
        if (recurrence != null) {
            val first = ScheduledTaskPolicy.nextOccurrenceMillis(
                recurrence, step.hour, step.minute, nowMillis,
                inclusive = false
            ) ?: return Triple(false, "تعذر حساب أول وقوع للتذكير المتكرر.", null)
            targetCal.timeInMillis = first
        } else if (step.hour != null && step.minute != null) {
            targetCal.set(Calendar.HOUR_OF_DAY, step.hour)
            targetCal.set(Calendar.MINUTE, step.minute)
            targetCal.set(Calendar.SECOND, 0)
            if (targetCal.timeInMillis <= nowMillis) {
                targetCal.add(Calendar.DAY_OF_YEAR, 1)
            }
        } else {
            targetCal.add(Calendar.MINUTE, 10)
        }

        val message = step.targetQueryOrText.ifBlank { step.descriptionAr }

        // v1.0.26 (96 — silent reminder loss, the CommandExecutor half of
        // 75b): this path used to schedule the AlarmManager alarm and
        // return only an undoJson — it NEVER created a Room task, so a
        // reminder made via a Gemini plan was invisible in the task list,
        // un-cancellable from the UI, and died silently on reboot (boot
        // rescheduling reads Room tasks only). Persist it exactly like
        // the direct-chat path does (CommandsViewModel): insert with a
        // null code, derive the code from the returned row id, schedule
        // with it, then store it.
        val repo = taskRepository()
        val taskRowId: Long = if (repo != null) {
            runCatching {
                repo.createTask(
                    AgentTaskEntity(
                        title = step.titleAr,
                        taskType = AgentTaskType.REMINDER.name,
                        dueAtMillis = targetCal.timeInMillis,
                        hour = step.hour,
                        minute = step.minute,
                        alarmRequestCode = null,
                        recurrencePattern = recurrence
                    )
                )
            }.getOrDefault(-1L)
        } else {
            -1L
        }
        // Row saved → the code is the row id (75b, same as the ViewModel
        // path and the boot fallback). Row NOT saved → session-only
        // scheduling with the content+time fallback code, and the reply
        // says so honestly instead of pretending the reminder persists.
        val reminderId: Int = if (taskRowId > 0) {
            alarmRequestCodeForRowId(taskRowId)
        } else {
            planStepReminderRequestCode(
                titleAr = step.titleAr,
                message = message,
                triggerAtMillis = targetCal.timeInMillis,
                nowMillis = System.currentTimeMillis()
            )
        }
        val sessionOnly = taskRowId <= 0
        val receiverIntent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TITLE, "تذكير: ${step.titleAr}")
            putExtra(ReminderReceiver.EXTRA_MESSAGE, message)
            putExtra(ReminderReceiver.EXTRA_NOTIFICATION_ID, reminderId)
            if (taskRowId > 0) putExtra(ReminderReceiver.EXTRA_TASK_ID, taskRowId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminderId,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return try {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    targetCal.timeInMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    targetCal.timeInMillis,
                    pendingIntent
                )
            }
            if (taskRowId > 0) {
                // Store the code; if the DB closed in between, keep null
                // semantics — the boot fallback derives the same value
                // from the row id, so the alarm is still rescheduled.
                runCatching {
                    repo?.setTaskAlarmRequestCode(taskRowId, reminderId)
                }
            }
            val undoJson = JSONObject().apply {
                put("type", "CANCEL_REMINDER")
                put("reminderId", reminderId)
                // The row id lets the undo (ActionLogViewModel) and the
                // automatic rollback (executeStep) cancel the Room row as
                // well as the alarm — otherwise boot would resurrect an
                // undone reminder from the surviving row.
                if (taskRowId > 0) put("taskId", taskRowId)
            }.toString()
            val formattedTime = String.format(
                java.util.Locale.US,
                "%02d:%02d",
                targetCal.get(Calendar.HOUR_OF_DAY),
                targetCal.get(Calendar.MINUTE)
            )
            // v1.0.25 (75a): same honesty rule as CommandsViewModel — the
            // inexact fallback (setAndAllowWhileIdle) must not be reported
            // as an exact scheduling.
            val recurrenceAr = ScheduledTaskPolicy.recurrenceLabelAr(recurrence)
            val nextAr = if (recurrence != null) {
                val next = ScheduledTaskPolicy.nextRunLabelAr(
                    targetCal.timeInMillis, false, false, false, nowMillis
                )
                " $recurrenceAr، و$next."
            } else {
                ""
            }
            val scheduledAr = if (canExact) {
                "تم جدولة تذكير «$message» للساعة $formattedTime.$nextAr"
            } else {
                "تم جدولة تذكير «$message» للساعة $formattedTime — قد يتأخر قليلاً لأن إذن المنبه الدقيق غير ممنوح.$nextAr"
            }
            val honestAr = if (sessionOnly) {
                "$scheduledAr (مجدول لهذه الجلسة فقط — تعذّر حفظه في قائمتك، وسيفقد عند إعادة تشغيل الهاتف.)"
            } else {
                scheduledAr
            }
            Triple(true, honestAr, undoJson)
        } catch (e: Exception) {
            val savedNote = if (taskRowId > 0) {
                " — محفوظ في قائمتك بلا منبه نظام."
            } else {
                ""
            }
            Triple(false, "تعذر جدولة التذكير: ${e.localizedMessage}$savedNote", null)
        }
    }

    fun cancelScheduledReminder(reminderId: Int): Boolean {
        return try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                ?: return false
            val receiverIntent = Intent(context, ReminderReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                reminderId,
                receiverIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: return false
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * إرسال رسالة (v1.0.30 — البند 141 كاملاً: نهاية-إلى-نهاية).
     *
     * سلوكان حسب مصدر الخطوة — وهذا التمييز مقصود وموثّق:
     * - خطوة مخططة (بلا مستلم — `recipientAr` فارغ): سلوك 1.0.29 —
     *   يُفتح تطبيق المراسلة بالنص مُعبّأً، وعلي هو من يختار المستلم
     *   ويرسل بنفسه. الرسالة "فُتحت واجهة الرسالة — راجع وأرسل يدوياً".
     * - خطوة بأداة (بها مستلم + موافقة صريحة على هذه الرسالة بالذات
     *   — الموافقة تُفرض في `toolCallToStep` وتُفحص في `authorizeStep`
     *   قبل الوصول إلى هنا): الوكيل يكمل التدفق بنفسه — يفتح واجهة
     *   المراسلة، ينقر المحادثة باسم المستلم إن ظهرت كورقة مشاركة،
     *   يكتب النص إن لم يكن مُعبّأً، ثم ينقر زر الإرسال. أي خطوة
     *   فرعية تفشل تُبلَّغ بصراحة («فُتحت الواجهة لكن لم أجد زر
     *   الإرسال — أرسلها بنفسك») بدل ادّعاء نجاح. حالة التسليم
     *   تُقرأ بعدها في `ScreenVerifier` (علامات واتساب ونحوها).
     */
    private suspend fun executeSendMessage(
        step: AgentPlanStep,
        installedApps: List<InstalledAppInfo>
    ): Pair<Boolean, String> {
        val messageBody = step.targetQueryOrText.ifBlank { step.descriptionAr }
        val targetApp = findMatchingAppPackage(step.targetAppName, installedApps)

        val intent = if (targetApp != null && targetApp.packageName.contains("whatsapp")) {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(targetApp.packageName)
                putExtra(Intent.EXTRA_TEXT, messageBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Intent.ACTION_SENDTO, "smsto:".toUri()).apply {
                putExtra("sms_body", messageBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        return try {
            context.startActivity(intent)
            val isPrivacyOn = privacyPreferences?.isPrivacyModeEnabled() == true
            val bodyDesc = if (isPrivacyOn) {
                "(محتوى محمي في وضع الخصوصية)"
            } else {
                "بمحتوى «${com.example.security.SensitiveDataScrubber.scrub(messageBody)}»"
            }
            val recipient = step.recipientAr.trim()
            if (recipient.isBlank()) {
                return true to "فُتحت واجهة الرسالة $bodyDesc — راجع وأرسل يدوياً."
            }
            // End-to-end: the user approved THIS exact message, so the
            // agent completes the flow itself — pick the chat, type,
            // tap send — and reports honestly at the first failure.
            val service = ScreenStateBridge.getService()
                ?: return true to "فُتحت واجهة الرسالة $bodyDesc — تعذّر إكمال الإرسال لعدم توفر خدمة إمكانية الوصول؛ أرسلها بنفسك."
            delay(1_200L)
            val sheetSnapshot = service.captureCurrentScreen()
            if (sheetSnapshot != null &&
                sheetSnapshot.clickableLabels.any { it.contains(recipient, ignoreCase = true) }
            ) {
                service.findAndClickHumanLike(recipient)
                delay(800L)
            }
            val afterPick = service.captureCurrentScreen()
            if (afterPick != null &&
                afterPick.visibleTexts.none { it.contains(messageBody.trim().take(40), ignoreCase = true) } &&
                afterPick.editableHints.isNotEmpty()
            ) {
                service.findAndInputText(afterPick.editableHints.firstOrNull().orEmpty(), messageBody)
                delay(500L)
            }
            val sent = service.findAndClickHumanLike("إرسال") ||
                service.findAndClickHumanLike("Send")
            if (!sent) {
                return false to "فُتحت واجهة الرسالة $bodyDesc لكن لم أجد زر الإرسال — أرسلها بنفسك."
            }
            true to "نُفذ الإرسال $bodyDesc — أتحقق الآن من وصولها."
        } catch (e: Exception) {
            val scrubbedErr = com.example.security.SensitiveDataScrubber.scrubLogMessage(e.localizedMessage)
            false to "تعذر فتح تطبيق المراسلة: $scrubbedErr"
        }
    }

    /**
     * ضبط وضع الرنين مباشرة عبر AudioManager (v1.0.17) — تنفيذ كامل قابل
     * للتحقق، لا فتح واجهة إعدادات: يُضبط الوضع ثم يُقرأ من الجهاز للتأكد.
     * يحتاج إذن MODIFY_AUDIO_SETTINGS (عادي — يُمنح تلقائياً عند التثبيت).
     * إن كان وضع «عدم الإزعاج» مفعّلاً قد يتجاهل الجهاز التغيير — عندها
     * تكشف قراءة الإرجاع ذلك بصراحة بدل ادعاء النجاح.
     */
    private fun executeSetRingerMode(step: AgentPlanStep): Pair<Boolean, String> {
        val mode = parseRingerMode(step.targetQueryOrText + " " + step.descriptionAr + " " + step.titleAr)
            ?: return false to "لم أفهم وضع الرنين المطلوب (صامت / اهتزاز / عادي) من الأمر."
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false to "تعذّر الوصول إلى خدمة الصوت على هذا الجهاز."
        return try {
            audioManager.setRingerMode(mode)
            val applied = audioManager.ringerMode
            if (applied == mode) {
                true to "تم ضبط وضع الرنين على «${ringerModeLabelAr(mode)}»."
            } else {
                false to "حاولت ضبط وضع الرنين على «${ringerModeLabelAr(mode)}» لكن الجهاز أعاد «${ringerModeLabelAr(applied)}» — قد يمنع وضع «عدم الإزعاج» التغيير."
            }
        } catch (e: SecurityException) {
            false to "تعذّر تغيير وضع الرنين: الصلاحية غير ممنوحة."
        } catch (e: Exception) {
            false to "تعذّر تغيير وضع الرنين: ${e.localizedMessage}"
        }
    }

    /**
     * ضبط سطوع الشاشة مباشرة عبر Settings.System (v1.0.18) — تنفيذ كامل
     * قابل للتحقق: يُضبط الوضع اليدوي أولاً (فالسطوع التلقائي يتجاهل قيمة
     * السطوع)، ثم تُكتب القيمة وتُقرأ للتأكد. يحتاج إذن «تعديل إعدادات
     * النظام» (WRITE_SETTINGS — يُمنح يدوياً من شاشة الإعدادات)؛ بدونه
     * فشل صريح مع الإرشاد بدل ادعاء النجاح. الحد الأدنى 5% حتى لا تُظلم
     * الشاشة تماماً (انظر clampBrightnessPercent).
     */
    private fun executeSetBrightness(step: AgentPlanStep): Pair<Boolean, String> {
        val text = step.targetQueryOrText + " " + step.descriptionAr + " " + step.titleAr
        val absolute = parseBrightnessPercent(text)
        val delta = if (absolute == null) parseBrightnessDelta(text) else null
        if (absolute == null && delta == null) {
            return false to "لم أفهم مستوى السطوع المطلوب (مثال: سطوع 70%)."
        }
        if (!Settings.System.canWrite(context)) {
            return false to "لضبط السطوع مباشرة أحتاج إذن «تعديل إعدادات النظام» — افتح الإعدادات ← التطبيقات ← وصول خاص ← تعديل إعدادات النظام، وفعّله لـ Agent ai ثم أعد المحاولة."
        }
        val resolver = context.contentResolver
        val currentSystem = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        }.getOrDefault(128)
        val requestedPercent = absolute ?: (brightnessSystemToPercent(currentSystem) + (delta ?: 0))
        val targetPercent = clampBrightnessPercent(requestedPercent)
        val targetSystem = brightnessPercentToSystem(targetPercent)
        val clampedNote = if (targetPercent != requestedPercent) {
            " (طُبّق الحد الأدنى 5% حتى تبقى الشاشة مقروءة)"
        } else {
            ""
        }
        return try {
            val modeOk = Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val valueOk = Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS,
                targetSystem
            )
            if (!modeOk || !valueOk) {
                return false to "تعذّر كتابة قيمة السطوع في إعدادات النظام."
            }
            val applied = runCatching {
                Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, -1)
            }.getOrNull() ?: -1
            if (applied >= 0 && kotlin.math.abs(applied - targetSystem) <= 3) {
                true to "تم ضبط سطوع الشاشة على $targetPercent%.$clampedNote"
            } else {
                false to "حاولت ضبط السطوع على $targetPercent% لكن الجهاز أعاد ${if (applied >= 0) "${brightnessSystemToPercent(applied)}%" else "قيمة غير مقروءة"} — قد يمنع وضع السطوع التلقائي التغيير."
            }
        } catch (e: SecurityException) {
            false to "تعذّر تغيير السطوع: إذن «تعديل إعدادات النظام» غير ممنوح."
        } catch (e: Exception) {
            false to "تعذّر تغيير السطوع: ${e.localizedMessage}"
        }
    }

    /**
     * فتح صفحة معلومات تطبيق في إعدادات النظام (v1.0.18) — الطريق الصادق
     * الوحيد لطلب «امسح كاش X»: لا واجهة عامة لمسح كاش تطبيق آخر، فيفتح
     * الوكيل الصفحة وينقر المستخدم «التخزين» ثم «مسح ذاكرة التخزين
     * المؤقت» بنفسه. التحقق الحقيقي في ScreenVerifier (قراءة الصفحة).
     */
    private fun executeOpenAppInfo(
        step: AgentPlanStep,
        installedApps: List<InstalledAppInfo>
    ): Pair<Boolean, String> {
        val targetApp = findMatchingAppPackage(step.targetAppName, installedApps)
            ?: return false to "لم أجد التطبيق «${step.targetAppName}» مثبتاً على الجهاز — " +
                "تأكد من اسمه أو قل لي اسمًا آخر، أو اطلب تثبيته من المتجر."
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", targetApp.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true to "فُتحت صفحة معلومات «${targetApp.label}» في الإعدادات — انقر «التخزين» ثم «مسح ذاكرة التخزين المؤقت» لمسح الكاش."
        } catch (e: Exception) {
            false to "تعذّر فتح صفحة معلومات «${targetApp.label}»: ${e.localizedMessage}"
        }
    }

    private fun executeChangeSetting(step: AgentPlanStep): Pair<Boolean, String> {        val hint = (step.targetQueryOrText + " " + step.descriptionAr).lowercase()
        val action = when {
            hint.contains("واي فاي") || hint.contains("wifi") || hint.contains("إنترنت") ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            hint.contains("بلوتوث") || hint.contains("bluetooth") ->
                Settings.ACTION_BLUETOOTH_SETTINGS
            hint.contains("صوت") || hint.contains("رنين") || hint.contains("volume") ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_VOLUME else Settings.ACTION_SOUND_SETTINGS
            hint.contains("سطوع") || hint.contains("شاشة") || hint.contains("display") ->
                Settings.ACTION_DISPLAY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return try {
            context.startActivity(intent)
            true to "فُتحت واجهة الإعدادات المطلوبة — أكمل التعديل والتأكيد."
        } catch (e: Exception) {
            val scrubbedErr = com.example.security.SensitiveDataScrubber.scrubLogMessage(e.localizedMessage)
            false to "تعذر فتح الإعدادات: $scrubbedErr"
        }
    }

    private suspend fun executeAccessibilityTap(step: AgentPlanStep): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        // v1.0.30 (R3): index-based tap — resolve the index against a
        // FRESH tree and refuse when the label at that index no longer
        // matches what the model saw (targetLabelAr). Coordinates come
        // from the tree only, never from the model.
        val target = step.targetQueryOrText.ifBlank { step.titleAr }
        if (target.startsWith("index:")) {
            val index = target.removePrefix("index:").trim().toIntOrNull()
                ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
            return executeIndexedGesture(step, service, index, longPress = false)
        }
        val clicked = service.findAndClickHumanLike(target)
        val scrubbedTarget = com.example.security.SensitiveDataScrubber.scrub(target)
        return if (clicked) {
            true to "تم الضغط على «$scrubbedTarget»."
        } else {
            false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        }
    }

    /**
     * Index-based tap / long-press on a freshly captured tree (v1.0.30,
     * R3). The element list is the SAME filtered list the model was
     * shown (`indexedElements` — unnamed elements dropped), so index N
     * means the same element on both sides. When the step carries the
     * label the model saw (`targetLabelAr`), the fresh element's label
     * must still match it — otherwise the screen changed under the
     * model and the gesture is refused with an honest "screen changed,
     * re-decide" instead of tapping the wrong element.
     */
    private suspend fun executeIndexedGesture(
        step: AgentPlanStep,
        service: com.example.service.PhoneAgentAccessibilityService,
        index: Int,
        longPress: Boolean
    ): Pair<Boolean, String> {
        val observation = service.captureDetailedScreenForGame()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        if (observation.snapshot.hasSensitiveSecurityField) {
            return false to "توقف التنفيذ لحماية أمانك: الشاشة الحالية تحتوي على حقل كلمة مرور أو بصمة أو دفع."
        }
        val element = observation.indexedElements().getOrNull(index)
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        val expectedLabel = step.targetLabelAr.trim()
        val freshLabel = element.label.trim()
        // v1.0.30 fix round (F2): exact / word-boundary match, blank
        // fails closed — see StaleLabelCheck.kt. The old substring
        // check let «تثبيت» match «إلغاء التثبيت».
        if (!staleLabelMatches(expectedLabel, freshLabel)) {
            return false to "تغيّرت الشاشة قبل النقر (العنصر $index صار «$freshLabel» بدل «$expectedLabel») — أعيد القرار من الشاشة الجديدة بدل النقر في المكان الخطأ."
        }
        val ok = if (longPress) {
            service.performLongPressAt(element.centerXRatio, element.centerYRatio)
        } else {
            service.performTapAt(element.centerXRatio, element.centerYRatio)
        }
        val scrubbedLabel = com.example.security.SensitiveDataScrubber.scrub(element.label)
        return if (ok) {
            true to if (longPress) "تم الضغط المطوّل على «$scrubbedLabel»." else "تم الضغط على «$scrubbedLabel»."
        } else {
            false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        }
    }

    private suspend fun executeAccessibilityLongPress(step: AgentPlanStep): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        val target = step.targetQueryOrText.ifBlank { step.titleAr }
        if (target.startsWith("index:")) {
            val index = target.removePrefix("index:").trim().toIntOrNull()
                ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
            return executeIndexedGesture(step, service, index, longPress = true)
        }
        // Label-based long-press (planned steps): resolve the label to
        // its bounds first, then long-press at its centre.
        val bounds = service.findTargetBounds(target)
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        val dm = service.resources.displayMetrics
        val xRatio = (bounds.exactCenterX() / dm.widthPixels).coerceIn(0.02f, 0.98f)
        val yRatio = (bounds.exactCenterY() / dm.heightPixels).coerceIn(0.02f, 0.98f)
        val ok = service.performLongPressAt(xRatio, yRatio)
        val scrubbedTarget = com.example.security.SensitiveDataScrubber.scrub(target)
        return if (ok) {
            true to "تم الضغط المطوّل على «$scrubbedTarget»."
        } else {
            false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        }
    }

    private suspend fun executeAccessibilitySwipe(step: AgentPlanStep): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        val direction = step.targetQueryOrText.trim().lowercase()
        val (sx, sy, ex, ey) = when (direction) {
            "up", "أعلى", "اعلى", "فوق" -> floatArrayOf(0.5f, 0.78f, 0.5f, 0.28f)
            "down", "أسفل", "اسفل", "تحت" -> floatArrayOf(0.5f, 0.28f, 0.5f, 0.78f)
            "left", "يسار" -> floatArrayOf(0.78f, 0.5f, 0.28f, 0.5f)
            "right", "يمين" -> floatArrayOf(0.28f, 0.5f, 0.78f, 0.5f)
            else -> return false to "اتجاه تمرير غير مفهوم: «${step.targetQueryOrText}»."
        }
        val ok = service.performSwipe(sx, sy, ex, ey)
        return if (ok) {
            true to "تم التمرير ${step.targetQueryOrText}."
        } else {
            false to "تعذّر التمرير على الشاشة الحالية."
        }
    }

    private fun executeOpenNotifications(): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        return if (service.openNotifications()) {
            true to "فُتحت ستارة الإشعارات."
        } else {
            false to "تعذّر فتح ستارة الإشعارات."
        }
    }

    private fun executePressHome(): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        return if (service.pressHome()) {
            true to "تم الرجوع إلى الشاشة الرئيسية."
        } else {
            false to "تعذّر الرجوع إلى الشاشة الرئيسية."
        }
    }

    private fun executePressBack(): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        return if (service.navigateBack()) {
            true to "تم الرجوع خطوة إلى الخلف."
        } else {
            false to "تعذّر الرجوع إلى الخلف."
        }
    }

    private fun executeAccessibilityInput(step: AgentPlanStep): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        // v1.0.30: index-based input — resolve the element fresh (same
        // R3 label check as taps) and type into its label; the text
        // lives in inputTextAr, not in targetQueryOrText.
        val target = step.targetQueryOrText
        if (target.startsWith("index:")) {
            // Slice 1: "index:N" or "index:N:append|clear|replace".
            val parts = target.removePrefix("index:").split(":")
            val index = parts.firstOrNull()?.trim()?.toIntOrNull()
                ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
            val inputMode = parts.getOrNull(1)?.trim()
                ?.takeIf { it in setOf("replace", "append", "clear") } ?: "replace"
            val observation = service.captureDetailedScreenForGame()
                ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
            if (observation.snapshot.hasSensitiveSecurityField) {
                return false to "توقف التنفيذ لحماية أمانك: الشاشة الحالية تحتوي على حقل كلمة مرور أو بصمة أو دفع."
            }
            val element = observation.indexedElements().getOrNull(index)
                ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
            val expectedLabel = step.targetLabelAr.trim()
            val freshLabel = element.label.trim()
            // v1.0.30 fix round (F2): exact / word-boundary match, blank
            // fails closed — see StaleLabelCheck.kt.
            if (!staleLabelMatches(expectedLabel, freshLabel)) {
                return false to "تغيّرت الشاشة قبل الكتابة (العنصر $index صار «$freshLabel» بدل «$expectedLabel») — أعيد القرار من الشاشة الجديدة."
            }
            val text = step.inputTextAr.ifBlank { step.descriptionAr }
            val ok = service.findAndInputText(element.label, text, inputMode)
            val isPrivacyOn = privacyPreferences?.isPrivacyModeEnabled() == true
            val textDesc = if (isPrivacyOn) "نص محمي" else com.example.security.SensitiveDataScrubber.scrub(text)
            return if (ok) {
                true to "تم كتابة «$textDesc» في الحقل الفعلي."
            } else {
                false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
            }
        }
        val text = target
        val ok = service.findAndInputText(step.targetAppName, text)
        val isPrivacyOn = privacyPreferences?.isPrivacyModeEnabled() == true
        val textDesc = if (isPrivacyOn) "نص محمي" else com.example.security.SensitiveDataScrubber.scrub(text)
        return if (ok) {
            true to "تم كتابة «$textDesc» في الحقل الفعلي."
        } else {
            false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        }
    }

    private suspend fun executeAccessibilityScroll(): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        val ok = service.scrollForward() || service.performSwipe(0.5f, 0.78f, 0.5f, 0.28f)
        return if (ok) {
            true to "تم تمرير الشاشة لعرض المزيد من المحتوى."
        } else {
            false to "لا يوجد عنصر قابل للتمرير في الشاشة الحالية."
        }
    }

    /**
     * Slice 1: constrained coordinate tap. The constraint (screenshot
     * sent + sparse tree) is enforced in the tool loop before the
     * step exists; here performTapAt's own guards run again —
     * sensitive screen refuses, purchase word under the point
     * refuses. Coordinates are logged in the step title/message
     * (action log), never silent.
     */
    private suspend fun executeTapAt(step: AgentPlanStep): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        val parts = step.targetQueryOrText.split(",").map { it.trim().toIntOrNull() }
        val x = parts.getOrNull(0); val y = parts.getOrNull(1)
        if (x == null || y == null || x !in 2..98 || y !in 2..98) {
            return false to "إحداثيات نقر غير صالحة: «${step.targetQueryOrText}»."
        }
        val ok = service.performTapAt(x / 100f, y / 100f)
        return if (ok) {
            true to "تم النقر على نقطة ($x%، $y%) — ${step.titleAr}."
        } else {
            false to "رُفض النقر على نقطة ($x%، $y%): شاشة حساسة أو زر شراء تحت النقطة أو تعذّرت الإيماءة."
        }
    }

    /** Slice 1: drag between percent points (same guards as tap_at). */
    private suspend fun executeDragAt(step: AgentPlanStep): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        val parts = step.targetQueryOrText.split(",").map { it.trim().toIntOrNull() }
        if (parts.size != 4 || parts.any { it == null || it !in 2..98 }) {
            return false to "إحداثيات سحب غير صالحة: «${step.targetQueryOrText}»."
        }
        val (x1, y1, x2, y2) = parts.map { it!! }
        val ok = service.performDrag(x1 / 100f, y1 / 100f, x2 / 100f, y2 / 100f)
        return if (ok) {
            true to "تم السحب من ($x1%، $y1%) إلى ($x2%، $y2%) — ${step.titleAr}."
        } else {
            false to "رُفض السحب: شاشة حساسة أو زر شراء عند أحد الطرفين أو تعذّرت الإيماءة."
        }
    }

    private fun executePressEnter(): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        return if (service.pressEnter()) {
            true to "تم الضغط على إدخال (Enter) في الحقل الحالي."
        } else {
            false to "لا حقل إدخال مركز عليه للضغط على Enter."
        }
    }

    private fun executeOpenRecents(): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        return if (service.openRecents()) {
            true to "فُتحت شاشة التطبيقات الحديثة."
        } else {
            false to "تعذّر فتح التطبيقات الحديثة."
        }
    }

    private suspend fun executeScrollSearch(step: AgentPlanStep): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
            ?: return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        val label = step.targetQueryOrText.trim()
        if (label.isBlank()) return false to ScreenVerifier.MSG_ELEMENT_NOT_FOUND
        val ok = service.scrollSearchAndTap(label)
        val scrubbed = com.example.security.SensitiveDataScrubber.scrub(label)
        return if (ok) {
            true to "وجدت «$scrubbed» بالتمرير وتم النقر عليه."
        } else {
            false to "بحثت بالتمرير عن «$scrubbed» ولم أجده (أو كان غامضًا بمكررات متعادلة)."
        }
    }

    private suspend fun executeReadAndSummarize(step: AgentPlanStep): Pair<Boolean, String> {
        val service = ScreenStateBridge.getService()
        val snapshot = service?.captureCurrentScreen()?.also {
            ScreenStateBridge.updateSnapshot(it)
        }
            ?: ScreenStateBridge.latestSnapshot.value
            ?: return false to "لا توجد محتويات مقروءة من الشاشة حالياً. تأكد من تفعيل خدمة إمكانية الوصول."

        val isPrivacyOn = privacyPreferences?.isPrivacyModeEnabled() == true
        if (isPrivacyOn) {
            return true to com.example.verifier.LocalScreenSummarizer.summarizeSnapshot(
                snapshot = snapshot,
                appLabel = step.targetAppName,
                privacyMode = true
            )
        }

        return try {
            // v1.0.29 (133): WithMeta variant so this logical model call
            // is counted (via onModelRouteUsed) like every ViewModel call.
            val meta = geminiRepository.summarizeAppScreensWithMeta(
                appName = step.targetAppName.ifBlank { snapshot.packageName },
                packageName = snapshot.packageName,
                capturedScreenTexts = listOf(snapshot.toCompactPromptText())
            )
            onModelRouteUsed?.invoke(meta)
            true to meta.value
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            val localFallback = com.example.verifier.LocalScreenSummarizer.summarizeSnapshot(
                snapshot = snapshot,
                appLabel = step.targetAppName,
                privacyMode = false
            )
            true to localFallback
        }
    }
}
