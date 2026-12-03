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
import java.util.Calendar

/**
 * وكيل الهاتف v1.0.22 — اختبارات سجل آخر تشغيل (SharedPreferences عبر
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

    private fun todayAt(hour: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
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

    @Test
    fun `v1-0-22 fields round-trip — run kind summary and update`() {
        val store = store()
        store.saveRun(
            NightRunLog(
                lastRunAtMillis = 1_800_000_000_000L,
                runKind = NightRunLog.RUN_KIND_NIGHT_WORKER,
                summaryPreparedAtMillis = 1_800_000_000_000L - 3_600_000L,
                summaryTaskCount = 2,
                summaryReminderCount = 1,
                summaryMessageCount = 5,
                updateChecked = true,
                updateAvailable = true,
                updateLatestVersion = "v1.0.23",
                duplicateCodeCount = 1
            )
        )
        val read = store.getLastRun()
        assertEquals(NightRunLog.RUN_KIND_NIGHT_WORKER, read.runKind)
        assertTrue(read.hasSummary)
        assertEquals(2, read.summaryTaskCount)
        assertEquals(1, read.summaryReminderCount)
        assertEquals(5, read.summaryMessageCount)
        assertTrue(read.updateChecked)
        assertTrue(read.updateAvailable)
        assertEquals("v1.0.23", read.updateLatestVersion)
        assertEquals(1, read.duplicateCodeCount)
    }

    @Test
    fun `v1-0-21 log without the new fields reads with honest defaults`() {
        val store = store()
        // سجل قديم: الحقول الجديدة غائبة من التفضيلات.
        store.saveRun(
            NightRunLog(
                lastRunAtMillis = 1_800_000_000_000L,
                rescheduledCount = 1,
                missedCount = 0,
                skippedCount = 0
            )
        )
        val read = store.getLastRun()
        assertEquals(NightRunLog.RUN_KIND_BOOT, read.runKind)
        assertFalse(read.hasSummary)
        assertFalse(read.updateChecked)
        assertFalse(read.updateAvailable)
        assertNull(read.updateLatestVersion)
        assertEquals(0, read.duplicateCodeCount)
    }

    @Test
    fun `worker run merges N1 counts from the 03-00 check of the same night`() {
        val threeAm = todayAt(3)
        val fourAm = todayAt(4)
        val previous = NightRunLog(
            lastRunAtMillis = threeAm,
            rescheduledCount = 4,
            missedCount = 1,
            skippedCount = 2,
            duplicateCodeCount = 1,
            exactAlarmAvailable = false,
            errorMessage = "خطأ 03:00",
            runKind = NightRunLog.RUN_KIND_NIGHT_03
        )
        val workerLog = NightRunLog(
            lastRunAtMillis = fourAm,
            runKind = NightRunLog.RUN_KIND_NIGHT_WORKER,
            summaryPreparedAtMillis = fourAm,
            summaryTaskCount = 1,
            updateChecked = true,
            updateAvailable = false
        ).mergePreviousNightCounts(previous, fourAm)
        assertEquals(4, workerLog.rescheduledCount)
        assertEquals(1, workerLog.missedCount)
        assertEquals(2, workerLog.skippedCount)
        assertEquals(1, workerLog.duplicateCodeCount)
        assertFalse(workerLog.exactAlarmAvailable)
        assertEquals("خطأ 03:00", workerLog.errorMessage)
        // حقول العمل الليلي نفسه لا تُمس بالدمج.
        assertEquals(1, workerLog.summaryTaskCount)
        assertTrue(workerLog.updateChecked)
        assertEquals(NightRunLog.RUN_KIND_NIGHT_WORKER, workerLog.runKind)
    }

    @Test
    fun `merge does not carry counts from a previous day`() {
        val yesterday = todayAt(3) - 24 * 3_600_000L
        val today = todayAt(4)
        val previous = NightRunLog(
            lastRunAtMillis = yesterday,
            rescheduledCount = 9,
            missedCount = 9,
            runKind = NightRunLog.RUN_KIND_NIGHT_03
        )
        val merged = NightRunLog(
            lastRunAtMillis = today,
            runKind = NightRunLog.RUN_KIND_NIGHT_WORKER
        ).mergePreviousNightCounts(previous, today)
        assertEquals(0, merged.rescheduledCount)
        assertEquals(0, merged.missedCount)
    }

    @Test
    fun `failed update check round-trips and is not merged from the 03-00 run`() {
        val store = store()
        store.saveRun(
            NightRunLog(
                lastRunAtMillis = 1_800_000_000_000L,
                runKind = NightRunLog.RUN_KIND_NIGHT_WORKER,
                updateChecked = false,
                updateAvailable = false,
                updateCheckFailed = true
            )
        )
        val read = store.getLastRun()
        assertFalse(read.updateChecked)
        assertFalse(read.updateAvailable)
        assertTrue(read.updateCheckFailed)

        // تشغيل 03:00 لا يفحص التحديث أبداً — دمجُه لا يمحو فشل العامل.
        val threeAm = todayAt(3)
        val fourAm = todayAt(4)
        val previous = NightRunLog(
            lastRunAtMillis = threeAm,
            rescheduledCount = 1,
            runKind = NightRunLog.RUN_KIND_NIGHT_03
        )
        val merged = NightRunLog(
            lastRunAtMillis = fourAm,
            runKind = NightRunLog.RUN_KIND_NIGHT_WORKER,
            updateChecked = false,
            updateCheckFailed = true
        ).mergePreviousNightCounts(previous, fourAm)
        assertTrue(merged.updateCheckFailed)
        assertFalse(merged.updateChecked)
    }

    @Test
    fun `merge keeps the worker error when the previous run was clean`() {
        val threeAm = todayAt(3)
        val fourAm = todayAt(4)
        val previous = NightRunLog(
            lastRunAtMillis = threeAm,
            rescheduledCount = 1,
            runKind = NightRunLog.RUN_KIND_NIGHT_03
        )
        val merged = NightRunLog(
            lastRunAtMillis = fourAm,
            runKind = NightRunLog.RUN_KIND_NIGHT_WORKER,
            errorMessage = "خطأ N2"
        ).mergePreviousNightCounts(previous, fourAm)
        assertEquals(1, merged.rescheduledCount)
        assertEquals("خطأ N2", merged.errorMessage)
    }
}
