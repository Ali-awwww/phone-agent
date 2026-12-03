package com.example.night

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * وكيل الهاتف v1.0.22 — اختبارات تواريخ الليل النقية (قرارات جدولة
 * فحص 03:00 والعمل 04:00 و«اليوم نفسه») — بلا أندرويد، kotlinc + JUnit.
 */
class NightDatesTest {

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `next 03-00 is today when now is before 03-00`() {
        val now = at(2027, Calendar.JANUARY, 15, 1, 30)
        val next = NightDates.nextAtHourMillis(now, 3)
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(15, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(3, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
        assertTrue(next > now)
    }

    @Test
    fun `next 03-00 is tomorrow when now is after 03-00`() {
        val now = at(2027, Calendar.JANUARY, 15, 4, 0)
        val next = NightDates.nextAtHourMillis(now, 3)
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(16, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(3, cal.get(Calendar.HOUR_OF_DAY))
        assertTrue(next > now)
        assertTrue(next - now < 24 * 3_600_000L)
    }

    @Test
    fun `next 03-00 is tomorrow when now is exactly 03-00`() {
        // الساعة نفسها ليست «قادمة» — الموعد التالي غداً، لا إطلاق فوري مكرر.
        val now = at(2027, Calendar.JANUARY, 15, 3, 0)
        val next = NightDates.nextAtHourMillis(now, 3)
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(16, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(3, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun `next 04-00 rolls over midnight correctly`() {
        val now = at(2027, Calendar.JANUARY, 15, 23, 30)
        val next = NightDates.nextAtHourMillis(now, 4)
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(16, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(4, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun `startOfDay is midnight of the same day`() {
        val now = at(2027, Calendar.JANUARY, 15, 14, 45)
        val start = NightDates.startOfDayMillis(now)
        val cal = Calendar.getInstance().apply { timeInMillis = start }
        assertEquals(15, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, cal.get(Calendar.MINUTE))
        assertEquals(0, cal.get(Calendar.SECOND))
        assertEquals(0, cal.get(Calendar.MILLISECOND))
    }

    @Test
    fun `isSameLocalDay distinguishes today from yesterday`() {
        val morning = at(2027, Calendar.JANUARY, 15, 8, 0)
        val night = at(2027, Calendar.JANUARY, 15, 23, 59)
        val nextMorning = at(2027, Calendar.JANUARY, 16, 0, 1)
        assertTrue(NightDates.isSameLocalDay(morning, night))
        assertFalse(NightDates.isSameLocalDay(morning, nextMorning))
        assertFalse(NightDates.isSameLocalDay(night, nextMorning))
    }

    @Test
    fun `scheduler constants are the single fixed names and hours`() {
        assertEquals("wakeel_night_work", NightScheduler.WORK_NAME)
        assertEquals(3, NightScheduler.NIGHT_CHECK_HOUR)
        assertEquals(4, NightScheduler.NIGHT_WORK_HOUR)
        assertEquals(90300, NightScheduler.NIGHT_ALARM_REQUEST_CODE)
        assertEquals(
            "com.example.night.ACTION_NIGHT_03_CHECK",
            NightScheduler.ACTION_NIGHT_03_CHECK
        )
    }
}
