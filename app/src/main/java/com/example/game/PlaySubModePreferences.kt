// تفضيلات وضع اللعب الفرعي — v1.0.31 (شريحة الأوضاع، N2).
//
// نفس نمط SharedPreferences في ExecutionArrowPreferences.
// الافتراضي «لاعب بطيء» (يحفظ سلوك «تولي اللعب» الحالي).
// لا يلمس هذا الملف مفتاح السهم أبداً (السهم مفعّل افتراضياً
// ولا يلغيه أي وضع فرعي).
package com.example.game

import androidx.core.content.edit

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PlaySubModePreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _playSubMode = MutableStateFlow(getPlaySubMode())
    val playSubMode: StateFlow<PlaySubMode> = _playSubMode.asStateFlow()

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == KEY_PLAY_SUB_MODE) {
            _playSubMode.value = getPlaySubMode()
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
    }

    fun getPlaySubMode(): PlaySubMode {
        return PlaySubMode.fromName(prefs.getString(KEY_PLAY_SUB_MODE, null))
    }

    fun setPlaySubMode(mode: PlaySubMode) {
        prefs.edit {
            putString(KEY_PLAY_SUB_MODE, mode.name)
        }
        _playSubMode.value = mode
    }

    companion object {
        const val PREFS_NAME = "wakeel_play_sub_mode_settings"
        const val KEY_PLAY_SUB_MODE = "play_sub_mode"
    }
}
