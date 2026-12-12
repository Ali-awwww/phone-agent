package com.example.data.ai

import com.example.data.local.ActionStatus
import com.example.data.local.ModelUsageDailyDao
import com.example.data.local.ModelUsageDailyEntity
import com.example.data.local.ModelUsageDailyStore
import com.example.ui.screens.matchesSettingsQuery
import com.example.ui.screens.normalizeArabicForSearch
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.56: تجميع دائم يومي + متوسط خطوات مربوطة + بحث إعدادات.
 * أرقام حقيقية فقط: ما قبل الإصدار لا يُخترع، والسجلات بلا
 * معرّف مهمة تُستثنى من المتوسط.
 */
class PersistentUsageTest {

    private val tz: TimeZone = TimeZone.getTimeZone("Asia/Damascus")

    private fun ms(year: Int, month: Int, day: Int, hour: Int = 12): Long {
        val cal = Calendar.getInstance(tz)
        cal.set(year, month - 1, day, hour, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    @Test
    fun `plusCall accumulates purpose fallback and tokens honestly`() {
        var record = DailyUsageRecord(dayStartMs = 100L)
        record = record.plusCall(
            ModelCallPurpose.PLANNING, false, ModelTokenUsage(100, 20, 120)
        )
        record = record.plusCall(
            ModelCallPurpose.DECISION, true, ModelTokenUsage(50, null, 50)
        )
        record = record.plusCall(ModelCallPurpose.VERIFICATION, false, null)
        assertEquals(3, record.calls)
        assertEquals(1, record.fallbackCalls)
        assertEquals(1, record.planningCalls)
        assertEquals(1, record.decisionCalls)
        assertEquals(1, record.verificationCalls)
        assertEquals(0, record.otherCalls)
        assertEquals(2, record.callsWithTokens)
        assertEquals(150L, record.promptTokens)
        assertEquals(20L, record.candidatesTokens)
        assertEquals(1, record.callsMissingCandidatesTokens)
        assertEquals(170L, record.totalTokens)
    }

    @Test
    fun `period summary respects window boundaries`() {
        val now = ms(2026, 12, 11)
        fun day(offset: Int, calls: Int) = DailyUsageRecord(
            dayStartMs = ModelUsageDaily.dayStartMs(
                now - offset * 86_400_000L, tz
            ),
            calls = calls,
            planningCalls = calls,
            totalTokens = calls * 10L,
            callsWithTokens = calls
        )
        val records = listOf(day(0, 2), day(6, 3), day(7, 5), day(29, 7), day(30, 11))
        val today = ModelUsageDaily.summarizePeriod(records, now, 1, tz)
        val week = ModelUsageDaily.summarizePeriod(records, now, 7, tz)
        val month = ModelUsageDaily.summarizePeriod(records, now, 30, tz)
        assertEquals(2, today.calls)
        assertEquals(5, week.calls)
        assertEquals(17, month.calls)
        assertEquals(170L, month.totalTokens)
        assertEquals(17, month.callsByPurpose[ModelCallPurpose.PLANNING])
    }

    @Test
    fun `counter forwards each recorded call exactly once`() {
        val forwarded = mutableListOf<ModelCallPurpose>()
        val counter = ModelUsageCounter(
            onRecorded = { purpose, _, _, _ -> forwarded.add(purpose) }
        )
        counter.recordCall("m", "سريع", false, ModelCallPurpose.PLANNING)
        counter.recordCall("m", "سريع", false, ModelCallPurpose.DECISION)
        assertEquals(
            listOf(ModelCallPurpose.PLANNING, ModelCallPurpose.DECISION),
            forwarded
        )
        assertEquals(2, counter.totalCalls)
    }

    private class FakeDailyDao : ModelUsageDailyDao {
        val rows = mutableMapOf<Long, ModelUsageDailyEntity>()
        override suspend fun getDay(dayStartMs: Long) = rows[dayStartMs]
        override suspend fun getSince(sinceMs: Long) =
            rows.values.filter { it.dayStartMs >= sinceMs }
                .sortedBy { it.dayStartMs }
        override suspend fun upsertDay(day: ModelUsageDailyEntity) {
            rows[day.dayStartMs] = day
        }
        override suspend fun deleteBefore(cutoffMs: Long) {
            rows.keys.removeAll { it < cutoffMs }
        }
    }

    @Test
    fun `store accumulates same day and prunes beyond retention`() = runBlocking {
        val dao = FakeDailyDao()
        var now = ms(2026, 12, 11)
        val store = ModelUsageDailyStore(dao = dao, nowMs = { now }, timeZone = tz)
        // صف قديم خارج الاحتفاظ يجب أن يُحذف عند أول كتابة.
        val oldDay = ModelUsageDaily.dayStartMs(now - 40L * 86_400_000L, tz)
        dao.rows[oldDay] = ModelUsageDailyEntity(dayStartMs = oldDay, calls = 9)

        store.recordNow(
            ModelCallPurpose.PLANNING, false, ModelTokenUsage(10, 2, 12)
        )
        store.recordNow(ModelCallPurpose.DECISION, true, null)
        val today = dao.rows[ModelUsageDaily.dayStartMs(now, tz)]
        assertEquals(2, today?.calls)
        assertEquals(1, today?.fallbackCalls)
        assertEquals(12L, today?.totalTokens)
        assertFalse(dao.rows.containsKey(oldDay))

        // يوم جديد = صف جديد، والقديم يبقى داخل النافذة.
        now += 86_400_000L
        store.recordNow(ModelCallPurpose.OTHER, false, null)
        assertEquals(2, dao.rows.size)
        assertEquals(2, store.loadLastDays(30).size)
        Unit
    }

    @Test
    fun `task steps average counts linked steps only`() {
        val now = ms(2026, 12, 11)
        fun log(taskId: String?, hoursAgo: Long = 1) = ActionLogStat(
            timestampMs = now - hoursAgo * 3_600_000L,
            status = ActionStatus.SUCCESS,
            taskId = taskId
        )
        val stats = UsageStats.summarizeTaskSteps(
            logs = listOf(
                log("task-a"), log("task-a"), log("task-a"),
                log("task-b"), log("task-b"),
                log(null), log(""), log("   "),
                log("task-old", hoursAgo = 24L * 40)
            ),
            nowMs = now,
            timeZone = tz
        )
        assertEquals(2, stats.measuredTasks)
        assertEquals(5, stats.totalSteps)
        assertEquals(2.5, stats.averageSteps!!, 0.001)
    }

    @Test
    fun `task steps average is null before any linked task`() {
        val now = ms(2026, 12, 11)
        val stats = UsageStats.summarizeTaskSteps(
            logs = listOf(
                ActionLogStat(now - 1_000L, ActionStatus.SUCCESS, null)
            ),
            nowMs = now,
            timeZone = tz
        )
        assertEquals(0, stats.measuredTasks)
        assertNull(stats.averageSteps)
    }

    @Test
    fun `settings search is arabic tolerant`() {
        assertTrue(matchesSettingsQuery("", "خصوصية"))
        assertTrue(matchesSettingsQuery("خصوصيه", "وضع الخصوصية إخفاء"))
        assertTrue(matchesSettingsQuery("تنبيه", "كلمة التنبيه يا وكيل"))
        assertTrue(matchesSettingsQuery("استهلاك توكنات", "استهلاك نداءات توكنات"))
        assertTrue(matchesSettingsQuery("إمكانية", "امكانية الوصول"))
        assertFalse(matchesSettingsQuery("خصوصية", "حديث اليوم"))
        assertFalse(matchesSettingsQuery("استهلاك لعب", "استهلاك توكنات"))
        assertEquals("الخصوصيه", normalizeArabicForSearch("الخصوصية"))
    }
}
