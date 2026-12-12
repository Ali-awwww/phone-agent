package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ActionLogEntity::class,
        AppOrganizationEntity::class,
        ChatMessageEntity::class,
        AgentTaskEntity::class,
        UserMemoryEntity::class,
        HabitLogEntity::class,
        ConversationSummaryEntity::class,
        QueuedCommandEntity::class,
        NightSummaryEntity::class,
        AppReportEntity::class,
        LearnedProcedureEntity::class,
        ModelUsageDailyEntity::class,
        TaskRunEntity::class
    ],
    version = 13,
    exportSchema = false
)
abstract class PhoneAgentDatabase : RoomDatabase() {
    abstract fun actionLogDao(): ActionLogDao
    abstract fun appOrganizationDao(): AppOrganizationDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun agentTaskDao(): AgentTaskDao
    abstract fun userMemoryDao(): UserMemoryDao
    abstract fun habitLogDao(): HabitLogDao
    abstract fun conversationSummaryDao(): ConversationSummaryDao
    abstract fun queuedCommandDao(): QueuedCommandDao
    abstract fun nightSummaryDao(): NightSummaryDao
    abstract fun appReportDao(): AppReportDao
    abstract fun learnedProcedureDao(): LearnedProcedureDao
    abstract fun modelUsageDailyDao(): ModelUsageDailyDao
    abstract fun taskRunDao(): TaskRunDao

