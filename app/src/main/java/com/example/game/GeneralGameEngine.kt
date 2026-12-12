package com.example.game

import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import android.os.Looper
import com.example.data.ai.GeminiRepository
import com.example.data.local.ActionLogRepository
import com.example.data.local.ActionStatus
import com.example.executor.ChatIntentRouter
import com.example.executor.GameActionDecision
import com.example.executor.GameGestureAction
import com.example.executor.ModelRouteTier
import com.example.overlay.AgentExecutionController
import com.example.overlay.AgentFloatingControlManager
import com.example.overlay.FloatingControlCallbacks
import com.example.permissions.PermissionHelper
import com.example.policy.AgentPolicy
import com.example.policy.AgentPromptRules
import com.example.policy.SensitiveActionGate
import com.example.policy.SensitiveActionSource
import com.example.service.GameScreenObservation
import com.example.service.PhoneAgentAccessibilityService
import com.example.service.ScreenStateBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "GeneralGameEngine"

object ForegroundAppPolicy {
    fun shouldShowFloatingOverlay(foregroundPackage: String, agentPackageName: String): Boolean {
        return foregroundPackage.isNotBlank() && foregroundPackage != agentPackageName
    }
}

data class GameLoopResult(
    val completedNaturally: Boolean,
    val stepsExecuted: Int,
    val summaryAr: String
)

data class GestureGateExecutionResult(
    val executed: Boolean,
    val blockedByGate: Boolean = false,
    val blockedByPolicy: Boolean = false,
    val timedOut: Boolean = false,
    val gateReasonAr: String = ""
)

/**
 * محرك لعب عام غير مرتبط بأي لعبة بعينها:
 * - يتحقق من الشاشة الحقيقية عبر شجرة إمكانية الوصول دون اختراع عناصر.
 * - يستخدم التطبيق كالإنسان (نقر، سحب، تمرير، انتظار، رجوع) ويتوقف فوراً عند طلب المستخدم.
 * - يعرض الحبّة العائمة فقط عندما يكون التطبيق المستهدف الخارجي في المقدمة، ويخفيها تماماً داخل تطبيق «Agent ai».
 */
// v1.0.36 (A-04): ملخصا نهاية الجولة — نتيجة فقط بجملة قصيرة واحدة،
// مع عدد الحركات ومؤشر الخطوة التالية؛ بلا مصطلحات داخلية
// («حلقة المراقبة والتنفيذ»). دوال نقية تُفحص مباشرة في الاختبار.
internal fun gameLoopDoneSummary(executedCount: Int): String =
    "انتهت الجولة — نفّذت $executedCount حركات."

internal fun gameLoopEndSummary(executedCount: Int): String =
    "انتهت الجولة ($executedCount حركات) — اضغط «تولّي اللعب» لجولة جديدة أو أرسل توجيهاً."

