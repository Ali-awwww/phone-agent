package com.example.executor

import androidx.test.core.app.ApplicationProvider
import com.example.night.BootDecision
import com.example.night.BootReminderTask
import com.example.night.BootRescheduleDecider
import com.example.night.BootSkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    // ---- 1.1.7: التكرار اليومي/الأسبوعي ----

    @Test
    fun recurrenceParseCanonicalAndLabels() {
        assertEquals("DAILY", ScheduledTaskPolicy.canonicalRecurrence("daily"))
        assertEquals(
            "WEEKLY:2,4",
            ScheduledTaskPolicy.canonicalRecurrence("weekly:wed, mon")
        )
        assertEquals(
            "DAILY",
            ScheduledTaskPolicy.canonicalRecurrence("WEEKLY:1,2,3,4,5,6,7")
        )
        assertNull(ScheduledTaskPolicy.canonicalRecurrence(""))
        assertNull(ScheduledTaskPolicy.canonicalRecurrence("weekly"))
        assertNull(ScheduledTaskPolicy.canonicalRecurrence("WEEKLY:9"))
        assertNull(ScheduledTaskPolicy.canonicalRecurrence("monthly"))
        assertEquals(
            "يتكرر يوميًا", ScheduledTaskPolicy.recurrenceLabelAr("DAILY")
        )
        assertEquals(
            "يتكرر أسبوعيًا: الاثنين، الأربعاء",
            ScheduledTaskPolicy.recurrenceLabelAr("WEEKLY:4,2")
        )
        assertEquals("", ScheduledTaskPolicy.recurrenceLabelAr(null))
    }

    @Test
    fun dailyNextOccurrenceTodayTomorrowAndBoundary() {
        val morning = at(0, 7, 0)
        assertEquals(
            at(0, 8, 0),
            ScheduledTaskPolicy.nextOccurrenceMillis("DAILY", 8, 0, morning)
        )
        assertEquals(
            at(1, 8, 0),
            ScheduledTaskPolicy.nextOccurrenceMillis("DAILY", 8, 0, at(0, 9, 0))
        )
        // عند الوقت تمامًا: شامل يعيد اليوم، حصري يعيد الغد.
        assertEquals(
            at(0, 8, 0),
            ScheduledTaskPolicy.nextOccurrenceMillis("DAILY", 8, 0, at(0, 8, 0))
        )
        assertEquals(
            at(1, 8, 0),
            ScheduledTaskPolicy.nextOccurrenceMillis(
                "DAILY", 8, 0, at(0, 8, 0), inclusive = false
            )
        )
        assertNull(
            ScheduledTaskPolicy.nextOccurrenceMillis("DAILY", null, 0, morning)
        )
        assertNull(
            ScheduledTaskPolicy.nextOccurrenceMillis("DAILY", 25, 0, morning)
        )
    }

    @Test
    fun weeklyNextOccurrencePicksSelectedWeekday() {
        // يوم أسبوع معروف: ابنِ اثنين (2) وأربعاء (4) من تقويم اليوم.
        val base = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 7); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        fun nextWeekday(day: Int): Long {
            val cal = base.clone() as Calendar
            while (cal.get(Calendar.DAY_OF_WEEK) != day) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            cal.set(Calendar.HOUR_OF_DAY, 8)
            return cal.timeInMillis
        }
        val monday = nextWeekday(Calendar.MONDAY)
        val wednesday = nextWeekday(Calendar.WEDNESDAY)
        val expected = minOf(monday, wednesday)
        assertEquals(
            expected,
            ScheduledTaskPolicy.nextOccurrenceMillis(
                "WEEKLY:2,4", 8, 0, base.timeInMillis
            )
        )
        // بعد وقوع اليوم المختار ينتقل للمختار التالي لا للغد العشوائي.
        val afterExpected = expected + 60_000L
        val following = ScheduledTaskPolicy.nextOccurrenceMillis(
            "WEEKLY:2,4", 8, 0, afterExpected
        )!!
        val followingDay = Calendar.getInstance()
            .apply { timeInMillis = following }.get(Calendar.DAY_OF_WEEK)
        assertTrue(followingDay == Calendar.MONDAY ||
            followingDay == Calendar.WEDNESDAY)
        assertTrue(following > afterExpected)
    }

    @Test
    fun advanceAfterFireMissAndEarlyComplete() {
        // إطلاق في وقته اليوم 8 → الغد 8.
        assertEquals(
            at(1, 8, 0),
            ScheduledTaskPolicy.advanceDueMillis(
                "DAILY", 8, 0, at(0, 8, 0), at(0, 8, 0)
            )
        )
        // فوات ثلاثة أيام (هاتف مغلق) → أول وقوع مستقبلي،
        // لا إطلاق متراكم للوقوعات الوسيطة.
        assertEquals(
            at(1, 8, 0),
            ScheduledTaskPolicy.advanceDueMillis(
                "DAILY", 8, 0, at(-3, 8, 0), at(0, 9, 0)
            )
        )
        // إكمال مبكر لوقوع الغد → ما بعد الغد لا اليوم.
        assertEquals(
            at(2, 8, 0),
            ScheduledTaskPolicy.advanceDueMillis(
                "DAILY", 8, 0, at(1, 8, 0), at(0, 7, 0)
            )
        )
        // بلا ساعة محفوظة تُشتق من الاستحقاق نفسه.
        assertEquals(
            at(1, 8, 30),
            ScheduledTaskPolicy.advanceDueMillis(
                "DAILY", null, null, at(0, 8, 30), at(0, 8, 30)
            )
        )
        assertNull(
            ScheduledTaskPolicy.advanceDueMillis(
                null, 8, 0, at(0, 8, 0), at(0, 8, 0)
            )
        )
    }

    @Test
    fun bootRecurringMissedAdvancesAndUnmarkedFiresOnce() {
        val now = at(0, 9, 0)
        fun task(missed: Boolean, paused: Boolean = false) = BootReminderTask(
            id = 9, title = "دواء", dueAtMillis = at(-2, 8, 0),
            hour = 8, minute = 0, alarmRequestCode = null,
            isCompleted = false, isCancelled = false,
            isMissed = missed, isPaused = paused,
            recurrencePattern = "DAILY"
        )
        // فائت غير معلَّم: يُعلَن قريبًا مرة (والمستقبِل يقدّمه).
        assertTrue(
            BootRescheduleDecider.decideOne(task(missed = false), now)
                is BootDecision.FireMissedSoon
        )
        // فائت معلَّم أصلًا: يتقدّم للوقوع التالي ويُجدول، لا يُتخطى.
        val advanced = BootRescheduleDecider.decideOne(task(missed = true), now)
        assertTrue(advanced is BootDecision.Reschedule)
        assertEquals(
            at(1, 8, 0),
            (advanced as BootDecision.Reschedule).triggerAtMillis
        )
        // موقوف متكرر: يُتخطى حتى الاستئناف.
        val paused = BootRescheduleDecider.decideOne(
            task(missed = true, paused = true), now
        )
        assertTrue(paused is BootDecision.Skip)
        assertEquals(
            BootSkipReason.PAUSED, (paused as BootDecision.Skip).reason
        )
        // متكرر بلا استحقاق محفوظ: وقوعه التالي من ساعته.
        val noDue = BootRescheduleDecider.decideOne(
            task(missed = false).copy(dueAtMillis = null), at(0, 7, 0)
        )
        assertTrue(noDue is BootDecision.Reschedule)
        assertEquals(
            at(0, 8, 0),
            (noDue as BootDecision.Reschedule).triggerAtMillis
        )
    }
    // 1.1.8: منتقي أيام — صيغة قانونية وتحويلات واستحقاق تعديل.
    @Test
    fun dayPickerPatternConversions() {
        val policy = ScheduledTaskPolicy
        assertEquals(setOf(2, 4), policy.daysOf("WEEKLY:2,4"))
        assertEquals((1..7).toSet(), policy.daysOf("DAILY"))
        assertEquals(emptySet<Int>(), policy.daysOf(null))
        assertNull(policy.patternForDays(emptySet()))
        assertEquals("DAILY", policy.patternForDays((1..7).toSet()))
        assertEquals("WEEKLY:2,4", policy.patternForDays(setOf(4, 2)))
        // أيام خارج النطاق لا تصل الصيغة.
        assertEquals("WEEKLY:2", policy.patternForDays(setOf(2, 9, 0)))
        assertEquals(listOf(7, 1, 2, 3, 4, 5, 6), policy.WEEK_ORDER_AR)
        assertEquals("السبت", policy.dayNameAr(7))
    }

    @Test
    fun recurrenceEditDueKeepsAdvancesAndStops() {
        val policy = ScheduledTaskPolicy
        val now = at(0, 8, 0)
        val todayDow = Calendar.getInstance().apply {
            timeInMillis = now
        }.get(Calendar.DAY_OF_WEEK)
        val tomorrowDow = todayDow % 7 + 1
        // مرة واحدة غدًا 9:00 -> أسبوعي بيوم غد: يبقى وقوعه.
        assertEquals(
            at(1, 9, 0),
            policy.recurrenceEditDueMillis(
                null, "WEEKLY:$tomorrowDow", 9, 0, at(1, 9, 0), now
            )
        )
        // مرة واحدة غدًا -> أسبوعي بيوم آخر: أقرب وقوع مختار تالٍ.
        val other = policy.recurrenceEditDueMillis(
            null, "WEEKLY:$todayDow", 9, 0, at(1, 9, 0), now
        )
        assertEquals(at(0, 9, 0), other)
        // فائت -> يومي: يتقدّم لوقوع مستقبلي لا يبقى ماضيًا.
        val advanced = policy.recurrenceEditDueMillis(
            null, "DAILY", 7, 0, at(0, 7, 0), now
        )
        assertEquals(at(1, 7, 0), advanced)
        // إيقاف تكرار مستقبلي: يبقى الوقوع التالي مرة واحدة.
        assertEquals(
            at(1, 9, 0),
            policy.recurrenceEditDueMillis(
                "WEEKLY:$tomorrowDow", null, 9, 0, at(1, 9, 0), now
            )
        )
        // إيقاف متكرر فائت: أقرب وقوع كان قادمًا يبقى مرة واحدة.
        assertEquals(
            at(1, 7, 0),
            policy.recurrenceEditDueMillis(
                "DAILY", null, 7, 0, at(0, 7, 0), now
            )
        )
        // مرة واحدة فائت بلا تكرار: يبقى فائتًا، لا موعد مخترع.
        assertEquals(
            at(0, 7, 0),
            policy.recurrenceEditDueMillis(
                null, null, 7, 0, at(0, 7, 0), now
            )
        )
    }

    // 1.1.9: تعديل ساعة — مرة واحدة/متكرر/فائت بعد التعديل.
    @Test
    fun timeEditOneTimeSameDayOrExplicitTomorrow() {
        val policy = ScheduledTaskPolicy
        val now = at(0, 8, 0)
        // مستقبلية اليوم 9:00 -> 10:30: نفس اليوم.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(0, 10, 30)),
            policy.timeEditDueMillis(null, 10, 30, at(0, 9, 0), now)
        )
        // غدًا 9:00 -> 7:00: يبقى غدًا ولو فاتت 7 اليوم.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(1, 7, 0)),
            policy.timeEditDueMillis(null, 7, 0, at(1, 9, 0), now)
        )
        // اليوم 9:00 -> 7:00 فاتت: غدًا صراحة بعلم النقل.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(1, 7, 0), movedToTomorrow = true),
            policy.timeEditDueMillis(null, 7, 0, at(0, 9, 0), now)
        )
        // فائت أصلًا أمس: يبقى فائتًا معلنًا بلا إحياء.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(-1, 10, 0), keptMissed = true),
            policy.timeEditDueMillis(null, 10, 0, at(-1, 9, 0), now)
        )
        // ساعة/دقيقة مشوهة أو بلا استحقاق: لا نتيجة.
        assertNull(policy.timeEditDueMillis(null, 24, 0, at(0, 9, 0), now))
        assertNull(policy.timeEditDueMillis(null, 9, 60, at(0, 9, 0), now))
        assertNull(policy.timeEditDueMillis(null, 9, 0, null, now))
    }

    @Test
    fun timeEditRecurringNextSelectedDayAtNewTime() {
        val policy = ScheduledTaskPolicy
        val now = at(0, 8, 0)
        val todayDow = Calendar.getInstance().apply {
            timeInMillis = now
        }.get(Calendar.DAY_OF_WEEK)
        val tomorrowDow = todayDow % 7 + 1
        // يومي 9:00 -> 7:30 فاتت اليوم: غدًا 7:30.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(1, 7, 30)),
            policy.timeEditDueMillis("DAILY", 7, 30, at(0, 9, 0), now)
        )
        // يومي -> 10:00 لم تفت: اليوم 10:00.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(0, 10, 0)),
            policy.timeEditDueMillis("DAILY", 10, 0, at(0, 9, 0), now)
        )
        // أسبوعي بيوم غد فقط -> ساعة جديدة: غدًا بها ولو لم تفت اليوم.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(1, 10, 15)),
            policy.timeEditDueMillis(
                "WEEKLY:$tomorrowDow", 10, 15, at(1, 9, 0), now
            )
        )
        // أسبوعي بيوم اليوم -> ساعة فاتت: بعد أسبوع بنفس اليوم.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(7, 7, 0)),
            policy.timeEditDueMillis(
                "WEEKLY:$todayDow", 7, 0, at(0, 9, 0), now
            )
        )
    }

    // 1.1.10: مسودة ساعة+أيام تُحسب دفعة واحدة.
    @Test
    fun scheduleEditCombinedDaysAndTime() {
        val policy = ScheduledTaskPolicy
        val now = at(0, 8, 0)
        val todayDow = Calendar.getInstance().apply {
            timeInMillis = now
        }.get(Calendar.DAY_OF_WEEK)
        val tomorrowDow = todayDow % 7 + 1
        // مرة واحدة اليوم 9 -> أسبوعي غدًا 10:30: غدًا بها.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(1, 10, 30)),
            policy.scheduleEditDueMillis(
                null, "WEEKLY:$tomorrowDow", 10, 30, at(0, 9, 0), now
            )
        )
        // متكرر يبقى وقوعه إن يومه مختار وساعته هي المسودة.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(1, 9, 0)),
            policy.scheduleEditDueMillis(
                "DAILY", "WEEKLY:$tomorrowDow", 9, 0, at(1, 9, 0), now
            )
        )
        // إيقاف تكرار مع ساعة جديدة: الوقوع التالي مرة واحدة بها.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(1, 11, 15)),
            policy.scheduleEditDueMillis(
                "WEEKLY:$tomorrowDow", null, 11, 15, at(1, 9, 0), now
            )
        )
        // إيقاف تكرار اليوم وساعة فاتت: نقل لغدٍ معلن.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(
                at(1, 7, 0), movedToTomorrow = true
            ),
            policy.scheduleEditDueMillis(
                "DAILY", null, 7, 0, at(0, 9, 0), now
            )
        )
        // فائت مرة واحدة يبقى فائتًا، ومتكرر فائت يتقدّم.
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(
                at(-1, 10, 0), keptMissed = true
            ),
            policy.scheduleEditDueMillis(
                null, null, 10, 0, at(-1, 9, 0), now
            )
        )
        assertEquals(
            ScheduledTaskPolicy.TimeEditResult(at(0, 10, 0)),
            policy.scheduleEditDueMillis(
                "DAILY", "DAILY", 10, 0, at(-1, 9, 0), now
            )
        )
    }

    @Test
    fun schedulePreviewDeclaresOutcomeBeforeSave() {
        val policy = ScheduledTaskPolicy
        val now = at(0, 8, 0)
        val moved = policy.schedulePreviewLabelAr(
            null, null, 7, 0, at(0, 9, 0), false, now
        )
        org.junit.Assert.assertTrue(moved.contains("معاينة قبل الحفظ"))
        org.junit.Assert.assertTrue(moved.contains("ينتقل لغدٍ"))
        org.junit.Assert.assertTrue(moved.contains("تذكير مرة واحدة"))
        val paused = policy.schedulePreviewLabelAr(
            "DAILY", "DAILY", 10, 0, at(0, 9, 0), true, now
        )
        org.junit.Assert.assertTrue(paused.contains("يتكرر يوميًا"))
        org.junit.Assert.assertTrue(paused.contains("لن يُجدول"))
        val missed = policy.schedulePreviewLabelAr(
            null, null, 10, 0, at(-1, 9, 0), false, now
        )
        org.junit.Assert.assertTrue(missed.contains("فائتًا معلنًا"))
    }
}
