package com.example.executor

import com.example.model.ScreenSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 2: per-step loop state + deterministic verification. */
class PerStepTaskLoopTest {

    private fun snap(pkg: String, vararg texts: String) =
        ScreenSnapshot(packageName = pkg, visibleTexts = texts.toList())

    @Test
    fun state_carriesGoalCompletedAndReadValues() {
        val s = TaskLoopState("افتح الإعدادات", listOf("فتح", "بحث"))
            .recordCompleted("فتح الإعدادات")
            .recordRead("الواي فاي مفعّل")
        val text = s.toPromptText()
        assertTrue(text.contains("افتح الإعدادات"))
        assertTrue(text.contains("الواي فاي مفعّل"))
        assertTrue(text.contains("قائمة تحقق"))
    }

    @Test
    fun loopDetection_sameActionSameScreen() {
        val fp = actionFingerprint("tap_element:3", snap("a.b", "ابدأ"))
        val s = TaskLoopState("هدف").recordDecision(fp)
        assertTrue(s.isLooping(fp))
        assertFalse(s.isLooping(actionFingerprint("tap_element:4", snap("a.b", "ابدأ"))))
    }

    @Test
    fun budget_exhausts() {
        var s = TaskLoopState("هدف", maxDecisions = 2)
        s = s.recordDecision("a").recordDecision("b")
        assertTrue(s.budgetExhausted)
    }

    @Test
    fun verify_packageChangeIsChanged() {
        val v = verifyDeterministically(snap("a.b", "x"), snap("c.d", "x"))
        assertEquals(DeterministicVerdict.CHANGED, v.verdict)
    }

    @Test
    fun verify_identicalIsNoChange() {
        val v = verifyDeterministically(snap("a.b", "ابدأ", "إعدادات"), snap("a.b", "إعدادات", "ابدأ"))
        assertEquals(DeterministicVerdict.NO_CHANGE, v.verdict)
    }

    @Test
    fun verify_expectedHintAppears() {
        val v = verifyDeterministically(snap("a.b", "بحث"), snap("a.b", "بحث", "نتيجة"), "نتيجة")
        assertEquals(DeterministicVerdict.CHANGED, v.verdict)
        assertTrue(v.appearedTexts.contains("نتيجة"))
    }

    @Test
    fun verify_missingSnapshotAmbiguous() {
        assertEquals(
            DeterministicVerdict.AMBIGUOUS,
            verifyDeterministically(null, snap("a.b", "x")).verdict
        )
    }

    @Test
    fun screenLoopActions_excludeDeterministicLocal() {
        assertTrue(isScreenLoopAction("TAP_ELEMENT"))
        assertTrue(isScreenLoopAction("OPEN_APP"))
        assertFalse(isScreenLoopAction("SET_ALARM"))
        assertFalse(isScreenLoopAction("SET_BRIGHTNESS"))
    }
}