class GeneralGameEngine(
    private val context: Context,
    private val geminiRepository: GeminiRepository,
    private val actionLogRepository: ActionLogRepository,
    private val agentPolicy: AgentPolicy = AgentPolicy(),
    private val executionController: AgentExecutionController = AgentExecutionController(),
    private val floatingControlManager: AgentFloatingControlManager = AgentFloatingControlManager(context),
    private val sensitiveActionGate: SensitiveActionGate = SensitiveActionGate(agentPolicy),
    private val privacyPreferences: com.example.security.PrivacyPreferences? = null
) {

    @Volatile
    private var currentOverlayStatusAr: String = "الوكيل جاهز"

    /**
     * v1.0.31 fix round 7: run a service call on the main thread WITHOUT
     * posting through Dispatchers.Main when the caller is already on the
     * main thread. Dispatchers.Main ALWAYS posts (HandlerContext.
     * invokeImmediately is false for Dispatchers.Main — verified in
     * kotlinx-coroutines-android 1.10.2 bytecode), so when the calling
     * thread is the main thread blocked inside runBlocking (Robolectric
     * unit tests), the posted runnable can never run: the only thread
     * that pumps the main looper is the blocked one — a deadlock with
     * no timeout on the fresh-capture path (CI run #56:
     * SensitiveActionGateTest.kt:205, 24m21s). The Looper check is
     * evaluated here, in the caller's world — NOT via
     * Dispatchers.Main.immediate, whose cached Handler can belong to a
     * different Robolectric sandbox (Dispatchers.Main is a JVM-global
     * singleton while each test class gets its own sandbox looper). The
     * call runs on the main thread either way, so production behaviour
     * is unchanged: off the main thread the hop is kept.
     */
    private suspend fun <T> runOnMainThread(block: suspend () -> T): T {
        return if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            withContext(Dispatchers.Main) { block() }
        }
    }

    suspend fun resolveForegroundPackage(service: PhoneAgentAccessibilityService): String {
        val fromAccessibility = runOnMainThread {
            service.getActivePackageName()
        }
        if (fromAccessibility.isNotBlank()) return fromAccessibility

        if (PermissionHelper.isUsageAccessGranted(context)) {
            return runCatching {
                val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                    ?: return@runCatching ""
                val end = System.currentTimeMillis()
                val start = end - 15_000L
                val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                    ?: return@runCatching ""
                stats.maxByOrNull { it.lastTimeUsed }?.packageName.orEmpty()
            }.getOrDefault("")
        }
        return ""
    }

    private suspend fun syncFloatingOverlayForCurrentForeground(
        service: PhoneAgentAccessibilityService,
        callbacks: FloatingControlCallbacks
    ): Boolean {
        val foregroundPkg = resolveForegroundPackage(service)
        val isExternal = ForegroundAppPolicy.shouldShowFloatingOverlay(foregroundPkg, context.packageName)
        if (isExternal) {
            floatingControlManager.show(
                initialStatusAr = currentOverlayStatusAr,
                isPaused = executionController.isPaused.value,
                callbacks = callbacks
            )
            floatingControlManager.setHostVisible(true)
        } else {
            floatingControlManager.setHostVisible(false)
        }
        return isExternal
    }

    suspend fun runObserveAndActLoop(
        goalAr: String,
        maxCycles: Int = 10,
        onCycleUpdate: suspend (String) -> Unit,
        callbacks: FloatingControlCallbacks,
        // v1.0.31 (N6): الوضع الفرعي الحالي (يُقرأ في كل دورة —
        // التبديل أثناء اللعب يسري من الدورة التالية).
        subModeProvider: () -> PlaySubMode = { PlaySubMode.DEFAULT },
        arrowEnabledProvider: () -> Boolean = { true },
        // 1.1.3: عند الإيقاف الفوري (إلغاء) لا يعود GameLoopResult،
        // فالملخص الصادق يصل بهذا النداء قبل إعادة رمي الإلغاء.
        onStoppedSummary: (String) -> Unit = {}
    ): GameLoopResult = coroutineScope {
        val service = ScreenStateBridge.getService()
            ?: return@coroutineScope GameLoopResult(
                completedNaturally = false,
                stepsExecuted = 0,
                summaryAr = "يتطلب وضع «العب مع الوكيل» تفعيل خدمة إمكانية الوصول أولاً ليتمكن الوكيل من مشاهدة الشاشة وتنفيذ اللمس والسحب."
            )

        // v1.0.31 (N4): «مساعد اللعبة» لا يدخل حلقة اللعب أبداً؛
        // و«لاعب بطيء» لا يدخل لعبة سريعة معروفة.
        when (PlayModeGates.decideGameplayLoopEntry(subModeProvider(), resolveForegroundPackage(service))) {
            GameplayLoopDecision.DECLINE_ASSISTANT_NO_LOOP -> return@coroutineScope GameLoopResult(
                completedNaturally = false,
                stepsExecuted = 0,
                summaryAr = "توقف اللعب — الوضع الحالي «مساعد اللعبة» لا يدخل حلقة اللعب."
            )
            GameplayLoopDecision.DECLINE_FAST_GAME -> return@coroutineScope GameLoopResult(
                completedNaturally = false,
                stepsExecuted = 0,
                summaryAr = PlayModeGates.fastGameDeclineAr(resolveForegroundPackage(service))
            )
            GameplayLoopDecision.ENTER -> { /* متابعة */ }
        }

        executionController.reset()
        currentOverlayStatusAr = "مراقبة الشاشة..."
        syncFloatingOverlayForCurrentForeground(service, callbacks)

        var consecutiveEmpty = 0
        val visibilityWatcherJob = launch {
            while (isActive) {
                runCatching {
                    val foregroundPkg = resolveForegroundPackage(service)
                    val isExternal = ForegroundAppPolicy.shouldShowFloatingOverlay(foregroundPkg, context.packageName)
                    if (isExternal) {
                        consecutiveEmpty = 0
                        floatingControlManager.show(
                            initialStatusAr = currentOverlayStatusAr,
                            isPaused = executionController.isPaused.value,
                            callbacks = callbacks
                        )
                        floatingControlManager.setHostVisible(true)
                    } else {
                        consecutiveEmpty++
                        if (consecutiveEmpty >= 3 && !floatingControlManager.isMiniChatOpen()) {
                            floatingControlManager.setHostVisible(false)
                        }
                    }
                }
                delay(300L)
            }
        }

        val recentActions = mutableListOf<String>()
        var executedCount = 0
        // وضع اللعب (لعب-2): جلسة بحدود وكشف حلقات ومقاطعات وتقرير.
        val sessionStartMs = System.currentTimeMillis()
        val sessionLimits = PlaySession.Limits()
        val loopDetector = PlaySession.LoopDetector()
        val sessionInterruptions = mutableListOf<PlaySession.Interruption>()
        // لعب-3/4: ذاكرة متعلمة تُحمَّل عند معرفة حزمة اللعبة
        // وتُحفظ عند أي خروج من الحلقة (finally).
        val gameMemoryStore = GameMemoryStore(context)
        var learnedMemory: LearnedGameMemory? = null
        var learnedGenre: GameGenre = GameGenre.UNKNOWN
        val learnedControls = mutableMapOf<String, Int>()
        val learnedWorked = mutableMapOf<String, Int>()
        var learnedStopReason = ""
        fun noteInterruption(kind: PlaySession.Interruption) {
            sessionInterruptions.add(kind)
        }
        // 1.1.3: عدّاد تسليمات — كم مرة أخذ علي التحكم وكم لعب بنفسه.
        val handoverTracker = PlaySession.HandoverTracker()
        val handoverWatcherJob = launch {
            executionController.isHandedOver.collect { handedOver ->
                handoverTracker.onHandedOverChanged(handedOver, System.currentTimeMillis())
            }
        }
        fun sessionSummary(reasonAr: String, natural: Boolean): String =
            PlaySession.sessionReportAr(
                gameLabel = "اللعبة الحالية", goalAr = goalAr,
                actionsExecuted = executedCount,
                durationSeconds = (System.currentTimeMillis() - sessionStartMs) / 1000,
                interruptions = sessionInterruptions,
                stopReasonAr = reasonAr, completedNaturally = natural,
                handovers = handoverTracker.handovers,
                userControlSeconds = handoverTracker.userControlSeconds(System.currentTimeMillis())
            )
        // v1.0.31 (N5): آخر نصيحة مدرب — لمنع التكرار المتتالي.
        var lastCoachAdvice: String? = null
        // v1.0.31 (F6): consecutive cycles whose observation is still
        // the agent's own package (overlay focused) — the old code spun
        // on this forever; at 3 the loop stops honestly instead.
        var consecutiveOwnPackage = 0

        try {
            for (cycle in 1..maxCycles) {
                currentCoroutineContext().ensureActive()
                executionController.awaitIfPaused()

                val isExternal = syncFloatingOverlayForCurrentForeground(service, callbacks)
                if (!isExternal) {
                    onCycleUpdate("أنت داخل «Agent ai» — تم إخفاء الحبّة العائمة، عد إلى التطبيق المستهدف للمتابعة.")
                    executionController.delayRespectingPause(650L)
                    continue
                }

                currentOverlayStatusAr = "مراقبة الشاشة والدورات..."
                floatingControlManager.updateStatus(
                    statusAr = currentOverlayStatusAr,
                    isPaused = executionController.isPaused.value
                )

                val observation = runOnMainThread {
                    service.captureDetailedScreenForGame()
                }
                if (observation == null) {
                    // v1.0.31 (§7.2.3.10): لا خبر = لا رسالة دردشة — النقاط
                    // (§7.3) هي إشارة الانتظار. يُحدَّث سطر الحالة الداخلي
                    // (للتراكب) فقط، بلا منشور GAME_STATUS.
                    currentOverlayStatusAr = "أنتظر استقرار الشاشة..."
                    floatingControlManager.updateStatus(
                        statusAr = currentOverlayStatusAr,
                        isPaused = executionController.isPaused.value
                    )
                    executionController.delayRespectingPause(1000L)
                    continue
                }

                if (!ForegroundAppPolicy.shouldShowFloatingOverlay(observation.snapshot.packageName, context.packageName)) {
                    // v1.0.31 (F6): the old code hid the overlay and
                    // `continue`d FOREVER while the mini-chat was focused
                    // (every observation was the agent's own bar). After
                    // P0-1 this should not happen — but if the foreground
                    // is still our own package, stop honestly after 3
                    // consecutive cycles. One screenshot decides WHICH
                    // honest stop: null = blocked screen, non-null = the
                    // screen is visible as pixels but its buttons are
                    // graphic and untappable this cycle (F9).
                    consecutiveOwnPackage++
                    if (consecutiveOwnPackage >= 3) {
                        val shot = runCatching {
                            runOnMainThread { service.captureScreenshotForModel() }
                        }.getOrNull()
                        val (stopMsg, stopTag) = if (shot == null) {
                            com.example.tools.blockedScreenMessage("") to "SCREEN_BLOCKED_SECURE"
                        } else {
                            "أرى شاشة اللعبة كصورة لكن أزرارها رسومية بلا أسماء مقروءة، فلا أستطيع الضغط عليها بنفسي بعد — اضغط الزر الذي تريده وقل لي ماذا ظهر بعدها." to "GAME_PIXEL_ONLY_SCREEN"
                        }
                        actionLogRepository.logAction(
                            title = "توقف محرك اللعب — شاشة غير مقروءة",
                            details = stopMsg,
                            status = ActionStatus.FAILED,
                            actionType = stopTag
                        )
                        return@coroutineScope GameLoopResult(false, executedCount, stopMsg)
                    }
                    floatingControlManager.setHostVisible(false)
                    executionController.delayRespectingPause(650L)
                    continue
                }
                consecutiveOwnPackage = 0

                if (observation.isNearEmptyTree()) {
                    val emptyMsg = "لا أرى أزرار اللعبة — صف لي مكان الزر"
                    actionLogRepository.logAction(
                        title = "تعذّر رصد أزرار اللعبة",
                        details = emptyMsg,
                        status = ActionStatus.FAILED,
                        actionType = "GAME_NEAR_EMPTY_TREE"
                    )
                    return@coroutineScope GameLoopResult(false, executedCount, emptyMsg)
                }

                if (observation.snapshot.hasSensitiveSecurityField) {
                    val safeMsg = "تم إيقاف محرك اللعب فوراً لحمايتك بعد رصد شاشة حساسة (كلمة مرور/دفع/بصمة)."
                    actionLogRepository.logAction(
                        title = "إيقاف محرك اللعب احترازياً",
                        details = safeMsg,
                        status = ActionStatus.CANCELLED,
                        actionType = "GAME_SAFETY_STOP"
                    )
                    return@coroutineScope GameLoopResult(false, executedCount, safeMsg)
                }

                if (learnedMemory == null && observation.snapshot.packageName.isNotBlank()) {
                    learnedMemory = gameMemoryStore.load(observation.snapshot.packageName)
                    learnedGenre = GameGenreStrategy.detect(
                        learnedMemory?.label.orEmpty(), observation.snapshot.packageName,
                        observation.snapshot.visibleTexts, goalAr
                    )
                    if (learnedGenre == GameGenre.UNKNOWN) {
                        learnedGenre = learnedMemory?.genre ?: GameGenre.UNKNOWN
                    }
                }
                // وضع اللعب: مقاطعات وحدود قبل أي قرار.
                val interruption = PlaySession.detectInterruption(observation.snapshot.visibleTexts)
                if (interruption != PlaySession.Interruption.NONE &&
                    interruption != PlaySession.Interruption.AD
                ) {
                    sessionInterruptions.add(interruption)
                    val stopAr = when (interruption) {
                        PlaySession.Interruption.ENERGY_OUT ->
                            "نفدت الطاقة/المحاولات — توقفت ولم أشترِ طاقة."
                        PlaySession.Interruption.LOGIN ->
                            "ظهرت شاشة تسجيل دخول — لا أسجّل دخولًا نيابة عنك، توقفت."
                        PlaySession.Interruption.UPDATE ->
                            "اللعبة تطلب تحديثًا — توقفت، التحديث قرارك."
                        PlaySession.Interruption.PURCHASE_OFFER ->
                            "ظهر عرض شراء — رفضته وتوقفت بدل النقر قرب الشراء."
                        else -> "مقاطعة: ${PlaySession.interruptionAr(interruption)}"
                    }
                    return@coroutineScope GameLoopResult(false, executedCount, sessionSummary(stopAr, false))
                }
                if (interruption == PlaySession.Interruption.AD) {
                    sessionInterruptions.add(interruption)
                    onCycleUpdate("أنتظر انتهاء الإعلان — لا أنقر عليه.")
                    executionController.delayRespectingPause(3000L)
                    continue
                }
                if (!sessionLimits.allowCompetitive &&
                    PlaySession.looksCompetitive(observation.snapshot.visibleTexts)
                ) {
                    return@coroutineScope GameLoopResult(
                        false, executedCount,
                        sessionSummary("ظهر وضع تنافسي/مصنّف — الافتراضي عندي لا ألعبه حماية لحسابك، توقفت.", false)
                    )
                }
                if ((System.currentTimeMillis() - sessionStartMs) / 60000 >= sessionLimits.maxMinutes ||
                    executedCount >= sessionLimits.maxActions
                ) {
                    return@coroutineScope GameLoopResult(
                        true, executedCount,
                        sessionSummary("بلغت حد الجلسة (${sessionLimits.maxMinutes} دقيقة/${sessionLimits.maxActions} حركة).", true)
                    )
                }

                // v1.0.31 (N6): الوضع الفرعي يُقرأ في كل دورة —
                // التبديل أثناء اللعب يسري فوراً من الدورة التالية.
                val subMode = subModeProvider()
                if (subMode == PlaySubMode.GAME_ASSISTANT) {
                    // بدّل علي إلى «مساعد اللعبة» أثناء الحلقة:
                    // الخروج عند حد الدورة التالية برسالة عادية.
                    return@coroutineScope GameLoopResult(
                        completedNaturally = false,
                        stepsExecuted = executedCount,
                        summaryAr = "توقفت عن اللعب — بدّلت إلى «مساعد اللعبة»."
                    )
                }
                if (subMode == PlaySubMode.SLOW_PLAYER &&
                    GamePace.isKnownFastGame(observation.snapshot.packageName)
                ) {
                    return@coroutineScope GameLoopResult(
                        completedNaturally = false,
                        stepsExecuted = executedCount,
                        summaryAr = PlayModeGates.fastGameDeclineAr(observation.snapshot.packageName)
                    )
                }

                executionController.awaitIfPaused()
                currentOverlayStatusAr = "يفكر في الحركة التالية"
                floatingControlManager.updateStatus(
                    statusAr = currentOverlayStatusAr,
                    isPaused = executionController.isPaused.value
                )

                val isPrivacyOn = privacyPreferences?.isPrivacyModeEnabled() == true
                val prompt = buildGameObservationPrompt(
                    goalAr, observation, recentActions, cycle, isPrivacyOn,
                    memoryContextAr = learnedMemory?.promptContextAr().orEmpty(),
                    strategyAr = GameGenreStrategy.strategyAr(learnedGenre)
                )
                // فشل النموذج/الشبكة منتصف الجلسة: توقف بتقرير جلسة
                // صادق بعدد الحركات، لا استثناء يفقد ملخص ما نُفّذ.
                // الإلغاء وحده يمر كما هو.
                val rawDecision = try {
                    geminiRepository.conversationalReply(
                        userMessage = prompt,
                        // v1.0.31 (N9): تعليم الوضع الفرعي في كل دورة.
                        contextSummary = AgentPromptRules.enrichGameContextSummary(
                            observation.toPromptSummary(isPrivacyOn),
                            subModeInstruction = subMode.promptInstructionAr
                        ),
                        modelTier = ModelRouteTier.FLASH
                    )
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    learnedStopReason = "انتهت مهلة رد النموذج"
                    return@coroutineScope GameLoopResult(
                        false, executedCount,
                        sessionSummary(
                            "انتهت مهلة رد النموذج أثناء اللعب فتوقفت — تحقق من الاتصال ثم قل «كمّل أنت» لأتابع من هنا.",
                            false
                        )
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val category = com.example.security.classifyModelError(e).category.titleAr
                    learnedStopReason = category
                    return@coroutineScope GameLoopResult(
                        false, executedCount,
                        sessionSummary(
                            "تعذّر الحصول على قرار الحركة التالية ($category) فتوقفت — تحقق من الاتصال ثم قل «كمّل أنت» لأتابع من هنا.",
                            false
                        )
                    )
                }
                val decision = ChatIntentRouter.parseGameActionDecision(rawDecision)

                // v1.0.31 (N5): «مدرب» يراقب وينصح فقط — لا ينفّذ.
                // نصيحة قصيرة واحدة في الدورة؛ تُتخطّى إن كانت فارغة
                // أو مكررة (لا رسائل متطابقة متتالية).
                if (subMode == PlaySubMode.COACH &&
                    decision.action != GameGestureAction.WAIT &&
                    decision.action != GameGestureAction.DONE
                ) {
                    val advice = decision.reasonAr.ifBlank { decision.targetText }
                    if (advice.isNotBlank() && advice != lastCoachAdvice) {
                        lastCoachAdvice = advice
                        onCycleUpdate("نصيحة: $advice")
                    }
                    executionController.delayRespectingPause(1000L)
                    continue
                }

                val actionPolicy = agentPolicy.validateAction(
                    actionType = when (decision.action) {
                        GameGestureAction.TAP_TEXT, GameGestureAction.TAP_XY -> com.example.model.StepActionType.TAP_ELEMENT
                        GameGestureAction.SCROLL, GameGestureAction.SWIPE -> com.example.model.StepActionType.SCROLL_SCREEN
                        else -> null
                    },
                    targetText = decision.targetText,
                    description = decision.reasonAr,
                    targetAppName = observation.snapshot.packageName
                )
                if (!actionPolicy.allowed) {
                    val blockedMsg = "توقف اللعب وفق سياسة الأمان (${actionPolicy.violationCategory?.titleAr ?: actionPolicy.reasonAr})."
                    actionLogRepository.logAction(
                        title = "إيقاف حركة مخالفة للسياسة",
                        details = blockedMsg,
                        status = ActionStatus.CANCELLED,
                        actionType = "GAME_POLICY_BLOCKED"
                    )
                    return@coroutineScope GameLoopResult(false, executedCount, blockedMsg)
                }

                if (decision.action == GameGestureAction.DONE) {
                    val doneMsg = decision.reasonAr.ifBlank {
                        gameLoopDoneSummary(executedCount)
                    }
                    actionLogRepository.logAction(
                        title = "اكتمال جولة «العب مع الوكيل»",
                        details = doneMsg,
                        status = ActionStatus.SUCCESS,
                        actionType = "GAME_LOOP_DONE"
                    )
                    return@coroutineScope GameLoopResult(true, executedCount, doneMsg)
                }

                executionController.awaitIfPaused()
                if (!syncFloatingOverlayForCurrentForeground(service, callbacks)) {
                    executionController.delayRespectingPause(500L)
                    continue
                }

                currentOverlayStatusAr = decision.reasonAr.ifBlank { "ينفّذ الحركة التالية" }
                floatingControlManager.updateStatus(
                    statusAr = currentOverlayStatusAr,
                    isPaused = executionController.isPaused.value
                )

                // v1.0.31 (A2): السهم يشير إلى الهدف قبل كل حركة
                // (400ms ليراه علي قبل أن تتحرك). لا يُخفى بين الدورات؛
                // dismiss() في finally يزيله عند انتهاء الحلقة.
                if (arrowEnabledProvider() &&
                    decision.action != GameGestureAction.WAIT &&
                    decision.action != GameGestureAction.DONE
                ) {
                    pointArrowAtGameDecision(service, decision, observation)
                    delay(400L)
                }

                val gestureResult = executeGameDecisionWithGate(service, decision, observation)
                if (gestureResult.blockedByPolicy) {
                    return@coroutineScope GameLoopResult(
                        completedNaturally = false,
                        stepsExecuted = executedCount,
                        summaryAr = gestureResult.gateReasonAr.ifBlank { "توقف اللعب وفق سياسة الأمان." }
                    )
                }
                val gestureOk = gestureResult.executed
                if (gestureOk) {
                    executedCount++
                    if (decision.targetText.isNotBlank()) {
                        learnedControls.merge(decision.targetText.take(40), 1, Int::plus)
                    }
                    val workedKey = decision.action.name + ": " +
                        decision.reasonAr.ifBlank { decision.targetText }.take(60)
                    if (workedKey.length > decision.action.name.length + 2) {
                        learnedWorked.merge(workedKey, 1, Int::plus)
                    }
                }
                val stepDesc = buildString {
                    append("خطوة $cycle (${decision.action.name}): ")
                    append(decision.reasonAr.ifBlank { decision.targetText.ifBlank { "تنفيذ إيماءة على الشاشة" } })
                    append(
                        when {
                            gestureOk -> " ✓"
                            gestureResult.blockedByGate -> " (${gestureResult.gateReasonAr})"
                            else -> " (لم تستجب الشاشة أو لم أجد العنصر)"
                        }
                    )
                }
                if (loopDetector.record(
                        PlaySession.fingerprint(observation.snapshot.visibleTexts),
                        decision.action.name + decision.targetText
                    )
                ) {
                    return@coroutineScope GameLoopResult(
                        false, executedCount,
                        sessionSummary("علقت في حلقة: نفس الشاشة ونفس الحركة ثلاث مرات بلا تقدّم — توقفت بدل الطحن.", false)
                    )
                }
                recentActions.add(stepDesc)
                if (recentActions.size > 4) recentActions.removeAt(0)
                onCycleUpdate(stepDesc)

                executionController.delayRespectingPause(1000L)
            }

            val endSummary = sessionSummary(gameLoopEndSummary(executedCount), true)
            actionLogRepository.logAction(
                title = "جولة «العب مع الوكيل» ($executedCount حركات)",
                details = endSummary,
                status = ActionStatus.SUCCESS,
                actionType = "GAME_LOOP_COMPLETE"
            )
            return@coroutineScope GameLoopResult(true, executedCount, endSummary)
        } catch (e: CancellationException) {
            // 1.1.3: إيقاف فوري بضغطة علي لا يعني جلسة بلا ملخص —
            // ملخص صادق (حركات/مدة/تسليمات/صفر صرف) يُسجَّل ويُسلَّم
            // قبل إعادة رمي الإلغاء كما يجب.
            val stoppedSummary = sessionSummary(
                "أوقفتَ الجلسة فورًا بزر الإيقاف — توقفت عند آخر حركة مؤكدة ولم ألمس شيئًا بعدها.",
                false
            )
            runCatching { onStoppedSummary(stoppedSummary) }
            withContext(kotlinx.coroutines.NonCancellable) {
                runCatching {
                    actionLogRepository.logAction(
                        title = "جلسة لعب أُوقفت فورًا ($executedCount حركات)",
                        details = stoppedSummary,
                        status = ActionStatus.CANCELLED,
                        actionType = "GAME_LOOP_STOPPED"
                    )
                }
            }
            throw e
        } finally {
            handoverWatcherJob.cancel()
            // لعب-3: حفظ الذاكرة المتعلمة مهما كان سبب الخروج.
            runCatching {
                learnedMemory?.let { mem ->
                    if (executedCount > 0 || sessionInterruptions.isNotEmpty()) {
                        gameMemoryStore.save(
                            mem.mergedWithSession(
                                genreNow = learnedGenre,
                                actions = executedCount,
                                controlsNow = learnedControls,
                                workedNow = learnedWorked,
                                interruptionsNow = sessionInterruptions
                                    .filter { it != PlaySession.Interruption.NONE }
                                    .groupingBy { PlaySession.interruptionAr(it) }.eachCount(),
                                goalAr = goalAr,
                                stopReasonAr = learnedStopReason,
                                nowMs = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
            visibilityWatcherJob.cancel()
            floatingControlManager.dismiss()
        }
    }

    internal fun findObservedElementLabel(
        observation: GameScreenObservation?,
        targetText: String,
        requestedX: Float,
        requestedY: Float
    ): String {
        val elements = observation?.elements.orEmpty()
        if (elements.isEmpty()) return ""
        val cleanQuery = targetText.trim()
        if (cleanQuery.isNotEmpty()) {
            val matchedByText = elements.firstOrNull { el ->
                el.label.isNotBlank() &&
                    el.label != "عنصر تفاعلي" &&
                    (el.label.contains(cleanQuery, ignoreCase = true) ||
                        cleanQuery.contains(el.label, ignoreCase = true))
            }
            if (matchedByText != null) return matchedByText.label
        }
        val matchedByCoords = elements.firstOrNull { el ->
            kotlin.math.abs(el.centerXRatio - requestedX) <= 0.08f &&
                kotlin.math.abs(el.centerYRatio - requestedY) <= 0.08f
        }
        return matchedByCoords?.label?.takeIf { it != "عنصر تفاعلي" }.orEmpty()
    }

    suspend fun executeMiniChatDirectiveAction(
        service: PhoneAgentAccessibilityService,
        directive: GeminiRepository.MiniChatDirectiveResult,
        observation: GameScreenObservation? = null
    ): Boolean {
        return executeMiniChatDirectiveWithGate(service, directive, observation).executed
    }

    suspend fun executeMiniChatDirectiveWithGate(
        service: PhoneAgentAccessibilityService,
        directive: GeminiRepository.MiniChatDirectiveResult,
        observation: GameScreenObservation? = null
    ): GestureGateExecutionResult {
        if (!directive.shouldAct) {
            return GestureGateExecutionResult(executed = false)
        }

        // v1.0.31 (G1/G5): إعادة التقاط طازجة قبل التنفيذ — لا نقرة
        // تنفَّذ من ملاحظة أقدم من النقرة نفسها؛ وتغيّر مادي في
        // الشاشة يُلغي التوجيه بدل النقر على هدف قديم.
        val freshObservation = runOnMainThread {
            service.captureDetailedScreenForGame()
        } ?: observation
        if (isMaterialScreenChange(observation, freshObservation)) {
            actionLogRepository.logAction(
                title = "أُلغي توجيه الدردشة — تغيّرت الشاشة",
                details = "تغيّرت الشاشة منذ اتخاذ القرار، فأُلغي التوجيه بدل النقر على هدف قديم.",
                status = ActionStatus.CANCELLED,
                actionType = "MINI_CHAT_STALE_OBSERVATION"
            )
            return GestureGateExecutionResult(executed = false)
        }

        val observedLabel = findObservedElementLabel(
            observation = freshObservation,
            targetText = directive.targetText,
            requestedX = directive.x,
            requestedY = directive.y
        )
        val gateResult = sensitiveActionGate.authorizeGestureAction(
            source = SensitiveActionSource.MINI_CHAT,
            action = directive.action,
            targetText = directive.targetText,
            inputText = directive.inputText,
            reasonAr = directive.replyOneLineAr,
            observedTargetLabel = observedLabel,
            targetAppName = freshObservation?.snapshot?.packageName.orEmpty()
        )
        if (!gateResult.approved) {
            val tag = when {
                gateResult.blockedByPolicy -> "MINI_CHAT_POLICY_BLOCKED"
                gateResult.timedOut -> "MINI_CHAT_APPROVAL_TIMEOUT"
                else -> "MINI_CHAT_USER_REJECTED"
            }
            actionLogRepository.logAction(
                title = "منع تنفيذ توجيه شريط الدردشة",
                details = gateResult.reasonAr,
                status = ActionStatus.CANCELLED,
                actionType = tag
            )
            return GestureGateExecutionResult(
                executed = false,
                blockedByGate = true,
                blockedByPolicy = gateResult.blockedByPolicy,
                timedOut = gateResult.timedOut,
                gateReasonAr = gateResult.reasonAr
            )
        }

        val beforeTexts = freshObservation?.snapshot?.visibleTexts.orEmpty().toSet()
        val executed = when (directive.action) {
            "TAP_TEXT" -> {
                val clicked = runOnMainThread {
                    directive.targetText.isNotBlank() && service.findAndClickHumanLike(directive.targetText)
                }
                if (clicked) {
                    true
                } else {
                    val revalidated = PlayModeGates.revalidateTarget(
                        fresh = freshObservation,
                        targetText = directive.targetText,
                        requestedX = directive.x,
                        requestedY = directive.y
                    )
                    if (revalidated == null) false
                    else service.performTapAt(revalidated.first, revalidated.second)
                }
            }
            "TAP_XY" -> {
                val revalidated = PlayModeGates.revalidateTarget(
                    fresh = freshObservation,
                    targetText = directive.targetText,
                    requestedX = directive.x,
                    requestedY = directive.y
                )
                if (revalidated == null) false
                else service.performTapAt(revalidated.first, revalidated.second)
            }
            "SWIPE" -> service.performSwipe(directive.x, directive.y, directive.endX, directive.endY)
            "SCROLL" -> runOnMainThread {
                service.scrollForward()
            } || service.performSwipe(0.5f, 0.78f, 0.5f, 0.28f)
            "INPUT_TEXT" -> runOnMainThread {
                val textToType = directive.inputText.ifBlank { directive.targetText }
                textToType.isNotBlank() && service.findAndInputText(directive.targetText, textToType)
            }
            "BACK" -> runOnMainThread {
                service.navigateBack()
            }
            else -> false
        }
        // v1.0.31 (G4): تحقق بعد النقر النصي — نصوص لم تتغير أبداً
        // تعني أن النقر لم يفعل شيئاً؛ لا يُسجَّل نجاحاً.
        if (executed && directive.action == "TAP_TEXT") {
            delay(700L)
            val after = runOnMainThread { service.captureDetailedScreenForGame() }
            val afterTexts = after?.snapshot?.visibleTexts.orEmpty().toSet()
            if (after != null && afterTexts == beforeTexts) {
                actionLogRepository.logAction(
                    title = "نقر لم يغيّر الشاشة",
                    details = "نقرت «${directive.targetText}» لكن نصوص الشاشة لم تتغير — لم يُسجَّل نجاحاً.",
                    status = ActionStatus.FAILED,
                    actionType = "MINI_CHAT_TAP_NO_CHANGE"
                )
                return GestureGateExecutionResult(executed = false)
            }
        }
        return GestureGateExecutionResult(executed = executed)
    }

    private fun buildGameObservationPrompt(
        goalAr: String,
        observation: GameScreenObservation,
        recentActions: List<String>,
        cycle: Int,
        privacyMode: Boolean = false,
        memoryContextAr: String = "",
        strategyAr: String = ""
    ): String {
        val scrubbedGoal = com.example.security.SensitiveDataScrubber.scrub(goalAr)
        val scrubbedActions = recentActions.map { com.example.security.SensitiveDataScrubber.scrub(it) }
        val historyText = if (scrubbedActions.isEmpty()) "لا يوجد" else scrubbedActions.joinToString(" -> ")
        return """
            أنت محرك لعب عام يتصرف كالإنسان داخل أي تطبيق أو لعبة. التزم بقواعد السلوك:
            - تحقق من الشاشة الحقيقية أولاً ولا تخترع أزراراً أو نصوصاً غير موجودة.
            - نفّذ حركة واحدة تشبه تصرف الإنسان في كل دورة، وتوقف فوراً إذا طُلب منك.
            - كن صريحاً وواضحاً: إذا لم تكن متأكداً أو احتارت عليك الشاشة، اختر action="WAIT" واذكر في reasonAr باختصار أنك غير متأكد واطلب توضيحاً بدل التخمين.
            هدف المستخدم: $scrubbedGoal
            $strategyAr
            $memoryContextAr
            حدود صلبة: صفر شراء وصفر صرف عملات مميزة ولا لعب تنافسي/مصنّف؛ عند عرض شراء أو طاقة نافدة اختر WAIT أو DONE واشرح.
            رقم الدورة: $cycle
            آخر الحركات المنفذة: $historyText
            الشاشة الحالية:
            ${observation.toPromptSummary(privacyMode)}

            أجب بصيغة JSON فقط بدون شرح إضافي لاختيار حركة واحدة مما يلي:
            {"action":"TAP_TEXT|TAP_XY|SWIPE|SCROLL|BACK|WAIT|DONE","text":"النص الدقيق للزر إن وجد","x":0.5,"y":0.5,"endX":0.5,"endY":0.2,"reasonAr":"شرح عربي قصير وواضح لما تفعله الآن"}
        """.trimIndent()
    }

    internal suspend fun executeGameDecision(
        service: PhoneAgentAccessibilityService,
        decision: GameActionDecision,
        observation: GameScreenObservation? = null
    ): Boolean {
        return executeGameDecisionWithGate(service, decision, observation).executed
    }

    internal suspend fun executeGameDecisionWithGate(
        service: PhoneAgentAccessibilityService,
        decision: GameActionDecision,
        observation: GameScreenObservation? = null
    ): GestureGateExecutionResult {
        if (decision.action == GameGestureAction.WAIT) {
            executionController.delayRespectingPause(700L)
            return GestureGateExecutionResult(executed = true)
        }
        if (decision.action == GameGestureAction.DONE) {
            return GestureGateExecutionResult(executed = true)
        }

        // v1.0.31 (G1/G5): إعادة التقاط طازجة قبل التنفيذ — لا نقرة
        // تنفَّذ من ملاحظة أقدم من النقرة نفسها؛ وتغيّر مادي في
        // الشاشة يُلغي القرار بدل النقر على هدف قديم.
        val freshObservation = runOnMainThread {
            service.captureDetailedScreenForGame()
        } ?: observation
        if (isMaterialScreenChange(observation, freshObservation)) {
            actionLogRepository.logAction(
                title = "أُلغيت حركة — تغيّرت الشاشة",
                details = "تغيّرت الشاشة منذ اتخاذ القرار، فأُلغيت الحركة بدل النقر على هدف قديم.",
                status = ActionStatus.CANCELLED,
                actionType = "GAME_STALE_OBSERVATION"
            )
            return GestureGateExecutionResult(executed = false)
        }

        val observedLabel = findObservedElementLabel(
            observation = freshObservation,
            targetText = decision.targetText,
            requestedX = decision.x,
            requestedY = decision.y
        )
        val gateResult = sensitiveActionGate.authorizeGestureAction(
            source = SensitiveActionSource.GAMEPLAY_LOOP,
            action = decision.action.name,
            targetText = decision.targetText,
            reasonAr = decision.reasonAr,
            observedTargetLabel = observedLabel,
            targetAppName = freshObservation?.snapshot?.packageName.orEmpty()
        )
        if (!gateResult.approved) {
            val tag = when {
                gateResult.blockedByPolicy -> "GAME_POLICY_BLOCKED"
                gateResult.timedOut -> "GAME_APPROVAL_TIMEOUT"
                else -> "GAME_USER_REJECTED"
            }
            actionLogRepository.logAction(
                title = "منع حركة في حلقة اللعب",
                details = gateResult.reasonAr,
                status = ActionStatus.CANCELLED,
                actionType = tag
            )
            return GestureGateExecutionResult(
                executed = false,
                blockedByGate = true,
                blockedByPolicy = gateResult.blockedByPolicy,
                timedOut = gateResult.timedOut,
                gateReasonAr = gateResult.reasonAr
            )
        }

        val beforeTexts = freshObservation?.snapshot?.visibleTexts.orEmpty().toSet()
        val executed = when (decision.action) {
            GameGestureAction.TAP_TEXT -> {
                val clicked = runOnMainThread {
                    decision.targetText.isNotBlank() && service.findAndClickHumanLike(decision.targetText)
                }
                if (clicked) {
                    true
                } else {
                    val revalidated = PlayModeGates.revalidateTarget(
                        fresh = freshObservation,
                        targetText = decision.targetText,
                        requestedX = decision.x,
                        requestedY = decision.y
                    )
                    if (revalidated == null) false
                    else service.performTapAt(revalidated.first, revalidated.second)
                }
            }
            GameGestureAction.TAP_XY -> {
                val revalidated = PlayModeGates.revalidateTarget(
                    fresh = freshObservation,
                    targetText = decision.targetText,
                    requestedX = decision.x,
                    requestedY = decision.y
                )
                if (revalidated == null) false
                else service.performTapAt(revalidated.first, revalidated.second)
            }
            GameGestureAction.SWIPE -> service.performSwipe(decision.x, decision.y, decision.endX, decision.endY)
            GameGestureAction.SCROLL -> runOnMainThread {
                service.scrollForward()
            } || service.performSwipe(0.5f, 0.78f, 0.5f, 0.28f)
            GameGestureAction.BACK -> runOnMainThread {
                service.navigateBack()
            }
            else -> false
        }
        // v1.0.31 (G4): تحقق بعد النقر النصي — نصوص لم تتغير أبداً
        // تعني أن النقر لم يفعل شيئاً؛ لا يُسجَّل نجاحاً.
        if (executed && decision.action == GameGestureAction.TAP_TEXT) {
            delay(700L)
            val after = runOnMainThread { service.captureDetailedScreenForGame() }
            val afterTexts = after?.snapshot?.visibleTexts.orEmpty().toSet()
            if (after != null && afterTexts == beforeTexts) {
                actionLogRepository.logAction(
                    title = "نقر لم يغيّر الشاشة",
                    details = "نقرت «${decision.targetText}» لكن نصوص الشاشة لم تتغير — لم يُسجَّل نجاحاً.",
                    status = ActionStatus.FAILED,
                    actionType = "GAME_TAP_NO_CHANGE"
                )
                return GestureGateExecutionResult(executed = false)
            }
        }
        return GestureGateExecutionResult(executed = executed)
    }

    /**
     * v1.0.31 (A2): السهم إلى هدف قرار اللعب قبل تنفيذه — تسمية
     * طازجة، أو مستطيل حول نقطة الإحداثيات، أو تسمية فقط
     * (تمرير/رجوع/انتظار). غياب الهدف أو إذن التراكب لا يوقف
     * التنفيذ أبداً.
     */
    private suspend fun pointArrowAtGameDecision(
        service: PhoneAgentAccessibilityService,
        decision: GameActionDecision,
        observation: GameScreenObservation?
    ) {
        val rect: android.graphics.Rect? = when (decision.action) {
            GameGestureAction.TAP_TEXT -> runOnMainThread {
                service.findTargetBounds(decision.targetText)
            }
            GameGestureAction.TAP_XY, GameGestureAction.SWIPE -> {
                val dm = context.resources.displayMetrics
                val r = PlayModeGates.coordinateRectForTap(
                    decision.x, decision.y, dm.widthPixels, dm.heightPixels, 48
                )
                android.graphics.Rect(r.left, r.top, r.right, r.bottom)
            }
            else -> null
        }
        floatingControlManager.pointExecutionArrowAt(
            target = rect,
            stepAr = decision.targetText.ifBlank {
                decision.reasonAr.ifBlank { decision.action.name }
            }
        )
    }

    /** v1.0.31 (G5): تغيّر مادي = أقل من نصف نصوص الملاحظة القديمة باقية في الطازجة. */
    private fun isMaterialScreenChange(
        old: GameScreenObservation?,
        fresh: GameScreenObservation?
    ): Boolean {
        val oldTexts = old?.snapshot?.visibleTexts.orEmpty().toSet()
        val freshTexts = fresh?.snapshot?.visibleTexts.orEmpty().toSet()
        if (oldTexts.isEmpty() || freshTexts.isEmpty()) return false
        return oldTexts.intersect(freshTexts).size * 2 < oldTexts.size
    }
}
