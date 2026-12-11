package com.example.text

/**
 * مطابقة بحث عربية متسامحة (أصلها بحث إعدادات 1.0.56، نُقلت هنا
 * في 1.0.58 حتى يستعملها بحث المهام أيضًا دون ازدواج): تُزال
 * الحركات والتطويل وتُوحَّد (إ/أ/آ←ا، ة←ه، ى←ي، ؤ←و، ئ←ي)
 * حتى يجد «خصوصيه» قسم «الخصوصية». كل كلمات الاستعلام يجب أن
 * تظهر في النص المبحوث. منطق نقي قابل للاختبار.
 */
fun normalizeArabicForSearch(text: String): String {
    val out = StringBuilder(text.length)
    for (ch in text) {
        when {
            // حركات وتطويل: تُحذف.
            ch in 'ً'..'ْ' || ch == 'ٰ' || ch == 'ـ' -> Unit
            ch == 'إ' || ch == 'أ' || ch == 'آ' -> out.append('ا')
            ch == 'ة' -> out.append('ه')
            ch == 'ى' -> out.append('ي')
            ch == 'ؤ' -> out.append('و')
            ch == 'ئ' -> out.append('ي')
            else -> out.append(ch.lowercaseChar())
        }
    }
    return out.toString()
}

/** هل يطابق النصُ الاستعلام؟ استعلام فارغ يطابق كل شيء. */
fun matchesArabicQuery(query: String, haystack: String): Boolean {
    val words = normalizeArabicForSearch(query)
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    if (words.isEmpty()) return true
    val normalizedHaystack = normalizeArabicForSearch(haystack)
    return words.all { it in normalizedHaystack }
}

/**
 * تصفية قائمة باستعلام عربي متسامح (بحث المحادثة 1.0.61): استعلام
 * فارغ يرجع القائمة كاملة كما هي، وغيره يرجع المطابق فقط بترتيبه
 * الأصلي. عدّاد النتائج الصادق هو حجم الناتج نفسه.
 */
fun <T> filterByArabicQuery(
    items: List<T>,
    query: String,
    textOf: (T) -> String
): List<T> {
    if (query.isBlank()) return items
    return items.filter { matchesArabicQuery(query, textOf(it)) }
}