    companion object {
        @Volatile
        private var INSTANCE: PhoneAgentDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sender` TEXT NOT NULL,
                        `text` TEXT NOT NULL,
                        `messageType` TEXT NOT NULL,
                        `payloadJson` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_tasks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `taskType` TEXT NOT NULL,
                        `dueAtMillis` INTEGER,
                        `hour` INTEGER,
                        `minute` INTEGER,
                        `alarmRequestCode` INTEGER,
                        `isCompleted` INTEGER NOT NULL,
                        `isCancelled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_memory` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `fact` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `confidence` REAL NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `habit_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `actionName` TEXT NOT NULL,
                        `hourOfDay` INTEGER NOT NULL,
                        `dayOfWeek` INTEGER NOT NULL,
                        `frequencyCount` INTEGER NOT NULL,
                        `lastTimestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `conversation_summaries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `summaryText` TEXT NOT NULL,
                        `turnsCount` INTEGER NOT NULL,
                        `summaryType` TEXT NOT NULL,
                        `fromTimestamp` INTEGER NOT NULL,
                        `toTimestamp` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `queued_commands` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `commandText` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `executedAt` INTEGER
                    )
                    """.trimIndent()
                )
            }
        }


        internal val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // v1.0.14 crash fix: AgentTaskEntity gained isMissed /
                // recurrencePattern / conditionalPackage (phases 5-6,
                // 2026-11-28) but no migration ever added those columns
                // to `agent_tasks`. Any database created before that
                // change crashes on open with
                // "Migration didn't properly handle: agent_tasks"
                // (Room 2.7.0 validates the schema field by field,
                // including default values). A plain ALTER TABLE cannot
                // fix it: adding the NOT NULL column `isMissed` needs a
                // DEFAULT, and that default ('0') would still mismatch
                // the expected schema (no default) — verified with
                // sqlite3. So this migration recreates the table with
                // EXACTLY the schema Room generates from the entity,
                // and copies the existing rows over with explicit values
                // for the new columns, so no user data is lost.
                val existingColumns = db.query("PRAGMA table_info(`agent_tasks`)").use { cursor ->
                    val names = mutableSetOf<String>()
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) {
                        names.add(cursor.getString(nameIndex))
                    }
                    names
                }
                val hasIsMissed = "isMissed" in existingColumns
                val hasRecurrencePattern = "recurrencePattern" in existingColumns
                val hasConditionalPackage = "conditionalPackage" in existingColumns
                if (hasIsMissed && hasRecurrencePattern && hasConditionalPackage) {
                    // Databases created fresh by v1.0.12/v1.0.13 already
                    // have the full schema; nothing to migrate.
                    return
                }
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_tasks_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `taskType` TEXT NOT NULL,
                        `dueAtMillis` INTEGER,
                        `hour` INTEGER,
                        `minute` INTEGER,
                        `alarmRequestCode` INTEGER,
                        `isCompleted` INTEGER NOT NULL,
                        `isCancelled` INTEGER NOT NULL,
                        `isMissed` INTEGER NOT NULL,
                        `recurrencePattern` TEXT,
                        `conditionalPackage` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                val isMissedExpr = if (hasIsMissed) "isMissed" else "0"
                val recurrenceExpr = if (hasRecurrencePattern) "recurrencePattern" else "NULL"
                val conditionalExpr = if (hasConditionalPackage) "conditionalPackage" else "NULL"
                db.execSQL(
                    """
                    INSERT INTO `agent_tasks_new`
                        (`id`, `title`, `taskType`, `dueAtMillis`, `hour`, `minute`,
                         `alarmRequestCode`, `isCompleted`, `isCancelled`, `isMissed`,
                         `recurrencePattern`, `conditionalPackage`, `createdAt`)
                    SELECT `id`, `title`, `taskType`, `dueAtMillis`, `hour`, `minute`,
                         `alarmRequestCode`, `isCompleted`, `isCancelled`, $isMissedExpr,
                         $recurrenceExpr, $conditionalExpr, `createdAt`
                    FROM `agent_tasks`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE IF EXISTS `agent_tasks`")
                db.execSQL("ALTER TABLE `agent_tasks_new` RENAME TO `agent_tasks`")
            }
        }

        internal val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // v1.0.22 (N2): جدول جديد واحد `night_summaries` لملخص اليوم
                // المجهز ليلاً — إضافة جدول فقط، بلا أي تغيير في الجداول
                // الثمانية القائمة وبلا مساس ببياناتها. الجملة هي نفسها
                // التي تولّدها Room من NightSummaryEntity (انظر
                // NightSummaryTable.CREATE_TABLE_SQL)؛ أي اختلاف عنها
                // يكشفه اختبار الهجرة NightMigrationTest عند الفتح.
                db.execSQL(NightSummaryTable.CREATE_TABLE_SQL)
            }
        }

        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // v1.0.29 (159): جدول جديد واحد `app_reports` لتقارير
                // التطبيقات — إضافة جدول فقط، بلا أي تغيير في الجداول
                // التسعة القائمة وبلا مساس ببياناتها. الجملة هي نفسها
                // التي تولّدها Room من AppReportEntity (انظر
                // AppReportTable.CREATE_TABLE_SQL).
                db.execSQL(AppReportTable.CREATE_TABLE_SQL)
            }
        }

        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // v1.0.29 (teach): جدول جديد واحد `learned_procedures`
                // للإجراءات المتعلَّمة — إضافة جدول فقط، بلا أي تغيير
                // في الجداول العشرة القائمة وبلا مساس ببياناتها. الجملة
                // هي نفسها التي تولّدها Room من LearnedProcedureEntity
                // (انظر LearnedProcedureTable.CREATE_TABLE_SQL).
                // جولة الإصلاح v1.0.29 (REVIEW §A بند 3): الفهرس
                // الفريد على الاسم أيضاً — يمنع صفين بالاسم نفسه.
                db.execSQL(LearnedProcedureTable.CREATE_TABLE_SQL)
                db.execSQL(LearnedProcedureTable.CREATE_NAME_INDEX_SQL)
            }
        }

        internal val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1.0.56: جدول جديد `model_usage_daily` (تجميع يومي
                // دائم لاستهلاك النموذج) + عمود `taskId` قابل للفراغ
                // في action_logs (ربط خطوات الخطة بمهمتها لقياس
                // المتوسط). لا حذف ولا إعادة بناء: السجلات القديمة
                // تبقى taskId=NULL وتُستثنى من المتوسط بصدق.
                // إضافة عمود TEXT قابل للفراغ بلا DEFAULT تطابق
                // مخطط Room للكيان تمامًا. الحارس بالفحص أولًا لأن
                // قاعدة اختبار الهجرة تُبنى من الكيانات الحالية
                // فتحمل العمود أصلًا.
                db.execSQL(ModelUsageDailyTable.CREATE_TABLE_SQL)
                val existingColumns = db.query("PRAGMA table_info(`action_logs`)").use { cursor ->
                    val names = mutableSetOf<String>()
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) {
                        names.add(cursor.getString(nameIndex))
                    }
                    names
                }
                if ("taskId" !in existingColumns) {
                    db.execSQL("ALTER TABLE `action_logs` ADD COLUMN `taskId` TEXT")
                }
            }
        }

        internal val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1.0.57: جدول `task_runs` — رأس كل تشغيل مهمة
                // (الأمر الأصلي + وقت البدء) لسجل مهام مجمّع.
                // جدول جديد فقط: لا حذف ولا إعادة بناء، والمهام
                // الأقدم تبقى خطواتها بلا رأس (أمر غير مسجل).
                db.execSQL(TaskRunTable.CREATE_TABLE_SQL)
            }
        }

        internal val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1.1.5: عمود إيقاف مؤقت للمهام المجدولة. حارس فحص
                // أولًا لأن قاعدة اختبار الهجرة تُبنى من الكيانات.
                val existingColumns = db.query("PRAGMA table_info(`agent_tasks`)").use { cursor ->
                    val names = mutableSetOf<String>()
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) names.add(cursor.getString(nameIndex))
                    names
                }
                if ("isPaused" !in existingColumns) {
                    db.execSQL(
                        "ALTER TABLE `agent_tasks` ADD COLUMN `isPaused` INTEGER NOT NULL DEFAULT 0"
                    )
                }
            }
        }

        internal val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1.1.17: سببا فشل/توقف المهمة على رأسها —
                // عمودا TEXT قابلان للفراغ بلا DEFAULT يطابقان
                // مخطط Room للكيان تمامًا. المهام القديمة تبقى
                // null = غير مصنّفة بصدق. حارس فحص أولًا لأن
                // قاعدة اختبار الهجرة تُبنى من الكيانات.
                val existingColumns = db.query("PRAGMA table_info(`task_runs`)").use { cursor ->
                    val names = mutableSetOf<String>()
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    while (cursor.moveToNext()) names.add(cursor.getString(nameIndex))
                    names
                }
                if ("failureReason" !in existingColumns) {
                    db.execSQL(
                        "ALTER TABLE `task_runs` ADD COLUMN `failureReason` TEXT"
                    )
                }
                if ("failureStage" !in existingColumns) {
                    db.execSQL(
                        "ALTER TABLE `task_runs` ADD COLUMN `failureStage` TEXT"
                    )
                }
            }
        }

        fun getInstance(context: Context): PhoneAgentDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhoneAgentDatabase::class.java,
                    "phone_agent.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

