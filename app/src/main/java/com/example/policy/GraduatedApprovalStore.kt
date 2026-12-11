package com.example.policy

/**
 * v1.0.27 (117/item 104): graduated consent — «مرة» / «لهذه المحادثة» /
 * «دائماً» for repeated LOW-RISK actions.
 *
 * HARD RULE (enforced here and in SensitiveActionGate): hard-sensitive
 * actions (دفع/شراء / كلمة مرور ورموز / حذف بيانات) NEVER get
 * graduated consent. The allow-list is the narrow fingerprint
 * prefixes below (1.0.87 سماح دائم بأمر علي) — and
 * [grant] refuses anything else. A grant never overrides the policy
 * gate either: SensitiveActionGate.authorizeStep runs the policy check
 * before consulting this store.
 *
 * Scopes: ONCE is never stored (the dialog's plain «موافق» path);
 * SESSION lives in memory only — it dies with the app process — and
 * expires after [SESSION_TTL_MS] (24h, the Claude Code session rule
 * from RESEARCH-1.0.27.md §3(b)); it also ends when the user clears
 * the chat ([clearSessionGrants] — the conversation boundary, fix
 * round F-QA4). ALWAYS is persisted through
 * [GraduationPersistence] (SharedPreferences, injected by the
 * ViewModel) and rehydrated on start.
 *
 * The store is pure Kotlin (no Android imports) so it is unit-testable
 * with plain JUnit (see GraduatedApprovalStoreTest). All public methods
 * are synchronized: the gate reads it from executor coroutines while
 * the ViewModel writes it from the approval UI path.
 */
enum class ApprovalScope {
    ONCE,
    SESSION,
    ALWAYS
}

interface GraduationPersistence {
    fun loadAlwaysFingerprints(): Set<String>
    fun saveAlwaysFingerprints(fingerprints: Set<String>)

    // 1.0.87: تواريخ المنح مع البصمات (قائمة الإدارة تعرض تاريخ
    // المنح). الافتراضي توافق خلفي: بصمات بلا تاريخ معروف (0).
    fun loadAlwaysGrants(): Map<String, Long> =
        loadAlwaysFingerprints().associateWith { 0L }

    fun saveAlwaysGrants(grants: Map<String, Long>) {
        saveAlwaysFingerprints(grants.keys)
    }
}

