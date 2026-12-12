package com.example.voice

import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.example.wakeword.WakeSampleQuality
import com.example.wakeword.WakeSensitivity
import com.example.wakeword.WakeWordModelFiles
import com.example.wakeword.WakeWordPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.1.4: حساسية كلمة التنبيه وأسباب فشل الاستماع وحكم
 * اختبار الميكروفون — سياسات نقية/مخزن حقيقي، لا رسم.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceWakePolicyTest {

    @Test
    fun sensitivityThresholdsOrderedAndBalancedIsPreviousDefault() {
        assertTrue(
            WakeSensitivity.LOW.threshold >
                WakeSensitivity.BALANCED.threshold
        )
        assertTrue(
            WakeSensitivity.BALANCED.threshold >
                WakeSensitivity.HIGH.threshold
        )
        assertEquals(
            WakeWordModelFiles.SCORE_THRESHOLD,
            WakeSensitivity.BALANCED.threshold
        )
        WakeSensitivity.entries.forEach {
            assertTrue(it.threshold in 0f..1f)
            assertTrue(it.labelAr.isNotBlank())
        }
    }

    @Test
    fun sensitivityPersistsAndDefaultsBalanced() {
        val prefs = WakeWordPreferences(
            ApplicationProvider.getApplicationContext()
        )
        assertEquals(WakeSensitivity.BALANCED, prefs.sensitivity())
        prefs.setSensitivity(WakeSensitivity.HIGH)
        assertEquals(WakeSensitivity.HIGH, prefs.sensitivity())
        assertEquals(WakeSensitivity.HIGH, prefs.sensitivity.value)
        prefs.setSensitivity(WakeSensitivity.BALANCED)
    }

    @Test
    fun recognitionErrorsNameCauseAndFix() {
        val permission = VoiceAssistantManager.recognitionErrorAr(
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
        )
        assertTrue(permission.contains("إذن الميكروفون"))
        val noMatch = VoiceAssistantManager.recognitionErrorAr(
            SpeechRecognizer.ERROR_NO_MATCH
        )
        assertTrue(noMatch.contains("ضجيج"))
        val timeout = VoiceAssistantManager.recognitionErrorAr(
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        )
        assertTrue(timeout.contains("أسمعك الآن"))
        val network = VoiceAssistantManager.recognitionErrorAr(
            SpeechRecognizer.ERROR_NETWORK
        )
        assertTrue(network.contains("شبكة"))
        val language = VoiceAssistantManager.recognitionErrorAr(
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
        )
        assertTrue(language.contains("العربية"))
        val busy = VoiceAssistantManager.recognitionErrorAr(
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY
        )
        assertTrue(busy.contains("مشغول"))
        // كل سبب مميز، لا رسالة عامة واحدة لكل شيء.
        val all = listOf(
            permission, noMatch, timeout, network, language, busy
        )
        assertEquals(all.size, all.toSet().size)
        val unknown = VoiceAssistantManager.recognitionErrorAr(999)
        assertTrue(unknown.contains("999"))
    }

    @Test
    fun micTestVerdictGuidesDistanceAndNoise() {
        // صوت طبيعي مقبول، منخفض يوجّه للتقريب، مشبّع للابتعاد.
        assertTrue(WakeSampleQuality.verdict(1_500, 2_000.0, 9_000).first)
        val quiet = WakeSampleQuality.verdict(1_500, 100.0, 500)
        assertTrue(!quiet.first && quiet.second.contains("قرّب"))
        val loud = WakeSampleQuality.verdict(1_500, 9_000.0, 32_500)
        assertTrue(!loud.first && loud.second.contains("ابتعد"))
    }
}
