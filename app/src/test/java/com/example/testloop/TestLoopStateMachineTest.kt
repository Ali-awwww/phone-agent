package com.example.testloop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * اختبارات وحدة لآلة حالات المراقبة — خالصة JVM (بلا Robolectric ولا أندرويد).
 * الساعة تُمرَّر يدوياً فكل سيناريو حتمي.
 *
 * نفس السيناريوهات تُشغَّل أيضاً عبر الحافظة المستقلة في
 * ~/workspace/phone-agent/fix-1.0.16/verify/ (تُترجم بـ kotlinc مباشرة).
 */
class TestLoopStateMachineTest {

    private val target = "com.example.game"
    private val grace = 10_000L
    private val watch = 60_000L

    private fun machine(launchedAt: Long = 0L) =
        TestLoopStateMachine(
            targetPackage = target,
            watchDurationMs = watch,
            graceMs = grace,
            launchedAtMs = launchedAt
        )

    @Test
    fun targetAppearsInGrace_thenStaysAliveFullWatch() {
        val m = machine()
        var r = m.onTick(target, crashDialogVisible = false, nowMs = 2_000L)
        assertEquals(TestLoopStateMachine.State.WATCHING, r.state)
        r = m.onTick(target, crashDialogVisible = false, nowMs = 32_000L)
        assertFalse(m.isFinished)
        r = m.onTick(target, crashDialogVisible = false, nowMs = 62_000L)
        assertTrue(m.isFinished)
        assertEquals(TestLoopStateMachine.FinishReason.ALIVE, r.finishReason)
        assertEquals(watch, r.aliveMs)
    }

