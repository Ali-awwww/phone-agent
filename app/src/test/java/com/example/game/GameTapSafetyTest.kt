package com.example.game

import com.example.model.ScreenSnapshot
import com.example.service.GameElementBound
import com.example.service.GameScreenObservation
import com.example.service.ScreenStateBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameTapSafetyTest {


    @Test
    fun `isNearEmptyTree returns true for Unity-like blank tree and false for real UI tree`() {
        val emptyObs = GameScreenObservation(
            snapshot = ScreenSnapshot(
                packageName = "com.unity.game",
                visibleTexts = emptyList(),
                clickableLabels = emptyList(),
                editableHints = emptyList(),
                hasSensitiveSecurityField = false
            ),
            elements = listOf(
                GameElementBound(
                    label = "عنصر تفاعلي",
                    centerXRatio = 0.5f,
                    centerYRatio = 0.5f,
                    isClickable = true
                )
            )
        )
        assertTrue(emptyObs.isNearEmptyTree())

        val richObs = GameScreenObservation(
            snapshot = ScreenSnapshot(
                packageName = "com.example.menu",
                visibleTexts = listOf("ابدأ اللعب"),
                clickableLabels = listOf("ابدأ اللعب"),
                editableHints = emptyList(),
                hasSensitiveSecurityField = false
            ),
            elements = listOf(
                GameElementBound(
                    label = "ابدأ اللعب",
                    centerXRatio = 0.5f,
                    centerYRatio = 0.72f,
                    isClickable = true
                )
            )
        )
        assertFalse(richObs.isNearEmptyTree())
    }

    @Test
    fun `revalidateTarget never falls back blindly to 0_5_0_5`() {
        val obsWithButton = GameScreenObservation(
            snapshot = ScreenSnapshot(
                packageName = "com.example.app",
                visibleTexts = listOf("إعدادات"),
                clickableLabels = listOf("إعدادات"),
                editableHints = emptyList(),
                hasSensitiveSecurityField = false
            ),
            elements = listOf(
                GameElementBound(
                    label = "إعدادات",
                    centerXRatio = 0.85f,
                    centerYRatio = 0.14f,
                    isClickable = true
                )
            )
        )

        assertNull(PlayModeGates.revalidateTarget(null, "ابدأ", 0.5f, 0.5f))
        assertNull(PlayModeGates.revalidateTarget(obsWithButton, "ابدأ", 0.5f, 0.5f))
        assertEquals(
            0.85f to 0.14f,
            PlayModeGates.revalidateTarget(obsWithButton, "إعدادات", 0.83f, 0.12f)
        )
        assertNull(PlayModeGates.revalidateTarget(obsWithButton, "إعدادات", 0.5f, 0.5f))
    }

    @Test
    fun `ScreenStateBridge tracks taskActive and screenReadActive states independently`() {
        ScreenStateBridge.setTaskActive(false)
        ScreenStateBridge.setScreenReadActive(false)
        assertFalse(ScreenStateBridge.isOperationActive())

        ScreenStateBridge.setTaskActive(true)
        assertTrue(ScreenStateBridge.isOperationActive())

        ScreenStateBridge.setTaskActive(false)
        assertFalse(ScreenStateBridge.isOperationActive())

        ScreenStateBridge.setScreenReadActive(true)
        assertTrue(ScreenStateBridge.isOperationActive())

        ScreenStateBridge.setScreenReadActive(false)
        assertFalse(ScreenStateBridge.isOperationActive())
    }
}
