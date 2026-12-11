package com.example.reports

import com.example.data.ai.UsageStats
import com.example.executor.TaskOutcome
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.69 — ملخص آخر ٧ أيام صادق: نافذة ٧ أيام وحدودها، تجميع
 * نتائج المهام ذات الترويسة فقط، متوسط خطوات، غياب التوكنات
 * يُقال ولا يُملأ، جديد المتعلَّم بتواريخه، فارغ صادق، وتنقية
 * نص المشاركة من الأسرار.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeeklySummaryTest {

    private val tz: TimeZone = TimeZone.getTimeZone("Asia/Damascus")

    /** ظهر يوم ثابت حتى تكون حدود النافذة حتمية. */
    private val now: Long = Calendar.getInstance(tz).apply {
        set(2026, Calendar.DECEMBER, 11, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun task(
        command: String?,
        atMs: Long,
        outcome: TaskOutcome = TaskOutcome.SUCCESS,
        steps: Int = 3
    ) = WeeklyTaskInput(command, atMs, outcome, steps)

    @Test
    fun windowIsLastSevenDaysInclusiveWithHonestBounds() {
        val start = UsageStats.windowStartMs(now, 7, tz)
        val summary = WeeklySummary.build(
            tasks = listOf(
                task("عند بداية النافذة تمامًا", start),
                task("قبل النافذة بميلي ثانية", start - 1),
                task("الآن تمامًا", now),
                task("في المستقبل", now + 1)
            ),
            learned = emptyList(),
            usage = WeeklyUsageInput(),
            nowMs = now,
            timeZone = tz
        )
        assertEquals(start, summary.windowStartMs)
        assertEquals(now, summary.generatedAtMs)
        assertEquals(2, summary.totalTasks)
    }

    @Test
    fun outcomesAggregateHeadedTasksOnly() {
        val summary = WeeklySummary.build(
            tasks = listOf(
                task("أ", now, TaskOutcome.SUCCESS, steps = 4),
                task("ب", now, TaskOutcome.PARTIAL, steps = 2),
                task("ج", now, TaskOutcome.FAILED, steps = 1),
                task("د", now, TaskOutcome.CANCELLED, steps = 1),
                task("هـ", now, TaskOutcome.UNVERIFIED, steps = 2),
                // بلا ترويسة: لا تُحسب في العدد ولا المتوسط.
                task(null, now, TaskOutcome.SUCCESS, steps = 99),
                task("  ", now, TaskOutcome.SUCCESS, steps = 99)
            ),
            learned = emptyList(),
            usage = WeeklyUsageInput(),
            nowMs = now,
            timeZone = tz
        )
        assertEquals(5, summary.totalTasks)
        assertEquals(1, summary.succeeded)
        assertEquals(1, summary.partial)
        assertEquals(1, summary.failed)
        assertEquals(1, summary.cancelled)
        assertEquals(1, summary.otherTasks)
        assertEquals(10, summary.totalSteps)
        assertEquals(2.0, summary.averageSteps!!, 0.001)
    }

    @Test
    fun repeatedCommandsNeedTwoRunsAndAreCapped() {
        val tasks = mutableListOf<WeeklyTaskInput>()
        repeat(3) { tasks += task("افتح واتساب", now) }
        repeat(2) { tasks += task("شغّل المنبه", now) }
        tasks += task("أمر وحيد", now)
        val summary = WeeklySummary.build(
            tasks, emptyList(), WeeklyUsageInput(), now, tz
        )
        assertEquals(2, summary.repeatedCommands.size)
        assertEquals("افتح واتساب", summary.repeatedCommands[0].commandAr)
        assertEquals(3, summary.repeatedCommands[0].count)
        assertEquals(2, summary.repeatedCommands[1].count)
    }

    @Test
    fun missingTokensAreStatedNotInvented() {
        val noCalls = WeeklySummary.usageLineAr(WeeklyUsageInput())
        assertTrue(noCalls.contains("لا نداءات مقاسة"))

        val unmeasured = WeeklySummary.usageLineAr(
            WeeklyUsageInput(calls = 5, callsWithTokens = 0)
        )
        assertTrue(unmeasured.contains("5 نداء"))
        assertTrue(unmeasured.contains("غير مقاسة"))

        val measured = WeeklySummary.usageLineAr(
            WeeklyUsageInput(
                calls = 4,
                callsWithTokens = 3,
                promptTokens = 100,
                candidatesTokens = 40,
                callsMissingCandidatesTokens = 1,
                totalTokens = 140
            )
        )
        assertTrue(measured.contains("إدخال 100"))
        assertTrue(measured.contains("مجموع 140"))
        assertTrue(measured.contains("3 من 4"))
        assertTrue(measured.contains("بلا توكنات رد"))
    }

    @Test
    fun learnedNewInWindowGroupedWithTitleCap() {
        val learned = listOf(
            WeeklyLearnedInput(WeeklyLearnedKind.FACT, "حقيقة أ", now),
            WeeklyLearnedInput(WeeklyLearnedKind.FACT, "حقيقة ب", now - 1000),
            WeeklyLearnedInput(WeeklyLearnedKind.FACT, "حقيقة ج", now - 2000),
            WeeklyLearnedInput(WeeklyLearnedKind.FACT, "حقيقة د", now - 3000),
            WeeklyLearnedInput(
                WeeklyLearnedKind.PROCEDURE, "إجراء صباحي", now
            ),
            WeeklyLearnedInput(
                WeeklyLearnedKind.HABIT, "فتح واتساب صباحًا", now
            ),
            WeeklyLearnedInput(
                WeeklyLearnedKind.GAME, "لعبة المطابقة", now
            ),
            // خارج النافذة: لا تُحسب.
            WeeklyLearnedInput(
                WeeklyLearnedKind.FACT, "حقيقة قديمة",
                now - 8L * 86_400_000L
            )
        )
        val summary = WeeklySummary.build(
            emptyList(), learned, WeeklyUsageInput(), now, tz
        )
        assertEquals(7, summary.learnedCount)
        val facts = summary.learnedGroups
            .first { it.kind == WeeklyLearnedKind.FACT }
        assertEquals(4, facts.count)
        // حد العرض ٣ عناوين والعدد الكلي مصرّح به.
        assertEquals(WeeklySummary.MAX_TITLES_PER_KIND, facts.titles.size)
        assertEquals("حقيقة أ", facts.titles.first())
        assertFalse(summary.isEmpty)
    }

    @Test
    fun emptyPeriodIsHonestlyEmpty() {
        val summary = WeeklySummary.build(
            tasks = listOf(task(null, now)),
            learned = emptyList(),
            usage = WeeklyUsageInput(),
            nowMs = now,
            timeZone = tz
        )
        assertTrue(summary.isEmpty)
        assertEquals(0, summary.totalTasks)
        assertNull(summary.averageSteps)
        val text = WeeklySummary.shareTextAr(summary) { "تاريخ" }
        assertTrue(text.contains("لا بيانات كافية بعد"))
        assertTrue(text.contains("لقطة لحظة المعاينة"))
    }

    @Test
    fun shareTextScrubsSecretsAndDeclaresScope() {
        val summary = WeeklySummary.build(
            tasks = listOf(
                task(
                    "ابعث بريدي ali@example.com وكلمة المرور: hunter2secret",
                    now
                ),
                task(
                    "ابعث بريدي ali@example.com وكلمة المرور: hunter2secret",
                    now
                )
            ),
            learned = listOf(
                WeeklyLearnedInput(
                    WeeklyLearnedKind.FACT,
                    "رمز التحقق 123456 لبريدي ali@example.com",
                    now
                )
            ),
            usage = WeeklyUsageInput(calls = 2, callsWithTokens = 0),
            nowMs = now,
            timeZone = tz
        )
        val text = WeeklySummary.shareTextAr(summary) { ms -> "وقت$ms" }
        assertFalse(text.contains("ali@example.com"))
        assertFalse(text.contains("hunter2secret"))
        assertTrue(text.contains("ملخص آخر سبعة أيام"))
        assertTrue(text.contains("لقطة لحظة المعاينة"))
        assertTrue(text.contains("نطاق القياس"))
        assertTrue(text.contains("غير مقاسة"))
        assertTrue(text.contains("المهام (ذات ترويسة مسجلة فقط): 2"))
    }
}
