package com.example.data.ai

/**
 * v1.0.27 (115/item 69, RESEARCH-1.0.27.md finding 125): display-only
 * counter of LOGICAL model requests in this session — no tokens, no
 * cost, no billing, no quota enforcement.
 *
 * Counting point: CommandsViewModel.recordModelRouteUsage — once per
 * logical call (6 sites). Counting at the withModelChainResilience
 * choke point would DOUBLE-count: analyzeMiniChatDirective calls it
 * twice for one logical request (first attempt + strict-JSON retry,
 * GeminiRepository.kt:1347 + :1361).
 *
 * The counter tracks the total, the per-model and per-tier breakdowns,
 * and how many calls used a fallback; the one-line summary is
 * «N طلبات هذه الجلسة • آخرها نموذج X • تحويل احتياطي M» (the fallback
 * segment is omitted while M is 0; 1/2 use the singular/dual forms,
 * 3–10 the plural «طلبات», 11+ the singular accusative «طلباً»).
 * Session-only: the instance lives in the ViewModel, so it resets when
 * the app process dies or the chat ViewModel is recreated — documented
 * honestly, no persistence. Pure Kotlin, no Android imports, so it is
 * unit-testable with plain JUnit (see ModelUsageCounterTest).
 */
class ModelUsageCounter {
    private val perModelCalls = mutableMapOf<String, Int>()
    private val perTierCalls = mutableMapOf<String, Int>()
    private var fallbackCalls = 0
    private var lastModelUsed: String? = null

    val totalCalls: Int get() = perModelCalls.values.sum()
    val fallbackCount: Int get() = fallbackCalls
    fun callsForModel(modelUsed: String): Int = perModelCalls[modelUsed] ?: 0
    fun callsForTier(tierLabelAr: String): Int = perTierCalls[tierLabelAr] ?: 0

    fun recordCall(modelUsed: String, tierLabelAr: String, usedFallback: Boolean) {
        perModelCalls[modelUsed] = (perModelCalls[modelUsed] ?: 0) + 1
        perTierCalls[tierLabelAr] = (perTierCalls[tierLabelAr] ?: 0) + 1
        if (usedFallback) fallbackCalls++
        lastModelUsed = modelUsed
    }

    fun reset() {
        perModelCalls.clear()
        perTierCalls.clear()
        fallbackCalls = 0
        lastModelUsed = null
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
