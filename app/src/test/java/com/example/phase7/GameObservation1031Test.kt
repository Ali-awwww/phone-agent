package com.example.phase7

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.example.service.PhoneAgentAccessibilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.0.31 — G6 (RESEARCH-1.0.31 §4.2): the traverse itself is untouched
 * by the P0-1 fix (filtering happens at the ROOT, never inside
 * traverse), so a fake WhatsApp-style root must still collect its
 * visible texts / clickable labels exactly as before.
 *
 * Robolectric (like the Phase7 fake-node pattern) — CI-only; the
 * kotlinc harness cannot run it (no AccessibilityNodeInfo there).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameObservation1031Test {

    @Test
    fun `G6 traverse collects a WhatsApp-style root exactly as before`() {
        val sendButton = AccessibilityNodeInfo.obtain().apply {
            text = "إرسال"
            isVisibleToUser = true
            isEnabled = true
            isClickable = true
            // v1.0.31 fix round 3 (CI run #52, F3): traverse only
            // records an element when getBoundsInScreen returns a
            // non-empty rect — a real button always has bounds, so the
            // fake node must too (was boundless -> never collected).
            setBoundsInScreen(Rect(100, 1400, 300, 1500))
        }
        val chatText = AccessibilityNodeInfo.obtain().apply {
            text = "مرحباً، كيف حالك؟"
            isVisibleToUser = true
            isEnabled = true
            isClickable = false
            setBoundsInScreen(Rect(100, 300, 800, 400))
        }
        val hiddenButton = AccessibilityNodeInfo.obtain().apply {
            text = "زر مخفي"
            isVisibleToUser = false
            isEnabled = true
            isClickable = true
        }
        val root = object : AccessibilityNodeInfo() {
            override fun getChildCount(): Int = 3
            override fun getChild(index: Int): AccessibilityNodeInfo? = when (index) {
                0 -> sendButton
                1 -> chatText
                2 -> hiddenButton
                else -> null
            }
        }.apply {
            isVisibleToUser = true
            isEnabled = true
            packageName = "com.whatsapp"
            // A real root window always has screen bounds; the root
            // itself is never added to elements (no text, not clickable),
            // so this only makes the fixture realistic.
            setBoundsInScreen(Rect(0, 0, 1080, 1920))
        }

        val obs = PhoneAgentAccessibilityService.extractScreenObservationFromRoot(root)
        assertEquals("com.whatsapp", obs.snapshot.packageName)
        assertTrue(obs.snapshot.visibleTexts.contains("إرسال"))
        assertTrue(obs.snapshot.visibleTexts.contains("مرحباً، كيف حالك؟"))
        assertTrue(obs.snapshot.clickableLabels.contains("إرسال"))
        // The invisible node never enters the tree (pre-existing rule).
        assertTrue(obs.snapshot.visibleTexts.none { it == "زر مخفي" })
        assertTrue(obs.elements.any { it.label == "إرسال" && it.isClickable })
    }
}
