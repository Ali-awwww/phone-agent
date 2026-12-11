package com.example.ui

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.0.70: منطق تنظيف شاشة الأوامر — شريط حالة وصف سريع وترويسة ووقت. */
class CommandsCleanPolicyTest {

    @Test
    fun statusStripCriticalOnlyWhenDisconnectedAndNotDismissed() {
        assertEquals(
            CommandsCleanPolicy.StatusStripMode.CRITICAL,
            CommandsCleanPolicy.statusStripMode(
                isAccessibilityConnected = false,
                isAccessibilityAlertDismissed = false
            )
        )
        // إغلاق التنبيه يضغط الشريط ولا يخفي الحالة من التوسيع.
        assertEquals(
            CommandsCleanPolicy.StatusStripMode.READY,
            CommandsCleanPolicy.statusStripMode(
                isAccessibilityConnected = false,
                isAccessibilityAlertDismissed = true
            )
        )
        assertEquals(
            CommandsCleanPolicy.StatusStripMode.READY,
            CommandsCleanPolicy.statusStripMode(
                isAccessibilityConnected = true,
                isAccessibilityAlertDismissed = false
            )
        )
    }

    @Test
    fun quickRowHidesWhileTypingOrSearching() {
        assertTrue(CommandsCleanPolicy.quickRowVisible("", isSearchOpen = false))
        assertTrue(CommandsCleanPolicy.quickRowVisible("  ", isSearchOpen = false))
        assertFalse(CommandsCleanPolicy.quickRowVisible("افتح", isSearchOpen = false))
        assertFalse(CommandsCleanPolicy.quickRowVisible("", isSearchOpen = true))
        assertFalse(CommandsCleanPolicy.quickRowVisible("افتح", isSearchOpen = true))
    }

    @Test
    fun senderHeaderOnlyOnSpeakerChangeOrSpecialLabel() {
        // أول رسالة: ترويسة.
        assertTrue(
            CommandsCleanPolicy.showSenderHeader(null, "AGENT", isSpecialLabel = false)
        )
        // ردّان متتاليان من الوكيل: الثاني بلا ترويسة مكررة.
        assertFalse(
            CommandsCleanPolicy.showSenderHeader("AGENT", "AGENT", isSpecialLabel = false)
        )
        // بعد رسالة علي: الترويسة تعود.
        assertTrue(
            CommandsCleanPolicy.showSenderHeader("USER", "AGENT", isSpecialLabel = false)
        )
        // نوع خاص (إيقاف/قراءة شاشة) عنوانه معلومة: يظهر دائمًا.
        assertTrue(
            CommandsCleanPolicy.showSenderHeader("AGENT", "AGENT", isSpecialLabel = true)
        )
    }

    @Test
    fun mergedQuickCommandsFavoritesFirstPresetsDeduped() {
        val merged = CommandsCleanPolicy.mergedQuickCommands(
            favorites = listOf("لخّص يومي", "افتح واتساب"),
            presets = listOf("الروتين الصباحي", "لخص يومي", "ذكّرني")
        )
        assertEquals(
            listOf(
                CommandsCleanPolicy.QuickCommand("لخّص يومي", true),
                CommandsCleanPolicy.QuickCommand("افتح واتساب", true),
                CommandsCleanPolicy.QuickCommand("الروتين الصباحي", false),
                CommandsCleanPolicy.QuickCommand("ذكّرني", false)
            ),
            merged
        )
        // بلا مفضلة: الاقتراحات وحدها؛ وبلا الاثنين: فارغ.
        assertEquals(
            2,
            CommandsCleanPolicy.mergedQuickCommands(
                emptyList(), listOf("أ", "ب")
            ).size
        )
        assertTrue(
            CommandsCleanPolicy.mergedQuickCommands(emptyList(), emptyList())
                .isEmpty()
        )
    }

    @Test
    fun chatTimeReadableLatinDigitsWithArabicPeriod() {
        val zone = TimeZone.getTimeZone("Asia/Damascus")
        fun at(hour: Int, minute: Int): Long =
            Calendar.getInstance(zone).apply {
                set(2026, Calendar.DECEMBER, 11, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

        assertEquals(
            "\u206607:17\u2069 ص",
            CommandsCleanPolicy.formatChatTime(at(7, 17), zone)
        )
        assertEquals(
            "\u206612:05\u2069 م",
            CommandsCleanPolicy.formatChatTime(at(12, 5), zone)
        )
        assertEquals(
            "\u206611:59\u2069 م",
            CommandsCleanPolicy.formatChatTime(at(23, 59), zone)
        )
        assertEquals(
            "\u206612:00\u2069 ص",
            CommandsCleanPolicy.formatChatTime(at(0, 0), zone)
        )
    }
}
