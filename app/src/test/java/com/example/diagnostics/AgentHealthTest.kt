package com.example.diagnostics

import com.example.backup.AutoBackupStatus
import com.example.providers.ProviderStatus
import com.example.quiet.QuietHoursSettings
import com.example.reports.WeeklyUsageInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.72 — صحة الوكيل: تجميع نقي من مصادر قائمة. الأولوية
 * (إمكانية وصول ثم بطارية)، عدّ المنطبق فقط، أهم إجراء،
 * حالات فارغة/غير مقاسة تُقال ولا تُملأ، ونص مشاركة منقّى.
 */
class AgentHealthTest {

    private val now = 1_800_000_000_000L

    private fun reliability(
        battery: Boolean = true,
        accessibility: Boolean = true,
        notifications: Boolean = true,
        overlay: Boolean = true,
        exactAlarms: Boolean = true,
        sdkInt: Int = 34
    ) = BackgroundReliability.evaluate(
        ReliabilityInput(
            sdkInt = sdkInt,
            batteryExempt = battery,
            accessibilityEnabled = accessibility,
            notificationsEnabled = notifications,
            overlayGranted = overlay,
            exactAlarmsGranted = exactAlarms,
            appLockEnabled = false
        )
    )

    private fun healthyInput() = AgentHealthInput(
        reliabilityChecks = reliability(),
        providers = listOf(
            HealthProviderInput("Groq", ProviderStatus.READY)
        ),
        autoBackup = AutoBackupStatus(
            enabled = true, latestAtMs = now - 86_400_000L,
            count = 2, lastFailureAtMs = null
        ),
        pending = HealthPendingInput(waiting = 1),
        startupSamplesMs = listOf(900L, 1100L, 1000L),
        appLockEnabled = true,
        quietSettings = QuietHoursSettings(enabled = true),
        quietMinuteOfDay = 12 * 60,
        usage7Days = WeeklyUsageInput(
            calls = 10, callsWithTokens = 10, totalTokens = 5000
        ),
        nowMs = now
    )

    private fun item(report: AgentHealthReport, id: String) =
        report.items.first { it.id == id }

    @Test
    fun allReadyCountsApplicableOnly() {
        val report = AgentHealth.build(healthyInput())
        assertTrue(report.allReady)
        assertEquals(report.applicable, report.ready)
        assertNull(report.topAction)
        assertTrue(report.headlineAr().contains("كل البنود"))
    }

    @Test
    fun accessibilityOutranksBatteryAsTopAction() {
        val report = AgentHealth.build(
            healthyInput().copy(
                reliabilityChecks = reliability(
                    battery = false, accessibility = false
                )
            )
        )
        assertEquals(
            "reliability_accessibility", report.topAction?.id
        )
        assertTrue(report.topAction?.critical == true)
        assertTrue(report.headlineAr().contains("إمكانية الوصول"))
        assertEquals(report.applicable - 2, report.ready)
    }

    @Test
    fun optionalOffAndUnmeasuredAreNotApplicable() {
        val report = AgentHealth.build(
            AgentHealthInput(
                reliabilityChecks = reliability(sdkInt = 30),
                providers = listOf(
                    HealthProviderInput("Groq", ProviderStatus.NO_KEY),
                    HealthProviderInput(
                        "OpenRouter", ProviderStatus.NO_KEY
                    )
                ),
                autoBackup = AutoBackupStatus(
                    enabled = false, latestAtMs = null,
                    count = 0, lastFailureAtMs = null
                ),
                nowMs = now
            )
        )
        // منبهات (إصدار قديم) + احتياطي بلا مفتاح + نسخ مطفأ +
        // إقلاع غير مقاس + قفل وهدوء مطفآن + استهلاك صفر.
        assertEquals(
            HealthStatus.NOT_APPLICABLE,
            item(report, "reliability_exact_alarms").status
        )
        assertEquals(
            HealthStatus.NOT_APPLICABLE,
            item(report, "fallback_providers").status
        )
        assertEquals(
            HealthStatus.NOT_APPLICABLE,
            item(report, "auto_backup").status
        )
        assertEquals(
            HealthStatus.NOT_APPLICABLE,
            item(report, "startup").status
        )
        assertTrue(item(report, "startup").detailAr.contains("غير مقاس"))
        assertEquals(
            HealthStatus.NOT_APPLICABLE,
            item(report, "app_lock").status
        )
        assertEquals(
            HealthStatus.NOT_APPLICABLE,
            item(report, "quiet_hours").status
        )
        assertEquals(
            HealthStatus.NOT_APPLICABLE,
            item(report, "usage_7d").status
        )
        // الجاهز: ٤ موثوقية + Gemini + معلقة + أعطال.
        assertEquals(7, report.applicable)
        assertEquals(7, report.ready)
        assertTrue(report.allReady)
    }

