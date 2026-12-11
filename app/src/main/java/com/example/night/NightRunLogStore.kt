package com.example.night

import androidx.core.content.edit

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * وكيل الهاتف v1.0.22 — الدفعة 2 (الوكيل الليلي): سجل آخر تشغيل ليلي.
 *
 * بلا ترقية لقاعدة البيانات لهذا السجل نفسه (يبقى SharedPreferences خاصة
 * بالتطبيق، على نمط MemoryAndHabitPreferences نفسه: ملف خاص MODE_PRIVATE
 * + StateFlow + مستمع تغييرات، وكتابة commit() المتزامنة ليكون السجل
 * ثابتاً قبل انتهاء المستقبِل). الحقول الجديدة في v1.0.22 لها قيم
 * افتراضية، فسجل v1.0.21 المحفوظ على هاتف علي يُقرأ سليماً دون هجرة.
 *
 * السجل يجيب عن سؤال واحد بصدق كل صباح: هل عمل الوكيل الليلة، وماذا فعل
 * في كل مهمة (N1 إعادة الجدولة، N2 ملخص الغد، N3 فحص التحديث)؟ وإن لم
 * يعمل يظهر «لم يعمل الليلة» بدل رقم كاذب.
 *
 * دمج الليلة الواحدة: العمل الليلي (04:00) يأتي بعد فحص 03:00 بساعة،
 * فيحمل سجله عدّادات N1 من تشغيل 03:00 نفسه إن كان في اليوم نفسه
 * ([NightRunLog.mergePreviousNightCounts]) — ليرى علي نتيجة الليلة
 * كاملة في صف واحد، لا آخر تشغيل فقط.
 */
