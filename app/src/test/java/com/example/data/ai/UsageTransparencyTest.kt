package com.example.data.ai

import com.example.data.local.ActionStatus
import com.example.model.AgentPlanStep
import com.example.model.ScreenSnapshot
import com.example.model.StepActionType
import com.example.security.AppCheckTokenClient
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * شفافية الاستهلاك (1.0.55): عدّاد بالغرض والتوكنات، إحصاء
 * سجل ٧ أيام، وعدّ نداءات التحقق التي لم تكن تُحسب قبلًا.
 */
class UsageTransparencyTest {

    @Test
    fun counterBreaksDownByPurposeAndTokens() {
        val counter = ModelUsageCounter()
        counter.recordCall(
            "m1", "سريع", false,
            purpose = ModelCallPurpose.PLANNING,
            tokens = ModelTokenUsage(100, 20, 120)
        )
        counter.recordCall(
            "m1", "سريع", true,
            purpose = ModelCallPurpose.DECISION,
            tokens = ModelTokenUsage(50, null, 60)
        )
        counter.recordCall(
            "m2", "خفيف", false,
            purpose = ModelCallPurpose.VERIFICATION
        )
        val snap = counter.snapshot()
        assertEquals(3, snap.totalCalls)
        assertEquals(1, snap.fallbackCalls)
        assertEquals(1, snap.callsByPurpose[ModelCallPurpose.PLANNING])
        assertEquals(1, snap.callsByPurpose[ModelCallPurpose.DECISION])
        assertEquals(1, snap.callsByPurpose[ModelCallPurpose.VERIFICATION])
        assertEquals(0, snap.callsByPurpose[ModelCallPurpose.OTHER])
        assertEquals(2, snap.callsWithTokens)
        assertEquals(150L, snap.promptTokens)
        assertEquals(20L, snap.candidatesTokens)
        assertEquals(1, snap.callsMissingCandidatesTokens)
        assertEquals(180L, snap.totalTokens)
        assertEquals("m2", snap.lastModelUsed)
    }

    @Test
    fun counterWithoutTokensReportsNoneMeasured() {
        val counter = ModelUsageCounter()
        counter.recordCall("m1", "سريع", false)
        val snap = counter.snapshot()
        assertEquals(0, snap.callsWithTokens)
        assertEquals(0L, snap.totalTokens)
    }

    @Test
    fun tokenUsagePlusMergesMissingCandidates() {
        val merged = ModelTokenUsage(10, null, 12) +
            ModelTokenUsage(5, 3, 8)
        assertEquals(ModelTokenUsage(15, 3, 20), merged)
    }

    @Test
    fun actionLogStatsBucketsLastSevenDays() {
        val tz = TimeZone.getTimeZone("Asia/Damascus")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 11, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis
        fun daysAgo(days: Int, hour: Int): Long {
            val c = Calendar.getInstance(tz).apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, -days)
                set(Calendar.HOUR_OF_DAY, hour)
            }
            return c.timeInMillis
        }
        val stats = UsageStats.summarizeActionLogs(
            logs = listOf(
                ActionLogStat(daysAgo(0, 9), ActionStatus.SUCCESS),
                ActionLogStat(daysAgo(0, 10), ActionStatus.FAILED),
                ActionLogStat(daysAgo(1, 9), ActionStatus.SUCCESS),
                ActionLogStat(daysAgo(6, 9), ActionStatus.CANCELLED),
                // خارج النافذة: قبل ٧ أيام وفي المستقبل — لا يُحسبان.
                ActionLogStat(daysAgo(7, 9), ActionStatus.SUCCESS),
                ActionLogStat(now + 3_600_000L, ActionStatus.FAILED)
            ),
            nowMs = now,
            timeZone = tz
        )
        assertEquals(7, stats.days.size)
        assertEquals(2, stats.succeeded)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.cancelled)
        assertEquals(4, stats.total)
        // اليوم الأخير (الأحدث) آخر عنصر.
        assertEquals(1, stats.days.last().succeeded)
        assertEquals(1, stats.days.last().failed)
        assertEquals(1, stats.days.first().other)
    }

    @Test
    fun verificationCallIsCountedOnceWithPurpose() = runBlocking {
        val counted = mutableListOf<ModelResponseMetadata<*>>()
        val repository = GeminiRepository(
            appCheckClient = object : AppCheckTokenClient {
                override suspend fun getToken(forceRefresh: Boolean) = "token"
                override suspend fun clearStoredTokens() = Unit
            },
            modelClient = object : GeminiModelClient {
                override suspend fun generatePlanJson(prompt: String) = ""
                override suspend fun generateAudioPlanJson(
                    audioBytes: ByteArray, mimeType: String, prompt: String
                ) = ""
                override suspend fun generateVerificationJson(prompt: String) =
                    """{"verified":true,"explanationAr":"ظهر التأكيد"}"""
                override suspend fun generateCategorizationJson(prompt: String) = "{}"
                override suspend fun generateGeneralArabicText(prompt: String) = ""
            },
            onModelCall = { counted.add(it) }
        )
        val step = AgentPlanStep(
            stepNumber = 1,
            titleAr = "افتح الإعدادات",
            descriptionAr = "فتح الإعدادات",
            actionType = StepActionType.OPEN_APP,
            expectedScreenHint = "تظهر الإعدادات"
        )
        val result = repository.verifyScreenAfterStep(
            step,
            ScreenSnapshot(
                packageName = "com.android.settings",
                visibleTexts = listOf("الإعدادات")
            )
        )
        assertTrue(result.verified)
        assertEquals(1, counted.size)
        assertEquals(ModelCallPurpose.VERIFICATION, counted[0].purpose)
        // المزيف لا يبلغ توكنات — تبقى null بلا اختراع.
        assertNull(counted[0].tokens)

        // رجوع مبكر (لا لقطة) لا يصل النموذج فلا يُحسب نداءً.
        repository.verifyScreenAfterStep(step, null)
        assertEquals(1, counted.size)
    }

    @Test
    fun categorizationCallIsCounted() = runBlocking {
        val counted = mutableListOf<ModelResponseMetadata<*>>()
        val repository = GeminiRepository(
            appCheckClient = object : AppCheckTokenClient {
                override suspend fun getToken(forceRefresh: Boolean) = "token"
                override suspend fun clearStoredTokens() = Unit
            },
            modelClient = object : GeminiModelClient {
                override suspend fun generatePlanJson(prompt: String) = ""
                override suspend fun generateAudioPlanJson(
                    audioBytes: ByteArray, mimeType: String, prompt: String
                ) = ""
                override suspend fun generateVerificationJson(prompt: String) = "{}"
                override suspend fun generateCategorizationJson(prompt: String) =
                    """{"assignments":[]}"""
                override suspend fun generateGeneralArabicText(prompt: String) = ""
            },
            onModelCall = { counted.add(it) }
        )
        repository.categorizeApps(listOf("com.example.app" to "تطبيق"))
        assertEquals(1, counted.size)
        assertEquals(ModelCallPurpose.OTHER, counted[0].purpose)
    }
}
