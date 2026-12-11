package com.example.data.ai

import java.util.TimeZone

/**
 * تجميع يومي دائم لاستهلاك النموذج (1.0.56): صف واحد لكل يوم محلي
 * يحمل عدّ النداءات والتوكنات المُبلَّغة فعلًا من الخادم، مقسمة
 * بالغرض. يبدأ التجميع من أول تشغيل لهذا الإصدار — لا يُرجع بأثر
 * رجعي ولا يُقدَّر ما قبل ذلك، والشاشة تعلن ذلك صراحة.
 *
 * منطق نقي بلا Android حتى يُختبر بـ JUnit وحده؛ الحفظ في Room
 * عبر ModelUsageDailyStore.
 */
data class DailyUsageRecord(
    /** بداية اليوم المحلي (منتصف الليل) بالملي ثانية — مفتاح الصف. */
    val dayStartMs: Long,
    val calls: Int = 0,
    val fallbackCalls: Int = 0,
    val planningCalls: Int = 0,
    val decisionCalls: Int = 0,
    val verificationCalls: Int = 0,
    val otherCalls: Int = 0,
    /** نداءات وصلت معها usageMetadata فعلًا. */
    val callsWithTokens: Int = 0,
    val promptTokens: Long = 0,
    val candidatesTokens: Long = 0,
    /** نداءات مُقاسة بلا candidatesTokenCount. */
    val callsMissingCandidatesTokens: Int = 0,
    val totalTokens: Long = 0
) {
    /** نسخة جديدة بعد إضافة نداء منطقي واحد. */
    fun plusCall(
        purpose: ModelCallPurpose,
        usedFallback: Boolean,
        tokens: ModelTokenUsage?
    ): DailyUsageRecord = copy(
        calls = calls + 1,
        fallbackCalls = fallbackCalls + if (usedFallback) 1 else 0,
        planningCalls = planningCalls +
            if (purpose == ModelCallPurpose.PLANNING) 1 else 0,
        decisionCalls = decisionCalls +
            if (purpose == ModelCallPurpose.DECISION) 1 else 0,
        verificationCalls = verificationCalls +
            if (purpose == ModelCallPurpose.VERIFICATION) 1 else 0,
        otherCalls = otherCalls +
            if (purpose == ModelCallPurpose.OTHER) 1 else 0,
        callsWithTokens = callsWithTokens + if (tokens != null) 1 else 0,
        promptTokens = promptTokens + (tokens?.promptTokens ?: 0),
        candidatesTokens = candidatesTokens + (tokens?.candidatesTokens ?: 0),
        callsMissingCandidatesTokens = callsMissingCandidatesTokens +
            if (tokens != null && tokens.candidatesTokens == null) 1 else 0,
        totalTokens = totalTokens + (tokens?.totalTokens ?: 0)
    )
}

/** مجموع فترة (اليوم/٧ أيام/٣٠ يومًا) من الصفوف اليومية. */
data class UsagePeriodSummary(
    val days: Int,
    val calls: Int,
    val fallbackCalls: Int,
    val callsByPurpose: Map<ModelCallPurpose, Int>,
    val callsWithTokens: Int,
    val promptTokens: Long,
    val candidatesTokens: Long,
    val callsMissingCandidatesTokens: Int,
    val totalTokens: Long
)

object ModelUsageDaily {

    /** أقصى احتفاظ: آخر ٣٠ يومًا، الأقدم يُحذف عند الكتابة. */
    const val RETENTION_DAYS = 30

    /** مفتاح يوم النداء: منتصف ليل اليوم المحلي الذي وقع فيه. */
    fun dayStartMs(
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long = UsageStats.windowStartMs(nowMs, days = 1, timeZone = timeZone)

    /** بداية نافذة الاحتفاظ: صفوف أقدم منها تُحذف. */
    fun retentionCutoffMs(
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long = UsageStats.windowStartMs(nowMs, RETENTION_DAYS, timeZone)

    /**
     * مجموع آخر [days] أيام شاملًا اليوم. صفوف خارج النافذة
     * (أقدم من أول يوم أو بعد اليوم) لا تُحسب.
     */
    fun summarizePeriod(
        records: List<DailyUsageRecord>,
        nowMs: Long,
        days: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): UsagePeriodSummary {
        val dayCount = days.coerceAtLeast(1)
        val start = UsageStats.windowStartMs(nowMs, dayCount, timeZone)
        val today = dayStartMs(nowMs, timeZone)
        val inWindow = records.filter { it.dayStartMs in start..today }
        return UsagePeriodSummary(
            days = dayCount,
            calls = inWindow.sumOf { it.calls },
            fallbackCalls = inWindow.sumOf { it.fallbackCalls },
            callsByPurpose = mapOf(
                ModelCallPurpose.PLANNING to inWindow.sumOf { it.planningCalls },
                ModelCallPurpose.DECISION to inWindow.sumOf { it.decisionCalls },
                ModelCallPurpose.VERIFICATION to
                    inWindow.sumOf { it.verificationCalls },
                ModelCallPurpose.OTHER to inWindow.sumOf { it.otherCalls }
            ),
            callsWithTokens = inWindow.sumOf { it.callsWithTokens },
            promptTokens = inWindow.sumOf { it.promptTokens },
            candidatesTokens = inWindow.sumOf { it.candidatesTokens },
            callsMissingCandidatesTokens =
                inWindow.sumOf { it.callsMissingCandidatesTokens },
            totalTokens = inWindow.sumOf { it.totalTokens }
        )
    }
}
