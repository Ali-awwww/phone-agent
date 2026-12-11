package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.data.ai.DailyUsageRecord

/**
 * وكيل الهاتف 1.0.56 — تجميع يومي دائم لاستهلاك النموذج.
 *
 * صف واحد لكل يوم محلي (المفتاح بداية اليوم): عدّ النداءات
 * والتوكنات المُبلَّغة فعلًا مقسمة بالغرض، فيبقى الاستهلاك
 * (اليوم/٧/٣٠ يومًا) بعد موت العملية بدل عدّاد جلسة فقط.
 * يبدأ التجميع من هذا الإصدار؛ لا أثر رجعي ولا تقدير.
 *
 * جدول جديد في DB v10 (MIGRATION_9_10) مع عمود taskId في
 * action_logs — بلا مساس ببيانات قائمة.
 */
@Entity(tableName = "model_usage_daily")
data class ModelUsageDailyEntity(
    @PrimaryKey
    val dayStartMs: Long,
    val calls: Int = 0,
    val fallbackCalls: Int = 0,
    val planningCalls: Int = 0,
    val decisionCalls: Int = 0,
    val verificationCalls: Int = 0,
    val otherCalls: Int = 0,
    val callsWithTokens: Int = 0,
    val promptTokens: Long = 0,
    val candidatesTokens: Long = 0,
    val callsMissingCandidatesTokens: Int = 0,
    val totalTokens: Long = 0
) {
    fun toRecord(): DailyUsageRecord = DailyUsageRecord(
        dayStartMs = dayStartMs,
        calls = calls,
        fallbackCalls = fallbackCalls,
        planningCalls = planningCalls,
        decisionCalls = decisionCalls,
        verificationCalls = verificationCalls,
        otherCalls = otherCalls,
        callsWithTokens = callsWithTokens,
        promptTokens = promptTokens,
        candidatesTokens = candidatesTokens,
        callsMissingCandidatesTokens = callsMissingCandidatesTokens,
        totalTokens = totalTokens
    )

    companion object {
        fun fromRecord(record: DailyUsageRecord): ModelUsageDailyEntity =
            ModelUsageDailyEntity(
                dayStartMs = record.dayStartMs,
                calls = record.calls,
                fallbackCalls = record.fallbackCalls,
                planningCalls = record.planningCalls,
                decisionCalls = record.decisionCalls,
                verificationCalls = record.verificationCalls,
                otherCalls = record.otherCalls,
                callsWithTokens = record.callsWithTokens,
                promptTokens = record.promptTokens,
                candidatesTokens = record.candidatesTokens,
                callsMissingCandidatesTokens =
                    record.callsMissingCandidatesTokens,
                totalTokens = record.totalTokens
            )
    }
}

@Dao
interface ModelUsageDailyDao {
    @Query("SELECT * FROM model_usage_daily WHERE dayStartMs = :dayStartMs")
    suspend fun getDay(dayStartMs: Long): ModelUsageDailyEntity?

    @Query(
        "SELECT * FROM model_usage_daily WHERE dayStartMs >= :sinceMs " +
            "ORDER BY dayStartMs ASC"
    )
    suspend fun getSince(sinceMs: Long): List<ModelUsageDailyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDay(day: ModelUsageDailyEntity)

    @Query("DELETE FROM model_usage_daily WHERE dayStartMs < :cutoffMs")
    suspend fun deleteBefore(cutoffMs: Long)
}

object ModelUsageDailyTable {
    const val TABLE_NAME = "model_usage_daily"

    /**
     * جملة إنشاء الجدول كما تولّدها Room تمامًا من الكيان أعلاه
     * (ترتيب الأعمدة وأنواعها وNOT NULL — بلا DEFAULT). يستخدمها
     * MIGRATION_9_10 حرفيًا؛ أي اختلاف يكشفه اختبار الهجرة عند
     * فتح قاعدة البيانات (Room تتحقق حقلًا بحقل).
     */
    const val CREATE_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS `model_usage_daily` (" +
            "`dayStartMs` INTEGER NOT NULL, " +
            "`calls` INTEGER NOT NULL, " +
            "`fallbackCalls` INTEGER NOT NULL, " +
            "`planningCalls` INTEGER NOT NULL, " +
            "`decisionCalls` INTEGER NOT NULL, " +
            "`verificationCalls` INTEGER NOT NULL, " +
            "`otherCalls` INTEGER NOT NULL, " +
            "`callsWithTokens` INTEGER NOT NULL, " +
            "`promptTokens` INTEGER NOT NULL, " +
            "`candidatesTokens` INTEGER NOT NULL, " +
            "`callsMissingCandidatesTokens` INTEGER NOT NULL, " +
            "`totalTokens` INTEGER NOT NULL, " +
            "PRIMARY KEY(`dayStartMs`))"
}
