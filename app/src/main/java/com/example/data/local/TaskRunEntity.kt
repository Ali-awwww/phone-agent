package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * وكيل الهاتف 1.0.57 — رأس تشغيل مهمة واحدة (خطة واحدة):
 * الأمر الأصلي ووقت البدء، مربوطًا بمعرّف التشغيل نفسه الذي
 * تُختم به خطواته في `action_logs.taskId` منذ 1.0.56.
 *
 * جدول منفصل لا صف في action_logs: صف رأس هناك كان سيُحسب
 * خطوة في متوسط الخطوات وحالة في إحصاءات الاستهلاك — تلوث
 * قياس. المهام المنفذة قبل 1.0.57 لها خطوات مربوطة بلا رأس،
 * فتظهر في «المهام» بأمر غير مسجل بصدق.
 */
@Entity(tableName = "task_runs")
data class TaskRunEntity(
    @PrimaryKey val taskId: String,
    val commandAr: String,
    val startedAtMs: Long
)

@Dao
interface TaskRunDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRun(run: TaskRunEntity)

    @Query("SELECT * FROM task_runs ORDER BY startedAtMs DESC")
    fun observeAllRuns(): Flow<List<TaskRunEntity>>

    @Query("DELETE FROM task_runs")
    suspend fun clearAllRuns()

    // 1.0.60: احتفاظ بالبيانات — حذف رؤوس المهام الأقدم من
    // الحد فقط، ويعيد عدد ما حُذف فعلًا.
    @Query("DELETE FROM task_runs WHERE startedAtMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int
}

object TaskRunTable {
    const val CREATE_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS `task_runs` (" +
            "`taskId` TEXT NOT NULL, " +
            "`commandAr` TEXT NOT NULL, " +
            "`startedAtMs` INTEGER NOT NULL, " +
            "PRIMARY KEY(`taskId`))"
}
