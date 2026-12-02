package com.example.night

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * وكيل الهاتف v1.0.21 — اختبارات سجل آخر تشغيل (SharedPreferences عبر
 * Robolectric، على نمط RemindersAndRebootTest الموجود).
 *
 * ملاحظة: كل اختبار يستخدم ملف التفضيلات المشترك نفسه
 * ("wakeel_night_run_log")؛ لذا يبدأ كل اختبار بحفظ قيمة معروفة قبل
 * التأكد، ولا يعتمد على حالة سابقة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NightRunLogStoreTest {

    private fun store(): NightRunLogStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return NightRunLogStore(context)
    }

    @Test
    fun `saved run round-trips all fields`() {
        val store = store()
        val log = NightRunLog(
            lastRunAtMillis = 1_800_000_000_000L,
            rescheduledCount = 3,
            missedCount = 1,
            skippedCount = 2,
            exactAlarmAvailable = false,
            errorMessage = "خطأ تجريبي"
        )
        store.saveRun(log)

        val read = store.getLastRun()
        assertEquals(1_800_000_000_000L, read.lastRunAtMillis)
        assertEquals(3, read.rescheduledCount)
        assertEquals(1, read.missedCount)
        assertEquals(2, read.skippedCount)
        assertFalse(read.exactAlarmAvailable)
        assertEquals("خطأ تجريبي", read.errorMessage)
        assertTrue(read.hasRun)
        assertTrue(read.hasError)
    }

    @Test
    fun `flow reflects the latest saved run`() {
        val store = store()
        store.saveRun(
            NightRunLog(
                lastRunAtMillis = 1_800_000_000_000L,
                rescheduledCount = 2,
                missedCount = 0,
                skippedCount = 0,
                exactAlarmAvailable = true,
                errorMessage = null
            )
        )
        val current = store.lastRunFlow.value
        assertEquals(2, current.rescheduledCount)
        assertTrue(current.hasRun)
        assertFalse(current.hasError)
        assertNull(current.errorMessage)
    }

    @Test
    fun `a later run overwrites the previous one — only the last run is kept`() {
        val store = store()
        store.saveRun(
            NightRunLog(lastRunAtMillis = 1_000L, rescheduledCount = 5, missedCount = 5)
        )
        store.saveRun(
            NightRunLog(lastRunAtMillis = 2_000L, rescheduledCount = 1, missedCount = 0)
        )
        val read = store.getLastRun()
        assertEquals(2_000L, read.lastRunAtMillis)
        assertEquals(1, read.rescheduledCount)
        assertEquals(0, read.missedCount)
    }

    @Test
    fun `a clean successful run has no error and exact alarm true by default`() {
        val store = store()
        store.saveRun(
            NightRunLog(lastRunAtMillis = 1_800_000_000_000L, rescheduledCount = 0, missedCount = 0)
        )
        val read = store.getLastRun()
        assertTrue(read.exactAlarmAvailable)
        assertNull(read.errorMessage)
        assertFalse(read.hasError)
    }
}