    @Test
    fun geminiCooldownWithoutFallbackOutranksMinorItems() {
        val report = AgentHealth.build(
            healthyInput().copy(
                reliabilityChecks = reliability(notifications = false),
                geminiCooldownUntilMs = now + 600_000L,
                providers = listOf(
                    HealthProviderInput("Groq", ProviderStatus.NO_KEY)
                )
            )
        )
        assertEquals("gemini", report.topAction?.id)
        assertTrue(
            item(report, "gemini").detailAr.contains("لا احتياطي")
        )
    }

    @Test
    fun authErrorProviderNeedsActionAndIsNamed() {
        val report = AgentHealth.build(
            healthyInput().copy(
                providers = listOf(
                    HealthProviderInput(
                        "Groq", ProviderStatus.AUTH_ERROR
                    )
                )
            )
        )
        val fallback = item(report, "fallback_providers")
        assertEquals(HealthStatus.NEEDS_ACTION, fallback.status)
        assertTrue(fallback.detailAr.contains("Groq"))
        assertTrue(fallback.detailAr.contains("خطأ مفتاح"))
    }

    @Test
    fun pendingExpiredAndConfirmNeedActionWaitingDoesNot() {
        val waitingOnly = AgentHealth.build(
            healthyInput().copy(
                pending = HealthPendingInput(waiting = 2, running = 1)
            )
        )
        assertEquals(
            HealthStatus.READY, item(waitingOnly, "pending").status
        )
        val stale = AgentHealth.build(
            healthyInput().copy(
                pending = HealthPendingInput(
                    needsConfirm = 1, expired = 2
                )
            )
        )
        assertEquals(
            HealthStatus.NEEDS_ACTION, item(stale, "pending").status
        )
        assertTrue(item(stale, "pending").detailAr.contains("منتهٍ"))
    }

    @Test
    fun backupFailureAndOverdueNeedAction() {
        val failed = AgentHealth.build(
            healthyInput().copy(
                autoBackup = AutoBackupStatus(
                    enabled = true, latestAtMs = now - 86_400_000L,
                    count = 1, lastFailureAtMs = now - 3_600_000L
                )
            )
        )
        assertEquals(
            HealthStatus.NEEDS_ACTION,
            item(failed, "auto_backup").status
        )
        val overdue = AgentHealth.build(
            healthyInput().copy(
                autoBackup = AutoBackupStatus(
                    enabled = true,
                    latestAtMs = now - 8L * 86_400_000L,
                    count = 3, lastFailureAtMs = null
                )
            )
        )
        assertEquals(
            HealthStatus.NEEDS_ACTION,
            item(overdue, "auto_backup").status
        )
    }

    @Test
    fun recentCrashNeedsActionOldCrashDoesNot() {
        val recent = AgentHealth.build(
            healthyInput().copy(lastCrashAtMs = now - 86_400_000L)
        )
        assertEquals(
            HealthStatus.NEEDS_ACTION, item(recent, "crashes").status
        )
        val old = AgentHealth.build(
            healthyInput().copy(
                lastCrashAtMs = now - 30L * 86_400_000L
            )
        )
        assertEquals(
            HealthStatus.READY, item(old, "crashes").status
        )
    }

    @Test
    fun shareTextIsSanitizedAndDeclaresSnapshot() {
        val report = AgentHealth.build(
            healthyInput().copy(
                providers = listOf(
                    HealthProviderInput(
                        "مزود ali@example.com",
                        ProviderStatus.AUTH_ERROR
                    )
                )
            )
        )
        val text = AgentHealth.shareTextAr(report) { "وقت-فحص" }
        assertFalse(text.contains("ali@example.com"))
        assertTrue(text.contains("لقطة لحظة معاينته"))
        assertTrue(text.contains("لا يحوي"))
        // المنقّي يحوّل الأرقام العربية لاتينية (كما في الملخص
        // الأسبوعي) فنتحقق من «جاهز» وعدد المنطبق لا الصيغة.
        assertTrue(text.contains("جاهز"))
        assertTrue(text.contains("${report.applicable}"))
        assertTrue(text.contains("وقت-فحص"))
    }
}
