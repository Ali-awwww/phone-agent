// سياسة واجهة الدردشة — v1.0.31 (§7 item 1، نقطة 2).
//
// نقية (بلا Android) لتُفحص في الـ harness: التحذير يظهر مرة
// واحدة فقط كرسالة دردشة عند أول فتح للمحادثة وهي فارغة، ثم
// يُحفظ العلم في SharedPreferences (ChatUiPreferences). النص
// حرفي كما وافق عليه علي — يتغيّر الموضع فقط، لا الصياغة.
package com.example.ui

object ChatUiPolicy {

    const val KEY_SAFETY_WARNING_SHOWN_ONCE = "safety_warning_shown_once"

    // v1.0.36 (A-09): إغلاق بطاقة «العب مع الوكيل» نهائياً — نفس نمط
    // علم التحذير لمرة واحدة أعلاه (SharedPreferences).
    const val KEY_PLAY_PROMO_DISMISSED = "play_with_agent_promo_dismissed"

    /** تظهر البطاقة ما لم يغلقها علي من قبل. */
    fun shouldShowPlayPromoCard(dismissed: Boolean): Boolean = !dismissed

    const val SAFETY_WARNING_TEXT_AR =
        "تنبيه: الوكيل قد يخطئ أحياناً، راجع الأفعال الحساسة قبل الموافقة عليها"

    /** يُنشر التحذير فقط إن لم يُعرض من قبل وكانت المحادثة فارغة. */
    fun shouldPostSafetyWarningOnce(alreadyShown: Boolean, existingMessageCount: Int): Boolean {
        return !alreadyShown && existingMessageCount == 0
    }
}
