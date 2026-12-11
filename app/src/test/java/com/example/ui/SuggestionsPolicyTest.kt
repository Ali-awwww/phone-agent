package com.example.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.0.85 «اقتراحات لك»: من وقائع محلية، اقتراح فقط. */
class SuggestionsPolicyTest {

    @Test
    fun `nothing missing means no suggestions`() {
        val out = SuggestionsPolicy.suggest(
            hasReadyProvider = true,
            connectorCount = 1,
            enabledConnectorTools = 2,
            appLockEnabled = true,
            habitsCount = 1
        )
        assertTrue(out.isEmpty())
    }

    @Test
    fun `missing pieces suggest existing destinations capped`() {
        val out = SuggestionsPolicy.suggest(
            hasReadyProvider = false,
            connectorCount = 0,
            enabledConnectorTools = 0,
            appLockEnabled = false,
            habitsCount = 5
        )
        assertEquals(3, out.size)
        assertEquals(
            SettingsCenterAction.PROVIDERS, out[0].action
        )
        assertEquals(
            SettingsCenterAction.CONNECTORS, out[1].action
        )
        // بديل آمن صريح: لا كشط كوكيز في نص الاقتراح.
        assertTrue(out[1].reasonAr.contains("بلا كشط كوكيز"))
        assertEquals(
            SettingsCenterAction.ABOUT_LOCK, out[2].action
        )
    }

    @Test
    fun `connector without tools and habits`() {
        val out = SuggestionsPolicy.suggest(
            hasReadyProvider = true,
            connectorCount = 2,
            enabledConnectorTools = 0,
            appLockEnabled = true,
            habitsCount = 4
        )
        assertEquals(2, out.size)
        assertEquals("suggestion_connector_tools", out[0].testTag)
        assertEquals("suggestion_habits", out[1].testTag)
    }
}
