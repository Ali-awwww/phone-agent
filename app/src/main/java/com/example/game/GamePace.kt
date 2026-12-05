// تصنيف سرعة اللعبة — v1.0.31 (شريحة الأوضاع، RESEARCH-1.0.31-MODES §6.3).
//
// حارس قائمة فقط، عمداً: لا تخمين بالكلمات المفتاحية («racing»
// في الاسم لا يثبت أن اللعبة سريعة) ولا استدلال من فئة Play
// (CATEGORY_GAME يثبت «لعبة» لا «سريعة»). القائمة تنمو فقط من
// حقائق موثّقة (علي يسمّي لعبة، أو تعدد لاعبين لحظي موثّق).
// لعبة مجهولة لا تُرفض: يحاول «لاعب بطيء» اللعب من الشجرة
// ويتوقف بصراحة على شاشة رسومية بلا أزرار (سلوك F6/F9 الحالي).
package com.example.game

object GamePace {

    /** حزم ألعاب سريعة موثّقة (مباريات لحظية ضد لاعبين). */
    val KNOWN_FAST_PACKAGES: Set<String> = setOf(
        // ONE PIECE Bounty Rush — 4v4 لحظي (RESEARCH-1.0.31 §1).
        "com.bandainamcoent.opbrww"
    )

    /** مطابقة دقيقة فقط — بلا سلسلة جزئية. */
    fun isKnownFastGame(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return KNOWN_FAST_PACKAGES.contains(packageName.trim())
    }
}
