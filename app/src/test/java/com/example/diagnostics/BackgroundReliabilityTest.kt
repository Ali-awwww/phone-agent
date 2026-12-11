package com.example.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.63 — موثوقية الخلفية: تجميع الحالات والملخص والبنود
 * الحرجة و«لا ينطبق» حسب إصدار الجهاز. منطق نقي فقط؛ الفحص
 * الفعلي من النظام رقيق ويُتحقق منه على جهاز علي.
 */
class BackgroundReliabilityTest {

    private fun input(
        sdkInt: Int = 34,
        batteryExempt: Boolean = true,
        accessibilityEnabled: Boolean = true,
        notificationsEnabled: Boolean = true,
        overlayGranted: Boolean = true,
        exactAlarmsGranted: Boolean = true,
        appLockEnabled: Boolean = false
    ) = ReliabilityInput(
        sdkInt = sdkInt,
        batteryExempt = batteryExempt,
        accessibilityEnabled = accessibilityEnabled,
        notificationsEnabled = notificationsEnabled,
        overlayGranted = overlayGranted,
        exactAlarmsGranted = exactAlarmsGranted,
        appLockEnabled = appLockEnabled
    )

    private fun statusOf(
        checks: List<ReliabilityCheck>,
        id: ReliabilityItemId
    ): ReliabilityStatus = checks.first { it.id == id }.status

    @Test
    fun allReadyExceptOptionalLockOff() {
        val checks = BackgroundReliability.evaluate(input())
        // القفل مطفأ اختياريًا: لا ينطبق ولا يُحسب نقصًا.
        assertEquals(
            ReliabilityStatus.NOT_APPLICABLE,
            statusOf(checks, ReliabilityItemId.APP_LOCK)
        )
        val summary = BackgroundReliability.summarize(checks)
        assertEquals(5, summary.ready)
        assertEquals(5, summary.applicable)
        assertTrue(summary.allReady)
        assertTrue(summary.criticalMissing.isEmpty())
        assertNull(BackgroundReliability.criticalWarningAr(summary))
        assertEquals(
            "٥ من ٥ جاهز",
            BackgroundReliability.summaryLineAr(summary)
        )
    }

    @Test
    fun appLockEnabledCountsReadyAndNeverConflicts() {
        val checks = BackgroundReliability.evaluate(
            input(appLockEnabled = true)
        )
        assertEquals(
            ReliabilityStatus.READY,
            statusOf(checks, ReliabilityItemId.APP_LOCK)
        )
        val summary = BackgroundReliability.summarize(checks)
        assertEquals(6, summary.ready)
        assertEquals(6, summary.applicable)
        assertTrue(summary.allReady)
    }

    @Test
    fun criticalMissingBatteryAndAccessibilityWarnsByName() {
        val checks = BackgroundReliability.evaluate(
            input(batteryExempt = false, accessibilityEnabled = false)
        )
        assertEquals(
            ReliabilityStatus.NEEDS_ACTION,
            statusOf(checks, ReliabilityItemId.BATTERY)
        )
        assertEquals(
            ReliabilityStatus.NEEDS_ACTION,
            statusOf(checks, ReliabilityItemId.ACCESSIBILITY)
        )
        val summary = BackgroundReliability.summarize(checks)
        assertEquals(3, summary.ready)
        assertEquals(5, summary.applicable)
        assertFalse(summary.allReady)
        assertEquals(
            listOf(
                ReliabilityItemId.BATTERY,
                ReliabilityItemId.ACCESSIBILITY
            ),
            summary.criticalMissing
        )
        val warning = BackgroundReliability.criticalWarningAr(summary)
        assertTrue(warning!!.contains("إعفاء تحسين البطارية"))
        assertTrue(warning.contains("خدمة إمكانية الوصول"))
        assertTrue(warning.contains("مهام الخلفية قد تتوقف"))
        assertEquals(
            "٣ من ٥ جاهز",
            BackgroundReliability.summaryLineAr(summary)
        )
    }

    @Test
    fun singleCriticalMissingNamesOnlyItself() {
        val summary = BackgroundReliability.summarize(
            BackgroundReliability.evaluate(input(batteryExempt = false))
        )
        assertEquals(
            listOf(ReliabilityItemId.BATTERY),
            summary.criticalMissing
        )
        val warning = BackgroundReliability.criticalWarningAr(summary)!!
        assertTrue(warning.contains("إعفاء تحسين البطارية"))
        assertFalse(warning.contains("إمكانية الوصول"))
    }

    @Test
    fun nonCriticalMissingDoesNotWarn() {
        val checks = BackgroundReliability.evaluate(
            input(
                notificationsEnabled = false,
                overlayGranted = false,
                exactAlarmsGranted = false
            )
        )
        val summary = BackgroundReliability.summarize(checks)
        assertEquals(2, summary.ready)
        assertEquals(5, summary.applicable)
        assertFalse(summary.allReady)
        assertTrue(summary.criticalMissing.isEmpty())
        assertNull(BackgroundReliability.criticalWarningAr(summary))
    }

    @Test
    fun exactAlarmsNotApplicableBeforeAndroid12() {
        // قبل API 31 لا قيد إذن على المنبهات الدقيقة: لا ينطبق
        // حتى لو قال الفحص «غير ممنوح»، ولا يُحسب في الملخص.
        val old = BackgroundReliability.evaluate(
            input(sdkInt = 30, exactAlarmsGranted = false)
        )
        assertEquals(
            ReliabilityStatus.NOT_APPLICABLE,
            statusOf(old, ReliabilityItemId.EXACT_ALARMS)
        )
        val oldSummary = BackgroundReliability.summarize(old)
        assertEquals(4, oldSummary.ready)
        assertEquals(4, oldSummary.applicable)
        assertTrue(oldSummary.allReady)

        // عند الحد بالضبط (31) ينطبق ويحتاج إجراء إن لم يُمنح.
        val atLimit = BackgroundReliability.evaluate(
            input(sdkInt = 31, exactAlarmsGranted = false)
        )
        assertEquals(
            ReliabilityStatus.NEEDS_ACTION,
            statusOf(atLimit, ReliabilityItemId.EXACT_ALARMS)
        )
        val granted = BackgroundReliability.evaluate(
            input(sdkInt = 31, exactAlarmsGranted = true)
        )
        assertEquals(
            ReliabilityStatus.READY,
            statusOf(granted, ReliabilityItemId.EXACT_ALARMS)
        )
    }

    @Test
    fun onlyBatteryAndAccessibilityAreCritical() {
        val checks = BackgroundReliability.evaluate(input())
        assertEquals(
            setOf(
                ReliabilityItemId.BATTERY,
                ReliabilityItemId.ACCESSIBILITY
            ),
            checks.filter { it.critical }.map { it.id }.toSet()
        )
        assertEquals(6, checks.size)
        assertEquals(
            ReliabilityItemId.values().toSet(),
            checks.map { it.id }.toSet()
        )
    }

    @Test
    fun arabicDigitsConversion() {
        assertEquals("٠", BackgroundReliability.toArabicDigits(0))
        assertEquals("٦", BackgroundReliability.toArabicDigits(6))
        assertEquals("١٢", BackgroundReliability.toArabicDigits(12))
    }
}
