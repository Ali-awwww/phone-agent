package com.example.system

/**
 * وجهات الدخول من مستوى النظام: ودجت الشاشة الرئيسية واختصارات
 * الضغطة المطولة على الأيقونة. كل وجهة تفتح مكانها الصحيح فعلًا
 * (تبويب + فعل) لا الشاشة الرئيسية فقط. منطق نقي قابل للاختبار:
 * تحليل قيمة الـ extra وتحويلها لمسار تنقّل.
 */
enum class EntryDestination(val extraValue: String, val route: String) {
    /** أمر سريع: تبويب المحادثة مع تركيز حقل الإدخال ولوحة مفاتيح. */
    COMMANDS("commands", "commands"),

    /** أمر صوتي: تبويب المحادثة وبدء الاستماع فورًا داخل التطبيق. */
    VOICE("voice", "commands"),

    /** وضع اللعب: تبويب المحادثة وحوار وضع اللعب مفتوحًا. */
    PLAY("play", "commands"),

    /** الثيمات: تبويب الثيمات مباشرة. */
    THEMES("themes", "themes");

    companion object {
        const val EXTRA_ENTRY_DESTINATION =
            "com.example.phoneagent.EXTRA_ENTRY_DESTINATION"

        /** قيمة غير معروفة أو غائبة = إطلاق عادي، لا وجهة. */
        fun fromExtra(value: String?): EntryDestination? =
            entries.firstOrNull { it.extraValue == value }
    }
}
