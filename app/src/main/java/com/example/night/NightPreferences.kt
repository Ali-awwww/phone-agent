package com.example.night

import androidx.core.content.edit

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * وكيل الهاتف v1.0.22 — الدفعة 2 (الوكيل الليلي): مفتاح تفعيل الوكيل الليلي.
 *
 * متوقف افتراضياً حتى يفعّله علي بنفسه (الخطة §4 — لا عمل ليلي دون
 * موافقة). SharedPreferences خاصة بالتطبيق على نمط
 * MemoryAndHabitPreferences / NightRunLogStore نفسه (ملف خاص MODE_PRIVATE
 * + StateFlow + مستمع تغييرات + كتابة commit() المتزامنة).
 *
 * التفعيل/الإيقاف وحدهما يجدولان العمل الليلي ويلغيانه (عبر
 * NightScheduler.setEnabled)؛ هذا الملف يحفظ التفضيل فقط ولا يجدول
 * شيئاً بنفسه.
 */
class NightPreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _nightAgentEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_NIGHT_AGENT_ENABLED, false)
    )
    val nightAgentEnabled: StateFlow<Boolean> = _nightAgentEnabled.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == KEY_NIGHT_AGENT_ENABLED) {
            _nightAgentEnabled.value = prefs.getBoolean(KEY_NIGHT_AGENT_ENABLED, false)
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun isNightAgentEnabled(): Boolean =
        prefs.getBoolean(KEY_NIGHT_AGENT_ENABLED, false)

    fun setNightAgentEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_NIGHT_AGENT_ENABLED, enabled)
        }
        _nightAgentEnabled.value = enabled
    }

    companion object {
        const val PREFS_NAME = "wakeel_night_preferences"
        const val KEY_NIGHT_AGENT_ENABLED = "night_agent_enabled"
    }
}
