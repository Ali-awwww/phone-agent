// Wake-word preferences + measurement stats — v1.0.29 (item 33).
//
// Same SharedPreferences pattern as PrivacyPreferences. The stats are
// what QA needs to MEASURE the battery cost (BUILD-1.0.29.md §device-
// test): listening uptime, detections, restarts, last start/stop.
// No estimate is recorded here — the numbers come from Ali's phone.
package com.example.wakeword

import androidx.core.content.edit

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * حساسية كلمة التنبيه بلا تعقيد (1.1.4): ثلاث درجات فقط،
 * عتبتها هي عتبة نتيجة الكاشف نفسها. منخفضة = تنبيهات
 * كاذبة أقل وقد تفوّت نداءً خافتًا؛ عالية = تلتقط الخافت
 * وقد تنبّه من كلام مشابه. المتوازنة هي الافتراضية السابقة.
 */
enum class WakeSensitivity(
    val threshold: Float,
    val labelAr: String,
    val hintAr: String
) {
    LOW(0.65f, "منخفضة", "تنبيهات كاذبة أقل"),
    BALANCED(0.5f, "متوازنة", "الافتراضية"),
    HIGH(0.35f, "عالية", "تلتقط النداء الخافت")
}

class WakeWordPreferences(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _sensitivity = MutableStateFlow(readSensitivity())
    val sensitivity: StateFlow<WakeSensitivity> = _sensitivity.asStateFlow()

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == KEY_ENABLED) {
            _enabled.value = prefs.getBoolean(KEY_ENABLED, false)
        }
        if (key == KEY_SENSITIVITY) {
            _sensitivity.value = readSensitivity()
        }
    }

    private fun readSensitivity(): WakeSensitivity =
        runCatching {
            WakeSensitivity.valueOf(
                prefs.getString(KEY_SENSITIVITY, null) ?: ""
            )
        }.getOrDefault(WakeSensitivity.BALANCED)

    fun sensitivity(): WakeSensitivity = readSensitivity()

    fun setSensitivity(sensitivity: WakeSensitivity) {
        prefs.edit { putString(KEY_SENSITIVITY, sensitivity.name) }
        _sensitivity.value = sensitivity
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
    }

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_ENABLED, enabled)
        }
        _enabled.value = enabled
    }

    // --- Battery-measurement stats (QA reads these, §device-test) ---

    /** Total time the service held the microphone, milliseconds. */
    fun totalListeningMs(): Long = prefs.getLong(KEY_LISTENING_MS, 0L)

    /** Wake detections since install. */
    fun totalDetections(): Long = prefs.getLong(KEY_DETECTIONS, 0L)

    /** Service (re)starts since install — XOS kills show up here. */
    fun totalRestarts(): Long = prefs.getLong(KEY_RESTARTS, 0L)

    fun lastStartedMs(): Long = prefs.getLong(KEY_LAST_STARTED_MS, 0L)
    fun lastStoppedMs(): Long = prefs.getLong(KEY_LAST_STOPPED_MS, 0L)
    fun lastWakeMs(): Long = prefs.getLong(KEY_LAST_WAKE_MS, 0L)

    /** Call when the service starts listening (also on every restart). */
    fun recordStarted() {
        prefs.edit {
            putLong(KEY_LAST_STARTED_MS, System.currentTimeMillis())
            putLong(KEY_RESTARTS, totalRestarts() + 1)
        }
    }

    /** Call when the service stops listening; adds the session uptime. */
    fun recordStopped() {
        val now = System.currentTimeMillis()
        val started = lastStartedMs()
        val sessionMs = if (started > 0) (now - started).coerceAtLeast(0L) else 0L
        prefs.edit {
            putLong(KEY_LAST_STOPPED_MS, now)
            putLong(KEY_LISTENING_MS, totalListeningMs() + sessionMs)
        }
    }

    fun recordWakeDetected() {
        prefs.edit {
            putLong(KEY_LAST_WAKE_MS, System.currentTimeMillis())
            putLong(KEY_DETECTIONS, totalDetections() + 1)
        }
    }

    companion object {
        const val PREFS_NAME = "wakeel_wakeword_settings"
        const val KEY_ENABLED = "wakeword_enabled"
        const val KEY_SENSITIVITY = "wakeword_sensitivity"
        const val KEY_LISTENING_MS = "wakeword_listening_ms_total"
        const val KEY_DETECTIONS = "wakeword_detections_total"
        const val KEY_RESTARTS = "wakeword_restarts_total"
        const val KEY_LAST_STARTED_MS = "wakeword_last_started_ms"
        const val KEY_LAST_STOPPED_MS = "wakeword_last_stopped_ms"
        const val KEY_LAST_WAKE_MS = "wakeword_last_wake_ms"
    }
}
