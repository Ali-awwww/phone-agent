package com.example.night

import com.example.data.local.NightSummaryTable
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * وكيل الهاتف v1.0.22 — حارس نصي نقي لجملة إنشاء جدول الملخصات
 * (kotlinc + JUnit، بلا Robolectric): جملة CREATE TABLE التي تنفذها
 * MIGRATION_6_7 يجب أن تطابق تماماً ما تولّده Room من الكيان
 * (ترتيب الأعمدة وأنواعها وNOT NULL وAUTOINCREMENT — بلا DEFAULT،
 * مثل باقي جداول التطبيق). أي انحراف هنا يعني فشل فتح قاعدة البيانات
 * على هاتف علي بعد الترقية.
 */
class NightSummaryTableTest {

    @Test
    fun `create table sql matches the exact schema Room generates`() {
        val expected = "CREATE TABLE IF NOT EXISTS `night_summaries` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`targetDateMillis` INTEGER NOT NULL, " +
            "`preparedAtMillis` INTEGER NOT NULL, " +
            "`taskCount` INTEGER NOT NULL, " +
            "`reminderCount` INTEGER NOT NULL, " +
            "`messageCount` INTEGER NOT NULL, " +
            "`summaryText` TEXT NOT NULL)"
        assertEquals(expected, NightSummaryTable.CREATE_TABLE_SQL)
    }
}
