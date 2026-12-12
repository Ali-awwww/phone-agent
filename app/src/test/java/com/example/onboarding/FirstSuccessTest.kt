package com.example.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.ui.viewmodel.ExecutionOutcome

/**
 * أول خمس دقائق أنجح (1.0.95): أمثلة آمنة تملأ الحقل فقط،
 * واحتفال أول نجاح مرة واحدة لمستخدم لم يُكمل الإعداد.
 */
class FirstSuccessTest {

    @Test
    fun `أمثلة آمنة بلا إرسال ولا حساب ولا مال`() {
        assertEquals(4, FirstSuccessPolicy.examples.size)
        FirstSuccessPolicy.examples.forEach { example ->
            assertTrue(example.commandAr.isNotBlank())
            assertTrue(example.whySafeAr.isNotBlank())
            assertFalse(example.commandAr.contains("أرسل"))
            assertFalse(example.commandAr.contains("اشتر"))
            assertFalse(example.commandAr.contains("ادفع"))
        }
        assertEquals(
            "شو فيك تعمل؟",
            FirstSuccessPolicy.examples.first().commandAr
        )
    }

    @Test
    fun `نجاح فعلي بلا فشل فقط يستحق الاحتفال`() {
        // حدث مهيكل (1.1.0) لا نص تقرير.
        assertTrue(
            FirstSuccessPolicy.isSuccessfulOutcome(
                ExecutionOutcome(1, 0, 0, 0)
            )
        )
        assertFalse(
            FirstSuccessPolicy.isSuccessfulOutcome(
                ExecutionOutcome(1, 0, 1, 0)
            )
        )
        assertFalse(
            FirstSuccessPolicy.isSuccessfulOutcome(
                ExecutionOutcome(0, 0, 1, 0)
            )
        )
        assertFalse(
            FirstSuccessPolicy.isSuccessfulOutcome(
                ExecutionOutcome(1, 0, 0, 1)
            )
        )
        assertFalse(FirstSuccessPolicy.isSuccessfulOutcome(null))
        assertFalse(
            FirstSuccessPolicy.isSuccessfulOutcome(
                ExecutionOutcome(0, 1, 0, 0)
            )
        )
    }

    @Test
    fun `احتفال مرة واحدة ولا احتفال متأخر بعد الإكمال`() {
        val outcome = ExecutionOutcome(2, 0, 0, 0)
        assertTrue(
            FirstSuccessPolicy.shouldCelebrate(
                outcome,
                guidedSetupCompleted = false,
                celebrationDismissed = false
            )
        )
        assertFalse(
            FirstSuccessPolicy.shouldCelebrate(
                outcome,
                guidedSetupCompleted = true,
                celebrationDismissed = false
            )
        )
        assertFalse(
            FirstSuccessPolicy.shouldCelebrate(
                outcome,
                guidedSetupCompleted = false,
                celebrationDismissed = true
            )
        )
    }

    @Test
    fun `أول أمر قبل الموثوقية والاختياري أخيرًا`() {
        val steps = GuidedSetupPolicy.steps
        assertTrue(
            steps.indexOf(GuidedSetupStep.FIRST_COMMAND) <
                steps.indexOf(GuidedSetupStep.NOTIFICATIONS)
        )
        assertTrue(
            steps.indexOf(GuidedSetupStep.BATTERY) <
                steps.indexOf(GuidedSetupStep.PROVIDER)
        )
        assertEquals(GuidedSetupStep.THEME, steps.last())
        // تخطي أول أمر آمن ويتقدم للإشعارات لا يحجب شيئًا.
        val states = GuidedSetupPolicy.states(
            GuidedSetupMeasured(
                accessibilityEnabled = true,
                notificationsEnabled = false,
                batteryExempt = false,
                backupProviderKeyPresent = false
            ),
            GuidedSetupSaved(
                doneSteps = setOf(GuidedSetupStep.WELCOME),
                skippedSteps = setOf(
                    GuidedSetupStep.FIRST_COMMAND
                )
            )
        )
        assertEquals(
            GuidedSetupStep.NOTIFICATIONS,
            GuidedSetupPolicy.nextPending(
                states, GuidedSetupStep.FIRST_COMMAND
            )
        )
    }
}
