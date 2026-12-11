// السهم المرئي للتنفيذ — مفتاح الإظهار/الإخفاء — v1.0.29 (arrow).
//
// نفس نمط SharedPreferences في WakeWordPreferences. الافتراضي
// مفعّل: يظهر السهم أثناء التنفيذ فقط، ويختفي بانتهائه.
package com.example.overlay

import androidx.core.content.edit

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ExecutionArrowPreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == KEY_ENABLED) {
            _enabled.value = prefs.getBoolean(KEY_ENABLED, true)
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
    }

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, true)

    fun setEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_ENABLED, enabled)
        }
        _enabled.value = enabled
    }

    companion object {
        const val PREFS_NAME = "wakeel_execution_arrow_settings"
        const val KEY_ENABLED = "execution_arrow_enabled"
    }
}
