package com.example.night

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * وكيل الهاتف v1.0.21 — الدفعة 1 (N1): سجل آخر تشغيل لإعادة الجدولة بعد الإقلاع.
 *
 * بلا ترقية لقاعدة البيانات (DB تبقى v6): يُحفظ التشغيل الأخير فقط في
 * SharedPreferences خاصة بالتطبيق، على نمط MemoryAndHabitPreferences نفسه
 * (ملف خاص MODE_PRIVATE + StateFlow + مستمع تغييرات، وكتابة commit()
 * المتزامنة ليكون السجل ثابتاً قبل انتهاء المستقبِل).
 *
 * السجل يجيب عن سؤال واحد بصدق: هل أعاد التطبيق جدولة التذكيرات بعد آخر
 * إقلاع، وكم أعاد وكم فات؟ وإن لم يعمل بعد يظهر «لم يعمل بعد» بدل رقم كاذب.
 */
data class NightRunLog(
    val lastRunAtMillis: Long = 0L,
    val rescheduledCount: Int = 0,
    val missedCount: Int = 0,
    val skippedCount: Int = 0,
    val exactAlarmAvailable: Boolean = true,
    val errorMessage: String? = null
) {
    /** لم يسجل أي تشغيل بعد (لا سجل إطلاقاً، لا صفراً كاذباً). */
    val hasRun: Boolean
        get() = lastRunAtMillis > 0L

    /** هل انتهى التشغيل بخطأ (كلي أو جزئي)؟ */
    val hasError: Boolean
        get() = errorMessage != null
}

class NightRunLogStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _lastRun = MutableStateFlow(readFromPrefs())
    val lastRunFlow: StateFlow<NightRunLog> = _lastRun.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _lastRun.value = readFromPrefs()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun getLastRun(): NightRunLog = readFromPrefs()

    /** يحفظ تشغيلاً واحداً (الأخير فقط) — الكتابة متزامنة commit(). */
    fun saveRun(log: NightRunLog) {
        prefs.edit()
            .putLong(KEY_LAST_RUN_AT, log.lastRunAtMillis)
            .putInt(KEY_RESCHEDULED_COUNT, log.rescheduledCount)
            .putInt(KEY_MISSED_COUNT, log.missedCount)
            .putInt(KEY_SKIPPED_COUNT, log.skippedCount)
            .putBoolean(KEY_EXACT_ALARM_AVAILABLE, log.exactAlarmAvailable)
            .putString(KEY_ERROR_MESSAGE, log.errorMessage)
            .commit()
        _lastRun.value = log
    }

    private fun readFromPrefs(): NightRunLog {
        return NightRunLog(
            lastRunAtMillis = prefs.getLong(KEY_LAST_RUN_AT, 0L),
            rescheduledCount = prefs.getInt(KEY_RESCHEDULED_COUNT, 0),
            missedCount = prefs.getInt(KEY_MISSED_COUNT, 0),
            skippedCount = prefs.getInt(KEY_SKIPPED_COUNT, 0),
            exactAlarmAvailable = prefs.getBoolean(KEY_EXACT_ALARM_AVAILABLE, true),
            errorMessage = prefs.getString(KEY_ERROR_MESSAGE, null)
        )
    }

    companion object {
        const val PREFS_NAME = "wakeel_night_run_log"
        const val KEY_LAST_RUN_AT = "night_last_run_at"
        const val KEY_RESCHEDULED_COUNT = "night_rescheduled_count"
        const val KEY_MISSED_COUNT = "night_missed_count"
        const val KEY_SKIPPED_COUNT = "night_skipped_count"
        const val KEY_EXACT_ALARM_AVAILABLE = "night_exact_alarm_available"
        const val KEY_ERROR_MESSAGE = "night_error_message"
    }
}
