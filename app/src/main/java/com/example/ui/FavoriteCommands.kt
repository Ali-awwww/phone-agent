package com.example.ui

import com.example.security.SensitiveDataScrubber
import com.example.text.normalizeArabicForSearch
import org.json.JSONArray

/**
 * أوامر مفضلة (1.0.61): أوامر يثبّتها علي من رسائله في المحادثة أو
 * من سجل المهام، تظهر رقائق سريعة فوق حقل الإدخال. النقر يملأ الحقل
 * مسودة فقط — لا تنفيذ تلقائي أبدًا (نفس قاعدة المشاركة كمسودة).
 *
 * منطق نقي هنا (إضافة/حذف/تكرار/حد/تسلسل) قابل للاختبار، والتخزين
 * في [ChatUiPreferences] داخل ملف تفضيلات الدردشة القائم (وهو داخل
 * قائمة النسخ الاحتياطي أصلًا، فتنتقل المفضلة مع النسخة).
 * النص يُنقّى من الأسرار عند الحفظ ويُعاد تنقيته عند العرض.
 */
object FavoriteCommands {

    /** حد أقصى معقول: رقائق سريعة لا أرشيف. */
    const val MAX_FAVORITES = 12

    /** أمر أطول من هذا لا يصلح رقاقة؛ يُرفض برسالة صريحة لا يُقصّ. */
    const val MAX_COMMAND_LENGTH = 300

    sealed interface AddResult {
        /** أُضيف؛ [favorites] القائمة الجديدة كاملة. */
        data class Added(val favorites: List<String>) : AddResult

        /** موجود أصلًا (بمطابقة عربية متسامحة). */
        data object Duplicate : AddResult

        /** بلغت الحد الأقصى. */
        data object Full : AddResult

        /** فارغ أو أطول من الحد أو صار فارغًا بعد التنقية. */
        data object Invalid : AddResult
    }

    /** النص كما يُحفظ ويُعرض: منقّى من الأسرار ومقصوص الأطراف. */
    fun clean(raw: String): String = SensitiveDataScrubber.scrub(raw).trim()

    fun isFavorite(favorites: List<String>, raw: String): Boolean {
        val key = normalizeArabicForSearch(clean(raw))
        if (key.isBlank()) return false
        return favorites.any { normalizeArabicForSearch(it) == key }
    }

    fun add(favorites: List<String>, raw: String): AddResult {
        val command = clean(raw)
        if (command.isBlank() || command.length > MAX_COMMAND_LENGTH) {
            return AddResult.Invalid
        }
        if (isFavorite(favorites, command)) return AddResult.Duplicate
        if (favorites.size >= MAX_FAVORITES) return AddResult.Full
        return AddResult.Added(favorites + command)
    }

    /** حذف بمطابقة متسامحة؛ يرجع القائمة الجديدة (قد تساوي القديمة). */
    fun remove(favorites: List<String>, raw: String): List<String> {
        val key = normalizeArabicForSearch(clean(raw))
        return favorites.filter { normalizeArabicForSearch(it) != key }
    }

    fun serialize(favorites: List<String>): String =
        JSONArray(favorites.map { clean(it) }.filter { it.isNotBlank() }).toString()

    /** قراءة متسامحة: أي تلف يرجع قائمة فارغة لا انهيارًا. */
    fun deserialize(stored: String?): List<String> {
        if (stored.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(stored)
            buildList {
                for (i in 0 until array.length()) {
                    val item = clean(array.optString(i))
                    if (item.isNotBlank() && !isFavorite(this, item)) add(item)
                }
            }.take(MAX_FAVORITES)
        }.getOrDefault(emptyList())
    }

    /** رسالة عربية صادقة لنتيجة الإضافة، لعرضها على علي. */
    fun addMessageAr(result: AddResult): String = when (result) {
        is AddResult.Added -> "ثُبّت في المفضلة ⭐"
        AddResult.Duplicate -> "هذا الأمر في المفضلة أصلًا"
        AddResult.Full ->
            "المفضلة ممتلئة ($MAX_FAVORITES أوامر) — احذف واحدًا أولًا بالضغط المطوّل على رقاقته"
        AddResult.Invalid ->
            "لا يمكن تثبيت هذا النص (فارغ أو أطول من $MAX_COMMAND_LENGTH حرفًا)"
    }
}
