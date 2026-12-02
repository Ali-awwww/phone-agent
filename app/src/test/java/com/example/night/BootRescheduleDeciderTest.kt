package com.example.night

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * وكيل الهاتف v1.0.21 — اختبارات منطق إعادة الجدولة بعد الإقلاع (منطق نقي،
 * بلا Robolectric وبلا أندرويد: يعمل بـ kotlinc العادي + JUnit).
 */
class BootRescheduleDeciderTest {

    // وقت ثابت: 2027-01-15 12:00:00 UTC تقريباً (لا يعتمد على ساعة التشغيل).
    private val now = 1_800_000_000_000L

    private fun task(
        id: Long = 1L,
        title: String = "شرب الماء",
        dueAtMillis: Long? = now + 60_000L,
        hour: Int? = null,
        minute: Int? = null,
        alarmRequestCode: Int? = null,
        isCompleted: Boolean = false,
        isCancelled: Boolean = false,
        isMissed: Boolean = false
    ) = BootReminderTask(
        id = id,
        title = title,
        dueAtMillis = dueAtMillis,
        hour = hour,
        minute = minute,
        alarmRequestCode = alarmRequestCode,
        isCompleted = isCompleted,
        isCancelled = isCancelled,
        isMissed = isMissed
    )

    @Test
    fun `future task is rescheduled at its original time`() {
        val due = now + 3_600_000L
        val decision = BootRescheduleDecider.decideOne(task(dueAtMillis = due), now)
        assertTrue(decision is BootDecision.Reschedule)
        val rescheduled = decision as BootDecision.Reschedule
        assertEquals(due, rescheduled.triggerAtMillis)
        assertEquals("تذكير: شرب الماء", rescheduled.title)
        assertEquals("شرب الماء", rescheduled.message)
    }

    @Test
    fun `request code prefers stored alarmRequestCode over row id`() {
        val decision = BootRescheduleDecider.decideOne(
            task(id = 7L, alarmRequestCode = 12345, dueAtMillis = now + 60_000L),
            now
        ) as BootDecision.Reschedule
        assertEquals(12345, decision.requestCode)
    }

    @Test
    fun `request code falls back to row id when no stored code`() {
        val decision = BootRescheduleDecider.decideOne(
            task(id = 77L, alarmRequestCode = null, dueAtMillis = now + 60_000L),
            now
        ) as BootDecision.Reschedule
        assertEquals(77, decision.requestCode)
    }

    @Test
    fun `past due unmarked task fires soon after boot as missed`() {
        val decision = BootRescheduleDecider.decideOne(
            task(dueAtMillis = now - 5_000L, isMissed = false),
            now
        )
        assertTrue(decision is BootDecision.FireMissedSoon)
        val missed = decision as BootDecision.FireMissedSoon
        assertEquals(now + BootRescheduleDecider.MISSED_FIRE_DELAY_MILLIS, missed.fireAtMillis)
        assertEquals("تذكير فائت: شرب الماء", missed.title)
        assertEquals("شرب الماء", missed.message)
    }

    @Test
    fun `past due task exactly at now counts as missed not rescheduled`() {
        val decision = BootRescheduleDecider.decideOne(task(dueAtMillis = now), now)
        assertTrue(decision is BootDecision.FireMissedSoon)
    }

    @Test
    fun `past due already missed task is skipped never fired twice`() {
        val decision = BootRescheduleDecider.decideOne(
            task(dueAtMillis = now - 5_000L, isMissed = true),
            now
        )
        assertTrue(decision is BootDecision.Skip)
        assertEquals(BootSkipReason.ALREADY_MISSED, (decision as BootDecision.Skip).reason)
    }

    @Test
    fun `completed and cancelled tasks are skipped`() {
        val completed = BootRescheduleDecider.decideOne(
            task(dueAtMillis = now + 60_000L, isCompleted = true), now
        ) as BootDecision.Skip
        assertEquals(BootSkipReason.COMPLETED, completed.reason)
        val cancelled = BootRescheduleDecider.decideOne(
            task(dueAtMillis = now + 60_000L, isCancelled = true), now
        ) as BootDecision.Skip
        assertEquals(BootSkipReason.CANCELLED, cancelled.reason)
    }

    @Test
    fun `empty store is a clean no-op with zero counts`() {
        val plan = BootRescheduleDecider.decide(emptyList(), now)
        assertTrue(plan.decisions.isEmpty())
        assertEquals(0, plan.rescheduledCount)
        assertEquals(0, plan.missedCount)
        assertEquals(0, plan.skippedCount)
    }

    @Test
    fun `mixed list counts each kind once`() {
        val plan = BootRescheduleDecider.decide(
            listOf(
                task(id = 1L, dueAtMillis = now + 60_000L),
                task(id = 2L, dueAtMillis = now - 60_000L, isMissed = false),
                task(id = 3L, dueAtMillis = now - 60_000L, isMissed = true),
                task(id = 4L, dueAtMillis = now + 60_000L, isCompleted = true)
            ),
            now
        )
        assertEquals(1, plan.rescheduledCount)
        assertEquals(1, plan.missedCount)
        assertEquals(2, plan.skippedCount)
        assertEquals(4, plan.decisions.size)
    }

    @Test
    fun `hour minute in the future today reschedules today`() {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        cal.add(Calendar.HOUR_OF_DAY, 2)
        val decision = BootRescheduleDecider.decideOne(
            task(
                dueAtMillis = null,
                hour = cal.get(Calendar.HOUR_OF_DAY),
                minute = cal.get(Calendar.MINUTE)
            ),
            now
        )
        assertTrue(decision is BootDecision.Reschedule)
        val rescheduled = decision as BootDecision.Reschedule
        assertTrue(rescheduled.triggerAtMillis > now)
        assertTrue(rescheduled.triggerAtMillis <= now + 2 * 3_600_000L + 60_000L)
    }

    @Test
    fun `hour minute already passed today rolls to tomorrow`() {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        cal.add(Calendar.HOUR_OF_DAY, -2)
        val decision = BootRescheduleDecider.decideOne(
            task(
                dueAtMillis = null,
                hour = cal.get(Calendar.HOUR_OF_DAY),
                minute = cal.get(Calendar.MINUTE)
            ),
            now
        )
        assertTrue(decision is BootDecision.Reschedule)
        val rescheduled = decision as BootDecision.Reschedule
        assertTrue(rescheduled.triggerAtMillis > now + 20 * 3_600_000L)
    }

    @Test
    fun `no due time at all falls back to ten minutes after boot`() {
        val decision = BootRescheduleDecider.decideOne(
            task(dueAtMillis = null, hour = null, minute = null),
            now
        )
        assertTrue(decision is BootDecision.Reschedule)
        assertEquals(
            now + BootRescheduleDecider.NO_DUE_FALLBACK_DELAY_MILLIS,
            (decision as BootDecision.Reschedule).triggerAtMillis
        )
    }
}
