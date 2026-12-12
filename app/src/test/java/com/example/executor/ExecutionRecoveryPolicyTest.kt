package com.example.executor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.1.6: تقرير استرداد التنفيذ — ما حدث/أُنجز/لم يُنجز/التالي. */
class ExecutionRecoveryPolicyTest {

    @Test
    fun stopReportNamesDoneNotDoneAndResumeOnly() {
        val report = ExecutionRecoveryPolicy.buildRecoveryReportAr(
            kind = ExecutionStopKind.USER_STOPPED,
            reasonAr = "",
            succeededAr = listOf("الخطوة 1 (فتح واتساب): نجح"),
            unverifiedAr = emptyList(),
            failedAr = emptyList(),
            notDoneTitlesAr = listOf("الخطوة 2: إرسال الرسالة"),
            sensitiveConfirmedTitlesAr = emptyList()
        )
        assertTrue(report.contains("أوقفتَ المهمة"))
        assertTrue(report.contains("ما أُنجز فعلًا"))
        assertTrue(report.contains("فتح واتساب"))
        assertTrue(report.contains("ما لم يُنجز"))
        assertTrue(report.contains("إرسال الرسالة"))
        assertTrue(report.contains("إكمال الباقي فقط"))
        assertTrue(report.contains("ما نجح لن يُعاد"))
    }

    @Test
    fun sensitiveConfirmedForbidsWholeCommandRetry() {
        val report = ExecutionRecoveryPolicy.buildRecoveryReportAr(
            kind = ExecutionStopKind.UNEXPECTED_ERROR,
            reasonAr = "انقطع الاتصال بالمزوّد.",
            succeededAr = listOf("الخطوة 1 (إرسال لمعاذ): نجح"),
            unverifiedAr = emptyList(),
            failedAr = emptyList(),
            notDoneTitlesAr = listOf("الخطوة 2: فتح الصور"),
            sensitiveConfirmedTitlesAr = listOf("إرسال لمعاذ")
        )
        assertTrue(report.contains("لا تعيد الأمر كاملًا"))
        assertTrue(report.contains("إرسال لمعاذ"))
        assertFalse(
            ExecutionRecoveryPolicy.canRetryWholeCommand(1, 0)
        )
    }

    @Test
    fun wholeRetryOnlyWhenNothingDoneOrAttempted() {
        assertTrue(ExecutionRecoveryPolicy.canRetryWholeCommand(0, 0))
        assertFalse(ExecutionRecoveryPolicy.canRetryWholeCommand(1, 0))
        assertFalse(ExecutionRecoveryPolicy.canRetryWholeCommand(0, 1))
        val next = ExecutionRecoveryPolicy.nextStepAr(
            kind = ExecutionStopKind.UNEXPECTED_ERROR,
            succeededCount = 0,
            unverifiedCount = 0,
            sensitiveConfirmedTitlesAr = emptyList(),
            hasRemainingSteps = true
        )
        assertTrue(next.contains("أعد إرسال الأمر"))
        assertTrue(next.contains("لا تكرار"))
    }

    @Test
    fun errorAfterProgressResumesRemainingOnly() {
        val next = ExecutionRecoveryPolicy.nextStepAr(
            kind = ExecutionStopKind.UNEXPECTED_ERROR,
            succeededCount = 2,
            unverifiedCount = 0,
            sensitiveConfirmedTitlesAr = emptyList(),
            hasRemainingSteps = true
        )
        assertTrue(next.contains("تحقق من الاتصال والمزوّد"))
        assertTrue(next.contains("إكمال الباقي فقط"))
    }

    @Test
    fun nothingDoneIsSaidPlainlyAndTailNeedsRemaining() {
        val report = ExecutionRecoveryPolicy.buildRecoveryReportAr(
            kind = ExecutionStopKind.USER_CANCELLED,
            reasonAr = "",
            succeededAr = emptyList(),
            unverifiedAr = listOf("الخطوة 1: نقر زر"),
            failedAr = listOf("الخطوة 2: عنصر غير موجود"),
            notDoneTitlesAr = emptyList(),
            sensitiveConfirmedTitlesAr = emptyList()
        )
        assertTrue(report.contains("لا شيء بعد"))
        assertTrue(report.contains("قد يكون تم أو لم يتم"))
        assertTrue(report.contains("لا خطوات متبقية"))
        assertNull(
            ExecutionRecoveryPolicy.recoveryTailAr(
                notDoneTitlesAr = emptyList(),
                succeededCount = 1,
                unverifiedCount = 0,
                sensitiveConfirmedTitlesAr = emptyList()
            )
        )
        val tail = ExecutionRecoveryPolicy.recoveryTailAr(
            notDoneTitlesAr = listOf("الخطوة 3: الحفظ"),
            succeededCount = 1,
            unverifiedCount = 0,
            sensitiveConfirmedTitlesAr = emptyList()
        )
        assertEquals(true, tail?.contains("الحفظ"))
        assertEquals(true, tail?.contains("الخطوة التالية"))
    }
}
