package com.example.system

import com.example.executor.InterruptedTask
import com.example.widget.WidgetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ودجت + اختصارات + إشعار إيقاف: توجيه وحالة وخنق تحديث. */
class SystemPresenceTest {

    @Test
    fun entryDestinationParsesKnownValues() {
        assertEquals(EntryDestination.VOICE, EntryDestination.fromExtra("voice"))
        assertEquals(EntryDestination.PLAY, EntryDestination.fromExtra("play"))
        assertEquals(EntryDestination.THEMES, EntryDestination.fromExtra("themes"))
        assertEquals(
            EntryDestination.COMMANDS, EntryDestination.fromExtra("commands")
        )
    }

    @Test
    fun entryDestinationRejectsUnknownAndMissing() {
        assertNull(EntryDestination.fromExtra(null))
        assertNull(EntryDestination.fromExtra(""))
        assertNull(EntryDestination.fromExtra("settings"))
        assertNull(EntryDestination.fromExtra("VOICE"))
    }

    @Test
    fun entryDestinationRoutesToRealTabs() {
        assertEquals("themes", EntryDestination.THEMES.route)
        assertEquals("commands", EntryDestination.VOICE.route)
        assertEquals("commands", EntryDestination.PLAY.route)
        assertEquals("commands", EntryDestination.COMMANDS.route)
    }

    private fun task(step: Int, total: Int, updatedAtMs: Long) = InterruptedTask(
        commandAr = "افتح الإعدادات",
        stepNumber = step,
        totalSteps = total,
        startedAtMs = updatedAtMs - 60_000,
        updatedAtMs = updatedAtMs
    )

    @Test
    fun widgetStatusReadyWithoutTask() {
        assertEquals("جاهز لأمرك", WidgetStatus.statusAr(null, 1_000_000L))
    }

    @Test
    fun widgetStatusShowsRunningStepWhenFresh() {
        val now = 10_000_000L
        assertEquals(
            "يعمل الآن — الخطوة 2 من 5",
            WidgetStatus.statusAr(task(2, 5, now - 30_000), now)
        )
    }

    @Test
    fun widgetStatusDoesNotLieAboutStaleTask() {
        val now = 10_000_000L
        val stale = task(2, 5, now - WidgetStatus.FRESH_WINDOW_MS - 1)
        assertEquals("جاهز لأمرك", WidgetStatus.statusAr(stale, now))
    }

    @Test
    fun widgetStatusClampsStepIntoRange() {
        val now = 10_000_000L
        assertEquals(
            "يعمل الآن — الخطوة 3 من 3",
            WidgetStatus.statusAr(task(9, 3, now), now)
        )
    }

    @Test
    fun tileRunningStateMatchesWidgetFreshness() {
        val now = 10_000_000L
        // نفس مصدر حالة الودجت: حديث = يعمل، قديم/غائب = جاهز.
        assertTrue(WidgetStatus.isRunning(task(1, 3, now - 1_000), now))
        assertFalse(
            WidgetStatus.isRunning(
                task(1, 3, now - WidgetStatus.FRESH_WINDOW_MS - 1), now
            )
        )
        assertFalse(WidgetStatus.isRunning(null, now))
        assertFalse(WidgetStatus.isRunning(task(1, 3, now + 1_000), now))
    }

    @Test
    fun notificationThrottleSkipsSameAndBlankText() {
        assertFalse(
            NotificationUpdateThrottle.shouldUpdate(1_000, 99_000, "أ", "أ")
        )
        assertFalse(
            NotificationUpdateThrottle.shouldUpdate(1_000, 99_000, "أ", "  ")
        )
    }

    @Test
    fun notificationThrottleEnforcesMinInterval() {
        assertFalse(
            NotificationUpdateThrottle.shouldUpdate(10_000, 11_000, "أ", "ب")
        )
        assertTrue(
            NotificationUpdateThrottle.shouldUpdate(10_000, 12_000, "أ", "ب")
        )
        assertTrue(
            NotificationUpdateThrottle.shouldUpdate(0, 500, null, "ب")
        )
    }
}
