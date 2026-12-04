package com.example.search

/**
 * v1.0.29 (§9.2 — RESEARCH-1.0.29.md): تطبيع نص البحث العربي للأسئلة
 * عن الأذكار والأحاديث والأدعية — نسخة حرفية من
 * `HadithSearchNormalizer` في تطبيق مساعد المسلم (التطبيق الشقيق، نفس
 * الاستوديو)، مع إضافة `fuzzyMatches` (مسافة تحرير 1 لكل رمز طوله ≥4).
 *
 * القاعدة: يُستخدم للتطبيع فقط؛ النص الأصلي يُعرض ويُنسخ كما هو.
 * المشكلة التي يحلها: `contains("النيات")` لا يجد "بِالنِّيَّاتِ" لأن
 * التشكيل يفصل الحروف — وخطأ حرف واحد في الذكر يُحل بالتطبيع أولاً
 * ثم بالمسافة.
 *
 * الحدّ الصادق (§9.2): وكيل الهاتف لا يحمل مجموعة أذكار موثقة بعد،
 * فلا «بحث» محلياً — والمسار الوحيد اليوم هو إرسال الاستعلام
 * المُطبَّع إلى Gemini مع طلب النص الدقيق ومصدره (انظر
 * CommandsViewModel.handleConversationalChat). `matches` و
 * `fuzzyMatches` هنا جاهزتان ليوم تُضمَّن مجموعة موثقة — لا تُستدعيان
 * على بيانات غير موجودة.
 */
object DhikrQueryNormalizer {

    // نزع التشكيل (Arabic diacritics/tashkeel)
    private val DIACRITICS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06DC\\u06DF-\\u06E8\\u06EA-\\u06ED]")

    // توحيد أشكال الألف (إلى أ)
    private val ALEF_VARIANTS = Regex("[\\u0622\\u0623\\u0625\\u0671]") // آ أ إ ٱ

    // توحيد أشكال الهمزة
    private val HAMZA_VARIANTS = Regex("[\\u0624\\u0626]") // ؤ ئ → همزة

    // إزالة التطويل (ـ)
    private val TATWEEL = Regex("\\u0640")

    // إزالة الأسطر الجديدة والمسافات الزائدة
    private val WHITESPACE = Regex("\\s+")

    /**
     * يطبع النص العربي للبحث:
     * 1) يزيل التشكيل
     * 2) يوحد أشكال الألف إلى أ
     * 3) يوحد أشكال الهمزة
     * 4) يزيل التطويل
     * 5) يوحّد المسافات
     */
    fun normalize(text: String): String {
        return text
            .let { DIACRITICS.replace(it, "") }      // إزالة التشكيل
            .let { ALEF_VARIANTS.replace(it, "ا") } // آأإٱ → ا
            .let { HAMZA_VARIANTS.replace(it, "ء") } // ؤئ → ء
            .let { TATWEEL.replace(it, "") }           // إزالة ـ
            .let { WHITESPACE.replace(it, " ") }       // توحيد المسافات
            .trim()
            .lowercase()
    }

    /**
     * البحث: يُطبع النص والاستعلام ثم يقارن contains.
     * ق82 (مساعد المسلم): الاستعلام متعدد الكلمات AND على الكلمات — كل
     * كلمة يجب أن تظهر في النص، بأي موضع.
     */
    fun matches(haystackArabic: String, needle: String): Boolean {
        if (needle.isBlank()) return false
        val normHay = normalize(haystackArabic)
        val tokens = normalize(needle).split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty()) return false
        return tokens.all { normHay.contains(it) }
    }

    /**
     * مطابقة ضبابية فوق AND: كل رمز في الاستعلام يجب أن يظهر في النص —
     * إما حرفياً، أو بمسافة تحرير 1 من كلمة في النص إن كان طول الرمز ≥4
     * أحرف (0 دونه — كلمة من 3 أحرف بمسافة 1 هي ثلث الكلمة، انظر §9.1ج).
     * تُستخدم للبحث المحلي حين توجد مجموعة موثقة؛ واليوم تُختبر فقط.
     */
    fun fuzzyMatches(haystackArabic: String, needle: String): Boolean {
        if (needle.isBlank()) return false
        val normHay = normalize(haystackArabic)
        val hayWords = normHay.split(" ").filter { it.isNotBlank() }
        val tokens = normalize(needle).split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty()) return false
        return tokens.all { token ->
            if (normHay.contains(token)) return@all true
            if (token.length < 4) return@all false
            hayWords.any { word ->
                word.length >= 4 &&
                    com.example.organizer.AppNameMatcher.levenshteinDistance(token, word) <= 1
            }
        }
    }

    /** هل يبدو السؤال طلباً لنص شرعي (ذكر/حديث/دعاء)؟ */
    fun looksLikeReligiousTextQuery(normalizedQuestion: String): Boolean {
        return normalizedQuestion.contains("اذكار") ||
            normalizedQuestion.contains("ذكر") ||
            normalizedQuestion.contains("حديث") ||
            normalizedQuestion.contains("دعاء") ||
            normalizedQuestion.contains("ادعيه")
    }
}
