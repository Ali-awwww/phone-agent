package com.ali.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * متحكم الثيم: تبديل حي بلا إعادة تشغيل، مع معاينة قبل التثبيت.
 *
 * - [currentTheme]: الثيم المثبّت والمحفوظ.
 * - [previewTheme]: ثيم يُعايَن مؤقتًا على الشاشة كاملة؛
 *   «تثبيت» يحفظه و«إلغاء» يرجع للسابق فورًا.
 * - [effectiveTheme]: ما يجب رسمه الآن (المعاينة إن وجدت).
 */
class AliThemeController(
    context: Context,
    private val themes: List<AliThemeData> = AliThemes.all,
) {
    private val prefs = context.applicationContext
        .getSharedPreferences(AliThemeCommand.PREFS_NAME, Context.MODE_PRIVATE)

    var currentTheme: AliThemeData by mutableStateOf(
        themes.firstOrNull {
            it.id == prefs.getString(AliThemeCommand.KEY_THEME_ID, null)
        } ?: themes.first()
    )
        private set

    // مرجع قوي: مستمع التفضيلات يُحفظ بمرجع ضعيف في النظام.
    // يلتقط أمر ثيم وصل من تطبيق الثيمات المتحكّم أثناء عمل
    // التطبيق فيُطبَّق حيًا دون إعادة تشغيل.
    private val prefsListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key != AliThemeCommand.KEY_THEME_ID) return@OnSharedPreferenceChangeListener
            val theme = themes.firstOrNull {
                it.id == prefs.getString(AliThemeCommand.KEY_THEME_ID, null)
            } ?: return@OnSharedPreferenceChangeListener
            if (theme.id != currentTheme.id) {
                previewTheme = null
                currentTheme = theme
            }
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
    }

    var previewTheme: AliThemeData? by mutableStateOf(null)
        private set

    val effectiveTheme: AliThemeData
        get() = previewTheme ?: currentTheme

    val isPreviewing: Boolean
        get() = previewTheme != null

    /** بدء معاينة ثيم على الشاشة كاملة دون حفظه. */
    fun startPreview(theme: AliThemeData) {
        previewTheme = if (theme.id == currentTheme.id) null else theme
    }

    /** تثبيت الثيم المعايَن وحفظ اختيار المستخدم. */
    fun confirmPreview() {
        val theme = previewTheme ?: return
        currentTheme = theme
        previewTheme = null
        prefs.edit().putString(AliThemeCommand.KEY_THEME_ID, theme.id).apply()
    }

    /** إلغاء المعاينة والرجوع للثيم المثبّت. */
    fun cancelPreview() {
        previewTheme = null
    }

    /** تبديل مباشر مثبّت فورًا (بدون معاينة). */
    fun applyTheme(theme: AliThemeData) {
        previewTheme = null
        currentTheme = theme
        prefs.edit().putString(AliThemeCommand.KEY_THEME_ID, theme.id).apply()
    }

}

/** إنشاء المتحكم وحفظه عبر إعادة التركيب. */
@Composable
fun rememberAliThemeController(
    themes: List<AliThemeData> = AliThemes.all,
): AliThemeController {
    val context = LocalContext.current
    return remember { AliThemeController(context, themes) }
}
