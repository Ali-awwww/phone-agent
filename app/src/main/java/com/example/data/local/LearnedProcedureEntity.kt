package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * إجراء متعلَّم (تعلّم بالتقليد) — v1.0.29 (teach).
 *
 * صف واحد لكل إجراء مسمّى: الخطوات كلها عمود JSON واحد
 * (`stepsJson` — انظر LearnedProcedure)؛ لا إحداثيات تُخزَّن
 * أبداً، ولا نص حساس (المُسجِّل يتوقف على الشاشات الحساسة).
 *
 * جدول جديد في DB v9 (MIGRATION_8_9) — إضافة جدول فقط، بلا أي
 * تغيير في الجداول العشرة القائمة وبلا مساس ببياناتها.
 */
@Entity(
    tableName = "learned_procedures",
    indices = [Index(value = ["name"], unique = true)]
)
data class LearnedProcedureEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    /** اسم يختاره علي («تقرير الأخطاء» مثلاً) — فريد. */
    val name: String,
    /** LearnedProcedure كاملاً (JSON) — خطوات + إصدارات + حالة. */
    val stepsJson: String = "",
    val createdAtMs: Long = 0,
    /** ACTIVE أو STALE (تغيّرت الواجهة فلم تُحلّ خطوة). */
    val status: String = "ACTIVE"
)

@Dao
interface LearnedProcedureDao {
    @Query("SELECT * FROM learned_procedures ORDER BY createdAtMs ASC")
    suspend fun getAll(): List<LearnedProcedureEntity>

    @Query("SELECT * FROM learned_procedures WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): LearnedProcedureEntity?

    @Query("SELECT * FROM learned_procedures WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): LearnedProcedureEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(procedure: LearnedProcedureEntity): Long

    @Query("UPDATE learned_procedures SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("DELETE FROM learned_procedures WHERE id = :id")
    suspend fun deleteById(id: Long)
}

object LearnedProcedureTable {
    const val TABLE_NAME = "learned_procedures"

    /**
     * جملة إنشاء الجدول كما تولّدها Room تماماً من الكيان أعلاه
     * (ترتيب الأعمدة وأنواعها وNOT NULL — بلا DEFAULT، مثل باقي
     * جداول التطبيق). يستخدمها MIGRATION_8_9 حرفياً.
     */
    const val CREATE_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS `learned_procedures` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`name` TEXT NOT NULL, " +
            "`stepsJson` TEXT NOT NULL, " +
            "`createdAtMs` INTEGER NOT NULL, " +
            "`status` TEXT NOT NULL" +
            ")"

    /**
     * فهرس فريد على الاسم كما تولّده Room تماماً من
     * `indices = [Index(value = ["name"], unique = true)]` —
     * يمنع صفين بالاسم نفسه على مستوى قاعدة البيانات (جولة
     * الإصلاح v1.0.29: REVIEW §A بند 3 — بلا الفهرس كان حفظ
     * الاسم نفسه مرتين يصنع زرين مكررين في «أزراري»، لأن
     * `upsert(REPLACE)` يستبدل على المفتاح الأساسي المولَّد
     * تلقائياً لا على الاسم). يستدعيه MIGRATION_8_9 بعد إنشاء
     * الجدول. قاعدة البيانات v9 لم تُشحن بعد، فلا توجد بيانات
     * قائمة يمكن أن يتعارض معها الفهرس.
     */
    const val CREATE_NAME_INDEX_SQL =
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_learned_procedures_name` " +
            "ON `learned_procedures` (`name`)"
}
