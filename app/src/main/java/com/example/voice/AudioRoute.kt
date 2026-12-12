package com.example.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * وجهة الصوت المعلنة (1.1.15): سماعة بلوتوث موصولة أم الهاتف.
 * شكوى منافسين موثقة: صوت لا يعمل عبر بلوتوث. هنا التوجيه صريح:
 * الاستماع يفتح قناة SCO لميكروفون السماعة إن وُجدت، والنطق يتبع
 * وجهة النظام المعلنة، والرجوع للهاتف تلقائي عند غياب السماعة أو
 * فشل القناة. لا أسماء أجهزة تُقرأ (لا إذن بلوتوث جديد) — أنواع فقط.
 */
enum class AudioRoute(val labelAr: String) {
    BLUETOOTH("سماعة بلوتوث"),
    PHONE("الهاتف")
}

/** اختيار الوجهة من أنواع الأجهزة — نقي قابل للاختبار. */
internal fun chooseAudioRoute(deviceTypes: Collection<Int>): AudioRoute {
    val bluetoothTypes = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        // TYPE_HEARING_AID (API 28) قيمته 23، وTYPE_BLE_HEADSET
        // (API 31) قيمته 26 — ثوابت حرفية بلا تحذير InlinedApi.
        23,
        26
    )
    return if (deviceTypes.any { it in bluetoothTypes }) {
        AudioRoute.BLUETOOTH
    } else {
        AudioRoute.PHONE
    }
}

/** هل توجد قناة ميكروفون بلوتوث (SCO) للاستماع عبر السماعة؟ */
internal fun hasBluetoothMic(deviceTypes: Collection<Int>): Boolean =
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO in deviceTypes || 26 in deviceTypes

class AudioRouter(context: Context) {
    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var scoStarted = false
    private var previousMode: Int? = null

    private fun deviceTypes(): List<Int> = runCatching {
        audioManager?.getDevices(
            AudioManager.GET_DEVICES_INPUTS or AudioManager.GET_DEVICES_OUTPUTS
        )
            ?.map { it.type }.orEmpty()
    }.getOrDefault(emptyList())

    /** الوجهة الحالية المعلنة للمستخدم. */
    fun currentRoute(): AudioRoute = chooseAudioRoute(deviceTypes())

    /**
     * بدء الاستماع عبر ميكروفون السماعة إن وُجدت قناة SCO.
     * يرجع الوجهة الفعلية بعد المحاولة — فشل القناة = الهاتف بصدق.
     */
    fun beginListeningRoute(): AudioRoute {
        val types = deviceTypes()
        if (!hasBluetoothMic(types)) return currentRoute()
        val manager = audioManager ?: return AudioRoute.PHONE
        return runCatching {
            previousMode = manager.mode
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            manager.startBluetoothSco()
            @Suppress("DEPRECATION")
            manager.isBluetoothScoOn = true
            scoStarted = true
            AudioRoute.BLUETOOTH
        }.getOrDefault(AudioRoute.PHONE)
    }

    /** إنهاء قناة SCO وإرجاع وضع الصوت كما كان. آمن عند التكرار. */
    fun endListeningRoute() {
        if (!scoStarted) return
        scoStarted = false
        val manager = audioManager ?: return
        runCatching {
            @Suppress("DEPRECATION")
            manager.isBluetoothScoOn = false
            @Suppress("DEPRECATION")
            manager.stopBluetoothSco()
            previousMode?.let { manager.mode = it }
        }
        previousMode = null
    }

    companion object {
        /** نص الوجهة لمرحلة الاستماع: «أسمعك الآن — عبر سماعة بلوتوث». */
        fun listeningPhaseAr(route: AudioRoute): String =
            "أسمعك الآن — عبر ${route.labelAr}، تحدث"

        fun speakingRouteAr(route: AudioRoute): String =
            "أتكلم عبر ${route.labelAr}"
    }
}
