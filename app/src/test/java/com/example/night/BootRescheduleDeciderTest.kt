package com.example.night

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * وكيل الهاتف v1.0.22 — اختبارات منطق إعادة الجدولة بعد الإقلاع (منطق نقي،
 * بلا Robolectric وبلا أندرويد: يعمل بـ kotlinc العادي + JUnit).
 *
 * التغييرات عن v1.0.21: O3 (حدّ `<`)، O5/F2 (تضييق احتياط 10 دقائق)،
 * F1 (إزالة تكرار رموز الطلب)، F3 (computeDueMillis القانوني مع delayMinutes).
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
        isMissed: Boolean = false,
        isReminderOrAlarm: Boolean = true
    ) = BootReminderTask(
        id = id,
        title = title,
        dueAtMillis = dueAtMillis,
        hour = hour,
        minute = minute,
        alarmRequestCode = alarmRequestCode,
        isCompleted = isCompleted,
        isCancelled = isCancelled,
        isMissed = isMissed,
        isReminderOrAlarm = isReminderOrAlarm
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
    fun `O3 due exactly at now is rescheduled not missed`() {
        // كان في v1.0.21 يُعدّ فائتاً (<=)؛ O3 جعله < مثل F33.
        val decision = BootRescheduleDecider.decideOne(task(dueAtMillis = now), now)
        assertTrue(decision is BootDecision.Reschedule)
        assertEquals(now, (decision as BootDecision.Reschedule).triggerAtMillis)
    }

    @Test
    fun `O3 due one millisecond before now is missed`() {
        val decision = BootRescheduleDecider.decideOne(task(dueAtMillis = now - 1L), now)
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
        assertEquals(0, plan.duplicateCodeCount)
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
    fun `O3 hour minute exactly now fires today not tomorrow`() {
        // كان في v1.0.21 ينقلب للغد (<=)؛ مع < يبقى اليوم فيُطلق فوراً.
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val decision = BootRescheduleDecider.decideOne(
            task(
                dueAtMillis = null,
                hour = cal.get(Calendar.HOUR_OF_DAY),
                minute = cal.get(Calendar.MINUTE)
            ),
            now
        )
        assertTrue(decision is BootDecision.Reschedule)
        assertEquals(now, (decision as BootDecision.Reschedule).triggerAtMillis)
    }

    @Test
    fun `dateless reminder falls back to ten minutes after boot`() {
        val decision = BootRescheduleDecider.decideOne(
            task(dueAtMillis = null, hour = null, minute = null, isReminderOrAlarm = true),
            now
        )
        assertTrue(decision is BootDecision.Reschedule)
        assertEquals(
            now + BootRescheduleDecider.NO_DUE_FALLBACK_DELAY_MILLIS,
            (decision as BootDecision.Reschedule).triggerAtMillis
        )
    }

    @Test
    fun `O5 F2 dateless plain task is skipped not fired after every boot`() {
        val decision = BootRescheduleDecider.decideOne(
            task(dueAtMillis = null, hour = null, minute = null, isReminderOrAlarm = false),
            now
        )
        assertTrue(decision is BootDecision.Skip)
        assertEquals(BootSkipReason.NO_DUE_TIME, (decision as BootDecision.Skip).reason)
    }

    @Test
    fun `F1 second task sharing a request code is skipped and counted`() {
        val plan = BootRescheduleDecider.decide(
            listOf(
                task(id = 1L, dueAtMillis = now + 60_000L, alarmRequestCode = 555),
                task(id = 2L, dueAtMillis = now + 60_000L, alarmRequestCode = 555),
                task(id = 3L, dueAtMillis = now + 120_000L, alarmRequestCode = 777)
            ),
            now
        )
        assertEquals(2, plan.rescheduledCount)
        assertEquals(1, plan.skippedCount)
        assertEquals(1, plan.duplicateCodeCount)
        val skipped = plan.decisions[1] as BootDecision.Skip
        assertEquals(BootSkipReason.DUPLICATE_REQUEST_CODE, skipped.reason)
        assertEquals(2L, skipped.task.id)
    }

    @Test
    fun `F1 id truncation collision is deduped the same way`() {
        // id = 2^32 + 5 يُقطع إلى 5 عبر toInt() فيصطدم بالصف id = 5.
        val bigId = (1L shl 32) + 5L
        val plan = BootRescheduleDecider.decide(
            listOf(
                task(id = 5L, dueAtMillis = now + 60_000L),
                task(id = bigId, dueAtMillis = now + 90_000L)
            ),
            now
        )
        assertEquals(1, plan.rescheduledCount)
        assertEquals(1, plan.duplicateCodeCount)
        assertEquals(
            BootSkipReason.DUPLICATE_REQUEST_CODE,
            (plan.decisions[1] as BootDecision.Skip).reason
        )
    }

    @Test
    fun `F1 first task keeps the code when a missed task collides later`() {
        val plan = BootRescheduleDecider.decide(
            listOf(
                task(id = 1L, dueAtMillis = now + 60_000L, alarmRequestCode = 999),
                task(id = 2L, dueAtMillis = now - 60_000L, alarmRequestCode = 999)
            ),
            now
        )
        assertTrue(plan.decisions[0] is BootDecision.Reschedule)
        assertTrue(plan.decisions[1] is BootDecision.Skip)
        assertEquals(0, plan.missedCount)
        assertEquals(1, plan.duplicateCodeCount)
    }

    @Test
    fun `F3 delayMinutes wins over hour and minute`() {
        val due = BootRescheduleDecider.computeDueMillis(
            hour = 7, minute = 0, nowMillis = now, delayMinutes = 10
        )
        assertEquals(now + 10 * 60_000L, due)
    }

    @Test
    fun `F3 computeDueMillis without delay keeps the old ten minute fallback`() {
        val due = BootRescheduleDecider.computeDueMillis(
            hour = null, minute = null, nowMillis = now
        )
        assertEquals(now + 10 * 60_000L, due)
    }
}