class GraduatedApprovalStore(
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    data class Grant(val fingerprint: String, val scope: ApprovalScope, val grantedAtMs: Long)

    companion object {
        const val SESSION_TTL_MS: Long = 24L * 60L * 60L * 1000L
        const val GRADUATABLE_ACTION_PREFIX = "OPEN_APP:"
        // Slice 3 bounded expansion: send to ONE named recipient,
        // toggle ONE named benign setting. Fingerprints bind the
        // exact recipient/setting; gate re-verifies each step.
        const val SEND_TO_PREFIX = "SEND_TO:"
        const val TOGGLE_SETTING_PREFIX = "TOGGLE_SETTING:"
        // 1.0.87 (سماح دائم بأمر علي): ضغط/كتابة داخل تطبيق
        // محدد بالاسم، وأداة موصّل MCP محددة بالموصّل والأداة.
        // النطاق أضيق ما يمكن — لا سماح عام شامل أبدًا.
        const val TAP_IN_APP_PREFIX = "TAP_IN_APP:"
        const val TYPE_IN_APP_PREFIX = "TYPE_IN_APP:"
        const val MCP_TOOL_PREFIX = "MCP_TOOL:"
        val GRADUATABLE_PREFIXES = listOf(
            GRADUATABLE_ACTION_PREFIX, SEND_TO_PREFIX, TOGGLE_SETTING_PREFIX,
            TAP_IN_APP_PREFIX, TYPE_IN_APP_PREFIX, MCP_TOOL_PREFIX
        )

        /** وصف عربي صريح لنطاق بصمة منح — للعرض قبل المنح وفي الإدارة. */
        fun scopeDescriptionAr(fingerprint: String): String {
            val target = fingerprint.substringAfter(':', "")
            return when {
                fingerprint.startsWith(GRADUATABLE_ACTION_PREFIX) ->
                    "فتح تطبيق «$target» فقط"
                fingerprint.startsWith(SEND_TO_PREFIX) ->
                    "الإرسال إلى «$target» فقط"
                fingerprint.startsWith(TOGGLE_SETTING_PREFIX) ->
                    "تبديل إعداد «$target» فقط"
                fingerprint.startsWith(TAP_IN_APP_PREFIX) ->
                    "الضغط داخل تطبيق «$target» فقط"
                fingerprint.startsWith(TYPE_IN_APP_PREFIX) ->
                    "الكتابة داخل تطبيق «$target» فقط"
                fingerprint.startsWith(MCP_TOOL_PREFIX) ->
                    "أداة الموصّل «${target.replace("/", " / ")}» فقط"
                else -> fingerprint
            }
        }
    }

    private val grants = mutableMapOf<String, Grant>()

    @Synchronized
    fun grant(fingerprint: String, scope: ApprovalScope, atMs: Long = nowMs()): Boolean {
        if (scope == ApprovalScope.ONCE) return false
        if (GRADUATABLE_PREFIXES.none { fingerprint.startsWith(it) }) return false
        if (fingerprint.substringAfter(':').isBlank()) return false
        grants[fingerprint] = Grant(fingerprint, scope, atMs)
        return true
    }

    @Synchronized
    fun isCovered(fingerprint: String, atMs: Long = nowMs()): Boolean {
        val grant = grants[fingerprint] ?: return false
        return when (grant.scope) {
            ApprovalScope.ONCE -> false // Never stored; defensive.
            ApprovalScope.ALWAYS -> true
            ApprovalScope.SESSION -> atMs - grant.grantedAtMs < SESSION_TTL_MS
        }
    }

    @Synchronized
    fun revoke(fingerprint: String): Boolean = grants.remove(fingerprint) != null

    /**
     * v1.0.27 fix round (F-QA4/117): end the conversation — drop
     * SESSION grants only. ALWAYS grants (persisted) survive a chat
     * clear; ONCE grants are never stored, so there is nothing of
     * theirs to clear. Called from CommandsViewModel.clearChatHistory
     * via the gate delegate.
     */
    @Synchronized
    fun clearSessionGrants() {
        grants.values.removeIf { it.scope == ApprovalScope.SESSION }
    }

    @Synchronized
    fun snapshot(): List<Grant> = grants.values.sortedBy { it.fingerprint }

    @Synchronized
    fun persistedFingerprints(): Set<String> =
        grants.values.filter { it.scope == ApprovalScope.ALWAYS }.map { it.fingerprint }.toSet()

    @Synchronized
    fun persistedGrants(): Map<String, Long> =
        grants.values.filter { it.scope == ApprovalScope.ALWAYS }
            .associate { it.fingerprint to it.grantedAtMs }

    /** 1.0.87: إلغاء كل المنح (دائمة وجلسة) — زر «إلغاء الكل». */
    @Synchronized
    fun revokeAll(): Int {
        val count = grants.size
        grants.clear()
        return count
    }

    @Synchronized
    fun loadPersisted(fingerprints: Set<String>, atMs: Long = nowMs()) {
        loadPersisted(fingerprints.associateWith { atMs })
    }

    @Synchronized
    fun loadPersisted(grantsByFingerprint: Map<String, Long>) {
        for ((fp, grantedAtMs) in grantsByFingerprint) {
            if (GRADUATABLE_PREFIXES.any { fp.startsWith(it) } &&
                fp.substringAfter(':').isNotBlank()) {
                grants[fp] = Grant(fp, ApprovalScope.ALWAYS, grantedAtMs)
            }
        }
    }
}
