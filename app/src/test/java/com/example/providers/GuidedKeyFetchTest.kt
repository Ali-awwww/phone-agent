package com.example.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.0.88: جلب مفتاح المزوّد بمساعدة الوكيل — توقف عند
 * الخطوات الحساسة، لا قراءة/تسجيل سر، روابط رسمية فقط،
 * إلغاء في أي لحظة. بلا شبكة وبلا مفتاح حقيقي.
 */
class GuidedKeyFetchTest {

    @Test
    fun `official urls only for presets and any provider name`() {
        val groq = FreeProviders.PRESETS[0]
        val openRouter = FreeProviders.PRESETS[1]
        assertTrue(GuidedKeyFetch.isAvailable(groq))
        assertTrue(GuidedKeyFetch.isAvailable(openRouter))
        assertEquals(
            "https://console.groq.com/keys",
            GuidedKeyFetch.officialUrl(groq)
        )
        assertEquals(
            "https://openrouter.ai/keys",
            GuidedKeyFetch.officialUrl(openRouter)
        )
        val custom = FreeProviderConfig(
            id = "custom-x", nameAr = "مخصص",
            baseUrl = "https://api.example.com/v1",
            model = "free-1", preset = false
        )
        assertFalse(GuidedKeyFetch.isAvailable(custom))
        assertNull(GuidedKeyFetch.officialUrl(custom))
        // 1.0.91: مخصص بصفحة صالحة له جلب موجَّه بنفس الحدود.
        val customWithPage = custom.copy(
            keyPageUrl = "https://example.com/keys"
        )
        assertTrue(GuidedKeyFetch.isAvailable(customWithPage))
        assertEquals(
            "https://example.com/keys",
            GuidedKeyFetch.officialUrl(customWithPage)
        )
        // الخطوات لأي مزوّد باسمه، لا Groq وحده.
        assertTrue(
            GuidedKeyFetch.steps("OpenRouter")
                .first().titleAr.contains("OpenRouter")
        )
        assertEquals(4, GuidedKeyFetch.steps("Groq").size)
    }

    @Test
    fun `stops at every sensitive step`() {
        assertEquals(
            GuidedKeyFetch.StopReason.LOGIN,
            GuidedKeyFetch.classifyLabels(listOf("Sign in"))
        )
        assertEquals(
            GuidedKeyFetch.StopReason.PASSWORD,
            GuidedKeyFetch.classifyLabels(listOf("Password"))
        )
        assertEquals(
            GuidedKeyFetch.StopReason.OTP,
            GuidedKeyFetch.classifyLabels(
                listOf("Enter verification code")
            )
        )
        assertEquals(
            GuidedKeyFetch.StopReason.CAPTCHA,
            GuidedKeyFetch.classifyLabels(listOf("I'm not a robot"))
        )
        assertEquals(
            GuidedKeyFetch.StopReason.SIGN_UP,
            GuidedKeyFetch.classifyLabels(listOf("Create account"))
        )
        assertEquals(
            GuidedKeyFetch.StopReason.CREATE_KEY,
            GuidedKeyFetch.classifyLabels(listOf("Create API key"))
        )
        assertNull(
            GuidedKeyFetch.classifyLabels(
                listOf("API Keys", "Documentation", "Models")
            )
        )
    }

    @Test
    fun `visible key detected by presence never returned`() {
        val fake = "gsk_" + "A".repeat(24)
        val reason = GuidedKeyFetch.classifyLabels(
            listOf("Your key", fake)
        )
        assertEquals(GuidedKeyFetch.StopReason.KEY_VISIBLE, reason)
        // النتيجة تصنيف فقط — رسالتها لا تحوي أي جزء من السر.
        assertFalse(reason!!.messageAr.contains(fake))
        assertFalse(reason.messageAr.contains("gsk_"))
    }

    @Test
    fun `session cancels anytime and locks on stop`() {
        val session = GuidedKeyFetch.Session("groq")
        assertTrue(session.active)
        assertNull(session.observe(listOf("API Keys")))
        assertTrue(session.active)
        assertEquals(
            GuidedKeyFetch.StopReason.PASSWORD,
            session.observe(listOf("Password"))
        )
        assertFalse(session.active)
        // لا استئناف تلقائي بعد توقف حساس.
        assertEquals(
            GuidedKeyFetch.StopReason.PASSWORD,
            session.observe(listOf("API Keys"))
        )

        val cancelled = GuidedKeyFetch.Session("openrouter")
        cancelled.cancel()
        assertFalse(cancelled.active)
        assertNull(cancelled.observe(listOf("Sign in")))
    }
}
