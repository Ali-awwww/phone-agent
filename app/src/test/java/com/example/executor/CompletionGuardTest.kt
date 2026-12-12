package com.example.executor

import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.1.11 — حارس انتهاء صارم: سيناريو شكوى المنافس
 * (حذف صورة واحدة ثم متابعة حذف) لا يتكرر عندنا.
 */
class CompletionGuardTest {

    private fun tap(number: Int, target: String, title: String = target) =
        AgentPlanStep(
            stepNumber = number,
            titleAr = title,
            descriptionAr = "",
            actionType = StepActionType.TAP_ELEMENT,
            targetQueryOrText = target,
            targetLabelAr = target
        )

    @Test
    fun `delete one photo - second similar delete is stopped`() {
        val first = tap(1, "حذف", "حذف الصورة")
        val key = CompletionGuard.similarityKey(first)!!
        val decision = CompletionGuard.decide(
            goalAr = "احذف هذه الصورة",
            executedRepeatableKeys = listOf(key),
            nextStep = tap(2, "حذف", "حذف الصورة التالية")
        )
        assertFalse(decision.allowed)
        assertTrue(decision.reasonAr.contains("حارس الانتهاء"))
    }

    @Test
    fun `confirm delete after delete is a different step and allowed`() {
        val key = CompletionGuard.similarityKey(tap(1, "حذف"))!!
        val decision = CompletionGuard.decide(
            goalAr = "احذف هذه الصورة",
            executedRepeatableKeys = listOf(key),
            nextStep = tap(2, "تأكيد الحذف")
        )
        assertTrue(decision.allowed)
    }

    @Test
    fun `explicit count allows up to the count then stops`() {
        val key = CompletionGuard.similarityKey(tap(1, "حذف"))!!
        assertTrue(
            CompletionGuard.decide(
                "احذف ٣ صور", listOf(key), tap(2, "حذف")
            ).allowed
        )
        assertFalse(
            CompletionGuard.decide(
                "احذف ٣ صور", listOf(key, key, key), tap(4, "حذف")
            ).allowed
        )
        assertEquals(3, CompletionGuard.explicitCount("احذف ٣ صور"))
    }

    @Test
    fun `explicit plural allows repeat but step cap still bounds`() {
        val key = CompletionGuard.similarityKey(tap(1, "حذف"))!!
        assertTrue(
            CompletionGuard.decide(
                "احذف كل الصور المكررة", listOf(key, key), tap(3, "حذف")
            ).allowed
        )
        assertEquals(20, CompletionGuard.MAX_TASK_STEPS)
    }

    @Test
    fun `send message repeat to same target stopped when goal singular`() {
        val send = AgentPlanStep(
            stepNumber = 1,
            titleAr = "إرسال رسالة إلى أحمد",
            descriptionAr = "",
            actionType = StepActionType.SEND_MESSAGE,
            targetQueryOrText = "أحمد",
            recipientAr = "أحمد"
        )
        val key = CompletionGuard.similarityKey(send)!!
        assertFalse(
            CompletionGuard.decide(
                "أرسل رسالة إلى أحمد", listOf(key), send.copy(stepNumber = 2)
            ).allowed
        )
    }

    @Test
    fun `normal multi step task is not classified repeatable`() {
        val steps = listOf(
            AgentPlanStep(
                1, "فتح يوتيوب", "", StepActionType.OPEN_APP,
                targetAppName = "يوتيوب"
            ),
            AgentPlanStep(
                2, "بحث عن دروس", "", StepActionType.SEARCH_IN_APP,
                targetQueryOrText = "دروس خط عربي"
            ),
            tap(3, "دروس الخط العربي للمبتدئين"),
            AgentPlanStep(
                4, "تمرير", "", StepActionType.SCROLL_SCREEN,
                targetQueryOrText = "down"
            ),
            AgentPlanStep(
                5, "كتابة تعليق فيه كلمة حذف", "",
                StepActionType.INPUT_TEXT,
                targetQueryOrText = "index:3",
                inputTextAr = "لا تحذف هذا"
            )
        )
        steps.forEach { step ->
            assertNull(
                "step ${step.titleAr} must not be repeatable",
                CompletionGuard.classify(step)
            )
            assertTrue(
                CompletionGuard.decide(
                    "افتح يوتيوب وابحث", emptyList(), step
                ).allowed
            )
        }
    }

    @Test
    fun `loop fingerprint repeated on same screen is detected`() {
        var state = TaskLoopState(goalAr = "هدف")
        val fp = actionFingerprint("TAP_ELEMENT:حذف", null)
        assertFalse(state.isLooping(fp))
        state = state.recordDecision(fp)
        // نفس الإجراء على نفس الشاشة مرة أخرى = حلقة توقف.
        assertTrue(state.isLooping(fp))
    }

    @Test
    fun `goal recheck prompt names original goal and finish`() {
        val prompt = CompletionGuard.goalRecheckPromptAr(
            "احذف هذه الصورة", "حذف الصورة"
        )
        assertTrue(prompt.contains("احذف هذه الصورة"))
        assertTrue(prompt.contains("finish_task"))
        assertTrue(prompt.contains("لا تكرر"))
    }
}
