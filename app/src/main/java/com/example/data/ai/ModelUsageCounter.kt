package com.example.data.ai

/**
 * توكنات رد نموذج واحد كما أبلغها الخادم في usageMetadata.
 * [candidatesTokens] قد تغيب من الرد فتبقى null — لا تُخترع.
 */
data class ModelTokenUsage(
    val promptTokens: Int,
    val candidatesTokens: Int?,
    val totalTokens: Int
) {
    operator fun plus(other: ModelTokenUsage): ModelTokenUsage = ModelTokenUsage(
        promptTokens = promptTokens + other.promptTokens,
        candidatesTokens = when {
            candidatesTokens == null -> other.candidatesTokens
            other.candidatesTokens == null -> candidatesTokens
            else -> candidatesTokens + other.candidatesTokens
        },
        totalTokens = totalTokens + other.totalTokens
    )
}

/** غرض نداء النموذج — لعرض الاستهلاك بلا تخمين. */
enum class ModelCallPurpose(val labelAr: String) {
    PLANNING("تخطيط"),
    DECISION("قرار خطوة"),
    VERIFICATION("تحقق من الشاشة"),
    OTHER("أخرى")
}

/** لقطة استهلاك الجلسة لشاشة «الاستهلاك» — أرقام حقيقية فقط. */
data class ModelUsageSnapshot(
    val totalCalls: Int,
    val fallbackCalls: Int,
    val lastModelUsed: String?,
    val callsByPurpose: Map<ModelCallPurpose, Int>,
    val callsByModel: Map<String, Int>,
    val callsByTier: Map<String, Int>,
    /** نداءات وصلت معها usageMetadata فعلًا. */
    val callsWithTokens: Int,
    val promptTokens: Long,
    val candidatesTokens: Long,
    /** نداءات بلا candidatesTokenCount داخل المُقاسة. */
    val callsMissingCandidatesTokens: Int,
    val totalTokens: Long
)

/**
 * v1.0.27 (115/item 69, RESEARCH-1.0.27.md finding 125): display-only
 * counter of LOGICAL model requests in this session — no cost, no
 * billing, no quota enforcement. Since 1.0.55 it also keeps the
 * per-purpose breakdown (planning / step decision / verification /
 * other) and the token totals the server actually reported in
 * usageMetadata; calls whose response carried no usageMetadata are
 * counted as calls only, never assigned invented tokens.
 *
 * Counting point: CommandsViewModel.recordModelRouteUsage and the
 * AppContainer onModelRouteUsed callback — once per logical call.
 * Counting at the withModelChainResilience choke point would
 * DOUBLE-count: analyzeMiniChatDirective calls it twice for one
 * logical request (first attempt + strict-JSON retry). Verification
 * calls (verifyScreenAfterStep) reach the same callback through
 * GeminiRepository.onVerificationCall — before 1.0.55 they were not
 * counted at all (the slice-0 remainder).
 *
 * The one-line summary is «N طلبات هذه الجلسة • آخرها نموذج X •
 * تحويل احتياطي M» (the fallback segment is omitted while M is 0;
 * 1/2 use the singular/dual forms, 3–10 the plural «طلبات», 11+ the
 * singular accusative «طلباً»). This counter itself is session-only
 * (it resets when the process dies); since 1.0.56 every recorded
 * call is ALSO forwarded once through [onRecorded] to the persistent
 * daily store (ModelUsageDailyStore), so the usage screen can show
 * today / 7 / 30 days across process death. The listener fires
 * exactly once per recordCall — the same once-per-logical-call
 * guarantee — so persistence cannot double-count. Pure Kotlin, no
 * Android imports, so it is unit-testable with plain JUnit.
 */
