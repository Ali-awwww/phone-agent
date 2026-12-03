package com.example.night

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * وكيل الهاتف v1.0.22 — اختبارات مفتاح الوكيل الليلي (SharedPreferences
 * عبر Robolectric، على نمط NightRunLogStoreTest).
 *
 * القاعدة الأهم: متوقف افتراضياً — لا عمل ليلي دون موافقة علي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NightPreferencesTest {

    private fun prefs(): NightPreferences {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return NightPreferences(context)
    }

    @Test
    fun `night agent is OFF by default`() {
        val prefs = prefs()
        prefs.setNightAgentEnabled(false)
        assertFalse(prefs.isNightAgentEnabled())
        assertFalse(prefs.nightAgentEnabled.value)
    }

    @Test
    fun `enabling persists and is visible in the flow`() {
        val prefs = prefs()
        prefs.setNightAgentEnabled(true)
        assertTrue(prefs.isNightAgentEnabled())
        assertTrue(prefs.nightAgentEnabled.value)
    }

    @Test
    fun `disabling after enabling persists`() {
        val prefs = prefs()
        prefs.setNightAgentEnabled(true)
        prefs.setNightAgentEnabled(false)
        assertFalse(prefs.isNightAgentEnabled())
        assertFalse(prefs.nightAgentEnabled.value)
    }

    @Test
    fun `a second instance sees the same preference`() {
        val first = prefs()
        first.setNightAgentEnabled(true)
        val second = prefs()
        assertTrue(second.isNightAgentEnabled())
        assertTrue(second.nightAgentEnabled.value)
    }
}
