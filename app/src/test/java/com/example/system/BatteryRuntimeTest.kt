package com.example.system

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.ModelUsageDaily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * بطارية بلا مفاجآت (1.1.20): مدد اليوم ونصيحة العمل
 * الطويل وحارس خمول خدمة التنفيذ ومخزن المدد.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class BatteryRuntimeTest {

    private val now = System.currentTimeMillis()
    private val dayStart = ModelUsageDaily.dayStartMs(now)

    @Test
    fun todayPortionClipsAtMidnightAndRejectsReversed() {
        // فترة بدأت قبل منتصف الليل: نصيب اليوم من منتصفه فقط.
        assertEquals(
            30 * 60_000L,
            BatteryRuntimePolicy.todayPortionMs(
                dayStart - 60 * 60_000L, dayStart + 30 * 60_000L, now
            )
        )
        assertEquals(
            10 * 60_000L,
            BatteryRuntimePolicy.todayPortionMs(
                dayStart + 5 * 60_000L, dayStart + 15 * 60_000L, now
            )
        )
        assertEquals(
            0L,
            BatteryRuntimePolicy.todayPortionMs(now, now - 1_000L, now)
        )
    }

    @Test
    fun adviceOnlyForLongRunningSources() {
        val quiet = BatterySnapshot(null, null, 0L, 0L, now)
        assertTrue(quiet.nothingRunning)
        assertNull(quiet.adviceAr)

        val shortWake = BatterySnapshot(
            null, now - 10 * 60_000L, 0L, 10 * 60_000L, now
        )
        assertNull(shortWake.adviceAr)

        val longWake = BatterySnapshot(
            null,
            now - BatteryRuntimePolicy.WAKE_LONG_MS,
            0L,
            BatteryRuntimePolicy.WAKE_LONG_MS,
            now
        )
        assertTrue(longWake.adviceAr!!.contains("إشعاره الدائم"))

        val longTask = BatterySnapshot(
            now - BatteryRuntimePolicy.TASK_LONG_MS,
            null,
            BatteryRuntimePolicy.TASK_LONG_MS,
            0L,
            now
        )
        assertTrue(longTask.adviceAr!!.contains("أوقفه من إشعاره"))
    }

    @Test
    fun idleTaskServiceStopsOnlyAfterThirtySilentMinutes() {
        assertFalse(
            BatteryRuntimePolicy.shouldStopIdleTaskService(0L, now)
        )
        assertFalse(
            BatteryRuntimePolicy.shouldStopIdleTaskService(
                now - BatteryRuntimePolicy.TASK_IDLE_STOP_MS + 1, now
            )
        )
        assertTrue(
            BatteryRuntimePolicy.shouldStopIdleTaskService(
                now - BatteryRuntimePolicy.TASK_IDLE_STOP_MS, now
            )
        )
    }

    @Test
    fun durationFormattingIsHonest() {
        assertEquals(
            "أقل من دقيقة",
            BatteryRuntimePolicy.formatDurationAr(30_000L)
        )
        assertEquals(
            "45 دقيقة",
            BatteryRuntimePolicy.formatDurationAr(45 * 60_000L)
        )
        assertEquals(
            "2 ساعة",
            BatteryRuntimePolicy.formatDurationAr(2 * 3_600_000L)
        )
        assertEquals(
            "1 ساعة و20 دقيقة",
            BatteryRuntimePolicy.formatDurationAr(
                3_600_000L + 20 * 60_000L
            )
        )
    }

    @Test
    fun storeAccumulatesTodayAndResetsNextDay() {
        val context = ApplicationProvider
            .getApplicationContext<Context>()
        context.getSharedPreferences(
            BatteryRuntimeStore.PREFS_NAME, Context.MODE_PRIVATE
        ).edit().clear().commit()
        val store = BatteryRuntimeStore(context)

        store.recordCompleted(
            BatterySource.TASK_SERVICE,
            dayStart + 60_000L, dayStart + 11 * 60_000L, now
        )
        store.recordCompleted(
            BatterySource.WAKE_LISTENING,
            dayStart, dayStart + 20 * 60_000L, now
        )
        store.recordCompleted(
            BatterySource.TASK_SERVICE,
            dayStart + 20 * 60_000L, dayStart + 25 * 60_000L, now
        )
        assertEquals(
            15 * 60_000L,
            store.todayCompletedMs(BatterySource.TASK_SERVICE, now)
        )
        assertEquals(
            20 * 60_000L,
            store.todayCompletedMs(BatterySource.WAKE_LISTENING, now)
        )
        // يوم جديد: المجموع القديم لا يُعرض كأنه اليوم.
        val tomorrow = dayStart + 25 * 3_600_000L
        assertEquals(
            0L,
            store.todayCompletedMs(BatterySource.TASK_SERVICE, tomorrow)
        )
    }
}
