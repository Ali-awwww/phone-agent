package com.example.executor

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 1.1.5: منطق نقي لعرض المهام المجدولة (تذكير/منبه/مهمة بوقت):
 * حالة صريحة، تشغيل تالٍ واضح (اليوم/غدًا/تاريخ + ساعة + بقي كم)،
 * وقرار الاستئناف بعد إيقاف مؤقت. بلا أندرويد — قابل للاختبار.
 *
 * حدود مصرّحة: التكرار (recurrencePattern) عمود قديم لا يُضبط من أي
 * مسار إنشاء اليوم، فلا يُعرض «يتكرر» كذبًا؛ كل مهمة تشغيل واحد.
 * الشبكة/الحصة لا تمس التذكير المحلي (منبه نظام) — التأجيل المعلَن
 * يخص فوات الوقت (هاتف مغلق/إذن إشعارات) لا الشبكة.
 */
object ScheduledTaskPolicy {

    enum class State { UPCOMING, PAUSED, MISSED, COMPLETED, NO_TIME }

    fun stateOf(
        dueAtMillis: Long?,
        isCompleted: Boolean,
        isPaused: Boolean,
        isMissed: Boolean,
        nowMillis: Long
    ): State = when {
        isCompleted -> State.COMPLETED
        isPaused -> State.PAUSED
        dueAtMillis == null -> State.NO_TIME
        isMissed || dueAtMillis < nowMillis -> State.MISSED
        else -> State.UPCOMING
    }

    fun stateLabelAr(state: State): String = when (state) {
        State.UPCOMING -> "قادم"
        State.PAUSED -> "موقوف مؤقتًا — لن يعمل حتى تستأنفه"
        State.MISSED -> "فات وقته — عُرض/سيُعرض متأخرًا عند فتح التطبيق"
        State.COMPLETED -> "مكتمل"
        State.NO_TIME -> "بلا وقت مجدول"
    }

    /** «التشغيل التالي: غدًا 08:00 ص (بعد 3 س 20 د)» أو سبب غيابه. */
    fun nextRunLabelAr(
        dueAtMillis: Long?,
        isCompleted: Boolean,
        isPaused: Boolean,
        isMissed: Boolean,
        nowMillis: Long
    ): String {
        val state = stateOf(dueAtMillis, isCompleted, isPaused, isMissed, nowMillis)
        if (state != State.UPCOMING || dueAtMillis == null) return stateLabelAr(state)
        return "التشغيل التالي: ${dayLabelAr(dueAtMillis, nowMillis)} " +
            "${timeLabelAr(dueAtMillis)} (${remainingLabelAr(dueAtMillis - nowMillis)})"
    }

    fun dayLabelAr(dueAtMillis: Long, nowMillis: Long): String {
        val due = Calendar.getInstance().apply { timeInMillis = dueAtMillis }
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dueDay = due.get(Calendar.YEAR) * 1000 + due.get(Calendar.DAY_OF_YEAR)
        val nowDay = now.get(Calendar.YEAR) * 1000 + now.get(Calendar.DAY_OF_YEAR)
        return when (dueDay - nowDay) {
            0 -> "اليوم"
            1 -> "غدًا"
            else -> SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(dueAtMillis))
        }
    }

    fun timeLabelAr(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val period = if (cal.get(Calendar.HOUR_OF_DAY) < 12) "ص" else "م"
        val time = SimpleDateFormat("hh:mm", Locale.US).format(Date(millis))
        return "‏$time‏ $period"
    }

    fun remainingLabelAr(deltaMillis: Long): String {
        if (deltaMillis <= 0) return "الآن"
        val minutes = deltaMillis / 60_000L
        return when {
            minutes < 1 -> "بعد أقل من دقيقة"
            minutes < 60 -> "بعد $minutes د"
            minutes < 24 * 60 -> {
                val h = minutes / 60
                val m = minutes % 60
                if (m == 0L) "بعد $h س" else "بعد $h س $m د"
            }
            else -> "بعد ${minutes / (24 * 60)} يوم"
        }
    }

    enum class ResumeDecision { RESCHEDULE, DEFERRED_MISSED, NO_TIME }

    /** استئناف موقوف: مستقبلي يُعاد جدولته، فائت يُعلَن متأخرًا لا يصمت. */
    fun resumeDecision(dueAtMillis: Long?, nowMillis: Long): ResumeDecision = when {
        dueAtMillis == null -> ResumeDecision.NO_TIME
        dueAtMillis < nowMillis -> ResumeDecision.DEFERRED_MISSED
        else -> ResumeDecision.RESCHEDULE
    }
}
