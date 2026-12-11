package com.example.diagnostics

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ActionLogEntity
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.TaskRunEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.60 — الاحتفاظ بالبيانات: الافتراضي بلا حذف، الأقدم من
 * الحد يُحذف والأحدث وعند الحد يبقى، والعدّاد صادق.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataRetentionTest {

    private lateinit var context: Context
    private lateinit var db: PhoneAgentDatabase
    private lateinit var store: DataRetentionStore
    private lateinit var diagnostics: DiagnosticsStore

    private val now = 1_800_000_000_000L
    private val day = DataRetentionLogic.DAY_MS

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PhoneAgentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        context.getSharedPreferences(DataRetentionStore.PREFS, Context.MODE_PRIVATE)
            .edit().clear().commit()
        store = DataRetentionStore(context)
        diagnostics = DiagnosticsStore(context)
        diagnostics.clearCrashes()
    }

    @After
    fun teardown() {
        db.close()
        diagnostics.clearCrashes()
        context.getSharedPreferences(DataRetentionStore.PREFS, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private suspend fun seedLogs() {
        // أقدم من ٣٠ يومًا، عند الحد تمامًا، وأحدث.
        listOf(now - 31 * day, now - 30 * day, now - day).forEachIndexed { i, ts ->
            db.actionLogDao().insertLog(
                ActionLogEntity(
                    timestamp = ts,
                    title = "فعل $i",
                    details = "تفاصيل"
                )
            )
        }
        db.taskRunDao().insertRun(
            TaskRunEntity("old-task", "أمر قديم", now - 40 * day)
        )
        db.taskRunDao().insertRun(
            TaskRunEntity("new-task", "أمر حديث", now - day)
        )
        // أعطال: قديم وحديث عبر الترميز العام نفسه.
        val records = listOf(
            CrashRecord(now - 45 * day, "عطل قديم", "كومة"),
            CrashRecord(now - day, "عطل حديث", "كومة")
        )
        context.getSharedPreferences(
            DiagnosticsStore.PREFS, Context.MODE_PRIVATE
        ).edit()
            .putString("crash_log_v1", CrashLogCodec.encode(records))
            .commit()
    }

    @Test
    fun cutoffLogicBoundaries() {
        assertNull(DataRetentionLogic.cutoffMs(now, RetentionChoice.NEVER))
        assertEquals(
            now - 30 * day,
            DataRetentionLogic.cutoffMs(now, RetentionChoice.DAYS_30)
        )
        assertEquals(
            now - 90 * day,
            DataRetentionLogic.cutoffMs(now, RetentionChoice.DAYS_90)
        )
        assertEquals(RetentionChoice.NEVER, RetentionChoice.fromName(null))
        assertEquals(RetentionChoice.NEVER, RetentionChoice.fromName("junk"))
        // تنقية أعطال نقية: عند الحد يبقى، الأقدم يُحذف.
        val cutoff = now - 30 * day
        val (kept, removed) = CrashLogCodec.pruneOlderThan(
            listOf(
                CrashRecord(cutoff - 1, "أقدم", ""),
                CrashRecord(cutoff, "عند الحد", ""),
                CrashRecord(now, "حديث", "")
            ),
            cutoff
        )
        assertEquals(2, kept.size)
        assertEquals(1, removed)
    }

    @Test
    fun defaultNeverDeletesNothingAndRecordsNoRun() = runBlocking {
        seedLogs()
        assertEquals(RetentionChoice.NEVER, store.choice())
        assertNull(store.lastRun())

        val result = store.runOnStartup(
            db.actionLogDao(), db.taskRunDao(), diagnostics, now
        )
        assertNull(result)
        assertNull(store.lastRun())
        assertEquals(3, db.actionLogDao().getLogsSince(0).size)
        assertEquals(2, diagnostics.crashes().size)
    }

    @Test
    fun thirtyDaysDeletesOlderOnlyWithHonestCounts() = runBlocking {
        seedLogs()
        store.setChoice(RetentionChoice.DAYS_30)
        assertEquals(RetentionChoice.DAYS_30, store.choice())

        val result = store.runOnStartup(
            db.actionLogDao(), db.taskRunDao(), diagnostics, now
        )
        assertTrue(result != null)
        // فعل واحد أقدم من الحد (عند الحد بقي)، رأس مهمة واحد،
        // عطل واحد.
        assertEquals(1, result!!.deletedActionLogs)
        assertEquals(1, result.deletedTaskRuns)
        assertEquals(1, result.deletedCrashes)
        assertEquals(3, result.totalDeleted)
        assertEquals(now, result.ranAtMs)

        val remainingLogs = db.actionLogDao().getLogsSince(0)
        assertEquals(2, remainingLogs.size)
        assertTrue(remainingLogs.all { it.timestamp >= now - 30 * day })
        assertEquals(1, diagnostics.crashes().size)
        assertEquals("عطل حديث", diagnostics.crashes()[0].summary)

        // آخر تنفيذ محفوظ بنفس الأرقام الحقيقية.
        val last = store.lastRun()
        assertEquals(result, last)

        // تشغيل ثانٍ فورًا: لا شيء أقدم، والعدّاد صفر صادق.
        val second = store.runOnStartup(
            db.actionLogDao(), db.taskRunDao(), diagnostics, now
        )
        assertEquals(0, second!!.totalDeleted)
        assertEquals(0, store.lastRun()!!.totalDeleted)
    }

    @Test
    fun ninetyDaysKeepsWhatThirtyWouldDelete() = runBlocking {
        seedLogs()
        store.setChoice(RetentionChoice.DAYS_90)
        val result = store.runOnStartup(
            db.actionLogDao(), db.taskRunDao(), diagnostics, now
        )
        assertEquals(0, result!!.totalDeleted)
        assertEquals(3, db.actionLogDao().getLogsSince(0).size)
        assertEquals(2, diagnostics.crashes().size)
    }
}
