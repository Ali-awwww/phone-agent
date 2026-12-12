package com.example.executor

import androidx.test.core.app.ApplicationProvider
import com.example.night.BootDecision
import com.example.night.BootReminderTask
import com.example.night.BootRescheduleDecider
import com.example.night.BootSkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

/** 1.1.5: حالة/تشغيل تالٍ/استئناف + إقلاع موقوف + سجل تشغيلات. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScheduledTaskPolicyTest {

    private fun at(dayOffset: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun nextRunLabelNamesDayAndRemaining() {
        val now = at(0, 8, 0)
        val label = ScheduledTaskPolicy.nextRunLabelAr(
            at(1, 8, 0), false, false, false, now
        )
        assertTrue(label, label.contains("غدًا"))
        assertTrue(label, label.contains("08:00"))
        assertTrue(label, label.contains("بعد 1 يوم"))
        val today = ScheduledTaskPolicy.nextRunLabelAr(
            at(0, 9, 30), false, false, false, now
        )
        assertTrue(today, today.contains("اليوم"))
        assertTrue(today, today.contains("بعد 1 س 30 د"))
    }

    @Test
    fun statesAreExplicitAndPausedWinsOverMissed() {
        val now = at(0, 8, 0)
        assertEquals(
            ScheduledTaskPolicy.State.PAUSED,
            ScheduledTaskPolicy.stateOf(at(0, 7, 0), false, true, false, now)
        )
        assertEquals(
            ScheduledTaskPolicy.State.MISSED,
            ScheduledTaskPolicy.stateOf(at(0, 7, 0), false, false, false, now)
        )
        assertTrue(
            ScheduledTaskPolicy.nextRunLabelAr(at(0, 7, 0), false, true, false, now)
                .contains("موقوف مؤقتًا")
        )
    }

    @Test
    fun resumeDecisionReschedulesFutureAndDefersPast() {
        val now = at(0, 8, 0)
        assertEquals(
            ScheduledTaskPolicy.ResumeDecision.RESCHEDULE,
            ScheduledTaskPolicy.resumeDecision(at(0, 9, 0), now)
        )
        assertEquals(
            ScheduledTaskPolicy.ResumeDecision.DEFERRED_MISSED,
            ScheduledTaskPolicy.resumeDecision(at(0, 7, 0), now)
        )
        assertEquals(
            ScheduledTaskPolicy.ResumeDecision.NO_TIME,
            ScheduledTaskPolicy.resumeDecision(null, now)
        )
    }

    @Test
    fun bootSkipsPausedTaskEvenWhenMissed() {
        val now = at(0, 8, 0)
        val decision = BootRescheduleDecider.decideOne(
            BootReminderTask(
                id = 7, title = "دواء", dueAtMillis = at(0, 7, 0),
                hour = null, minute = null, alarmRequestCode = null,
                isCompleted = false, isCancelled = false,
                isMissed = false, isPaused = true
            ), now
        )
        assertTrue(decision is BootDecision.Skip)
        assertEquals(
            BootSkipReason.PAUSED,
            (decision as BootDecision.Skip).reason
        )
    }

    @Test
    fun runLogRecordsOutcomesNewestFirstAndStripsPrefix() {
        val store = ScheduledRunLogStore(ApplicationProvider.getApplicationContext())
        store.record("تذكير: دواء", ScheduledRunOutcome.FIRED, 1_000L)
        store.record("رياضة", ScheduledRunOutcome.DEFERRED_MISSED, 2_000L)
        store.record("ماء", ScheduledRunOutcome.BLOCKED_NO_PERMISSION, 3_000L)
        val entries = store.entriesFlow.value
        assertEquals(3, entries.size)
        assertEquals("ماء", entries[0].title)
        assertEquals("دواء", entries[2].title)
        assertTrue(entries[1].lineAr().contains("تأجل"))
    }
}
