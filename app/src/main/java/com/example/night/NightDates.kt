package com.example.night

import java.util.Calendar

/**
 * وكيل الهاتف v1.0.22 — الدفعة 2 (الوكيل الليلي): أدوات تواريخ نقية
 * (بلا أي استيراد أندرويد) تشترك فيها قرارات الليل: بداية اليوم، والمقارنة
 * «اليوم نفسه»، وحساب موعد قادم في ساعة ثابتة.
 *
 * كلها تعمل بتوقيت الجهاز المحلي (المنطقة الزمنية الافتراضية) — وهو
 * التوقيت الذي يرى به علي ساعته وتذكيراته — لا UTC.
 */
object NightDates {

    /** بداية اليوم (00:00:00.000) الذي يقع فيه [millis]. */
    fun startOfDayMillis(millis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /** هل يقع الوقتان في اليوم المحلي نفسه؟ */
    fun isSameLocalDay(aMillis: Long, bMillis: Long): Boolean {
        val a = Calendar.getInstance().apply { timeInMillis = aMillis }
        val b = Calendar.getInstance().apply { timeInMillis = bMillis }
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * الموعد القادم في الساعة [hour] (دقيقة 0): اليوم إن كانت الساعة لم
     * تمرّ بعد، وإلا الغد. تُستخدم لحساب موعد فحص 03:00 وموعد بدء
     * العمل الليلي 04:00. (إضافة يوم عبر Calendar تحترم التوقيت الصيفي،
     * بخلاف جمع 24 ساعة يدوياً.)
     */
    fun nextAtHourMillis(nowMillis: Long, hour: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }
}
