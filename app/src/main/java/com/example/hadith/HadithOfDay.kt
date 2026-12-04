package com.example.hadith

/**
 * وكيل الهاتف v1.0.29 (36): حديث اليوم — النواة النقية.
 *
 * بلا أي استيراد أندرويد، لتُختبر في الحزمة مباشرة.
 *
 * الحقائق:
 * - المجموعة: صحيح البخاري 7,277 حديثاً + صحيح مسلم 7,459 حديثاً
 *   = 14,736 حديثاً، منسوخة بايتاً بايتاً من ملفَّي مساعد المسلم
 *   (app/src/main/assets/hadith/) بعد فحص عينة عشوائية من 20 حديثاً
 *   حرفاً حرفاً ضد مصادر مستقلة (sunnah.com / dorar.net / shamela /
 *   islamweb / wikisource) — النتيجة 20/20 مطابقة حرفياً
 *   (work-1.0.29/hadith-spotcheck-results.json).
 * - رقم الفهرس: `idInBook` في الملف هو فهرس المجموعة نفسها
 *   (1..7277 للبخاري، 1..7459 لمسلم)، وليس رقم sunnah.com ولا رقم
 *   الطبعة المطبوعة (مثال: فهرس البخاري 679 = sunnah.com رقم 693؛
 *   فهرس مسلم 173 = sunnah.com رقم 91). النص نفسه مطابق حرفياً،
 *   لكن الاستشهاد يجب أن يقول إن الرقم رقم فهرس النسخة + اسم الباب،
 *   حتى يستطيع علي التحقق — لا يُستشهد بـ idInBook أبداً على أنه
 *   رقم sunnah.com.
 * - الاختيار عشوائي كل يوم (SecureRandom على اتحاد الكتابين)، ولا
 *   يتكرر الحديث نفسه يومين متتاليين، ولا يعود قبل 30 يوماً
 *   (نافذة الاستبعاد في HadithPreferences).
 * - لا توليد ولا إعادة صياغة أبداً: النص يُؤخذ حرفياً من الملف،
 *   والاستشهاد من حقول الملف نفسه (الكتاب + الباب + رقم الفهرس).
 */
enum class HadithBook(
    /** bookId كما في الملف (1 = البخاري، 2 = مسلم). */
    val bookId: Int,
    /** عدد الأحاديث في الكتاب كما في الملف. */
    val totalCount: Int,
    /** الاسم العربي للكتاب كما يُعرض لعلي. */
    val titleAr: String
) {
    BUKHARI(1, 7277, "صحيح البخاري"),
    MUSLIM(2, 7459, "صحيح مسلم");

    companion object {
        /** اتحاد الكتابين: 7,277 + 7,459 = 14,736. */
        const val TOTAL_COUNT: Int = 7277 + 7459
    }
}

/** إشارة إلى حديث واحد: الكتاب + رقم فهرسه في النسخة. */
data class HadithRef(val book: HadithBook, val idInBook: Int) {
    /** المفتاح المستعمل في مجموعة المستبعدات: «B:123» أو «M:456». */
    fun key(): String = "${if (book == HadithBook.BUKHARI) "B" else "M"}:$idInBook"
}

/** حديث اليوم الكامل: النص حرفياً من الملف + موضعه فيه. */
data class HadithOfDay(
    val book: HadithBook,
    val idInBook: Int,
    val chapterId: Int,
    val chapterArabic: String,
    /** النص العربي الكامل كما في الملف (إسناد + متن)، بلا أي تعديل. */
    val arabic: String
) {
    fun ref(): HadithRef = HadithRef(book, idInBook)

    /**
     * الاستشهاد كما يُعرض لعلي (أول سطر في الإشعار + أعلى الحوار):
     * الكتاب، والباب، ورقم الفهرس في النسخة — مع التصريح بأنه رقم
     * فهرس النسخة لا رقم sunnah.com.
     */
    fun citationAr(): String =
        "${book.titleAr} — الباب: $chapterArabic — فهرس النسخة رقم $idInBook"
}

/**
 * ملاحظة الصدق عن الرقم — تُعرض في الحوار داخل التطبيق (لا في
 * الإشعار، لضيق مساحته): تشرح لعلي أن الرقم رقم فهرس النسخة لا رقم
 * موقع sunnah.com، وأن النص فُحص حرفياً قبل التضمين.
 */
const val INDEX_NUMBER_NOTE_AR: String =
    "الرقم هو رقم الفهرس في نسخة التطبيق (1..7277 للبخاري، 1..7459 لمسلم)، " +
        "وليس رقم موقع sunnah.com أو الطبعة المطبوعة. النص نفسه مطابق حرفياً " +
        "للصحيحين — فُحصت عينة عشوائية من 20 حديثاً حرفاً حرفاً ضد مصادر " +
        "مستقلة قبل تضمين المجموعة."

/**
 * الاختيار العشوائي — منطق نقي قابل للاختبار في الحزمة.
 *
 * موحَّد على اتحاد الكتابين: فهرس 0..14735؛ أقل من 7277 → البخاري،
 * وإلا مسلم. المستبعدات (حديث الأمس + نافذة 30 يوماً) لا تُرجَع
 * أبداً — بعد 200 محاولة فاشلة (شبه مستحيلة عملياً: النافذة 30
 * حديثاً من 14,736) يمسح للأمام حتى أول غير مستبعد.
 */
object HadithPicker {

    /** نافذة عدم التكرار: 30 يوماً (تشمل الأمس قطعاً). */
    const val RECENT_WINDOW_DAYS: Int = 30

    private const val MAX_PICK_ATTEMPTS: Int = 200

    fun pickRandom(excludedKeys: Set<String>, random: java.util.Random): HadithRef {
        repeat(MAX_PICK_ATTEMPTS) {
            val ref = pickOne(random)
            if (ref.key() !in excludedKeys) return ref
        }
        var ref = pickOne(random)
        var steps = 0
        while (ref.key() in excludedKeys && steps <= HadithBook.TOTAL_COUNT) {
            ref = nextRef(ref)
            steps++
        }
        return ref
    }

    /** سحب واحد موحد على الاتحاد كله (0..14735). */
    fun pickOne(random: java.util.Random): HadithRef {
        val index = random.nextInt(HadithBook.TOTAL_COUNT)
        return if (index < HadithBook.BUKHARI.totalCount) {
            HadithRef(HadithBook.BUKHARI, index + 1)
        } else {
            HadithRef(HadithBook.MUSLIM, index - HadithBook.BUKHARI.totalCount + 1)
        }
    }

    /** التالي في الترتيب الدائري: البخاري 1..7277 ثم مسلم 1..7459 ثم عودة. */
    fun nextRef(ref: HadithRef): HadithRef = when {
        ref.book == HadithBook.BUKHARI && ref.idInBook < HadithBook.BUKHARI.totalCount ->
            HadithRef(HadithBook.BUKHARI, ref.idInBook + 1)
        ref.book == HadithBook.BUKHARI ->
            HadithRef(HadithBook.MUSLIM, 1)
        ref.idInBook < HadithBook.MUSLIM.totalCount ->
            HadithRef(HadithBook.MUSLIM, ref.idInBook + 1)
        else -> HadithRef(HadithBook.BUKHARI, 1)
    }
}