data class NightRunLog(
    val lastRunAtMillis: Long = 0L,
    val rescheduledCount: Int = 0,
    val missedCount: Int = 0,
    val skippedCount: Int = 0,
    val exactAlarmAvailable: Boolean = true,
    val errorMessage: String? = null,
    /** نوع آخر تشغيل: "boot" (إقلاع) أو "night_03" (فحص 03:00) أو "night_worker" (عمل ليلي). */
    val runKind: String = RUN_KIND_BOOT,
    /** وقت تجهيز ملخص الغد (N2)؛ 0 إن لم يُجهَّز في هذا التشغيل. */
    val summaryPreparedAtMillis: Long = 0L,
    val summaryTaskCount: Int = 0,
    val summaryReminderCount: Int = 0,
    val summaryMessageCount: Int = 0,
    /** هل حاول فحص التحديث (N3) فعلاً هذه الليلة؟ false إن لم تكن هناك شبكة. */
    val updateChecked: Boolean = false,
    val updateAvailable: Boolean = false,
    val updateLatestVersion: String? = null,
    /**
     * هل حاول فحص التحديث وفشل (شبكة موجودة لكن الجلب أو التحليل
     * فشل)؟ حالة ثالثة متميزة عن «فُحص ولا يوجد تحديث» وعن «بلا
     * شبكة» — إصلاح F2 في جولة إصلاح v1.0.22. لا يُدمج من تشغيل
     * 03:00 (فهو لا يفحص التحديث أبداً): قيمة العامل الليلي تبقى.
     */
    val updateCheckFailed: Boolean = false,
    /** كم مهمة أُسقطت لرمز طلب مكرر في هذا التشغيل (F1). */
    val duplicateCodeCount: Int = 0
) {
    /** لم يسجل أي تشغيل بعد (لا سجل إطلاقاً، لا صفراً كاذباً). */
    val hasRun: Boolean
        get() = lastRunAtMillis > 0L

    /** هل انتهى التشغيل بخطأ (كلي أو جزئي)؟ */
    val hasError: Boolean
        get() = errorMessage != null

    /** هل جُهّز ملخص الغد (N2) في هذا التشغيل؟ */
    val hasSummary: Boolean
        get() = summaryPreparedAtMillis > 0L

    /**
     * يحمل عدّادات N1 (وخطأها) من تشغيل سابق في الليلة نفسها — يستدعيه
     * العمل الليلي بعد فحص 03:00، ليعرض الصف نتيجة الليلة كاملة.
     * إن كان التشغيل السابق في يوم آخر (أو لا يوجد) لا يتغير شيء.
     */
    fun mergePreviousNightCounts(previous: NightRunLog, nowMillis: Long): NightRunLog {
        if (!previous.hasRun) return this
        if (!NightDates.isSameLocalDay(previous.lastRunAtMillis, nowMillis)) return this
        return copy(
            rescheduledCount = previous.rescheduledCount,
            missedCount = previous.missedCount,
            skippedCount = previous.skippedCount,
            duplicateCodeCount = previous.duplicateCodeCount,
            exactAlarmAvailable = previous.exactAlarmAvailable,
            errorMessage = previous.errorMessage ?: errorMessage
            // updateChecked/updateAvailable/updateLatestVersion/
            // updateCheckFailed لا تُدمج: تشغيل 03:00 لا يفحص التحديث
            // أبداً، فقيم العامل الليلي (هذا التشغيل) تبقى.
        )
    }

    companion object {
        const val RUN_KIND_BOOT = "boot"
        const val RUN_KIND_NIGHT_03 = "night_03"
        const val RUN_KIND_NIGHT_WORKER = "night_worker"
    }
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
        prefs.edit {
            putLong(KEY_LAST_RUN_AT, log.lastRunAtMillis)
            putInt(KEY_RESCHEDULED_COUNT, log.rescheduledCount)
            putInt(KEY_MISSED_COUNT, log.missedCount)
            putInt(KEY_SKIPPED_COUNT, log.skippedCount)
            putBoolean(KEY_EXACT_ALARM_AVAILABLE, log.exactAlarmAvailable)
            putString(KEY_ERROR_MESSAGE, log.errorMessage)
            putString(KEY_RUN_KIND, log.runKind)
            putLong(KEY_SUMMARY_PREPARED_AT, log.summaryPreparedAtMillis)
            putInt(KEY_SUMMARY_TASK_COUNT, log.summaryTaskCount)
            putInt(KEY_SUMMARY_REMINDER_COUNT, log.summaryReminderCount)
            putInt(KEY_SUMMARY_MESSAGE_COUNT, log.summaryMessageCount)
            putBoolean(KEY_UPDATE_CHECKED, log.updateChecked)
            putBoolean(KEY_UPDATE_AVAILABLE, log.updateAvailable)
            putString(KEY_UPDATE_LATEST_VERSION, log.updateLatestVersion)
            putBoolean(KEY_UPDATE_CHECK_FAILED, log.updateCheckFailed)
            putInt(KEY_DUPLICATE_CODE_COUNT, log.duplicateCodeCount)
        }
        _lastRun.value = log
    }

    private fun readFromPrefs(): NightRunLog {
        return NightRunLog(
            lastRunAtMillis = prefs.getLong(KEY_LAST_RUN_AT, 0L),
            rescheduledCount = prefs.getInt(KEY_RESCHEDULED_COUNT, 0),
            missedCount = prefs.getInt(KEY_MISSED_COUNT, 0),
            skippedCount = prefs.getInt(KEY_SKIPPED_COUNT, 0),
            exactAlarmAvailable = prefs.getBoolean(KEY_EXACT_ALARM_AVAILABLE, true),
            errorMessage = prefs.getString(KEY_ERROR_MESSAGE, null),
            runKind = prefs.getString(KEY_RUN_KIND, NightRunLog.RUN_KIND_BOOT)
                ?: NightRunLog.RUN_KIND_BOOT,
            summaryPreparedAtMillis = prefs.getLong(KEY_SUMMARY_PREPARED_AT, 0L),
            summaryTaskCount = prefs.getInt(KEY_SUMMARY_TASK_COUNT, 0),
            summaryReminderCount = prefs.getInt(KEY_SUMMARY_REMINDER_COUNT, 0),
            summaryMessageCount = prefs.getInt(KEY_SUMMARY_MESSAGE_COUNT, 0),
            updateChecked = prefs.getBoolean(KEY_UPDATE_CHECKED, false),
            updateAvailable = prefs.getBoolean(KEY_UPDATE_AVAILABLE, false),
            updateLatestVersion = prefs.getString(KEY_UPDATE_LATEST_VERSION, null),
            updateCheckFailed = prefs.getBoolean(KEY_UPDATE_CHECK_FAILED, false),
            duplicateCodeCount = prefs.getInt(KEY_DUPLICATE_CODE_COUNT, 0)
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
        const val KEY_RUN_KIND = "night_run_kind"
        const val KEY_SUMMARY_PREPARED_AT = "night_summary_prepared_at"
        const val KEY_SUMMARY_TASK_COUNT = "night_summary_task_count"
        const val KEY_SUMMARY_REMINDER_COUNT = "night_summary_reminder_count"
        const val KEY_SUMMARY_MESSAGE_COUNT = "night_summary_message_count"
        const val KEY_UPDATE_CHECKED = "night_update_checked"
        const val KEY_UPDATE_AVAILABLE = "night_update_available"
        const val KEY_UPDATE_LATEST_VERSION = "night_update_latest_version"
        const val KEY_UPDATE_CHECK_FAILED = "night_update_check_failed"
        const val KEY_DUPLICATE_CODE_COUNT = "night_duplicate_code_count"
    }
}
