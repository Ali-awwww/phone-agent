// تفضيلات واجهة الدردشة — v1.0.31 (§7 item 1، نقطة 2).
//
// نفس نمط SharedPreferences في ExecutionArrowPreferences.
// يحفظ علم «ظهر تحذير الأمان مرة واحدة كرسالة دردشة» — مرة
// واحدة فقط في عمر التثبيت، لا في الجلسة (النمط المستند إلى
// الجلسة رُفض: علي يرى التحذير مرة واحدة ثم لا يعود أبداً).
package com.example.ui

import android.content.Context
import android.content.SharedPreferences

class ChatUiPreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun isSafetyWarningShown(): Boolean =
        prefs.getBoolean(ChatUiPolicy.KEY_SAFETY_WARNING_SHOWN_ONCE, false)

    fun markSafetyWarningShown() {
        prefs.edit().putBoolean(ChatUiPolicy.KEY_SAFETY_WARNING_SHOWN_ONCE, true).commit()
    }

    // v1.0.36 (A-09): إغلاق بطاقة «العب مع الوكيل» نهائياً.
    fun isPlayPromoDismissed(): Boolean =
        prefs.getBoolean(ChatUiPolicy.KEY_PLAY_PROMO_DISMISSED, false)

    fun markPlayPromoDismissed() {
        prefs.edit().putBoolean(ChatUiPolicy.KEY_PLAY_PROMO_DISMISSED, true).commit()
    }

    companion object {
        const val PREFS_NAME = "wakeel_chat_ui_settings"
    }
}
