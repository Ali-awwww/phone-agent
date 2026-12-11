package com.example.policy

import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import kotlinx.coroutines.withTimeoutOrNull

enum class SensitiveActionSource(val titleAr: String) {
    PLAN_STEP("خطة التنفيذ"),
    MINI_CHAT("شريط الدردشة المصغّر"),
    GAMEPLAY_LOOP("محرك اللعب والتفاعل")
}

data class SensitiveActionRequest(
    val source: SensitiveActionSource,
    val actionType: StepActionType?,
    val titleAr: String,
    val descriptionAr: String,
    val targetText: String = "",
    val targetAppName: String = "",
    val safetyReasonAr: String = "",
    val step: AgentPlanStep? = null,
    val plan: AgentPlan? = null,
    val nextStep: AgentPlanStep? = null,
    // v1.0.27 (117): true only when the gate's isGraduatableLowRisk
    // allows graduated consent for this step — the dialog then offers
    // «لهذه المحادثة» / «دائماً» next to the plain once-only approval.
    val graduatedOptionsAllowed: Boolean = false,
    // 1.0.87: وصف نطاق السماح الدائم بالضبط («الضغط داخل
    // تطبيق واتساب فقط») — يظهر في حوار الموافقة قبل المنح.
    val graduatedScopeAr: String = ""
)

/**
 * تصريح موافقة أحادي الاستخدام مرتبط بخطوة واحدة محددة فقط،
 * لا يمكن إعادة استخدامه لخطوة لاحقة في الخطة بأي حال.
 */
class GateApprovalToken internal constructor(
    val stepNumber: Int,
    val actionType: StepActionType,
    val targetQueryOrText: String
) {
    @Volatile
    private var consumed: Boolean = false

    internal fun consumeIfValidFor(step: AgentPlanStep): Boolean {
        synchronized(this) {
            if (consumed) return false
            if (step.stepNumber != stepNumber ||
                step.actionType != actionType ||
                step.targetQueryOrText != targetQueryOrText
            ) {
                return false
            }
            consumed = true
            return true
        }
    }

    val isConsumed: Boolean
        get() = consumed
}

data class GateAuthorizationResult(
    val approved: Boolean,
    val requiresApproval: Boolean,
    val blockedByPolicy: Boolean = false,
    val timedOut: Boolean = false,
    val violationCategory: ForbiddenCategory? = null,
    val reasonAr: String = "",
    val approvalToken: GateApprovalToken? = null
)

fun interface SensitiveApprovalHandler {
    suspend fun requestApproval(request: SensitiveActionRequest): Boolean
}

/**
 * بوابة الموافقة الموحّدة في طبقة التنفيذ:
 * تمر عبرها جميع مسارات التنفيذ (خطوات الخطة، شريط الدردشة المصغّر، وحلقة اللعب)
 * وتفرض فحص السياسة على مستوى الأفعال، وقائمة العناصر الحساسة، ومهلة 120 ثانية،
 * والإغلاق الآمن (Fail-Closed) عند غياب معالج الموافقة أو انتهاء المهلة.
 */