class ModelUsageCounter(
    private val onRecorded: ((
        purpose: ModelCallPurpose,
        usedFallback: Boolean,
        tokens: ModelTokenUsage?,
        modelUsed: String
    ) -> Unit)? = null
) {
    private val perModelCalls = mutableMapOf<String, Int>()
    private val perTierCalls = mutableMapOf<String, Int>()
    private val perPurposeCalls = mutableMapOf<ModelCallPurpose, Int>()
    private var fallbackCalls = 0
    private var lastModelUsed: String? = null
    private var callsWithTokens = 0
    private var promptTokens = 0L
    private var candidatesTokens = 0L
    private var callsMissingCandidatesTokens = 0
    private var totalTokens = 0L

    val totalCalls: Int get() = perModelCalls.values.sum()
    val fallbackCount: Int get() = fallbackCalls
    fun callsForModel(modelUsed: String): Int = perModelCalls[modelUsed] ?: 0
    fun callsForTier(tierLabelAr: String): Int = perTierCalls[tierLabelAr] ?: 0
    fun callsForPurpose(purpose: ModelCallPurpose): Int =
        perPurposeCalls[purpose] ?: 0

    fun recordCall(
        modelUsed: String,
        tierLabelAr: String,
        usedFallback: Boolean,
        purpose: ModelCallPurpose = ModelCallPurpose.OTHER,
        tokens: ModelTokenUsage? = null
    ) {
        perModelCalls[modelUsed] = (perModelCalls[modelUsed] ?: 0) + 1
        perTierCalls[tierLabelAr] = (perTierCalls[tierLabelAr] ?: 0) + 1
        perPurposeCalls[purpose] = (perPurposeCalls[purpose] ?: 0) + 1
        if (usedFallback) fallbackCalls++
        lastModelUsed = modelUsed
        if (tokens != null) {
            callsWithTokens++
            promptTokens += tokens.promptTokens
            totalTokens += tokens.totalTokens
            val candidates = tokens.candidatesTokens
            if (candidates == null) {
                callsMissingCandidatesTokens++
            } else {
                candidatesTokens += candidates
            }
        }
        // الحفظ الدائم اليومي: مرة واحدة لكل نداء منطقي، وأي فشل
        // فيه لا يكسر العدّ ولا العملية التي سجّلت النداء.
        runCatching {
            onRecorded?.invoke(purpose, usedFallback, tokens, modelUsed)
        }
    }

    fun snapshot(): ModelUsageSnapshot = ModelUsageSnapshot(
        totalCalls = totalCalls,
        fallbackCalls = fallbackCalls,
        lastModelUsed = lastModelUsed,
        callsByPurpose = ModelCallPurpose.entries.associateWith {
            perPurposeCalls[it] ?: 0
        },
        callsByModel = perModelCalls.entries
            .sortedByDescending { it.value }
            .associate { it.key to it.value },
        callsByTier = perTierCalls.entries
            .sortedByDescending { it.value }
            .associate { it.key to it.value },
        callsWithTokens = callsWithTokens,
        promptTokens = promptTokens,
        candidatesTokens = candidatesTokens,
        callsMissingCandidatesTokens = callsMissingCandidatesTokens,
        totalTokens = totalTokens
    )

    fun reset() {
        perModelCalls.clear()
        perTierCalls.clear()
        perPurposeCalls.clear()
        fallbackCalls = 0
        lastModelUsed = null
        callsWithTokens = 0
        promptTokens = 0L
        candidatesTokens = 0L
        callsMissingCandidatesTokens = 0
        totalTokens = 0L
    }

    // v1.0.29 (142): per-model / per-tier breakdown for display, from
    // the data this counter already keeps — no new counting. One line
    // per model («نموذج X: N») then one per tier («المستوى Y: N»),
    // most-used first; empty while nothing is counted yet.
    fun breakdownAr(): String {
        if (totalCalls == 0) return ""
        val lines = mutableListOf<String>()
        perModelCalls.entries.sortedByDescending { it.value }.forEach { (model, count) ->
            lines.add("نموذج $model: $count")
        }
        perTierCalls.entries.sortedByDescending { it.value }.forEach { (tier, count) ->
            lines.add("المستوى $tier: $count")
        }
        return lines.joinToString("\n")
    }

    fun summaryAr(): String {
        val total = totalCalls
        if (total == 0) return ""
        val countPart = when (total) {
            1 -> "طلب واحد هذه الجلسة"
            2 -> "طلبان هذه الجلسة"
            in 3..10 -> "$total طلبات هذه الجلسة"
            // v1.0.27 fix round (NB-5/115): 11+ takes the singular
            // accusative («11 طلباً»), not the 3–10 plural «طلبات».
            else -> "$total طلباً هذه الجلسة"
        }
        val lastPart = lastModelUsed?.let { " • آخرها نموذج $it" } ?: ""
        val fallbackPart = if (fallbackCalls > 0) " • تحويل احتياطي $fallbackCalls" else ""
        return countPart + lastPart + fallbackPart
    }
}
