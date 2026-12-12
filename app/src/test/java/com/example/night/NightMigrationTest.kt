package com.example.night

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ActionLogEntity
import com.example.data.local.AgentTaskDao
import com.example.data.local.AgentTaskEntity
import com.example.data.local.AppOrganizationEntity
import com.example.data.local.ChatMessageDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationSummaryEntity
import com.example.data.local.HabitLogEntity
import com.example.data.local.NightSummaryEntity
import com.example.data.local.PhoneAgentDatabase
import com.example.data.local.QueuedCommandEntity
import com.example.data.local.UserMemoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * وكيل الهاتف v1.0.22 — اختبار هجرة قاعدة البيانات v6→v9 (كان v6→v7
 * حين كُتب؛ قاعدة البيانات صارت v9 في v1.0.29: 7→8 جدول app_reports
 * للبند 159، 8→9 جدول learned_procedures — فالمسار الكامل 6→7→8→9
 * هو ما يُختبر الآن، وتبقى غايته كما هي: بيانات المستخدم الحقيقية
 * تنجو من الترقية وأن جدول `night_summaries` يُنشأ بمخطط يطابق
 * الكيان تماماً (Room تتحقق من المخطط حقلاً بحقل عند الفتح بعد الهجرة
 * — وهو الفحص نفسه الذي كشف كارثة v1.0.14).
 *
 * كيف تُبنى قاعدة v6 بأمانة (لا SQL مُعاد بناؤه يدوياً): قاعدة اختبارية
 * خاصة بنفس الكيانات الثمانية ونفس الإصدار 6 — فيفتحها Room نفسه
 * فيولّد مخطط v6 الحقيقي + بصمة الهوية، ثم تُفتح بالكود الحقيقي v9
 * مع MIGRATION_6_7 وMIGRATION_7_8 وMIGRATION_8_9.
 */
@Database(
    entities = [
        ActionLogEntity::class,
        AppOrganizationEntity::class,
        ChatMessageEntity::class,
        AgentTaskEntity::class,
        UserMemoryEntity::class,
        HabitLogEntity::class,
        ConversationSummaryEntity::class,
        QueuedCommandEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class TestV6Database : RoomDatabase() {
    abstract fun agentTaskDao(): AgentTaskDao
    abstract fun chatMessageDao(): ChatMessageDao
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NightMigrationTest {

    private val dbName = "night-migration-test.db"

    @Test
    fun `v6 to v13 preserves tasks and messages and creates new tables`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(dbName)

        // 1. قاعدة v6 حقيقية (يولّدها Room) مع صف مهمة ورسالة.
        val v6 = Room.databaseBuilder(context, TestV6Database::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val taskId = v6.agentTaskDao().insertTask(
            AgentTaskEntity(
                title = "تذكير قبل الترقية",
                taskType = "REMINDER",
                dueAtMillis = 1_800_000_000_000L,
                isMissed = true
            )
        )
        val messageId = v6.chatMessageDao().insertMessage(
            ChatMessageEntity(sender = "USER", text = "رسالة قبل الترقية")
        )
        v6.close()

        // 2. الفتح بالكود الحقيقي v9 + الهجرات — لا fallback مدمر هنا عمداً:
        //    إن نقصت الهجرة أو خالف المخطط، يرمي الفتح نفسه.
        //    جولة إصلاح v1.0.29: قاعدة البيانات صارت v9 (7→8 جدول
        //    app_reports للبند 159، 8→9 جدول learned_procedures)، فالمسار
        //    الكامل 6→7→8→9 مطلوب — تسجيل MIGRATION_6_7 وحدها يرمي
        //    "A migration from 6 to 9 was required but not found"
        //    (RoomConnectionManager.kt:221 في Room 2.7.0).
        val db = Room.databaseBuilder(context, PhoneAgentDatabase::class.java, dbName)
            .addMigrations(
                PhoneAgentDatabase.MIGRATION_6_7,
                PhoneAgentDatabase.MIGRATION_7_8,
                PhoneAgentDatabase.MIGRATION_8_9,
                PhoneAgentDatabase.MIGRATION_9_10,
                PhoneAgentDatabase.MIGRATION_10_11,
                PhoneAgentDatabase.MIGRATION_11_12,
                PhoneAgentDatabase.MIGRATION_12_13
            )
            .allowMainThreadQueries()
            .build()

        // 3. البيانات القديمة نجت كما هي — المهمة والرسالة معاً.
        val tasks = db.agentTaskDao().getActiveTasks()
        assertEquals(1, tasks.size)
        assertEquals(taskId, tasks[0].id)
        assertEquals("تذكير قبل الترقية", tasks[0].title)
        assertTrue(tasks[0].isMissed)

        val messages = db.chatMessageDao().observeRecentMessages(10).first()
        assertEquals(1, messages.size)
        assertEquals(messageId, messages[0].id)
        assertEquals("رسالة قبل الترقية", messages[0].text)

        // 4. الجدول الجديد يعمل: كتابة ملخص وقراءته.
        val summaryId = db.nightSummaryDao().insertSummary(
            NightSummaryEntity(
                targetDateMillis = 1_800_000_000_000L,
                preparedAtMillis = 1_800_000_000_000L,
                taskCount = 2,
                reminderCount = 1,
                messageCount = 1,
                summaryText = "ملخص اليوم — اختبار"
            )
        )
        assertTrue(summaryId > 0L)
        val latest = db.nightSummaryDao().getLatest()
        assertNotNull(latest)
        assertEquals("ملخص اليوم — اختبار", latest?.summaryText)
        assertEquals(2, latest?.taskCount)

        // 5. جداول/أعمدة 1.0.56 (DB v10): تجميع يومي يعمل، وعمود
        //    taskId في action_logs يقبل قيمة ويقرأها.
        db.modelUsageDailyDao().upsertDay(
            com.example.data.local.ModelUsageDailyEntity(
                dayStartMs = 1_800_000_000_000L, calls = 3, totalTokens = 42L
            )
        )
        val daily = db.modelUsageDailyDao().getDay(1_800_000_000_000L)
        assertEquals(3, daily?.calls)
        assertEquals(42L, daily?.totalTokens)
        val logId = db.actionLogDao().insertLog(
            ActionLogEntity(
                title = "خطوة مربوطة", details = "تفاصيل",
                taskId = "task-run-1"
            )
        )
        assertTrue(logId > 0L)
        val logs = db.actionLogDao().getLogsSince(0L)
        assertEquals("task-run-1", logs.first { it.id == logId }.taskId)

        // 6. جدول 1.0.57 (DB v11): رأس مهمة يُكتب ويُقرأ.
        db.taskRunDao().insertRun(
            com.example.data.local.TaskRunEntity(
                taskId = "task-run-1",
                commandAr = "افتح واتساب",
                startedAtMs = 1_800_000_000_000L
            )
        )
        val runs = db.taskRunDao().observeAllRuns().first()
        assertEquals(1, runs.size)
        assertEquals("افتح واتساب", runs[0].commandAr)

        // 7. أعمدة 1.1.17 (DB v13): رأس قديم بلا سبب =
        //    غير مصنّف، وختم السبب يُكتب ويُقرأ فئات فقط.
        assertEquals(null, runs[0].failureReason)
        db.taskRunDao().recordFailure(
            "task-run-1", "QUOTA_EXHAUSTED", "DECISION"
        )
        val stamped = db.taskRunDao().getRunsSince(0L)
        assertEquals("QUOTA_EXHAUSTED", stamped[0].failureReason)
        assertEquals("DECISION", stamped[0].failureStage)

        db.close()
        context.deleteDatabase(dbName)
        // B2 (جولة إصلاح v1.0.22): آخر عبارة كانت deleteDatabase
        // (Boolean) فأرجع الاختبار Boolean ورفضه JUnit 4 (يجب أن يكون
        // void) — فيموت سير الإصدار عند خطوة الاختبارات. Unit هنا
        // تجعل runBlocking (والاختبار) يعيد Unit.
        Unit
    }
}
