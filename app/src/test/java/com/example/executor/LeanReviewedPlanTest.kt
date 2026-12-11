package com.example.executor

import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.0.85: بساطة + مراجعة بعين جديدة — سياسات نقية. */
class LeanReviewedPlanTest {

    private fun step(
        n: Int,
        type: StepActionType,
        title: String = "خطوة $n",
        app: String = "",
        target: String = "",
        approval: Boolean = false
    ) = AgentPlanStep(
        stepNumber = n,
        titleAr = title,
        descriptionAr = title,
        actionType = type,
        targetAppName = app,
        targetQueryOrText = target,
        requiresApproval = approval
    )

    private fun plan(steps: List<AgentPlanStep>) = AgentPlan(
        originalCommand = "أمر",
        understandingSummaryAr = "فهم",
        spokenReplyAr = "رد",
        steps = steps
    )

    @Test
    fun `compact removes only certain filler`() {
        val verbose = plan(
            listOf(
                step(1, StepActionType.OPEN_APP, "افتح واتساب", app = "واتساب"),
                step(2, StepActionType.WAIT_AND_VERIFY, "انتظر"),
                step(3, StepActionType.WAIT_AND_VERIFY, "انتظر أكثر"),
                step(4, StepActionType.READ_SCREEN_AND_SUMMARIZE, "اقرأ"),
                step(5, StepActionType.READ_SCREEN_AND_SUMMARIZE, "اقرأ مجددًا"),
                step(6, StepActionType.TAP_ELEMENT, "اضغط معاذ", target = "معاذ"),
                step(7, StepActionType.TAP_ELEMENT, "اضغط معاذ", target = "معاذ"),
                step(
                    8, StepActionType.SEND_MESSAGE, "أرسل",
                    target = "تمام", approval = true
                )
            )
        )
        val result = LeanPlanPolicy.compact(verbose)
        assertEquals(3, result.removedSteps)
        assertEquals(5, result.plan.steps.size)
        // الموافقة والفعل الحقيقي بقيا، والترقيم متسلسل.
        assertTrue(result.plan.steps.last().requiresApproval)
        assertEquals(
            listOf(1, 2, 3, 4, 5),
            result.plan.steps.map { it.stepNumber }
        )
    }

    @Test
    fun `compact keeps different targets and approvals`() {
        val real = plan(
            listOf(
                step(1, StepActionType.TAP_ELEMENT, "اضغط", target = "أ"),
                step(2, StepActionType.TAP_ELEMENT, "اضغط", target = "ب"),
                step(
                    3, StepActionType.SEND_MESSAGE, "أرسل",
                    target = "تمام", approval = true
                ),
                step(
                    4, StepActionType.SEND_MESSAGE, "أرسل",
                    target = "تمام", approval = true
                )
            )
        )
        val result = LeanPlanPolicy.compact(real)
        assertEquals(0, result.removedSteps)
        assertEquals(4, result.plan.steps.size)
    }

    @Test
    fun `simulated before after average steps`() {
        // قياس محاكى مصرّح: خطط مطوّلة نموذجية من المخطط.
        val verbosePlans = listOf(
            plan(
                listOf(
                    step(1, StepActionType.OPEN_APP, "افتح", app = "واتساب"),
                    step(2, StepActionType.WAIT_AND_VERIFY, "انتظر"),
                    step(3, StepActionType.WAIT_AND_VERIFY, "انتظر"),
                    step(4, StepActionType.TAP_ELEMENT, "اضغط", target = "معاذ"),
                    step(5, StepActionType.READ_SCREEN_AND_SUMMARIZE, "اقرأ"),
                    step(6, StepActionType.READ_SCREEN_AND_SUMMARIZE, "اقرأ")
                )
            ),
            plan(
                listOf(
                    step(1, StepActionType.OPEN_APP, "افتح", app = "الإعدادات"),
                    step(2, StepActionType.SCROLL_SCREEN, "مرّر"),
                    step(3, StepActionType.SCROLL_SCREEN, "مرّر"),
                    step(4, StepActionType.TAP_ELEMENT, "اضغط", target = "واي فاي")
                )
            ),
            plan(
                listOf(
                    step(1, StepActionType.SET_ALARM, "منبه", target = "٧")
                )
            )
        )
        val before = LeanPlanPolicy.averageSteps(verbosePlans)
        val after = LeanPlanPolicy.averageSteps(
            verbosePlans.map { LeanPlanPolicy.compact(it).plan }
        )
        assertEquals(11.0 / 3, before, 0.001)
        assertEquals(8.0 / 3, after, 0.001)
        assertTrue(after < before)
    }

    @Test
    fun `review only complex or sensitive`() {
        val simple = plan(
            listOf(step(1, StepActionType.OPEN_APP, "افتح", app = "واتساب"))
        )
        assertFalse(PlanReviewPolicy.shouldReview(simple))

        val complex = plan(
            (1..5).map {
                step(it, StepActionType.TAP_ELEMENT, "اضغط $it", target = "$it")
            }
        )
        assertTrue(PlanReviewPolicy.shouldReview(complex))

        val sensitive = plan(
            listOf(
                step(
                    1, StepActionType.SEND_MESSAGE, "أرسل",
                    target = "تمام", approval = true
                )
            )
        )
        assertTrue(PlanReviewPolicy.shouldReview(sensitive))

        val connector = plan(
            listOf(step(1, StepActionType.CONNECTOR_TOOL, "أداة"))
        )
        assertTrue(PlanReviewPolicy.shouldReview(connector))
    }

    @Test
    fun `review validate caps and notice`() {
        val review = PlanReviewPolicy.validate(
            risksAr = listOf(
                "الشخص قد يكون خطأ", "الشخص قد يكون خطأ",
                "  ", "x".repeat(200), "خطر ثانٍ", "خطر ثالث",
                "خطر رابع"
            ),
            suggestedChangeAr = "تحقق من الاسم أولًا"
        )
        assertEquals(3, review.risksAr.size)
        assertTrue(review.hasFindings)
        assertTrue(review.noticeAr().contains("مراجعة بعين جديدة"))
        assertTrue(review.noticeAr().contains("القرار والموافقة لك"))

        val clean = PlanReviewPolicy.validate(emptyList(), "")
        assertFalse(clean.hasFindings)
        assertEquals("", clean.noticeAr())
    }
}
