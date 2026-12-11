package com.example.quiet

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.0.66 — ساعات الهدوء: افتراضيًا مطفأة، نافذة تعبر
 * منتصف الليل، حدود بداية شاملة ونهاية غير شاملة، تساوي
 * الوقتين بلا نافذة، والكتم للسرد وإشعار الاكتمال فقط —
 * الموافقة الحساسة وإشعار التنفيذ وأمر علي لا تُكتم أبدًا.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuietHoursTest {

    private lateinit var context: Context

    private fun at(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(QuietHoursStore.PREFS, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun `الافتراضي مطفأ والنافذة 23 إلى 7`() {
        val store = QuietHoursStore(context)
        val settings = store.settings()
        assertFalse("الهدوء يجب أن يكون مطفأً افتراضيًا", settings.enabled)
        assertEquals(at(23), settings.startMinute)
        assertEquals(at(7), settings.endMinute)
        assertFalse(store.isActiveNow())
    }

    @Test
    fun `نافذة عابرة لمنتصف الليل تعمل بالاتجاهين`() {
        val settings = QuietHoursSettings(
            enabled = true, startMinute = at(23), endMinute = at(7)
        )
        assertTrue(QuietHoursPolicy.isActive(settings, at(23, 30)))
        assertTrue(QuietHoursPolicy.isActive(settings, at(0)))
        assertTrue(QuietHoursPolicy.isActive(settings, at(3, 15)))
        assertTrue(QuietHoursPolicy.isActive(settings, at(6, 59)))
        assertFalse(QuietHoursPolicy.isActive(settings, at(12)))
        assertFalse(QuietHoursPolicy.isActive(settings, at(22, 59)))
    }

    @Test
    fun `الحدود تماما بداية شاملة ونهاية غير شاملة`() {
        val crossing = QuietHoursSettings(
            enabled = true, startMinute = at(23), endMinute = at(7)
        )
        assertTrue(
            "عند البداية تمامًا يبدأ الهدوء",
            QuietHoursPolicy.isActive(crossing, at(23))
        )
        assertFalse(
            "عند النهاية تمامًا ينتهي الهدوء",
            QuietHoursPolicy.isActive(crossing, at(7))
        )
        val sameDay = QuietHoursSettings(
            enabled = true, startMinute = at(13), endMinute = at(15)
        )
        assertTrue(QuietHoursPolicy.isActive(sameDay, at(13)))
        assertTrue(QuietHoursPolicy.isActive(sameDay, at(14, 59)))
        assertFalse(QuietHoursPolicy.isActive(sameDay, at(15)))
        assertFalse(QuietHoursPolicy.isActive(sameDay, at(12, 59)))
    }

    @Test
    fun `المطفأ لا يفعّل الهدوء أبدا وتساوي الوقتين بلا نافذة`() {
        val off = QuietHoursSettings(
            enabled = false, startMinute = at(23), endMinute = at(7)
        )
        assertFalse(QuietHoursPolicy.isActive(off, at(2)))
        val equal = QuietHoursSettings(
            enabled = true, startMinute = at(23), endMinute = at(23)
        )
        assertFalse(QuietHoursPolicy.isActive(equal, at(23)))
        assertFalse(QuietHoursPolicy.isActive(equal, at(0)))
        assertTrue(
            QuietHoursPolicy.statusAr(equal, at(23))
                .contains("لا نافذة")
        )
    }

    @Test
    fun `الكتم للسرد وإشعار الاكتمال فقط لا للموافقة الحساسة`() {
        assertTrue(
            QuietHoursPolicy.shouldSuppress(
                QuietEffect.STEP_NARRATION, quietActive = true
            )
        )
        assertTrue(
            QuietHoursPolicy.shouldSuppress(
                QuietEffect.COMPLETION_NOTIFICATION, quietActive = true
            )
        )
        // السلامة والتحكم وأمر علي نفسه: لا كتم أبدًا.
        assertFalse(
            QuietHoursPolicy.shouldSuppress(
                QuietEffect.SENSITIVE_APPROVAL, quietActive = true
            )
        )
        assertFalse(
            QuietHoursPolicy.shouldSuppress(
                QuietEffect.EXECUTION_NOTIFICATION, quietActive = true
            )
        )
        assertFalse(
            QuietHoursPolicy.shouldSuppress(
                QuietEffect.USER_COMMAND, quietActive = true
            )
        )
        // خارج النافذة لا يُكتم شيء.
        QuietEffect.entries.forEach { effect ->
            assertFalse(
                QuietHoursPolicy.shouldSuppress(effect, quietActive = false)
            )
        }
    }

    @Test
    fun `الحالة صادقة مطفأ وفعّال الآن ويبدأ لاحقا`() {
        val on = QuietHoursSettings(
            enabled = true, startMinute = at(23), endMinute = at(7)
        )
        assertEquals(
            "الهدوء فعّال الآن حتى \u206607:00\u2069.",
            QuietHoursPolicy.statusAr(on, at(2))
        )
        assertEquals(
            "يبدأ الهدوء \u206623:00\u2069 وينتهي \u206607:00\u2069.",
            QuietHoursPolicy.statusAr(on, at(12))
        )
        assertEquals(
            "ساعات الهدوء مطفأة.",
            QuietHoursPolicy.statusAr(on.copy(enabled = false), at(2))
        )
        assertEquals("\u206607:05\u2069", QuietHoursPolicy.formatMinute(at(7, 5)))
        assertEquals("\u206623:00\u2069", QuietHoursPolicy.formatMinute(at(23)))
    }

    @Test
    fun `الإعداد يُحفظ ويُقرأ والقيم الشاذة تُقيّد`() {
        val store = QuietHoursStore(context)
        store.setEnabled(true)
        store.setStartMinute(at(22, 30))
        store.setEndMinute(at(6, 15))
        val settings = QuietHoursStore(context).settings()
        assertTrue(settings.enabled)
        assertEquals(at(22, 30), settings.startMinute)
        assertEquals(at(6, 15), settings.endMinute)
        store.setStartMinute(99_999)
        store.setEndMinute(-5)
        val clamped = store.settings()
        assertEquals(1439, clamped.startMinute)
        assertEquals(0, clamped.endMinute)
    }
}