    @Test
    fun targetNeverAppears_thenLaunchFailedAfterGrace() {
        val m = machine()
        var r = m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 5_000L)
        assertFalse(m.isFinished)
        r = m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 10_001L)
        assertTrue(m.isFinished)
        assertEquals(TestLoopStateMachine.FinishReason.LAUNCH_FAILED, r.finishReason)
        assertEquals(0L, r.aliveMs)
    }

    @Test
    fun blankPackageTicksDoNotEndGraceEarly() {
        val m = machine()
        var r = m.onTick("", crashDialogVisible = false, nowMs = 9_000L)
        assertFalse(m.isFinished)
        r = m.onTick(target, crashDialogVisible = false, nowMs = 9_500L)
        assertEquals(TestLoopStateMachine.State.WATCHING, r.state)
    }

    @Test
    fun singleAwayPollIsIgnored_targetReturns() {
        val m = machine()
        m.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        val r = m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 1_500L)
        assertFalse(m.isFinished)
        assertEquals(TestLoopStateMachine.State.WATCHING, r.state)
        val r2 = m.onTick(target, crashDialogVisible = false, nowMs = 2_000L)
        assertFalse(m.isFinished)
        assertEquals(TestLoopStateMachine.State.WATCHING, r2.state)
    }

    @Test
    fun twoConsecutiveAwayPolls_isUnexpectedExit_withPreciseAliveTime() {
        val m = machine()
        m.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        m.onTick(target, crashDialogVisible = false, nowMs = 5_000L)
        m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 5_500L)
        val r = m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 6_000L)
        assertTrue(m.isFinished)
        assertEquals(TestLoopStateMachine.FinishReason.EXITED_UNEXPECTEDLY, r.finishReason)
        // مدة البقاء = آخر ظهور (5_000) − أول ظهور (1_000) = 4_000، لا لحظة الاكتشاف (6_000).
        assertEquals(4_000L, r.aliveMs)
    }

    @Test
    fun blankTicksDoNotCountAsAway() {
        val m = machine()
        m.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 1_500L)
        val r = m.onTick("", crashDialogVisible = false, nowMs = 2_000L)
        assertFalse(m.isFinished)
        val r2 = m.onTick(target, crashDialogVisible = false, nowMs = 2_500L)
        assertFalse(m.isFinished)
        assertEquals(TestLoopStateMachine.State.WATCHING, r2.state)
    }

    @Test
    fun crashDialogWhileForeground_isCrash() {
        val m = machine()
        m.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        m.onTick(target, crashDialogVisible = false, nowMs = 5_000L)
        val r = m.onTick(target, crashDialogVisible = true, nowMs = 5_500L)
        assertTrue(m.isFinished)
        assertEquals(TestLoopStateMachine.FinishReason.CRASHED, r.finishReason)
        assertEquals(4_500L, r.aliveMs)
    }

    @Test
    fun crashDialogAtExitMoment_beatsExitClassification() {
        val m = machine()
        m.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 1_500L)
        val r = m.onTick("android", crashDialogVisible = true, nowMs = 2_000L)
        assertTrue(m.isFinished)
        assertEquals(TestLoopStateMachine.FinishReason.CRASHED, r.finishReason)
    }

    @Test
    fun lateCrashDialogAfterUnexpectedExit_upgradesToCrash() {
        // v1.0.17 — ملاحظة المراجع 1: حوار انهيار يظهر بعد انتهاء المراقبة
        // بخروج مفاجئ يُرقّي النتيجة إلى انهيار مؤكد.
        val m = machine()
        m.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        m.onTick(target, crashDialogVisible = false, nowMs = 5_000L)
        m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 5_500L)
        val exited = m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 6_000L)
        assertTrue(m.isFinished)
        assertEquals(TestLoopStateMachine.FinishReason.EXITED_UNEXPECTEDLY, exited.finishReason)
        val upgraded = m.noteCrashDialogAfterExit(crashDialogVisible = true, nowMs = 6_500L)
        assertEquals(TestLoopStateMachine.FinishReason.CRASHED, upgraded.finishReason)
        assertEquals(4_000L, upgraded.aliveMs)
    }

    @Test
    fun noLateCrashDialog_exitStaysUnexpected_andOtherOutcomesUntouched() {
        // بلا حوار انهيار متأخر يبقى الخروج المفاجئ كما هو، والترقية لا تمس
        // نتيجة ALIVE ولا آلة ما زالت تراقب.
        val m = machine()
        m.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        m.onTick(target, crashDialogVisible = false, nowMs = 5_000L)
        m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 5_500L)
        m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 6_000L)
        val same = m.noteCrashDialogAfterExit(crashDialogVisible = false, nowMs = 6_500L)
        assertEquals(TestLoopStateMachine.FinishReason.EXITED_UNEXPECTEDLY, same.finishReason)

        val alive = machine()
        alive.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        alive.onTick(target, crashDialogVisible = false, nowMs = 61_000L)
        assertEquals(TestLoopStateMachine.FinishReason.ALIVE, alive.noteCrashDialogAfterExit(true, 61_500L).finishReason)

        val watching = machine()
        watching.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        val stillWatching = watching.noteCrashDialogAfterExit(true, 1_500L)
        assertEquals(TestLoopStateMachine.State.WATCHING, stillWatching.state)
        assertEquals(null, stillWatching.finishReason)
    }

    @Test
    fun finishedMachineIsIdempotent() {
        val m = machine()
        m.onTick(target, crashDialogVisible = false, nowMs = 1_000L)
        m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 1_500L)
        val first = m.onTick("com.android.launcher", crashDialogVisible = false, nowMs = 2_000L)
        val second = m.onTick(target, crashDialogVisible = false, nowMs = 90_000L)
        assertEquals(first.finishReason, second.finishReason)
        assertEquals(first.aliveMs, second.aliveMs)
        assertEquals(TestLoopStateMachine.State.FINISHED, second.state)
    }

    @Test
    fun crashPhraseDetection_arabicAndEnglish() {
        assertTrue(
            CrashDialogPhrases.containsCrashPhrase(
                listOf("واتساب", "توقف التطبيق", "معلومات التطبيق", "إغلاق التطبيق")
            )
        )
        assertTrue(
            CrashDialogPhrases.containsCrashPhrase(
                listOf("WhatsApp keeps stopping", "App info", "Close app")
            )
        )
        assertTrue(
            CrashDialogPhrases.containsCrashPhrase(
                listOf("التطبيق لا يستجيب", "انتظار", "موافق")
            )
        )
        assertFalse(
            CrashDialogPhrases.containsCrashPhrase(
                listOf("الإعدادات", "خيارات المطوّر", "أخذ تقرير أخطاء")
            )
        )
        assertFalse(CrashDialogPhrases.containsCrashPhrase(emptyList()))
    }

    @Test
    fun reportShareText_containsAllRequiredFields() {
        val report = TestReport(
            target = TestTarget("com.example.game", "لعبة الاختبار", "1.2.3"),
            startedAtMs = 0L,
            outcome = TestOutcome.CRASHED,
            aliveMs = 45_000L,
            watchedMs = 180_000L,
            bugReportStatus = BugReportStatus.TAKEN_AND_SHARE_OPENED
        )
        val text = report.toShareTextAr()
        assertTrue(text.contains("لعبة الاختبار"))
        assertTrue(text.contains("com.example.game"))
        assertTrue(text.contains("1.2.3"))
        assertTrue(text.contains(TestOutcome.CRASHED.labelAr))
        assertTrue(text.contains("45 ث"))
        assertTrue(text.contains(BugReportStatus.TAKEN_AND_SHARE_OPENED.labelAr))
        assertTrue(report.needsBugReport)
    }

    @Test
    fun aliveOutcome_needsNoBugReport() {
        val report = TestReport(
            target = TestTarget("com.example.game", "لعبة الاختبار", "1.2.3"),
            startedAtMs = 0L,
            outcome = TestOutcome.ALIVE,
            aliveMs = 180_000L,
            watchedMs = 180_000L
        )
        assertFalse(report.needsBugReport)
        assertEquals(BugReportStatus.NOT_NEEDED, report.bugReportStatus)
    }
}
