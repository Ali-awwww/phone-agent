package com.example.executor

import com.example.model.ScreenSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.1.14: هدر مقاس من الكود أُزيل، وأبطأ مرحلة تُسمّى بالقياس. */
class StepSpeedTest {

    @Test
    fun guardedStepCapturesDropFromSixToThree() {
        assertEquals(6, StepTiming.simulatedTreeCapturesPerGuardedStep(false))
        assertEquals(3, StepTiming.simulatedTreeCapturesPerGuardedStep(true))
    }

    @Test
    fun slowestNeedsEnoughSamplesAndUsesMedian() {
        val few = StepTiming.summarize(
            mapOf(StepPhase.MODEL to listOf(9_000L, 9_000L))
        )
        assertNull(StepTiming.slowestPhase(few))
        assertTrue(
            StepTiming.slowestAdviceAr(null).contains("أجمع عينات")
        )
        val stats = StepTiming.summarize(
            mapOf(
                // متوسط ضخم بقيمة شاذة، وسيط صغير: لا يُسمّى أبطأ.
                StepPhase.OBSERVE to listOf(100L, 100L, 100L, 90_000L),
                StepPhase.MODEL to listOf(2_000L, 2_400L, 2_800L)
            )
        )
        val slowest = StepTiming.slowestPhase(stats)
        assertEquals(StepPhase.MODEL, slowest?.phase)
        val advice = StepTiming.slowestAdviceAr(slowest)
        assertTrue(advice.contains("نداء النموذج"))
        assertTrue(advice.contains("مستوى قرار أسرع"))
        assertFalse(advice.contains("مدفوع"))
    }

    @Test
    fun slowestAdvicePerPhaseIsActionable() {
        fun advice(phase: StepPhase): String =
            StepTiming.slowestAdviceAr(
                StepPhaseStats(phase, 5, 1_000L, 900L)
            )
        assertTrue(advice(StepPhase.WAIT).contains("السماح الدائم"))
        assertTrue(advice(StepPhase.OBSERVE).contains("أعيد استخدام"))
        assertTrue(advice(StepPhase.EXECUTE).contains("لا اختصار"))
    }

    @Test
    fun decisionPayloadDropsDuplicatedIndexedLabels() {
        val labels = (1..20).map { "عنصر رقم $it على الشاشة" }
        val snapshot = ScreenSnapshot(
            packageName = "com.example.app",
            visibleTexts = labels + listOf("فقرة شرح غير مرقّمة"),
            clickableLabels = labels.take(10),
            editableHints = listOf("ابحث هنا")
        )
        val before = snapshot.toCompactPromptText()
        val after = snapshot.toDecisionPromptText(labels.toSet())
        // معلومة فريدة تبقى، مكررة تختفي، والحمولة أخف فعلًا.
        assertTrue(after.contains("فقرة شرح غير مرقّمة"))
        assertTrue(after.contains("ابحث هنا"))
        assertTrue(after.contains("com.example.app"))
        assertFalse(after.contains("عنصر رقم 1 على الشاشة"))
        assertTrue(
            "before=${before.length} after=${after.length}",
            after.length < before.length / 2
        )
    }

    @Test
    fun decisionPayloadWithoutIndexedFallsBackToFull() {
        val snapshot = ScreenSnapshot(
            packageName = "com.example.app",
            visibleTexts = listOf("نص ظاهر"),
            clickableLabels = listOf("زر")
        )
        assertEquals(
            snapshot.toCompactPromptText(),
            snapshot.toDecisionPromptText(emptySet())
        )
    }
}
