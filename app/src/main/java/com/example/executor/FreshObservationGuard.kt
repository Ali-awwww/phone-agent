package com.example.executor

/**
 * 1.1.12 — حارس رصد حديث (تحسين منافسين رقم 2): لا نقرة على
 * شاشة غير مرصودة حديثًا. قرار النموذج يُختم ببصمة الشاشة التي
 * بُني عليها (حزمة التطبيق بالمقدمة + نصوصها الظاهرة + وقت
 * الرصد)، وقبل التنفيذ مباشرة — بعد نداء النموذج وانتظار
 * موافقة علي وسهم التنفيذ — تُرصد الشاشة الحية وتُقارن:
 * تغيّر التطبيق بالمقدمة أو الشاشة جوهريًا أو تجاوز عمر الرصد
 * الحد الموثق = إبطال القرار وإعادة الرصد وقرار النموذج من
 * الشاشة الحية، لا تنفيذ أعمى على شاشة لم يرها القرار.
 * النموذج صاحب القرار دائمًا؛ الحارس يبطل ويعيد السؤال فقط.
 * سياسة نقية بلا أندرويد — قابلة للاختبار بالمحاكاة.
 */
object FreshObservationGuard {

    /**
     * عمر رصد القرار الأقصى عند التنفيذ: نداء نموذج حر وموافقة
     * علي الطبيعية يقعان عادة داخل نصف دقيقة؛ فوقها حتى الشاشة
     * المطابقة نصيًا قد تخفي تغير Canvas/حوار، فيُعاد القرار.
     */
    const val MAX_DECISION_AGE_MS = 30_000L

    /**
     * النقر/السحب بالإحداثيات من لقطة شاشة متناثرة الشجرة: لا
     * تسمية هدف يعيد المنفّذ مطابقتها، فالحد أضيق.
     */
    const val MAX_COORDINATE_AGE_MS = 10_000L

    /** سقف إبطالات لكل مهمة — بعده توقف بتقرير استرداد صادق. */
    const val MAX_INVALIDATIONS_PER_TASK = 3

    /**
     * تشابه نصوص الشاشة الأدنى (Jaccard): ساعة/شارة/تقدم يتغير
     * بلا إبطال، وحوار أو انتقال شاشة يهبط بالتشابه دونه فيُبطل.
     */
    const val MIN_SCREEN_SIMILARITY = 0.75

    /** أفعال تلمس الشاشة فتخضع للحارس. */
    private val GUARDED_ACTIONS = setOf(
        "TAP_ELEMENT", "LONG_PRESS", "INPUT_TEXT", "TAP_AT",
        "DRAG_AT", "SWIPE", "SCROLL_SCREEN", "SCROLL_SEARCH",
        "PRESS_ENTER", "SEARCH_IN_APP"
    )

    /** إحداثيات/تمرير أعمى: لا هدف مسمى يعيد المنفّذ التحقق منه. */
    private val BLIND_ACTIONS = setOf(
        "TAP_AT", "DRAG_AT", "SWIPE", "SCROLL_SCREEN"
    )

    fun isGuarded(actionName: String): Boolean =
        actionName.uppercase() in GUARDED_ACTIONS

    data class Verdict(
        val allowed: Boolean,
        val reasonAr: String = ""
    )

    /**
     * حكم الحارس قبل تنفيذ خطوة لمس شاشة.
     *
     * [stampObservedAtMs] صفر = خطوة خطة بلا رصد قرار مختوم:
     * المنفّذ يعيد حلّ الهدف المسمى/المفهرس من شجرة طازجة
     * ومطابقة تسميته، فيُسمح — إلا فعلًا أعمى على شاشة الوكيل
     * نفسه أو بلا مقدمة معروفة، فهذا تنفيذ أعمى يُبطل.
     * [currentAvailable] كاذبة = تعذّر رصد الشاشة الحية أصلًا.
     */
    fun decide(
        actionName: String,
        stampPackage: String,
        stampTexts: List<String>,
        stampObservedAtMs: Long,
        nowMs: Long,
        currentAvailable: Boolean,
        currentPackage: String,
        currentTexts: List<String>,
        ownPackage: String
    ): Verdict {
        val action = actionName.uppercase()
        if (action !in GUARDED_ACTIONS) return Verdict(true)
        if (!currentAvailable) {
            return Verdict(
                false,
                "تعذّر رصد الشاشة الحالية قبل التنفيذ — " +
                    "لا أنفّذ على شاشة لم أرصدها."
            )
        }
        if (action in BLIND_ACTIONS &&
            (currentPackage.isBlank() || currentPackage == ownPackage)
        ) {
            return Verdict(
                false,
                "الشاشة الحالية ليست شاشة التطبيق المستهدف " +
                    "(الوكيل نفسه أو مقدمة غير معروفة) — " +
                    "لا تمرير أو نقر إحداثيات أعمى."
            )
        }
        if (stampObservedAtMs <= 0L) return Verdict(true)

        val ageMs = nowMs - stampObservedAtMs
        val maxAgeMs = if (action == "TAP_AT" || action == "DRAG_AT") {
            MAX_COORDINATE_AGE_MS
        } else {
            MAX_DECISION_AGE_MS
        }
        if (ageMs < -5_000L || ageMs > maxAgeMs) {
            return Verdict(
                false,
                "رصد القرار صار قديمًا (${maxOf(ageMs, 0L) / 1_000} ثانية، " +
                    "الحد ${maxAgeMs / 1_000}) — أعيد الرصد والقرار " +
                    "من الشاشة الحية بدل التنفيذ على رصد منتهٍ."
            )
        }
        if (stampPackage.isNotBlank() &&
            currentPackage != stampPackage
        ) {
            return Verdict(
                false,
                "تغيّر التطبيق بالمقدمة قبل التنفيذ — أعيد " +
                    "الرصد والقرار من الشاشة الحية بدل النقر " +
                    "في تطبيق لم يره القرار."
            )
        }
        val stampSet = normalizeTexts(stampTexts)
        val currentSet = normalizeTexts(currentTexts)
        if (stampSet.isNotEmpty() && currentSet.isEmpty()) {
            return Verdict(
                false,
                "الشاشة التي بُني عليها القرار لم تعد ظاهرة — " +
                    "أعيد الرصد والقرار من الشاشة الحية."
            )
        }
        if (stampSet.isNotEmpty() && currentSet.isNotEmpty() &&
            similarity(stampSet, currentSet) < MIN_SCREEN_SIMILARITY
        ) {
            return Verdict(
                false,
                "تغيّرت الشاشة قبل التنفيذ (إشعار أو انتقال أو " +
                    "حوار جديد) — أعيد الرصد والقرار من الشاشة " +
                    "الحية بدل النقر على شاشة لم يرها القرار."
            )
        }
        return Verdict(true)
    }

    /** تشابه Jaccard لمجموعتي نصوص مطبّعة (1 = مطابقة). */
    fun similarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val union = a union b
        if (union.isEmpty()) return 1.0
        return (a intersect b).size.toDouble() / union.size
    }

    fun normalizeTexts(texts: List<String>): Set<String> =
        texts.map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
}
