package com.example.data.ai

import com.example.executor.ModelRouteTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.81 سرعة القرار بلا مساس بقيمة النموذج: اختيار طبقة،
 * إعلان استهلاك، وقياس محاكى قبل/بعد. القياس الحقيقي على
 * هاتف علي — هنا أرقام وهمية مصرّح بها.
 */
class DecisionSpeedTest {

    @Test
    fun `simple labelled decision goes lite, model still decides`() {
        assertEquals(
            ModelRouteTier.LITE,
            DecisionSpeed.tierForDecision(
                hasScreenshot = false, connectorToolCount = 0,
                completedStepCount = 2, screenChars = 900, goalChars = 40
            )
        )
    }

    @Test
    fun `complex decisions stay on the big tier`() {
        // لقطة، موصّلات، شاشة كبيرة، هدف طويل، خطوات كثيرة.
        assertEquals(ModelRouteTier.FLASH, DecisionSpeed.tierForDecision(true, 0, 0, 100, 10))
        assertEquals(ModelRouteTier.FLASH, DecisionSpeed.tierForDecision(false, 1, 0, 100, 10))
        assertEquals(ModelRouteTier.FLASH, DecisionSpeed.tierForDecision(false, 0, 0, 9_000, 10))
        assertEquals(ModelRouteTier.FLASH, DecisionSpeed.tierForDecision(false, 0, 0, 100, 500))
        assertEquals(ModelRouteTier.FLASH, DecisionSpeed.tierForDecision(false, 0, 20, 100, 10))
    }

    @Test
    fun `tier is announced honestly in usage`() {
        val counter = ModelUsageCounter()
        counter.recordCall(
            "gemini-3.5-flash-lite",
            DecisionSpeed.tierLabelAr(ModelRouteTier.LITE),
            usedFallback = false, purpose = ModelCallPurpose.DECISION
        )
        counter.recordCall(
            "gemini-3.8-flash",
            DecisionSpeed.tierLabelAr(ModelRouteTier.FLASH),
            usedFallback = false, purpose = ModelCallPurpose.DECISION
        )
        val snap = counter.snapshot()
        assertEquals(1, snap.callsByTier["قرار خفيف (Lite)"])
        assertEquals(1, snap.callsByTier["قرار كبير (Flash)"])
        assertTrue(counter.breakdownAr().contains("قرار خفيف"))
    }

    @Test
    fun `simulated stability wait before and after`() {
        // شاشة مستقرة أصلًا: 150 قبل، 60 بعد — توفير 90ms/خطوة.
        assertEquals(150L, DecisionSpeed.simulatedStabilityWaitMs(0, adaptive = false))
        assertEquals(60L, DecisionSpeed.simulatedStabilityWaitMs(0, adaptive = true))
        // شاشة تستقر عند 400ms: لا تحقق أبكر من الاستقرار.
        val before = DecisionSpeed.simulatedStabilityWaitMs(400, adaptive = false)
        val after = DecisionSpeed.simulatedStabilityWaitMs(400, adaptive = true)
        assertTrue(before >= 400 && after >= 400)
        assertTrue(after <= before + 60)
        // جدول الفحص: أول سريع ثم الإيقاع السابق.
        assertEquals(60L, DecisionSpeed.stabilityPollMs(0))
        assertEquals(150L, DecisionSpeed.stabilityPollMs(1))
        assertEquals(150L, DecisionSpeed.stabilityPollMs(5))
    }

    @Test
    fun `no providers means lite chain is still free gemini only`() {
        // بلا مزوّدات مضافة: السلسلة الخفيفة نماذج Gemini
        // المجانية القائمة فقط، بلا أي مسار بلا نموذج.
        assertEquals(
            listOf(
                FALLBACK_LITE_GEMINI_MODEL,
                PRIMARY_GEMINI_MODEL,
                THIRD_FALLBACK_GEMINI_MODEL
            ),
            getModelChainForTier(ModelRouteTier.LITE)
        )
    }
}
