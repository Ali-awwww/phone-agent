package com.example.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * منطق تنظيف شاشة الأوامر (1.0.70، طلب علي: «شاشة الأوامر أنظف»).
 *
 * قرارات عرض نقية قابلة للاختبار، بلا حذف أي قدرة:
 * - شريط حالة واحد: حرج واضح عند توقف خدمة إمكانية الوصول،
 *   ومضغوط بسطر واحد عندما كل شيء جاهز (التفاصيل بالتوسيع).
 * - صف أوامر سريعة واحد يدمج المفضلة والاقتراحات الجاهزة بلا
 *   ازدواج، ويختفي عند الكتابة أو فتح البحث حتى لا يزحم.
 * - اسم الوكيل يظهر عند تغيّر المتحدث فقط، لا على كل فقاعة.
 * - وقت رسالة مقروء: أرقام لاتينية معزولة الاتجاه + ص/م، بدل
 *   صيغة عربية كانت تنعكس مقاطعها بصريًا في RTL.
 */
object CommandsCleanPolicy {

    enum class StatusStripMode {
        /** خدمة إمكانية الوصول متوقفة والتنبيه غير مغلق: تحذير واضح. */
        CRITICAL,

        /** كل شيء جاهز (أو أُغلق التنبيه): سطر واحد مضغوط. */
        READY
    }

    fun statusStripMode(
        isAccessibilityConnected: Boolean,
        isAccessibilityAlertDismissed: Boolean
    ): StatusStripMode =
        if (!isAccessibilityConnected && !isAccessibilityAlertDismissed) {
            StatusStripMode.CRITICAL
        } else {
            StatusStripMode.READY
        }

    /** صف الأوامر السريعة يظهر فقط بلا كتابة وبلا بحث مفتوح. */
    fun quickRowVisible(inputText: String, isSearchOpen: Boolean): Boolean =
        inputText.isBlank() && !isSearchOpen

    /**
     * ترويسة مرسل فقاعة الوكيل: تظهر عند أول رسالة أو تغيّر
     * المتحدث عن الرسالة السابقة، ودائمًا للأنواع الخاصة
     * (إيقاف/قراءة شاشة/لعب) لأن عنوانها معلومة لا اسم مكرر.
     */
    fun showSenderHeader(
        previousSender: String?,
        sender: String,
        isSpecialLabel: Boolean
    ): Boolean = isSpecialLabel || previousSender != sender

    data class QuickCommand(val text: String, val isFavorite: Boolean)

    /**
     * دمج المفضلة والاقتراحات الجاهزة في صف واحد: المفضلة أولًا
     * (نجمة)، ثم الاقتراحات غير المكررة بمطابقة عربية متسامحة —
     * الاقتراح المثبّت مفضلةً يظهر مرة واحدة كمفضلة.
     */
    fun mergedQuickCommands(
        favorites: List<String>,
        presets: List<String>
    ): List<QuickCommand> {
        val favoriteChips = favorites
            .map { FavoriteCommands.clean(it) }
            .filter { it.isNotBlank() }
            .map { QuickCommand(it, isFavorite = true) }
        val presetChips = presets
            .map { FavoriteCommands.clean(it) }
            .filter { it.isNotBlank() }
            .filter { !FavoriteCommands.isFavorite(favorites, it) }
            .map { QuickCommand(it, isFavorite = false) }
        return favoriteChips + presetChips
    }

    /**
     * وقت رسالة واضح في RTL: «⁦07:17⁩ ص» — أرقام لاتينية داخل
     * عزل اتجاهي حتى لا تنعكس المقاطع، وفترة عربية قصيرة.
     */
    fun formatChatTime(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val format = SimpleDateFormat("hh:mm", Locale.US).apply {
            this.timeZone = timeZone
        }
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMs
        }
        val period = if (calendar.get(Calendar.HOUR_OF_DAY) < 12) "ص" else "م"
        return "\u2066${format.format(Date(epochMs))}\u2069 $period"
    }
}
