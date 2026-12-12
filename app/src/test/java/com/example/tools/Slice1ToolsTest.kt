package com.example.tools

import com.example.model.ScreenSnapshot
import com.example.model.StepActionType
import com.example.service.GameElementBound
import com.example.service.GameScreenObservation
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 1: constrained tap_at, vocabulary, rich observation, stability. */
class Slice1ToolsTest {

    private fun call(json: String) = parseToolCallJson(JSONObject(json))

    @Test
    fun tapAt_parsesPercentAndMaps() {
        val c = call("""{"name":"tap_at","args":{"x_percent":50,"y_percent":80,"reason":"زر ابدأ"}}""")
        assertEquals("tap_at", c?.name)
        val step = toolCallToStep(c!!, 1)
        assertEquals(StepActionType.TAP_AT, step?.actionType)
        assertEquals("50,80", step?.targetQueryOrText)
    }

    @Test
    fun tapAt_rejectsEdgePercents() {
        assertNull(call("""{"name":"tap_at","args":{"x_percent":0,"y_percent":50,"reason":"x"}}"""))
        assertNull(call("""{"name":"tap_at","args":{"x_percent":50,"y_percent":100,"reason":"x"}}"""))
        assertNull(call("""{"name":"tap_at","args":{"x_percent":50,"y_percent":50}}"""))
    }

    @Test
    fun dragAt_parsesFourPercents() {
        val c = call(
            """{"name":"drag_at","args":{"from_x_percent":30,"from_y_percent":50,""" +
                """"to_x_percent":70,"to_y_percent":50,"reason":"مطابقة"}}"""
        )
        assertEquals("30,50,70,50", toolCallToStep(c!!, 2)?.targetQueryOrText)
    }

    @Test
    fun vocabulary_enterRecentsScrollSearch() {
        assertEquals(
            StepActionType.PRESS_ENTER,
            toolCallToStep(call("""{"name":"press_enter","args":{}}""")!!, 1)?.actionType
        )
        assertEquals(
            StepActionType.OPEN_RECENTS,
            toolCallToStep(call("""{"name":"open_recents","args":{}}""")!!, 1)?.actionType
        )
        val search = call("""{"name":"scroll_search","args":{"label":"الإعدادات المتقدمة"}}""")
        assertEquals(StepActionType.SCROLL_SEARCH, toolCallToStep(search!!, 1)?.actionType)
    }

    @Test
    fun inputText_modes() {
        val append = call(
            """{"name":"input_text","args":{"element_index":3,"text":"سلام","mode":"append"}}"""
        )
        assertEquals("index:3:append", toolCallToStep(append!!, 1)?.targetQueryOrText)
        // clear needs no text; replace/append do.
        assertTrue(
            call("""{"name":"input_text","args":{"element_index":3,"mode":"clear"}}""") != null
        )
        assertNull(call("""{"name":"input_text","args":{"element_index":3}}"""))
        assertNull(
            call("""{"name":"input_text","args":{"element_index":3,"text":"x","mode":"bogus"}}""")
        )
    }

    @Test
    fun sparseTree_gate() {
        assertTrue(isSparseTree(clickableCount = 0, namedNodeCount = 0, isGame = false))
        assertTrue(isSparseTree(clickableCount = 9, namedNodeCount = 9, isGame = true))
        assertTrue(isSparseTree(clickableCount = 2, namedNodeCount = 5, isGame = false))
        assertFalse(isSparseTree(clickableCount = 8, namedNodeCount = 8, isGame = false))
    }

    @Test
    fun fingerprint_stableAndSensitive() {
        val a = screenFingerprint("com.x", listOf("أ", "ب"), listOf("زر"), 10)
        val b = screenFingerprint("com.x", listOf("أ", "ب"), listOf("زر"), 10)
        val c = screenFingerprint("com.x", listOf("أ", "ج"), listOf("زر"), 10)
        assertEquals(a, b)
        assertNotEquals(a, c)
    }

    @Test
    fun richObservation_duplicatesAndStates() {
        fun el(label: String, y: Float, checked: Boolean = false) = GameElementBound(
            label = label, centerXRatio = 0.5f, centerYRatio = y,
            isClickable = true, isChecked = checked,
            leftRatio = 0.1f, topRatio = y - 0.02f,
            rightRatio = 0.9f, bottomRatio = y + 0.02f
        )
        val obs = GameScreenObservation(
            snapshot = ScreenSnapshot(packageName = "com.x"),
            elements = listOf(el("حذف", 0.1f), el("حذف", 0.9f), el("واي فاي", 0.5f, checked = true))
        )
        val text = obs.toIndexedPromptText()
        assertTrue(text.contains("نسخة 1"))
        assertTrue(text.contains("نسخة 2"))
        assertTrue(text.contains("أسفل الشاشة"))
        assertTrue(text.contains("مفعّل"))
        assertTrue(text.contains("حدود"))
    }

    // 1.1.7: تكرار التذكير يصل من الأداة إلى الخطوة.
    @Test
    fun setReminder_recurrenceReachesStep() {
        val weekly = call(
            """{"name":"set_reminder","args":{"title":"رياضة","hour":8,"minute":0,"recurrence":"WEEKLY:2,4"}}"""
        )
        val step = toolCallToStep(weekly!!, 1)
        assertEquals(StepActionType.SET_REMINDER, step?.actionType)
        assertEquals("WEEKLY:2,4", step?.recurrencePattern)
        assertEquals(8, step?.hour)
        val oneOff = call(
            """{"name":"set_reminder","args":{"title":"دواء","hour":9,"minute":30}}"""
        )
        assertEquals("", toolCallToStep(oneOff!!, 1)?.recurrencePattern)
    }
}
