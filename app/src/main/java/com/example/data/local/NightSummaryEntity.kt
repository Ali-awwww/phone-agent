package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * وكيل الهاتف v1.0.22 — الدفعة 2 (N2): ملخص اليوم المجهز ليلاً.
 *
 * صف واحد لكل يوم: يكتبه NightWorker ليلاً (~04:00) ويقرأه الروتين
 * الصباحي صباحاً ليعرضه فوراً دون إعادة حساب. يُحفظ مع وقت تجهيزه؛
 * والروتين يقبله فقط إن كان تاريخه هو اليوم نفسه — أي مهمة تُضاف
 * بعده تُقرأ حيّة لا من الملخص.
 *
 * جدول جديد في DB v7 (MIGRATION_6_7) — إضافة جدول فقط، بلا أي تغيير
 * في الجداول الثمانية القائمة وبلا مساس ببياناتها.
 */
@Entity(tableName = "night_summaries")
data class NightSummaryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    /** بداية اليوم (00:00) الذي يغطيه الملخص. */
    val targetDateMillis: Long = 0,
    /** وقت تجهيز الملخص. */
    val preparedAtMillis: Long = 0,
    val taskCount: Int = 0,
    val reminderCount: Int = 0,
    val messageCount: Int = 0,
    /** النص العربي المجهز كاملاً. */
    val summaryText: String = ""
)

@Dao
interface NightSummaryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSummary(summary: NightSummaryEntity): Long

    @Query("SELECT * FROM night_summaries ORDER BY targetDateMillis DESC, id DESC LIMIT 1")
    suspend fun getLatest(): NightSummaryEntity?

    @Query("DELETE FROM night_summaries WHERE targetDateMillis < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long)
}

object NightSummaryTable {
    const val TABLE_NAME = "night_summaries"

    /**
     * جملة إنشاء الجدول كما تولّدها Room تماماً من الكيان أعلاه (ترتيب
     * الأعمدة وأنواعها وNOT NULL وAUTOINCREMENT — بلا DEFAULT، مثل باقي
     * جداول التطبيق). يستخدمها MIGRATION_6_7 حرفياً؛ وأي اختلاف عنها
     * يكشفه اختبار الهجرة (NightMigrationTest) عند فتح قاعدة البيانات.
     */
    const val CREATE_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS `night_summaries` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`targetDateMillis` INTEGER NOT NULL, " +
            "`preparedAtMillis` INTEGER NOT NULL, " +
            "`taskCount` INTEGER NOT NULL, " +
            "`reminderCount` INTEGER NOT NULL, " +
            "`messageCount` INTEGER NOT NULL, " +
            "`summaryText` TEXT NOT NULL)"
}
