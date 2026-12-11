// ساعات الهدوء (1.0.66): نافذة زمنية يختارها علي يكتم فيها
// الوكيل إزعاجه فقط — سرد الخطوات صوتيًا وإشعار اكتمال أمر
// الطابور — ولا يكتم عمله ولا سلامته أبدًا: موافقات الأفعال
// الحساسة تظهر دائمًا، إشعار التنفيذ الجاري وزر إيقافه
// يبقيان، والأوامر التي يطلبها علي بنفسه تُنفّذ فورًا
// وردودها لا تُكتم، وتذكيراته ومنبهاته وإشعار الحديث لا
// تُمس. الافتراضي مطفأ تمامًا؛ عند التفعيل أول مرة النافذة
// 23:00–07:00 وتعبر منتصف الليل. إن تساوى وقتا البداية
// والنهاية فلا نافذة (لا هدوء طوال اليوم بالخطأ).
package com.example.quiet

import androidx.core.content.edit

import android.content.Context
import java.util.Calendar
import java.util.Locale

/** إعداد ساعات الهدوء: دقائق من منتصف الليل (0..1439). */
data class QuietHoursSettings(
    val enabled: Boolean = false,
    val startMinute: Int = DEFAULT_START_MINUTE,
    val endMinute: Int = DEFAULT_END_MINUTE
) {
    companion object {
        const val DEFAULT_START_MINUTE = 23 * 60
        const val DEFAULT_END_MINUTE = 7 * 60
    }
}

/** ما قد يتأثر بالهدوء — القرار في [QuietHoursPolicy]. */
enum class QuietEffect {
    /** سرد الخطوات صوتيًا أثناء التنفيذ: يُكتم. */
    STEP_NARRATION,

    /** إشعار اكتمال/تعذّر أمر من الطابور: يُكتم (الرسالة في المحادثة تبقى). */
    COMPLETION_NOTIFICATION,

    /** موافقة فعل حساس: لا تُكتم أبدًا (سلامة). */
    SENSITIVE_APPROVAL,

    /** إشعار التنفيذ الجاري وزر إيقافه: لا يُكتم أبدًا. */
    EXECUTION_NOTIFICATION,

    /** أمر يطلبه علي بنفسه وردّه المباشر: لا يُكتم أبدًا. */
    USER_COMMAND
}

/** منطق نقي لساعات الهدوء — قابل للاختبار بلا جهاز. */
object QuietHoursPolicy {

    /**
     * هل الهدوء فعّال عند [minuteOfDay] (0..1439)؟
     * البداية شاملة والنهاية غير شاملة: عند 23:00 تمامًا
     * يبدأ، وعند 07:00 تمامًا ينتهي. نافذة تعبر منتصف
     * الليل (بداية بعد النهاية) تعمل بالاتجاهين.
     */
    fun isActive(settings: QuietHoursSettings, minuteOfDay: Int): Boolean {
        if (!settings.enabled) return false
        val start = settings.startMinute
        val end = settings.endMinute
        if (start == end) return false
        return if (start < end) {
            minuteOfDay in start until end
        } else {
            minuteOfDay >= start || minuteOfDay < end
        }
    }

    /** الكتم للسرد وإشعار الاكتمال فقط — الباقي لا يُكتم أبدًا. */
    fun shouldSuppress(effect: QuietEffect, quietActive: Boolean): Boolean =
        quietActive && (effect == QuietEffect.STEP_NARRATION ||
            effect == QuietEffect.COMPLETION_NOTIFICATION)

    /**
     * "HH:mm" معزول اتجاهيًا (\u2066…\u2069) حتى لا ينعكس ترتيبه ولا
     * تقفز نقطة نهاية الجملة قبله داخل نص عربي RTL — لوحظ
     * في لقطة 1.0.66 الأولى.
     */
    fun formatMinute(minuteOfDay: Int): String = "\u2066" + String.format(
        Locale.US, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60
    ) + "\u2069"

    /** حالة صادقة محسوبة من ساعة الجهاز لعرضها في البطاقة. */
    fun statusAr(settings: QuietHoursSettings, minuteOfDay: Int): String {
        if (!settings.enabled) return "ساعات الهدوء مطفأة."
        if (settings.startMinute == settings.endMinute) {
            return "وقتا البداية والنهاية متساويان — لا نافذة هدوء."
        }
        return if (isActive(settings, minuteOfDay)) {
            "الهدوء فعّال الآن حتى ${formatMinute(settings.endMinute)}."
        } else {
            "يبدأ الهدوء ${formatMinute(settings.startMinute)} " +
                "وينتهي ${formatMinute(settings.endMinute)}."
        }
    }

    /** دقيقة اليوم الآن من ساعة الجهاز المحلية. */
    fun nowMinuteOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }
}

/**
 * إعداد الهدوء في ملف تفضيلات خاص به، خارج قائمة سماح
 * النسخ الاحتياطي عمدًا (كقفل التطبيق والنسخ التلقائي):
 * استيراد نسخة قديمة لا يبدّل قرار هدوء علي الحالي.
 */
class QuietHoursStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun settings(): QuietHoursSettings = QuietHoursSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        startMinute = prefs.getInt(
            KEY_START, QuietHoursSettings.DEFAULT_START_MINUTE
        ).coerceIn(0, 1439),
        endMinute = prefs.getInt(
            KEY_END, QuietHoursSettings.DEFAULT_END_MINUTE
        ).coerceIn(0, 1439)
    )

    fun setEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_ENABLED, enabled)
        }
    }

    fun setStartMinute(minute: Int) {
        prefs.edit {
            putInt(KEY_START, minute.coerceIn(0, 1439))
        }
    }

    fun setEndMinute(minute: Int) {
        prefs.edit {
            putInt(KEY_END, minute.coerceIn(0, 1439))
        }
    }

    /** هل الهدوء فعّال الآن بساعة الجهاز؟ */
    fun isActiveNow(): Boolean = QuietHoursPolicy.isActive(
        settings(), QuietHoursPolicy.nowMinuteOfDay()
    )

    companion object {
        const val PREFS = "wakeel_quiet_hours"
        private const val KEY_ENABLED = "quiet_enabled"
        private const val KEY_START = "quiet_start_minute"
        private const val KEY_END = "quiet_end_minute"
    }
}
