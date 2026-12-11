package com.example.data.ai

import com.example.executor.ModelRouteTier

/**
 * سرعة القرار بلا مساس بقيمة النموذج (1.0.81) — قاعدة علي:
 * النموذج صاحب القرار دائمًا، ولا مهمة تُنفَّذ بلا نموذج.
 * السرعة تأتي من اختيار طبقة النموذج المجانية المناسبة لحجم
 * القرار فقط: قرار خطوة بسيط على شاشة موسومة بلا لقطة وبلا
 * أدوات موصّلات يذهب للطبقة الخفيفة (flash-lite) أولًا،
 * والمعقد (لقطة/موصّلات/شاشة كبيرة/هدف طويل/خطوات كثيرة)
 * يبقى على الطبقة الكبيرة. إن لم يرد الخفيف بقرار قابل
 * للتنفيذ، إعادة المحاولة الباردة القائمة أصلًا على النموذج
 * الكبير تصعّد تلقائيًا — لا قرار بلا نموذج في أي مسار.
 * منطق نقي قابل للاختبار.
 */
object DecisionSpeed {

    const val SIMPLE_SCREEN_MAX_CHARS = 2_500
    const val SIMPLE_GOAL_MAX_CHARS = 160
    const val SIMPLE_MAX_COMPLETED_STEPS = 6

    fun tierForDecision(
        hasScreenshot: Boolean,
        connectorToolCount: Int,
        completedStepCount: Int,
        screenChars: Int,
        goalChars: Int
    ): ModelRouteTier {
        val simple = !hasScreenshot &&
            connectorToolCount == 0 &&
            completedStepCount <= SIMPLE_MAX_COMPLETED_STEPS &&
            screenChars <= SIMPLE_SCREEN_MAX_CHARS &&
            goalChars <= SIMPLE_GOAL_MAX_CHARS
        return if (simple) ModelRouteTier.LITE else ModelRouteTier.FLASH
    }

    /** اسم طبقة القرار لشاشة الاستهلاك — صريح لا مخفي. */
    fun tierLabelAr(tier: ModelRouteTier): String = when (tier) {
        ModelRouteTier.LITE -> "قرار خفيف (Lite)"
        ModelRouteTier.FLASH -> "قرار كبير (Flash)"
    }

    /**
     * جدول فحص استقرار الشاشة: فحص أول سريع (60ms) يلتقط
     * الشاشة المستقرة أصلًا بدل انتظار 150ms كاملة، ثم
     * 150ms كالسابق إن كانت ما تزال تتغير — نفس شرط
     * بصمتين متطابقتين ونفس المهلة القصوى، فلا تحقق أبكر
     * على شاشة متحركة.
     */
    fun stabilityPollMs(attempt: Int): Long =
        if (attempt <= 0) 60L else 150L

    /**
     * زمن انتظار الاستقرار المحاكى لشاشة تستقر بعد
     * [stableAfterMs]: قبل (فحص كل 150ms) وبعد (الجدول
     * الجديد) — قياس وهمي للاختبار، والحقيقي على هاتف علي.
     */
    fun simulatedStabilityWaitMs(stableAfterMs: Long, adaptive: Boolean): Long {
        var elapsed = 0L
        var attempt = 0
        while (elapsed < 3_000L) {
            elapsed += if (adaptive) stabilityPollMs(attempt) else 150L
            attempt++
            if (elapsed >= stableAfterMs) return elapsed
        }
        return 3_000L
    }
}
