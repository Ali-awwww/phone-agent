// تفضيلات واجهة الدردشة — v1.0.31 (§7 item 1، نقطة 2).
//
// نفس نمط SharedPreferences في ExecutionArrowPreferences.
// يحفظ علم «ظهر تحذير الأمان مرة واحدة كرسالة دردشة» — مرة
// واحدة فقط في عمر التثبيت، لا في الجلسة (النمط المستند إلى
// الجلسة رُفض: علي يرى التحذير مرة واحدة ثم لا يعود أبداً).
package com.example.ui

import androidx.core.content.edit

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
        prefs.edit {
            putBoolean(ChatUiPolicy.KEY_SAFETY_WARNING_SHOWN_ONCE, true)
        }
    }

    // v1.0.36 (A-09): إغلاق بطاقة «العب مع الوكيل» نهائياً.
    fun isPlayPromoDismissed(): Boolean =
        prefs.getBoolean(ChatUiPolicy.KEY_PLAY_PROMO_DISMISSED, false)

    fun markPlayPromoDismissed() {
        prefs.edit {
            putBoolean(ChatUiPolicy.KEY_PLAY_PROMO_DISMISSED, true)
        }
    }

    // 1.0.61: أوامر مفضلة مثبّتة — منطقها في FavoriteCommands،
    // وهنا التخزين فقط. نفس ملف التفضيلات فيدخل النسخ الاحتياطي.
    fun favoriteCommands(): List<String> =
        FavoriteCommands.deserialize(prefs.getString(KEY_FAVORITE_COMMANDS, null))

    fun saveFavoriteCommands(favorites: List<String>) {
        prefs.edit {
            putString(KEY_FAVORITE_COMMANDS, FavoriteCommands.serialize(favorites))
        }
    }

    companion object {
        const val PREFS_NAME = "wakeel_chat_ui_settings"
        private const val KEY_FAVORITE_COMMANDS = "favorite_commands_json"
    }
}
