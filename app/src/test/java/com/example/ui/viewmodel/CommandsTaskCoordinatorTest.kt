package com.example.ui.viewmodel

import com.example.executor.QueuePolicy
import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-logic tests for the extracted task coordinator: queue wording,
 * stale-command decisions, and the plan chat summary must stay
 * byte-identical to the pre-extraction CommandsViewModel behavior.
 */
class CommandsTaskCoordinatorTest {

    @Test
    fun `queued offline message keeps command and reason`() {
        val msg = CommandsTaskCoordinatorLogic.queuedOfflineMessage("افتح المتصفح", "لا شبكة")
        assertTrue(msg.contains("«افتح المتصفح»"))
        assertTrue(msg.endsWith("\n(لا شبكة)"))
    }

    @Test
    fun `stale decisions map to message and stored error, execute maps to null`() {
        assertNull(
            CommandsTaskCoordinatorLogic.staleQueuedMessage("أمر", QueuePolicy.Decision.EXECUTE)
        )
        assertNull(CommandsTaskCoordinatorLogic.staleQueuedError(QueuePolicy.Decision.EXECUTE))

        val expired = CommandsTaskCoordinatorLogic.staleQueuedMessage(
            "أمر", QueuePolicy.Decision.EXPIRED
        )
        assertTrue(expired!!.contains("انتهت صلاحية"))
        assertTrue(expired.contains("«أمر»"))
        assertEquals(
            "انتهت صلاحية الأمر المعلّق (أكثر من يوم)",
            CommandsTaskCoordinatorLogic.staleQueuedError(QueuePolicy.Decision.EXPIRED)
        )

        val reconfirm = CommandsTaskCoordinatorLogic.staleQueuedMessage(
            "أمر", QueuePolicy.Decision.NEEDS_RECONFIRM
        )
        assertTrue(reconfirm!!.contains("أكثر من ساعتين"))
        assertEquals(
            "يحتاج إعادة تأكيد لقدمه",
            CommandsTaskCoordinatorLogic.staleQueuedError(QueuePolicy.Decision.NEEDS_RECONFIRM)
        )
    }

    @Test
    fun `queue policy boundaries still drive the coordinator decisions`() {
        val now = 100L * 60 * 60 * 1000
        assertEquals(
            QueuePolicy.Decision.EXECUTE,
            QueuePolicy.decide(now - QueuePolicy.RECONFIRM_AFTER_MS, now)
        )
        assertEquals(
            QueuePolicy.Decision.NEEDS_RECONFIRM,
            QueuePolicy.decide(now - QueuePolicy.RECONFIRM_AFTER_MS - 1, now)
        )
        assertEquals(
            QueuePolicy.Decision.EXPIRED,
            QueuePolicy.decide(now - QueuePolicy.EXPIRE_AFTER_MS - 1, now)
        )
    }

    @Test
    fun `done message and notification wording`() {
        assertEquals(
            "✅ عاد الاتصال بالشبكة: نُفّذ الأمر المجدول «افتح الساعة» بنجاح.",
            CommandsTaskCoordinatorLogic.queuedDoneMessage("افتح الساعة")
        )
        assertEquals(
            "اكتمل تنفيذ أمر من الطابور",
            CommandsTaskCoordinatorLogic.queuedNotificationTitle(true)
        )
        assertEquals(
            "تعذّر تنفيذ أمر من الطابور",
            CommandsTaskCoordinatorLogic.queuedNotificationTitle(false)
        )
        assertEquals(
            "عاد الاتصال وتم تنفيذ: أمر",
            CommandsTaskCoordinatorLogic.queuedNotificationBody("أمر", true)
        )
        assertEquals(
            "عاد الاتصال لكن تعذّر إكمال: أمر",
            CommandsTaskCoordinatorLogic.queuedNotificationBody("أمر", false)
        )
    }

    @Test
    fun `plan summary lists steps, approval tags and spoken reply`() {
        val plan = AgentPlan(
            originalCommand = "افتح المتصفح وابحث",
            understandingSummaryAr = "فتح المتصفح ثم البحث",
            spokenReplyAr = "جهّزت الخطة، أكمل؟",
            steps = listOf(
                AgentPlanStep(
                    stepNumber = 1,
                    titleAr = "فتح المتصفح",
                    descriptionAr = "",
                    actionType = StepActionType.OPEN_APP
                ),
                AgentPlanStep(
                    stepNumber = 2,
                    titleAr = "إرسال النتيجة",
                    descriptionAr = "",
                    actionType = StepActionType.SEND_MESSAGE,
                    requiresApproval = true
                )
            )
        )
        assertEquals(
            "جهّزت خطة من 2 خطوات: فتح المتصفح ثم البحث\n" +
                "1. فتح المتصفح\n" +
                "2. إرسال النتيجة [يتطلب موافقتك]\n" +
                "\n" +
                "جهّزت الخطة، أكمل؟",
            CommandsTaskCoordinatorLogic.planChatSummary(plan)
        )
    }

    @Test
    fun `plan summary omits blank spoken reply`() {
        val plan = AgentPlan(
            originalCommand = "أمر",
            understandingSummaryAr = "ملخص",
            spokenReplyAr = "  ",
            steps = listOf(
                AgentPlanStep(
                    stepNumber = 1,
                    titleAr = "خطوة",
                    descriptionAr = "",
                    actionType = StepActionType.OPEN_APP
                )
            )
        )
        assertEquals(
            "جهّزت خطة من 1 خطوات: ملخص\n1. خطوة",
            CommandsTaskCoordinatorLogic.planChatSummary(plan)
        )
    }
}
