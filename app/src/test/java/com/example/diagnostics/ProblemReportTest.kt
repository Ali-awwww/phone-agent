package com.example.diagnostics

import com.example.data.ai.ModelCallPurpose
import com.example.data.ai.UsagePeriodSummary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تقرير المشكلة (1.0.58): تجميع كامل بأرقام حقيقية الشكل،
 * وتنقية كل نص حر قبل خروجه من التطبيق.
 */
class ProblemReportTest {

    private fun data(
        description: String = "يتجمد عند فتح اللعبة",
        usage: UsagePeriodSummary? = UsagePeriodSummary(
            days = 7,
            calls = 20,
            fallbackCalls = 2,
            callsByPurpose = mapOf(
                ModelCallPurpose.PLANNING to 6,
                ModelCallPurpose.DECISION to 10,
                ModelCallPurpose.VERIFICATION to 3,
                ModelCallPurpose.OTHER to 1
            ),
            callsWithTokens = 18,
            promptTokens = 16_000,
            candidatesTokens = 2_000,
            callsMissingCandidatesTokens = 1,
            totalTokens = 18_500
        ),
        crashes: List<CrashRecord> = listOf(
            CrashRecord(
                atMs = 1_700_000_000_000,
                summary = "IllegalStateException: token=abc123secret",
                stack = "at com.example.Foo.bar(Foo.kt:1) " +
                    "password: hunter2pass"
            )
        )
    ) = ProblemReportData(
        versionName = "1.0.58",
        versionCode = 59,
        androidRelease = "14",
        sdkInt = 34,
        deviceModel = "SM-S918B",
        themeNameAr = "ليلي عميق",
        essentialPermissions = listOf(
            EssentialPermissionState("خدمة إمكانية الوصول", granted = true),
            EssentialPermissionState("الإشعارات", granted = false)
        ),
        startupSamplesMs = listOf(900, 1100, 1000),
        usage7Days = usage,
        crashes = crashes,
        userDescription = description
    )

    @Test
    fun `report gathers version device theme permissions startup usage crashes`() {
        val report = ProblemReport.build(data()) { "وقت-$it" }
        assertTrue(report.contains("تقرير مشكلة — وكيل الهاتف"))
        assertTrue(report.contains("الإصدار: 1.0.58 (بناء 59)"))
        assertTrue(report.contains("أندرويد: 14 (API 34)"))
        assertTrue(report.contains("SM-S918B"))
        assertTrue(report.contains("الثيم الحالي: ليلي عميق"))
        assertTrue(report.contains("يتجمد عند فتح اللعبة"))
        assertTrue(report.contains("خدمة إمكانية الوصول: ممنوح"))
        assertTrue(report.contains("الإشعارات: غير ممنوح"))
        // آخر إقلاع 1000 ووسيط 1000 من ثلاث قياسات.
        assertTrue(report.contains("آخر إقلاع بارد: 1000"))
        assertTrue(report.contains("النداءات: 20"))
        assertTrue(report.contains("تخطيط 6"))
        assertTrue(report.contains("قرار خطوة 10"))
        assertTrue(report.contains("تحويل احتياطي: 2"))
        assertTrue(report.contains("18500"))
        assertTrue(report.contains("18 من 20"))
        assertTrue(report.contains("IllegalStateException"))
        assertTrue(report.contains("لا يحمل مفاتيح"))
    }

    @Test
    fun `secrets in description and crashes are scrubbed`() {
        val report = ProblemReport.build(
            data(
                description = "كلمة المرور: mysecret99 " +
                    "وراسلني ali@example.com ورمز التحقق 482913"
            )
        ) { "وقت" }
        assertFalse(report.contains("mysecret99"))
        assertFalse(report.contains("ali@example.com"))
        assertFalse(report.contains("482913"))
        assertFalse(report.contains("abc123secret"))
        assertFalse(report.contains("hunter2pass"))
    }

    @Test
    fun `empty description no crashes and unmeasured usage are honest`() {
        val report = ProblemReport.build(
            data(
                description = "  ",
                usage = UsagePeriodSummary(
                    days = 7,
                    calls = 0,
                    fallbackCalls = 0,
                    callsByPurpose = emptyMap(),
                    callsWithTokens = 0,
                    promptTokens = 0,
                    candidatesTokens = 0,
                    callsMissingCandidatesTokens = 0,
                    totalTokens = 0
                ),
                crashes = emptyList()
            )
        ) { "وقت" }
        assertTrue(report.contains("بلا وصف."))
        assertTrue(report.contains("لا نداءات نموذج مسجلة"))
        assertTrue(report.contains("لا أعطال مسجلة"))
    }

    @Test
    fun `unreadable usage and unmeasured tokens say so`() {
        val unreadable = ProblemReport.build(data(usage = null)) { "وقت" }
        assertTrue(unreadable.contains("تعذّرت قراءة ملخص الاستهلاك"))

        val unmeasured = ProblemReport.build(
            data(
                usage = UsagePeriodSummary(
                    days = 7,
                    calls = 5,
                    fallbackCalls = 0,
                    callsByPurpose = mapOf(ModelCallPurpose.PLANNING to 5),
                    callsWithTokens = 0,
                    promptTokens = 0,
                    candidatesTokens = 0,
                    callsMissingCandidatesTokens = 0,
                    totalTokens = 0
                )
            )
        ) { "وقت" }
        assertTrue(unmeasured.contains("النداءات: 5"))
        assertTrue(unmeasured.contains("التوكنات غير مُقاسة بعد"))
    }
}
