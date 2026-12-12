package com.example.executor

import com.example.data.local.ActionLogEntity
import com.example.data.local.ActionStatus
import com.example.data.local.TaskRunEntity
import com.example.model.StepVerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.1.17 «لماذا تفشل المهمة؟»: تصنيف كل نهاية فشل،
 * تجميع ونسب آخر 30 يومًا، توافق رجعي (غير مصنّف)،
 * ولا محتوى في الفئات.
 */
class TaskFailureTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    @Test
    fun throwableClassificationCoversQuotaAuthBusyNetwork() {
        assertEquals(
            TaskFailureReason.QUOTA_EXHAUSTED,
            TaskFailurePolicy.fromThrowable(
                RuntimeException("429 RESOURCE_EXHAUSTED quota")
            ).reason
        )
        assertEquals(
            TaskFailureReason.PROVIDER_AUTH,
            TaskFailurePolicy.fromThrowable(
                RuntimeException("401 invalid api key")
            ).reason
        )
        assertEquals(
            TaskFailureReason.MODEL_BUSY,
            TaskFailurePolicy.fromThrowable(
                RuntimeException("503 UNAVAILABLE overloaded")
            ).reason
        )
        assertEquals(
            TaskFailureReason.NETWORK_TIMEOUT,
            TaskFailurePolicy.fromThrowable(
                java.net.UnknownHostException("Unable to resolve host")
            ).reason
        )
        assertEquals(
            TaskFailureStage.DECISION,
            TaskFailurePolicy.fromThrowable(
                RuntimeException("429 quota")
            ).stage
        )
    }

    @Test
    fun stepOutcomeClassificationCoversGateAndVerification() {
        assertEquals(
            TaskFailureReason.SENSITIVE_SCREEN,
            TaskFailurePolicy.fromStepOutcome(
                StepVerificationStatus.VERIFICATION_FAILED,
                sensitiveUiDetected = true,
                unableToVerify = false,
                screenReadable = true
            ).reason
        )
        assertEquals(
            TaskFailureReason.SCREEN_UNREADABLE,
            TaskFailurePolicy.fromStepOutcome(
                StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                sensitiveUiDetected = false,
                unableToVerify = false,
                screenReadable = false
            ).reason
        )
        assertEquals(
            TaskFailureReason.ELEMENT_NOT_FOUND,
            TaskFailurePolicy.fromStepOutcome(
                StepVerificationStatus.NOT_FOUND_ON_SCREEN,
                sensitiveUiDetected = false,
                unableToVerify = false,
                screenReadable = true
            ).reason
        )
        assertEquals(
            TaskFailureReason.UNABLE_TO_VERIFY,
            TaskFailurePolicy.fromStepOutcome(
                StepVerificationStatus.UNABLE_TO_VERIFY,
                sensitiveUiDetected = false,
                unableToVerify = true,
                screenReadable = true
            ).reason
        )
        assertEquals(
            TaskFailureReason.VERIFICATION_FAILED,
            TaskFailurePolicy.fromStepOutcome(
                StepVerificationStatus.VERIFICATION_FAILED,
                sensitiveUiDetected = false,
                unableToVerify = false,
                screenReadable = true
            ).reason
        )
    }

    @Test
    fun everyReasonHasArabicLabelAndAdvice() {
        // لا فئة صامتة: كل سبب له اسم عربي وخطوة علاج،
        // والعدد يغطي نهايات الحلقة والمنفّذ المعدودة.
        assertEquals(20, TaskFailureReason.entries.size)
        TaskFailureReason.entries.forEach { reason ->
            assertTrue(reason.labelAr.isNotBlank())
            assertTrue(reason.adviceAr.isNotBlank())
            assertEquals(
                reason,
                TaskFailureReason.fromName(reason.name)
            )
        }
        assertNull(TaskFailureReason.fromName(null))
        assertNull(TaskFailureReason.fromName("OTHER"))
        assertNull(TaskFailureStage.fromName("مجهولة"))
    }

    private fun log(
        taskId: String,
        status: ActionStatus,
        agoDays: Long = 1
    ) = ActionLogEntity(
        timestamp = now - agoDays * day,
        title = "خطوة",
        details = "تفاصيل",
        status = status.name,
        taskId = taskId
    )

    private fun run(
        taskId: String,
        reason: TaskFailureReason?,
        agoDays: Long = 1
    ) = TaskRunEntity(
        taskId = taskId,
        commandAr = "أمر",
        startedAtMs = now - agoDays * day,
        failureReason = reason?.name,
        failureStage = reason?.let { "EXECUTION" }
    )

    @Test
    fun summarizeCountsPercentsAndTopReason() {
        val logs = listOf(
            log("a", ActionStatus.FAILED),
            log("b", ActionStatus.FAILED),
            log("c", ActionStatus.SUCCESS),
            log("c", ActionStatus.FAILED),
            log("d", ActionStatus.SUCCESS),
            // إيقاف علي بعد نجاح: النتيجة نجاح والسبب وحده يكشف.
            log("e", ActionStatus.SUCCESS),
            // خارج النافذة.
            log("f", ActionStatus.FAILED, agoDays = 40)
        )
        val runs = listOf(
            run("a", TaskFailureReason.QUOTA_EXHAUSTED),
            run("b", TaskFailureReason.QUOTA_EXHAUSTED),
            run("c", TaskFailureReason.ELEMENT_NOT_FOUND),
            run("d", null),
            run("e", TaskFailureReason.USER_STOPPED),
            run("f", TaskFailureReason.QUOTA_EXHAUSTED, agoDays = 40)
        )
        val stats = TaskFailureStatsPolicy.summarize(
            logs, runs, now
        )
        // a,b,c,e — الناجحة d وخارج النافذة f لا تُحسبان.
        assertEquals(4, stats.totalFailedOrStopped)
        assertEquals(
            TaskFailureReason.QUOTA_EXHAUSTED,
            stats.topReason
        )
        val quota = stats.counts.first {
            it.reason == TaskFailureReason.QUOTA_EXHAUSTED
        }
        assertEquals(2, quota.count)
        assertEquals(50, quota.percent)
        assertEquals(25, stats.counts[1].percent)
    }

    @Test
    fun legacyTasksWithoutReasonAreUnclassifiedNotGuessed() {
        val logs = listOf(
            log("old", ActionStatus.FAILED),
            log("new", ActionStatus.CANCELLED)
        )
        val runs = listOf(
            // رأس قبل 1.1.17: بلا سبب مسجل.
            run("old", null),
            run("new", TaskFailureReason.APPROVAL_TIMEOUT)
        )
        val stats = TaskFailureStatsPolicy.summarize(
            logs, runs, now
        )
        assertEquals(2, stats.totalFailedOrStopped)
        val unclassified = stats.counts.first { it.reason == null }
        assertEquals(1, unclassified.count)
        assertEquals(
            "غير مصنّف (قبل هذا الإصدار)",
            unclassified.labelAr
        )
        // الأكثر مصنّفًا لا يختار غير المصنّف أبدًا.
        assertEquals(
            TaskFailureReason.APPROVAL_TIMEOUT,
            stats.topReason
        )
    }

    @Test
    fun emptyAndSuccessOnlyGiveHonestZero() {
        val stats = TaskFailureStatsPolicy.summarize(
            listOf(log("ok", ActionStatus.SUCCESS)),
            listOf(run("ok", null)),
            now
        )
        assertEquals(0, stats.totalFailedOrStopped)
        assertTrue(stats.counts.isEmpty())
        assertNull(stats.topReason)
    }
}
