package com.example.night

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * وكيل الهاتف v1.0.22 — اختبارات باني ملخص اليوم N2 (منطق نقي، بلا
 * Robolectric وبلا أندرويد: يعمل بـ kotlinc العادي + JUnit).
 */
class NightSummaryBuilderTest {

    /** وقت تجهيز ثابت: يوم ثابت الساعة 04:00 بالتوقيت المحلي. */
    private val now: Long = Calendar.getInstance().apply {
        set(2027, Calendar.JANUARY, 15, 4, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val dayStart: Long = NightDates.startOfDayMillis(now)

    private fun at(hour: Int, dayOffset: Int = 0): Long {
        return Calendar.getInstance().apply {
            timeInMillis = dayStart
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun task(
        title: String,
        taskType: String = "TASK",
        dueAtMillis: Long? = null,
        hour: Int? = null,
        minute: Int? = null,
        isCompleted: Boolean = false,
        isCancelled: Boolean = false
    ) = SummaryTaskInput(
        title = title,
        taskType = taskType,
        dueAtMillis = dueAtMillis,
        hour = hour,
        minute = minute,
        isCompleted = isCompleted,
        isCancelled = isCancelled
    )

    private fun msg(sender: String, text: String) = SummaryMessageInput(sender, text)

    @Test
    fun `today tasks and reminders are split into their sections`() {
        val summary = NightSummaryBuilder.build(
            tasks = listOf(
                task("شراء خبز", dueAtMillis = at(9)),
                task("اتصال بالطبيب", taskType = "REMINDER", dueAtMillis = at(10)),
                task("منبه الفجر", taskType = "ALARM", dueAtMillis = at(5))
            ),
            messages = emptyList(),
            nowMillis = now
        )
        assertEquals(dayStart, summary.targetDateMillis)
        assertEquals(now, summary.preparedAtMillis)
        assertEquals(1, summary.taskCount)
        assertEquals(2, summary.reminderCount)
        assertEquals(0, summary.overdueCount)
        assertTrue(summary.summaryText.contains("شراء خبز"))
        assertTrue(summary.summaryText.contains("اتصال بالطبيب"))
        assertTrue(summary.summaryText.contains("منبه الفجر"))
    }

    @Test
    fun `tomorrow tasks are excluded and overdue go to their own section`() {
        val summary = NightSummaryBuilder.build(
            tasks = listOf(
                task("غداً", dueAtMillis = at(9, dayOffset = 1)),
                task("متأخر", dueAtMillis = at(9, dayOffset = -1)),
                task("اليوم", dueAtMillis = at(11))
            ),
            messages = emptyList(),
            nowMillis = now
        )
        assertEquals(1, summary.taskCount)
        assertEquals(1, summary.overdueCount)
        assertTrue(summary.summaryText.contains("متأخر"))
        assertTrue(summary.summaryText.contains("اليوم"))
        assertFalse(summary.summaryText.contains("غداً"))
    }

    @Test
    fun `completed cancelled and dateless tasks are excluded`() {
        val summary = NightSummaryBuilder.build(
            tasks = listOf(
                task("مكتملة", dueAtMillis = at(9), isCompleted = true),
                task("ملغاة", dueAtMillis = at(9), isCancelled = true),
                task("بلا وقت"),
                task("حية", dueAtMillis = at(9))
            ),
            messages = emptyList(),
            nowMillis = now
        )
        assertEquals(1, summary.taskCount)
        assertTrue(summary.summaryText.contains("حية"))
        assertFalse(summary.summaryText.contains("مكتملة"))
        assertFalse(summary.summaryText.contains("ملغاة"))
        assertFalse(summary.summaryText.contains("بلا وقت"))
    }

    @Test
    fun `hour minute task uses its next occurrence today`() {
        val summary = NightSummaryBuilder.build(
            tasks = listOf(task("ساعة ودقيقة", hour = 6, minute = 30)),
            messages = emptyList(),
            nowMillis = now
        )
        assertEquals(1, summary.taskCount)
        assertTrue(summary.summaryText.contains("ساعة ودقيقة"))
        // SimpleDateFormat بـ Locale("ar") يرسم الأرقام مشرقية (٠٦:٣٠) —
        // نفس سلوك باقي التطبيق (صف «آخر تشغيل» مثلاً).
        assertTrue(summary.summaryText.contains("٠٦:٣٠"))
    }

    @Test
    fun `only the last five non-blank messages are included`() {
        val messages = listOf(
            msg("USER", "الأولى"),
            msg("AGENT", "الثانية"),
            msg("USER", "   "),
            msg("USER", "الثالثة"),
            msg("AGENT", "الرابعة"),
            msg("USER", "الخامسة"),
            msg("AGENT", "السادسة"),
            msg("USER", "السابعة")
        )
        val summary = NightSummaryBuilder.build(
            tasks = emptyList(), messages = messages, nowMillis = now
        )
        assertEquals(5, summary.messageCount)
        assertTrue(summary.summaryText.contains("الثالثة"))
        assertTrue(summary.summaryText.contains("السابعة"))
        assertFalse(summary.summaryText.contains("الأولى"))
        assertFalse(summary.summaryText.contains("الثانية"))
        assertTrue(summary.summaryText.contains("أنت: "))
        assertTrue(summary.summaryText.contains("الوكيل: "))
    }

    @Test
    fun `long messages are truncated to sixty characters`() {
        val longText = "x".repeat(100)
        val summary = NightSummaryBuilder.build(
            tasks = emptyList(),
            messages = listOf(msg("USER", longText)),
            nowMillis = now
        )
        assertEquals(1, summary.messageCount)
        assertTrue(summary.summaryText.contains("x".repeat(60)))
        assertFalse(summary.summaryText.contains("x".repeat(61)))
    }

    @Test
    fun `empty day states honestly that there is nothing`() {
        val summary = NightSummaryBuilder.build(
            tasks = emptyList(), messages = emptyList(), nowMillis = now
        )
        assertEquals(0, summary.taskCount)
        assertEquals(0, summary.reminderCount)
        assertEquals(0, summary.messageCount)
        assertTrue(summary.summaryText.contains("لا توجد مهام أو تذكيرات اليوم."))
    }

    @Test
    fun `effectiveDueMillis prefers dueAtMillis over hour minute`() {
        val input = task("م", dueAtMillis = at(15), hour = 6, minute = 0)
        assertEquals(at(15), NightSummaryBuilder.effectiveDueMillis(input, now))
    }

    @Test
    fun `effectiveDueMillis returns null for a dateless task`() {
        assertEquals(null, NightSummaryBuilder.effectiveDueMillis(task("م"), now))
    }
}
