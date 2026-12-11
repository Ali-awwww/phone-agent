package com.example.hadith

import androidx.core.content.edit

import android.content.Context
import android.content.SharedPreferences
import com.example.night.NightDates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * وكيل الهاتف v1.0.29 (36): تفضيلات حديث اليوم + سجل آخر إشعار.
 *
 * SharedPreferences خاصة بالتطبيق على نمط NightPreferences نفسه
 * (ملف خاص MODE_PRIVATE + StateFlow + مستمع تغييرات + كتابة
 * commit() المتزامنة، لتكون الحالة ثابتة قبل انتهاء المستقبِل).
 *
 * ما يُحفظ:
 * - مفتاح الإشعار (مفعّل افتراضياً — علي أمر به) وساعة الصباح
 *   (افتراضية 07:00 بتوقيت الجهاز، Asia/Damascus على هاتف علي).
 * - الحديث المجهَّز لتاريخه: يُختار ليلاً (عند الجدولة أو بعد نشر
 *   حديث اليوم) ويُحفظ نصه كاملاً هنا — فالمستقبِل عند الإطلاق لا
 *   يقرأ ملف 8MB، بل ينشر ما جُهّز فقط.
 * - مفاتيح الأحاديث المعروضة في آخر 30 يوماً («B:123:<بداية اليوم>»):
 *   الاختيار العشوائي يستبعدها كلها، فلا يتكرر حديث قبل 30 يوماً
 *   ولا يتكرر حديث الأمس أبداً.
 * - سجل آخر إشعار: تاريخه، ووقته، وحالته (وصل / تعذّر + السبب) —
 *   يظهر في التطبيق؛ فالفشل لا يمرّ بصمت أبداً (خلافاً لـ
 *   ReminderReceiver الذي يعود بصمت عند غياب إذن الإشعارات).
 */
enum class HadithDeliveryStatus {
    /** لم يُرسل بعد في ذلك اليوم (قبل الساعة أو بانتظار الاحتياط). */
    NOT_SENT_YET,
    /** وصل الإشعار. */
    DELIVERED,
    /** تعذّر: إذن الإشعارات غير ممنوح. */
    MISSED_NO_PERMISSION,
    /** تعذّر: لم يتحمّل الحديث من الملف. */
    MISSED_NO_HADITH
}

class HadithPreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == KEY_ENABLED) {
            _enabled.value = prefs.getBoolean(KEY_ENABLED, true)
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    fun setEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_ENABLED, enabled)
        }
        _enabled.value = enabled
    }

    /** ساعة الصباح (0..23) بتوقيت الجهاز؛ افتراضية 07:00. */
    fun morningHour(): Int =
        prefs.getInt(KEY_MORNING_HOUR, HadithScheduler.DEFAULT_MORNING_HOUR).coerceIn(0, 23)

    fun setMorningHour(hour: Int) {
        prefs.edit {
            putInt(KEY_MORNING_HOUR, hour.coerceIn(0, 23))
        }
    }

    /** الحديث المجهَّز لذلك التاريخ (بداية اليوم بالملي ثانية)، أو null. */
    fun preparedFor(dateStartMillis: Long): HadithOfDay? {
        if (prefs.getLong(KEY_PICKED_DATE, 0L) != dateStartMillis) return null
        val text = prefs.getString(KEY_PICKED_TEXT, null) ?: return null
        val id = prefs.getInt(KEY_PICKED_ID, 0)
        if (id <= 0 || text.isBlank()) return null
        val book = if (prefs.getString(KEY_PICKED_BOOK, "B") == "M") {
            HadithBook.MUSLIM
        } else {
            HadithBook.BUKHARI
        }
        return HadithOfDay(
            book = book,
            idInBook = id,
            chapterId = prefs.getInt(KEY_PICKED_CHAPTER_ID, 0),
            chapterArabic = prefs.getString(KEY_PICKED_CHAPTER, "") ?: "",
            arabic = text
        )
    }

    /** يحفظ حديثاً مجهَّزاً لتاريخه، ويسجّله في نافذة الـ 30 يوماً. */
    fun storePrepared(dateStartMillis: Long, hadith: HadithOfDay) {
        prefs.edit {
            putLong(KEY_PICKED_DATE, dateStartMillis)
            putString(KEY_PICKED_BOOK, if (hadith.book == HadithBook.BUKHARI) "B" else "M")
            putInt(KEY_PICKED_ID, hadith.idInBook)
            putInt(KEY_PICKED_CHAPTER_ID, hadith.chapterId)
            putString(KEY_PICKED_CHAPTER, hadith.chapterArabic)
            putString(KEY_PICKED_TEXT, hadith.arabic)
        }
        recordShown(hadith.ref(), dateStartMillis)
    }

    /**
     * مفاتيح الأحاديث المعروضة («B:123» / «M:456») في نافذة الـ 30
     * يوماً — ما يستبعده الاختيار العشوائي. تُحفظ مع تاريخها
     * («B:123:<بداية اليوم>») لتُحذف القديمة منها.
     */
    fun shownKeys(): Set<String> {
        val raw = prefs.getStringSet(KEY_SHOWN_KEYS, emptySet()) ?: emptySet()
        return raw.mapNotNull { it.substringBeforeLast(":", missingDelimiterValue = "") }
            .filter { it.isNotBlank() }
            .toSet()
    }

    private fun recordShown(ref: HadithRef, dateStartMillis: Long) {
        val raw = prefs.getStringSet(KEY_SHOWN_KEYS, emptySet()) ?: emptySet()
        val cutoff = dateStartMillis - HadithPicker.RECENT_WINDOW_DAYS * 24L * 3_600_000L
        val kept = raw.filter { entry ->
            val day = entry.substringAfterLast(":", missingDelimiterValue = "").toLongOrNull()
            day != null && day >= cutoff
        }.toMutableSet()
        kept.add("${ref.key()}:$dateStartMillis")
        prefs.edit {
            putStringSet(KEY_SHOWN_KEYS, kept)
        }
    }

    /** آخر يوم سُجّل فيه إشعار (بداية اليوم)، أو 0 إن لم يُرسل أبداً. */
    fun lastStatusDateStartMillis(): Long = prefs.getLong(KEY_LAST_STATUS_DATE, 0L)

    fun lastStatus(): HadithDeliveryStatus {
        val raw = prefs.getString(KEY_LAST_STATUS, null) ?: return HadithDeliveryStatus.NOT_SENT_YET
        return runCatching { HadithDeliveryStatus.valueOf(raw) }
            .getOrDefault(HadithDeliveryStatus.NOT_SENT_YET)
    }

    fun lastStatusAtMillis(): Long = prefs.getLong(KEY_LAST_STATUS_AT, 0L)

    fun lastMissReason(): String? = prefs.getString(KEY_LAST_MISS_REASON, null)

    fun recordDelivered(dateStartMillis: Long, atMillis: Long) {
        prefs.edit {
            putLong(KEY_LAST_STATUS_DATE, dateStartMillis)
            putString(KEY_LAST_STATUS, HadithDeliveryStatus.DELIVERED.name)
            putLong(KEY_LAST_STATUS_AT, atMillis)
            putString(KEY_LAST_MISS_REASON, null)
        }
    }

    fun recordMissed(
        dateStartMillis: Long,
        atMillis: Long,
        status: HadithDeliveryStatus,
        reasonAr: String
    ) {
        prefs.edit {
            putLong(KEY_LAST_STATUS_DATE, dateStartMillis)
            putString(KEY_LAST_STATUS, status.name)
            putLong(KEY_LAST_STATUS_AT, atMillis)
            putString(KEY_LAST_MISS_REASON, reasonAr)
        }
    }

    /**
     * سطر الحالة كما يظهر في بطاقة حديث اليوم — صادق دائماً:
     * «وصل الساعة 07:05»، أو «تعذّر اليوم: …»، أو «سيصل الساعة
     * 07:00»، أو «لم يُرسل بعد اليوم». لا رقم كاذب ولا صمت.
     */
    fun statusAr(nowMillis: Long): String {
        val todayStart = NightDates.startOfDayMillis(nowMillis)
        val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
        if (lastStatusDateStartMillis() == todayStart) {
            val at = timeFormat.format(Date(lastStatusAtMillis()))
            return when (lastStatus()) {
                HadithDeliveryStatus.DELIVERED ->
                    "وصل حديث اليوم الساعة $at"
                HadithDeliveryStatus.MISSED_NO_PERMISSION ->
                    "تعذّر إرسال حديث اليوم الساعة $at: ${lastMissReason() ?: "إذن الإشعارات غير ممنوح"}"
                HadithDeliveryStatus.MISSED_NO_HADITH ->
                    "تعذّر إرسال حديث اليوم الساعة $at: ${lastMissReason() ?: "تعذّر تحميل الحديث"}"
                HadithDeliveryStatus.NOT_SENT_YET ->
                    "لم يُرسل حديث اليوم بعد"
            }
        }
        val hour = morningHour()
        val morningToday = todayStart + hour * 3_600_000L
        return if (nowMillis < morningToday) {
            "سيصل حديث اليوم الساعة %02d:00".format(hour)
        } else {
            "لم يُرسل حديث اليوم بعد"
        }
    }

    companion object {
        const val PREFS_NAME = "wakeel_hadith_preferences"
        const val KEY_ENABLED = "hadith_enabled"
        const val KEY_MORNING_HOUR = "hadith_morning_hour"
        const val KEY_PICKED_DATE = "hadith_picked_date"
        const val KEY_PICKED_BOOK = "hadith_picked_book"
        const val KEY_PICKED_ID = "hadith_picked_id"
        const val KEY_PICKED_CHAPTER_ID = "hadith_picked_chapter_id"
        const val KEY_PICKED_CHAPTER = "hadith_picked_chapter"
        const val KEY_PICKED_TEXT = "hadith_picked_text"
        const val KEY_SHOWN_KEYS = "hadith_shown_keys"
        const val KEY_LAST_STATUS_DATE = "hadith_last_status_date"
        const val KEY_LAST_STATUS = "hadith_last_status"
        const val KEY_LAST_STATUS_AT = "hadith_last_status_at"
        const val KEY_LAST_MISS_REASON = "hadith_last_miss_reason"
    }
}
