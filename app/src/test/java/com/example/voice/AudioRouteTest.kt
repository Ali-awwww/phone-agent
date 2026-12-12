package com.example.voice

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.1.15: وجهة صوت معلنة — بلوتوث عند وجود سماعة، هاتف غير ذلك. */
class AudioRouteTest {

    @Test
    fun bluetoothHeadsetRoutesToBluetooth() {
        assertEquals(
            AudioRoute.BLUETOOTH,
            chooseAudioRoute(listOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
        )
        assertEquals(
            AudioRoute.BLUETOOTH,
            chooseAudioRoute(
                listOf(
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                )
            )
        )
        assertEquals(
            AudioRoute.BLUETOOTH,
            chooseAudioRoute(listOf(26)) // TYPE_BLE_HEADSET (API 31)
        )
    }

    @Test
    fun noBluetoothFallsBackToPhone() {
        assertEquals(AudioRoute.PHONE, chooseAudioRoute(emptyList()))
        assertEquals(
            AudioRoute.PHONE,
            chooseAudioRoute(
                listOf(
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                    AudioDeviceInfo.TYPE_BUILTIN_MIC,
                    AudioDeviceInfo.TYPE_WIRED_HEADSET
                )
            )
        )
    }

    @Test
    fun bluetoothMicOnlyWithScoChannel() {
        assertTrue(hasBluetoothMic(listOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)))
        assertTrue(hasBluetoothMic(listOf(26)))
        // A2DP نطق فقط بلا ميكروفون — لا نفتح SCO وهميًا.
        assertFalse(hasBluetoothMic(listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)))
        assertFalse(hasBluetoothMic(emptyList()))
    }

    @Test
    fun routeLabelsDeclaredInArabic() {
        assertEquals(
            "أسمعك الآن — عبر سماعة بلوتوث، تحدث",
            AudioRouter.listeningPhaseAr(AudioRoute.BLUETOOTH)
        )
        assertEquals(
            "أسمعك الآن — عبر الهاتف، تحدث",
            AudioRouter.listeningPhaseAr(AudioRoute.PHONE)
        )
        assertEquals(
            "أتكلم عبر سماعة بلوتوث",
            AudioRouter.speakingRouteAr(AudioRoute.BLUETOOTH)
        )
    }
}
