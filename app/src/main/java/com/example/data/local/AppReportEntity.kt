package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * تقرير كل تطبيق — البند 159، v1.0.29 (Q4b).
 *
 * صف واحد لكل (حزمة، إصدار): التقرير كله عمود JSON واحد (`reportJson`
 * — انظر AppReport)؛ لا لقطات شاشة تُخزَّن أبداً. عند تغيّر إصدار
 * التطبيق يُبنى صف جديد كسولاً عند أول دخول، ويُحتفظ بالقديم
 * احتياطاً (يُعلَّم قديماً لا يُحذف).
 *
 * جدول جديد في DB v8 (MIGRATION_7_8) — إضافة جدول فقط، بلا أي تغيير
 * في الجداول التسعة القائمة وبلا مساس ببياناتها.
 */
@Entity(
    tableName = "app_reports",
    primaryKeys = ["packageName", "versionCode"]
)
data class AppReportEntity(
    val packageName: String,
    val versionCode: Long,
    val versionName: String = "",
    /** التقرير كاملاً (AppReport JSON) — شاشات + عناصر + انتقالات. */
    val reportJson: String = "",
    val builtAtMs: Long = 0,
    /** قديم (تغيّر الإصدار أو رُصد تناقض بنيوي) — يُعاد بناؤه. */
    val isStale: Boolean = false,
    /** بُني جزئياً (بلغ سقف الشاشات/الوقت أثناء الزحف). */
    val partial: Boolean = false
)

@Dao
interface AppReportDao {
    @Query("SELECT * FROM app_reports WHERE packageName = :packageName AND versionCode = :versionCode LIMIT 1")
    suspend fun getReport(packageName: String, versionCode: Long): AppReportEntity?

    @Query("SELECT * FROM app_reports WHERE packageName = :packageName ORDER BY versionCode DESC LIMIT 1")
    suspend fun getLatestForPackage(packageName: String): AppReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(report: AppReportEntity)

    @Query("UPDATE app_reports SET isStale = 1 WHERE packageName = :packageName")
    suspend fun markStale(packageName: String)

    @Query("DELETE FROM app_reports WHERE packageName = :packageName AND versionCode = :versionCode")
    suspend fun deleteReport(packageName: String, versionCode: Long)
}

object AppReportTable {
    const val TABLE_NAME = "app_reports"

    /**
     * جملة إنشاء الجدول كما تولّدها Room تماماً من الكيان أعلاه (ترتيب
     * الأعمدة وأنواعها وNOT NULL والمفتاح المركّب — بلا DEFAULT، مثل
     * باقي جداول التطبيق). يستخدمها MIGRATION_7_8 حرفياً؛ وأي اختلاف
     * عنها يكشفه اختبار الهجرة عند فتح قاعدة البيانات.
     */
    const val CREATE_TABLE_SQL =
        "CREATE TABLE IF NOT EXISTS `app_reports` (" +
            "`packageName` TEXT NOT NULL, " +
            "`versionCode` INTEGER NOT NULL, " +
            "`versionName` TEXT NOT NULL, " +
            "`reportJson` TEXT NOT NULL, " +
            "`builtAtMs` INTEGER NOT NULL, " +
            "`isStale` INTEGER NOT NULL, " +
            "`partial` INTEGER NOT NULL, " +
            "PRIMARY KEY(`packageName`, `versionCode`)" +
            ")"
}
