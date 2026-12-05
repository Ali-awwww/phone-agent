// Fix-round probes for phone-agent v1.0.31 (QA-1.0.31 B1/B2 + reviewer
// F-1). Written FIRST (TDD red): the B2 tests FAIL to compile on the
// pre-fix code (the pure helpers do not exist yet); the F-1 test FAILS
// at runtime while AgentPromptRules.kt:58 still carries the seconds
// phrase. Test content is NEUTRAL (standing examples rule).
// - B2: the mini-chat reply fallback must use the EFFECTIVE shouldAct
//   (after the COACH forcing), never the raw directive's — otherwise a
//   COACH turn with shouldAct=true + blank reply publishes a false
//   «تم تنفيذ توجيهك على الشاشة.» although nothing was executed.
// - F-1: «الانتظار ثواني للملاحظة» must not survive in the game prompt.
package com.example.executor

import com.example.policy.AgentPromptRules
import com.example.tools.isMiniChatParseFailure
import com.example.tools.resolveMiniChatReplyLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixRound1031Test {

    // ---------- B2: COACH mini-chat must never publish a false success ----------

    @Test
    fun `coach blank reply with shouldAct forced false is not a success line`() {
        // The exact B2 case: COACH mode, the model returned shouldAct=true
        // with a blank replyOneLineAr; the COACH gate forces the effective
        // shouldAct to false, so the published reply must NOT claim success.
        val replyLine = resolveMiniChatReplyLine("", effectiveShouldAct = false)
        assertFalse(replyLine.contains("تم تنفيذ توجيهك على الشاشة."))
        assertEquals("لم أستطع تنفيذ الضغط", replyLine)
        assertTrue(isMiniChatParseFailure(effectiveShouldAct = false, replyLine = replyLine))
    }

    @Test
    fun `non-coach blank reply with shouldAct true still publishes the success line`() {
        val replyLine = resolveMiniChatReplyLine("", effectiveShouldAct = true)
        assertEquals("تم تنفيذ توجيهك على الشاشة.", replyLine)
        assertFalse(isMiniChatParseFailure(effectiveShouldAct = true, replyLine = replyLine))
    }

    @Test
    fun `non-blank reply passes through unchanged in both modes`() {
        val advice = "جرّب الضغط على زر البدء بنفسك."
        assertEquals(advice, resolveMiniChatReplyLine(advice, effectiveShouldAct = false))
        assertEquals(advice, resolveMiniChatReplyLine(advice, effectiveShouldAct = true))
        assertFalse(isMiniChatParseFailure(effectiveShouldAct = false, replyLine = advice))
    }

    // ---------- F-1: no seconds narration survives in the game prompt ----------

    @Test
    fun `game context summary carries no seconds narration`() {
        val summary = AgentPromptRules.enrichGameContextSummary("شاشة لعبة")
        assertFalse(summary.contains("ثواني للملاحظة"))
        assertFalse(summary.contains("بضع ثوان"))
        assertTrue(summary.contains("اطلب توضيحاً"))
    }
}