class SensitiveActionGate(
    private val agentPolicy: AgentPolicy = AgentPolicy(),
    initialApprovalHandler: SensitiveApprovalHandler? = null,
    val approvalTimeoutMs: Long = DEFAULT_APPROVAL_TIMEOUT_MS
) {
    companion object {
        const val DEFAULT_APPROVAL_TIMEOUT_MS: Long = 120_000L

        private val SENSITIVE_TAP_PATTERNS: List<Regex> = listOf(
            // العربية: إرسال، حذف، تأكيد، دفع، شراء، تحويل، إزالة، تثبيت، موافق، سماح، نشر
            Regex("(?:^|\\s)(?:ال)?(?:ارسال|ارسل)(?:\\s|$)"),
            Regex("(?:^|\\s)(?:ال)?(?:حذف|احذف)(?:\\s|$)"),
            Regex("(?:^|\\s)(?:ال)?(?:تاكيد|اكد)(?:\\s|$)"),
            Regex("(?:^|\\s)(?:ال)?(?:دفع|ادفع|سدد|تسديد)(?:\\s|$)"),
            Regex("(?:^|\\s)(?:ال)?(?:شراء|اشتري|اشتر)(?:\\s|$)"),
            // v1.0.29 (154): tap layer matches the gate — booking («احجز»),
            // top-up («اشحن») and subscription («اشتراك») taps need
            // approval exactly like a buy tap. «اطلب» is food-order only
            // (bare «اطلب المساعدة» stays allowed, mirroring the gate).
            Regex("(?:^|\\s)(?:ال)?(?:احجز|حجز)(?:\\s|$)"),
            Regex("(?:^|\\s)(?:ال)?(?:اشحن|شحن)(?:\\s|$)"),
            Regex("(?:^|\\s)(?:ال)?(?:اشتراك)(?:\\s|$)"),
            Regex("اطلب\\s+(?:بيتزا|طعام|اكل|وجبه|سندويش|برجر|شاورما|قهوه|عصير|مشروب|حلويات|خبز|دواء|ادويه|فطور|غداء|عشاء)"),
            Regex("(?:^|\\s)(?:ال)?(?:تحويل|حول)(?:\\s|$)"),
            Regex("(?:^|\\s)(?:ال)?(?:ازالة|ازل|الغاء\\s*تثبيت)(?:\\s|$)"),
            Regex("(?:^|\\s)(?:سماح|موافق|تسليم|نشر|مشاركة)(?:\\s|$)"),
            // الإنجليزية
            Regex("\\b(?:send|delete|remove|confirm|pay|purchase|buy|transfer|uninstall|submit|allow|grant|post|publish|erase)\\b", RegexOption.IGNORE_CASE)
        )
    }

    @Volatile
    private var approvalHandler: SensitiveApprovalHandler? = initialApprovalHandler

    // v1.0.27 (117): graduated consent. The store is owned here (one
    // gate instance is shared by AppContainer between the ViewModel
    // and the CommandExecutor, so both see the same grants). Session
    // grants live in memory only; ALWAYS grants persist through the
    // delegate the ViewModel injects in init — without it, ALWAYS
    // degrades to session-only (the store still works).
    private val graduationStore = GraduatedApprovalStore()

    @Volatile
    private var graduationPersistence: GraduationPersistence? = null

    // 1.0.87: شفافية — كل تنفيذ بسماح دائم/جلسة بلا سؤال
    // يُبلَّغ هنا ليُسجَّل في تاريخ المهام (ماذا نُفّذ ومتى).
    @Volatile
    var onGrantUsed: ((fingerprint: String, step: AgentPlanStep) -> Unit)? = null

    fun setApprovalHandler(handler: SensitiveApprovalHandler?) {
        approvalHandler = handler
    }

    fun setGraduationPersistence(persistence: GraduationPersistence?) {
        graduationPersistence = persistence
        if (persistence != null) {
            val stored = runCatching { persistence.loadAlwaysGrants() }
                .getOrDefault(emptyMap())
            graduationStore.loadPersisted(stored)
        }
    }

    /**
     * v1.0.27 (117): is this step eligible for graduated consent?
     * Exactly ONE low-risk class for this cycle: OPEN_APP (opening an
     * app changes nothing by itself; the user still sees the app open
     * and can close it). Everything else — SEND_MESSAGE, CHANGE_SETTING,
     * TAP_ELEMENT, INPUT_TEXT, SCROLL_SCREEN, SET_ALARM, SET_REMINDER,
     * and any step whose target trips the sensitive-tap patterns — is
     * never graduated, however often it repeats.
     */
    fun isGraduatableLowRisk(step: AgentPlanStep): Boolean {
        if (graduationFingerprint(step) == null) return false
        return when (step.actionType) {
            StepActionType.OPEN_APP -> !isSensitiveTapTarget(
                step.targetQueryOrText, step.titleAr, step.descriptionAr
            )
            // Slice 3: send only to the exact named recipient, and
            // never when the step text trips hard-sensitive patterns
            // (payment/password/delete/transfer…). The send verb
            // itself is expected, so it is excluded from the check.
            StepActionType.SEND_MESSAGE ->
                step.recipientAr.isNotBlank() &&
                    !isHardSensitiveText(step.titleAr, step.descriptionAr, step.targetQueryOrText)
            // Slice 3: toggle only a named benign setting.
            StepActionType.CHANGE_SETTING ->
                benignSettingKey(step) != null &&
                    !isSensitiveTapTarget(step.titleAr, step.descriptionAr)
            // 1.0.87: ضغط/كتابة داخل تطبيق محدد بالاسم — فقط
            // حين الهدف نفسه غير حساس (زر إرسال/حذف/دفع لا
            // يُسمح دائمًا أبدًا ويبقى بسؤال كل مرة).
            StepActionType.TAP_ELEMENT, StepActionType.INPUT_TEXT ->
                step.targetAppName.isNotBlank() &&
                    !isSensitiveTapTarget(
                        step.targetQueryOrText, step.targetLabelAr,
                        step.titleAr, step.descriptionAr
                    ) &&
                    !isHardSensitiveText(
                        step.titleAr, step.descriptionAr,
                        step.targetQueryOrText, step.inputTextAr
                    )
            // 1.0.87: أداة موصّل MCP محددة بالاسم باختيار علي
            // الصريح — إلا إن دلّ اسمها/وسائطها على حد صلب
            // (حذف/دفع/كلمة مرور) فتبقى بموافقة كل مرة.
            StepActionType.CONNECTOR_TOOL ->
                step.connectorId.isNotBlank() &&
                    step.connectorToolName.isNotBlank() &&
                    !isHardSensitiveText(
                        step.connectorToolName, step.titleAr,
                        step.descriptionAr, step.targetQueryOrText,
                        step.connectorArgsJson
                    )
            else -> false
        }
    }

    /** Benign settings eligible for graduated consent (Slice 3). */
    private fun benignSettingKey(step: AgentPlanStep): String? {
        val text = agentPolicy.normalizeArabic(
            "${step.targetQueryOrText} ${step.titleAr} ${step.descriptionAr}"
        )
        val benign = listOf(
            "wifi" to listOf("واي فاي", "wifi", "wi-fi"),
            "bluetooth" to listOf("بلوتوث", "bluetooth"),
            "brightness" to listOf("سطوع", "brightness"),
            "ringer" to listOf("رنين", "صامت", "اهتزاز", "ringer", "silent")
        )
        return benign.firstOrNull { (_, needles) ->
            needles.any { text.contains(agentPolicy.normalizeArabic(it)) }
        }?.first
    }

    private fun isHardSensitiveText(vararg texts: String): Boolean {
        val combined = texts.joinToString(" ") { agentPolicy.normalizeArabic(it) }
        val hard = listOf(
            "كلمه مرور", "كلمة مرور", "كلمه المرور", "كلمة المرور", "password", "passwd", "credential",
            "دفع", "pay", "payment", "شراء", "buy", "purchase", "checkout",
            "حذف", "delete", "remove", "erase", "wipe",
            "تحويل", "transfer", "بصمه", "بصمة", "otp", "رمز تحقق",
            "secret", "token"
        )
        return hard.any { combined.contains(agentPolicy.normalizeArabic(it)) }
    }

    /**
     * v1.0.27 (117): the grant fingerprint for a step — action type +
     * normalised target app. Null for anything but OPEN_APP or a blank
     * target. The target is normalised with the policy normaliser and
     * its digits converted to ASCII: the fingerprint travels in an
     * action-log undo payload, and the log scrubber normalises
     * Arabic-Indic digits — a fingerprint with «٥» would not match its
     * scrubbed form on revoke.
     */
    fun graduationFingerprint(step: AgentPlanStep): String? {
        // Slice 3 prefixes bind the exact recipient / benign setting.
        if (step.actionType == StepActionType.SEND_MESSAGE) {
            val recipient = step.recipientAr.trim()
            if (recipient.isBlank()) return null
            val normalized = agentPolicy.normalizeArabic(recipient)
            if (normalized.isBlank()) return null
            return "${GraduatedApprovalStore.SEND_TO_PREFIX}$normalized"
        }
        if (step.actionType == StepActionType.CHANGE_SETTING) {
            val key = benignSettingKey(step) ?: return null
            return "${GraduatedApprovalStore.TOGGLE_SETTING_PREFIX}$key"
        }
        // 1.0.87: بصمات ضيقة النطاق للأنواع الجديدة.
        if (step.actionType == StepActionType.CONNECTOR_TOOL) {
            val connectorId = step.connectorId.trim()
            val toolName = step.connectorToolName.trim()
            if (connectorId.isBlank() || toolName.isBlank()) return null
            return "${GraduatedApprovalStore.MCP_TOOL_PREFIX}$connectorId/$toolName"
        }
        if (step.actionType == StepActionType.TAP_ELEMENT ||
            step.actionType == StepActionType.INPUT_TEXT
        ) {
            val app = normalizeFingerprintTarget(step.targetAppName)
                ?: return null
            val prefix = if (step.actionType == StepActionType.TAP_ELEMENT) {
                GraduatedApprovalStore.TAP_IN_APP_PREFIX
            } else {
                GraduatedApprovalStore.TYPE_IN_APP_PREFIX
            }
            return "$prefix$app"
        }
        if (step.actionType != StepActionType.OPEN_APP) return null
        val target = step.targetAppName.ifBlank { step.targetQueryOrText }.trim()
        val normalizedTarget = normalizeFingerprintTarget(target) ?: return null
        return "${GraduatedApprovalStore.GRADUATABLE_ACTION_PREFIX}$normalizedTarget"
    }

    private fun normalizeFingerprintTarget(raw: String): String? {
        val target = raw.trim()
        if (target.isBlank()) return null
        val normalized = agentPolicy.normalizeArabic(target)
        val digitsAscii = buildString(normalized.length) {
            for (ch in normalized) {
                when (ch) {
                    in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                    in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                    else -> append(ch)
                }
            }
        }
        return digitsAscii.ifBlank { null }
    }

    /** 1.0.87: وصف نطاق السماح لخطوة — فارغ إن لم تكن قابلة للمنح. */
    fun graduatedScopeAr(step: AgentPlanStep): String {
        if (!isGraduatableLowRisk(step)) return ""
        val fingerprint = graduationFingerprint(step) ?: return ""
        return GraduatedApprovalStore.scopeDescriptionAr(fingerprint)
    }

    /**
     * v1.0.27 (117): record a SESSION/ALWAYS grant. Returns false for
     * ONCE (never stored) and for fingerprints outside the graduatable
     * class — the store enforces the hard rule a second time here.
     */
    fun recordGraduatedApproval(fingerprint: String, scope: ApprovalScope): Boolean {
        if (!graduationStore.grant(fingerprint, scope)) return false
        persistGraduationStore()
        return true
    }

    /**
     * v1.0.29 (161): لقطة المنح الممنوحة (SESSION + ALWAYS) — لإدارة
     * الأذونات على نمط Claude Code `/permissions`. القائمة وحدها؛
     * الإبطال عبر [revokeGraduatedApproval] أدناه.
     */
    fun snapshotGrants(): List<GraduatedApprovalStore.Grant> = graduationStore.snapshot()

    /**
     * v1.0.27 (117): revoke a grant (action-log undo). Idempotent: a
     * grant that is not (or no longer) covered — e.g. a SESSION grant
     * lost to a restart — is already revoked in effect, so undoing its
     * log row succeeds instead of confusingly failing; a stale entry
     * is pruned at the same time.
     */
    fun revokeGraduatedApproval(fingerprint: String): Boolean {
        if (!graduationStore.isCovered(fingerprint)) {
            graduationStore.revoke(fingerprint)
            return true
        }
        val removed = graduationStore.revoke(fingerprint)
        if (removed) persistGraduationStore()
        return removed
    }

    /**
     * v1.0.27 fix round (F-QA4/117): end the conversation — drop
     * SESSION grants. ALWAYS grants are persisted, never in this
     * store's session set, so no persistence write is needed here.
     * Called from CommandsViewModel.clearChatHistory (the app's only
     * "new conversation" action).
     */
    fun clearSessionGrants() {
        graduationStore.clearSessionGrants()
    }

    /** 1.0.87: إلغاء كل المنح دفعة واحدة (بتأكيد علي في الواجهة). */
    fun revokeAllGraduatedApprovals(): Int {
        val count = graduationStore.revokeAll()
        if (count > 0) persistGraduationStore()
        return count
    }

    private fun persistGraduationStore() {
        val persistence = graduationPersistence ?: return
        runCatching { persistence.saveAlwaysGrants(graduationStore.persistedGrants()) }
    }

    fun isSensitiveTapTarget(vararg texts: String): Boolean {
        val combined = texts
            .map { agentPolicy.normalizeArabic(it) }
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (combined.isBlank()) return false
        return SENSITIVE_TAP_PATTERNS.any { it.containsMatchIn(combined) }
    }

    fun requiresApprovalForStep(step: AgentPlanStep): Boolean {
        if (step.requiresApproval) return true
        if (step.actionType == StepActionType.SEND_MESSAGE ||
            step.actionType == StepActionType.CHANGE_SETTING ||
            // 1.0.79/1.0.87: أداة موصّل خارجي بموافقة صريحة —
            // لا تخرّج إلا بسماح دائم صريح من علي لأداة محددة
            // بالاسم، وادعاء الخادم أنها قراءة لا يُوثق به.
            step.actionType == StepActionType.CONNECTOR_TOOL
        ) {
            return true
        }
        return isSensitiveTapTarget(
            step.targetQueryOrText,
            step.titleAr,
            step.descriptionAr
        )
    }

    fun requiresApprovalForGesture(
        action: String,
        targetText: String,
        inputText: String = "",
        reasonAr: String = "",
        observedTargetLabel: String = ""
    ): Boolean {
        if (action.equals("SEND_MESSAGE", ignoreCase = true)) return true
        return isSensitiveTapTarget(targetText, observedTargetLabel, inputText, reasonAr)
    }

    suspend fun authorizeStep(
        step: AgentPlanStep,
        plan: AgentPlan? = null,
        nextStep: AgentPlanStep? = null,
        existingToken: GateApprovalToken? = null
    ): GateAuthorizationResult {
        val policyDecision = agentPolicy.validateStep(step)
        if (!policyDecision.allowed) {
            return GateAuthorizationResult(
                approved = false,
                requiresApproval = false,
                blockedByPolicy = true,
                violationCategory = policyDecision.violationCategory,
                reasonAr = policyDecision.reasonAr
            )
        }

        val needsApproval = requiresApprovalForStep(step)
        if (!needsApproval) {
            return GateAuthorizationResult(
                approved = true,
                requiresApproval = false
            )
        }

        // v1.0.27 (117): a standing grant covers this step — proceed
        // without asking. The policy check above already ran, so a
        // grant never overrides a policy refusal; and only the
        // low-risk class can hold a grant at all (see
        // recordGraduatedApproval + the store's prefix allow-list).
        // Fix round (NB-1): re-verify low-risk-ness for THIS step —
        // the fingerprint binds only the target app name, not the
        // step's title/description, so a sensitive-titled step on an
        // already-granted app (e.g. «احذف سجل المشاهدة» on يوتيوب)
        // must ask again instead of auto-approving.
        val fingerprint = graduationFingerprint(step)
        if (fingerprint != null && graduationStore.isCovered(fingerprint) && isGraduatableLowRisk(step)) {
            // 1.0.87: تنفيذ بلا سؤال — يُسجَّل للشفافية.
            runCatching { onGrantUsed?.invoke(fingerprint, step) }
            return GateAuthorizationResult(
                approved = true,
                requiresApproval = false
            )
        }

        if (existingToken != null && existingToken.consumeIfValidFor(step)) {
            return GateAuthorizationResult(
                approved = true,
                requiresApproval = true,
                approvalToken = existingToken
            )
        }

        val resolvedNextStep = nextStep ?: plan?.steps?.firstOrNull { it.stepNumber > step.stepNumber }
        val request = SensitiveActionRequest(
            source = SensitiveActionSource.PLAN_STEP,
            actionType = step.actionType,
            titleAr = step.titleAr,
            descriptionAr = step.descriptionAr,
            targetText = step.targetQueryOrText,
            targetAppName = step.targetAppName,
            safetyReasonAr = step.safetyReasonAr.ifBlank {
                "إجراء حساس يتطلب موافقة مستقلة قبل التنفيذ."
            },
            step = step,
            plan = plan,
            nextStep = resolvedNextStep,
            // v1.0.27 (117): offer the graduated buttons only for the
            // low-risk class.
            graduatedOptionsAllowed = isGraduatableLowRisk(step),
            graduatedScopeAr = graduatedScopeAr(step)
        )
        return requestApprovalWithTimeout(request) {
            GateApprovalToken(
                stepNumber = step.stepNumber,
                actionType = step.actionType,
                targetQueryOrText = step.targetQueryOrText
            )
        }
    }

    suspend fun authorizeGestureAction(
        source: SensitiveActionSource,
        action: String,
        targetText: String,
        inputText: String = "",
        reasonAr: String = "",
        observedTargetLabel: String = "",
        targetAppName: String = ""
    ): GateAuthorizationResult {
        val mappedType = when (action.uppercase()) {
            "TAP_TEXT", "TAP_XY" -> StepActionType.TAP_ELEMENT
            "INPUT_TEXT" -> StepActionType.INPUT_TEXT
            "SCROLL", "SWIPE" -> StepActionType.SCROLL_SCREEN
            else -> null
        }

        val combinedTarget = listOf(targetText, observedTargetLabel, inputText)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")

        val policyDecision = agentPolicy.validateAction(
            actionType = mappedType,
            targetText = combinedTarget,
            description = reasonAr,
            targetAppName = targetAppName,
            actionTitleAr = targetText.ifBlank { action }
        )
        if (!policyDecision.allowed) {
            return GateAuthorizationResult(
                approved = false,
                requiresApproval = false,
                blockedByPolicy = true,
                violationCategory = policyDecision.violationCategory,
                reasonAr = policyDecision.reasonAr
            )
        }

        val needsApproval = requiresApprovalForGesture(
            action = action,
            targetText = targetText,
            inputText = inputText,
            reasonAr = reasonAr,
            observedTargetLabel = observedTargetLabel
        )
        if (!needsApproval) {
            return GateAuthorizationResult(
                approved = true,
                requiresApproval = false
            )
        }

        val label = observedTargetLabel.ifBlank { targetText.ifBlank { inputText.ifBlank { action } } }
        val request = SensitiveActionRequest(
            source = source,
            actionType = mappedType,
            titleAr = "التفاعل مع عنصر حساس: «$label»",
            descriptionAr = reasonAr.ifBlank {
                "يستعد الوكيل لتنفيذ ($action) على «$label» عبر ${source.titleAr}."
            },
            targetText = label,
            targetAppName = targetAppName,
            safetyReasonAr = "النقر أو الإدخال على عناصر حساسة (إرسال/حذف/تأكيد/دفع) يتطلب موافقتك الصريحة."
        )
        return requestApprovalWithTimeout(request)
    }

    private suspend fun requestApprovalWithTimeout(
        request: SensitiveActionRequest,
        tokenFactory: (() -> GateApprovalToken)? = null
    ): GateAuthorizationResult {
        val handler = approvalHandler
            ?: return GateAuthorizationResult(
                approved = false,
                requiresApproval = true,
                reasonAr = "بوابة الموافقة غير متاحة حالياً — رُفض الإجراء الحساس احترازياً (Fail-Closed)."
            )

        val decision = withTimeoutOrNull(approvalTimeoutMs) {
            handler.requestApproval(request)
        }

        return when (decision) {
            true -> GateAuthorizationResult(
                approved = true,
                requiresApproval = true,
                approvalToken = tokenFactory?.invoke()
            )
            false -> GateAuthorizationResult(
                approved = false,
                requiresApproval = true,
                timedOut = false,
                reasonAr = "رفض المستخدم تنفيذ الإجراء الحساس «${request.titleAr}»."
            )
            null -> GateAuthorizationResult(
                approved = false,
                requiresApproval = true,
                timedOut = true,
                reasonAr = "انتهت مهلة الموافقة (${approvalTimeoutMs / 1000} ثانية) وأُلغي الإجراء احترازياً."
            )
        }
    }
}
