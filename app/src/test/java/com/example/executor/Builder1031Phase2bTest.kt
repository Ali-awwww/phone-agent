package com.example.executor

import com.example.explain.AiExplainer
import com.example.game.GamePace
import com.example.game.GameplayLoopDecision
import com.example.game.PlayModeGates
import com.example.game.PlaySubMode
import com.example.modes.AgentMode
import com.example.overlay.ExecutionArrowGeometry
import com.example.policy.AgentPromptRules
import com.example.service.GameElementBound
import com.example.service.GameScreenObservation
import com.example.model.ScreenSnapshot
import com.example.ui.ChatUiPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.31 Phase 2b — §7 (clean screen / natural replies / waiting
 * state) + Learn (tolerant replay) + Modes (sub-modes / arrow /
 * concurrency).
 *
 * RED-before: written against the code with only the vision fix
 * applied. Every case that touches a new/changed helper must FAIL
 * here (assertion failure or unresolved reference) until the slice
 * that implements it lands. Pure-Kotlin cases only, so the kotlinc
 * harness runs them; Compose cases (A2–A4, C1–C3) live in
 * app/src/test CI-only (WaitingState1031Test) and the on-device
 * checks are QA's.
 */
class Builder1031Phase2bTest {

    // ---- §7 item 2 (B1): natural replies — prompt strings ----

    @Test
    fun b1_rulesContainNoNarrationOrders() {
        val rules = AgentPromptRules.SYSTEM_BEHAVIOR_RULES_AR
        assertFalse(rules.contains("ليس لحظياً"))
        assertFalse(rules.contains("بضع ثوان"))
        assertFalse(rules.contains("أبلغ المستخدم بالنتيجة الحقيقية لكل خطوة"))
        assertFalse(rules.contains("أخبر المستخدم بما تفعله"))
        assertFalse(rules.contains("نبّه بوضوح أنك لست لحظياً"))
    }

    @Test
    fun b1_rulesCarryStandingStyleLine() {
        val rules = AgentPromptRules.SYSTEM_BEHAVIOR_RULES_AR
        assertTrue(rules.contains("أسلوب الرد: كلام طبيعي مباشر"))
        assertTrue(rules.contains("النتيجة أولاً وباختصار"))
    }

    @Test
    fun b1_rule4IsResultOnly() {
        val rules = AgentPromptRules.SYSTEM_BEHAVIOR_RULES_AR
        assertTrue(rules.contains("أخبر المستخدم بالنتيجة النهائية الحقيقية وحدها بجملة قصيرة طبيعية"))
        assertTrue(rules.contains("لا تشرح خطواتك"))
    }

    @Test
    fun b1_explainInstructionHasNoForcedScaffold() {
        val instruction = AiExplainer.EXPLAIN_INSTRUCTION_AR
        assertFalse(instruction.contains("خطوة بخطوة"))
        assertFalse(instruction.contains("اختم بسطر يلخّص"))
        assertFalse(instruction.contains("ابدأ بخلاصة في سطر واحد"))
        assertTrue(instruction.contains("كما يشرح شخص لصديقه"))
    }

    @Test
    fun b2_safetyRulesStillPresentVerbatim() {
        val rules = AgentPromptRules.SYSTEM_BEHAVIOR_RULES_AR
        // Rule 2 — never invent names.
        assertTrue(rules.contains("لا تخترع أبداً أسماء تطبيقات أو أزرار أو أرقام غير موجودة فعلياً"))
        // Rule 3 — ask before sensitive actions.
        assertTrue(rules.contains("اسأل المستخدم واطلب موافقته الصريحة (requiresApproval = true) قبل أي فعل حساس"))
        // Rule 7 bullet 1 — direct answers.
        assertTrue(rules.contains("أجب عن الأسئلة المعرفية والنقاشات مباشرة وبشكل مفيد ومختصر دون اعتذار غير مبرر"))
        // Rule 7 bullet 3 — uncertainty.
        assertTrue(rules.contains("إذا كنت غير متأكد أو لم تجد العنصر على الشاشة، صرّح بوضوح أنك غير متأكد واطلب التوضيح من المستخدم بدل التخمين"))
    }

    @Test
    fun b2_waitThinkingNoticeIsGone() {
        // WAIT_THINKING_NOTICE_AR is deleted in this cycle; the rules
        // file must not carry it any more. (Compile-time: the constant
        // no longer exists — this test asserts via the rules text that
        // no waiting-narration sentence survives.)
        val rules = AgentPromptRules.SYSTEM_BEHAVIOR_RULES_AR
        assertFalse(rules.contains("يرجى الانتظار"))
    }

    // ---- §7 item 1 (A1): warning exactly once ----

    @Test
    fun a1_warningPostedOnceOnly() {
        assertTrue(ChatUiPolicy.shouldPostSafetyWarningOnce(alreadyShown = false, existingMessageCount = 0))
        assertFalse(ChatUiPolicy.shouldPostSafetyWarningOnce(alreadyShown = true, existingMessageCount = 0))
        assertFalse(ChatUiPolicy.shouldPostSafetyWarningOnce(alreadyShown = false, existingMessageCount = 3))
        assertEquals(
            "تنبيه: الوكيل قد يخطئ أحياناً، راجع الأفعال الحساسة قبل الموافقة عليها",
            ChatUiPolicy.SAFETY_WARNING_TEXT_AR
        )
        assertEquals("safety_warning_shown_once", ChatUiPolicy.KEY_SAFETY_WARNING_SHOWN_ONCE)
    }

    // ---- Modes R3/R4: NORMAL only + upgrade fallback ----

    @Test
    fun r3_agentModeHasNormalOnly() {
        assertEquals(listOf(AgentMode.NORMAL), AgentMode.entries.toList())
        assertEquals(AgentMode.NORMAL, AgentMode.fromName(null))
        assertEquals(AgentMode.NORMAL, AgentMode.fromName("  "))
        assertEquals(AgentMode.NORMAL, AgentMode.fromName("normal_mode"))
    }

    @Test
    fun r4_upgradeFallbackOldModeNamesAreNormal() {
        assertEquals(AgentMode.NORMAL, AgentMode.fromName("LEARNING"))
        assertEquals(AgentMode.NORMAL, AgentMode.fromName("CLEANING"))
        assertEquals(AgentMode.NORMAL, AgentMode.fromName("TRAVEL"))
        assertEquals(AgentMode.NORMAL, AgentMode.fromName("learning"))
        assertNull(AgentMode.fromToolName("learning_mode"))
        assertNull(AgentMode.fromToolName("cleaning_mode"))
        assertNull(AgentMode.fromToolName("travel_mode"))
    }

    @Test
    fun r3_normalNeedsNoTap() {
        val route = ChatIntentRouter.classifyIntent("الوضع العادي")
        assertTrue(route is ChatRouteIntent.ActivateAgentMode)
        val mode = route as ChatRouteIntent.ActivateAgentMode
        assertEquals(AgentMode.NORMAL, mode.mode)
        assertFalse(mode.enable)
    }

    // ---- Modes R2: old router phrases are dead ----

    @Test
    fun r2_oldModePhrasesDoNotSwitchModes() {
        for (phrase in listOf("فعّل وضع التعلّم", "وضع التنظيف", "وضع السفر", "شغل وضع السفر")) {
            val route = ChatIntentRouter.classifyIntent(phrase)
            val isOldModeSwitch = route is ChatRouteIntent.ActivateAgentMode &&
                route.mode != AgentMode.NORMAL
            assertFalse("'$phrase' must not switch to an old mode, got $route", isOldModeSwitch)
        }
        assertNull(ToolRegistry.getTool("learning_mode"))
        assertNull(ToolRegistry.getTool("cleaning_mode"))
        assertNull(ToolRegistry.getTool("travel_mode"))
        val prompt = ToolRegistry.getRegistryPromptDescription()
        assertFalse(prompt.contains("learning_mode"))
        assertFalse(prompt.contains("cleaning_mode"))
        assertFalse(prompt.contains("travel_mode"))
    }

    // ---- Modes R5: sub-mode enum + default ----

    @Test
    fun r5_playSubModeEnumAndDefault() {
        assertEquals(3, PlaySubMode.entries.size)
        for (mode in PlaySubMode.entries) {
            assertTrue(mode.titleAr.isNotBlank())
            assertTrue(mode.shortBadgeAr.isNotBlank())
            assertTrue(mode.descriptionAr.isNotBlank())
            assertTrue(mode.promptInstructionAr.isNotBlank())
            // Every sub-mode instruction carries its never-rule and the
            // natural-replies style (result only, no narration).
            assertTrue(mode.promptInstructionAr.contains("قاعدة صارمة"))
            assertTrue(mode.promptInstructionAr.contains("أجب مباشرة بالنتيجة وحدها"))
            assertFalse(mode.promptInstructionAr.contains("بضع ثوان"))
            assertFalse(mode.promptInstructionAr.contains("اشرح للمستخدم باختصار ما ستفعله"))
        }
        assertEquals(PlaySubMode.SLOW_PLAYER, PlaySubMode.DEFAULT)
        assertEquals(PlaySubMode.SLOW_PLAYER, PlaySubMode.fromName(null))
        assertEquals(PlaySubMode.SLOW_PLAYER, PlaySubMode.fromName("nope"))
        assertEquals(PlaySubMode.COACH, PlaySubMode.fromName("COACH"))
        assertEquals(PlaySubMode.GAME_ASSISTANT, PlaySubMode.fromName("game_assistant"))
    }

    // ---- Modes R6: fast-game guard is list-only ----

    @Test
    fun r6_fastGameGuardIsExactListOnly() {
        assertTrue(GamePace.isKnownFastGame("com.bandainamcoent.opbrww"))
        assertFalse(GamePace.isKnownFastGame("com.example.chess"))
        assertFalse(GamePace.isKnownFastGame("com.bandainamcoent.opbrww2"))
        assertFalse(GamePace.isKnownFastGame(""))
        assertFalse(GamePace.isKnownFastGame(null))
    }

    // ---- Modes R7: sub-mode router ----

    @Test
    fun r7_subModeRouterPhrases() {
        val coach = ChatIntentRouter.classifyIntent("بدل للمدرب")
        assertTrue(coach is ChatRouteIntent.SelectPlaySubMode)
        assertEquals(PlaySubMode.COACH, (coach as ChatRouteIntent.SelectPlaySubMode).mode)

        val assistant = ChatIntentRouter.classifyIntent("مساعد اللعبة")
        assertTrue(assistant is ChatRouteIntent.SelectPlaySubMode)
        assertEquals(PlaySubMode.GAME_ASSISTANT, (assistant as ChatRouteIntent.SelectPlaySubMode).mode)

        val slow = ChatIntentRouter.classifyIntent("العب ببطء")
        assertTrue(slow is ChatRouteIntent.SelectPlaySubMode)
        assertEquals(PlaySubMode.SLOW_PLAYER, (slow as ChatRouteIntent.SelectPlaySubMode).mode)

        assertEquals(
            ModelRouteTier.FLASH,
            ChatIntentRouter.classifyModelTier("بدل للمدرب")
        )
    }

    @Test
    fun r7_subModeQuestionStaysConversational() {
        assertTrue(
            ChatIntentRouter.classifyIntent("ما هو وضع المدرب؟") is ChatRouteIntent.ConversationalChat
        )
    }

    // ---- Modes R8: arrow geometry for coordinate taps ----

    @Test
    fun r8_arrowGeometryForCoordinateTap() {
        // Tap point centre (540, 1170) on a 1080x2400 screen, 48dp half-size.
        val rect = PlayModeGates.coordinateRectForTap(
            xRatio = 0.5f, yRatio = 0.4875f, screenW = 1080, screenH = 2400, halfSizePx = 48
        )
        val placement = ExecutionArrowGeometry.computePlacement(
            targetLeft = rect.left, targetTop = rect.top,
            targetRight = rect.right, targetBottom = rect.bottom,
            screenW = 1080, screenH = 2400, arrowW = 120, arrowH = 120
        )
        assertTrue(placement.x in 0..(1080 - 120))
        assertTrue(placement.y in 0..(2400 - 120))
        assertTrue(placement.pointsDown)
        // Point near the top flips the arrow below the target.
        val topRect = PlayModeGates.coordinateRectForTap(
            xRatio = 0.5f, yRatio = 0.02f, screenW = 1080, screenH = 2400, halfSizePx = 48
        )
        val topPlacement = ExecutionArrowGeometry.computePlacement(
            targetLeft = topRect.left, targetTop = topRect.top,
            targetRight = topRect.right, targetBottom = topRect.bottom,
            screenW = 1080, screenH = 2400, arrowW = 120, arrowH = 120
        )
        assertFalse(topPlacement.pointsDown)
    }

    // ---- Modes R9: fresh re-resolve (concurrency G1/G2) ----

    private fun observationWith(vararg labels: Triple<String, Float, Float>): GameScreenObservation {
        val elements = labels.map { (label, x, y) ->
            GameElementBound(label = label, centerXRatio = x, centerYRatio = y, isClickable = true)
        }
        return GameScreenObservation(
            snapshot = ScreenSnapshot(packageName = "com.example.game", visibleTexts = labels.map { it.first }),
            elements = elements
        )
    }

    @Test
    fun r9_revalidateAbortsOnMovedTarget() {
        val fresh = observationWith(
            Triple("ابدأ", 0.5f, 0.8f),
            Triple("إلغاء", 0.5f, 0.2f)
        )
        // Decision wanted "ابدأ" at (0.5, 0.3) — the button moved.
        assertNull(PlayModeGates.revalidateTarget(fresh, "ابدأ", 0.5f, 0.3f))
        // Target removed entirely.
        assertNull(PlayModeGates.revalidateTarget(fresh, "تشغيل", 0.5f, 0.3f))
        // Blank target with a point that matches nothing.
        assertNull(PlayModeGates.revalidateTarget(fresh, "", 0.1f, 0.1f))
    }

    @Test
    fun r9_revalidateReturnsFreshCoordsOnMatch() {
        val fresh = observationWith(Triple("ابدأ", 0.5f, 0.3f))
        val coords = PlayModeGates.revalidateTarget(fresh, "ابدأ", 0.5f, 0.31f)
        assertNotNull(coords)
        assertEquals(0.5f, coords!!.first)
        assertEquals(0.3f, coords.second)
    }

    // ---- Modes R10/R11: COACH never acts, GAME_ASSISTANT never loops ----

    @Test
    fun r10_coachNeverActs() {
        for (action in listOf("TAP_TEXT", "TAP_XY", "SWIPE", "SCROLL", "INPUT_TEXT", "BACK")) {
            assertFalse(PlayModeGates.shouldExecuteGesture(PlaySubMode.COACH, action))
        }
        assertFalse(PlayModeGates.shouldActFromMiniChat(PlaySubMode.COACH))
        assertTrue(PlayModeGates.shouldExecuteGesture(PlaySubMode.SLOW_PLAYER, "TAP_TEXT"))
        assertTrue(PlayModeGates.shouldActFromMiniChat(PlaySubMode.SLOW_PLAYER))
    }

    @Test
    fun r11_gameAssistantNeverLoopsAndSlowPlayerRefusesFastGames() {
        assertEquals(
            GameplayLoopDecision.DECLINE_ASSISTANT_NO_LOOP,
            PlayModeGates.decideGameplayLoopEntry(PlaySubMode.GAME_ASSISTANT, "com.example.chess")
        )
        assertEquals(
            GameplayLoopDecision.DECLINE_FAST_GAME,
            PlayModeGates.decideGameplayLoopEntry(PlaySubMode.SLOW_PLAYER, "com.bandainamcoent.opbrww")
        )
        assertEquals(
            GameplayLoopDecision.ENTER,
            PlayModeGates.decideGameplayLoopEntry(PlaySubMode.SLOW_PLAYER, "com.example.chess")
        )
        assertEquals(
            GameplayLoopDecision.ENTER,
            PlayModeGates.decideGameplayLoopEntry(PlaySubMode.COACH, "com.bandainamcoent.opbrww")
        )
        assertFalse(PlayModeGates.shouldExecuteGesture(PlaySubMode.GAME_ASSISTANT, "TAP_TEXT"))
    }

    // ---- Modes R12: index-step arrow target (A1) ----

    @Test
    fun r12_indexStepResolvesFromFreshObservation() {
        val obs = observationWith(
            Triple("ابدأ", 0.5f, 0.3f),
            Triple("خيارات", 0.5f, 0.5f),
            Triple("خروج", 0.5f, 0.7f)
        )
        val element = PlayModeGates.resolveIndexElement(obs, "index:1")
        assertNotNull(element)
        assertEquals("خيارات", element!!.label)
        assertNull(PlayModeGates.resolveIndexElement(obs, "index:9"))
        assertNull(PlayModeGates.resolveIndexElement(obs, "ابدأ"))
        assertNull(PlayModeGates.resolveIndexElement(null, "index:0"))
    }

    // ---- §7.2: sub-mode prompt follows the §7 rewrite (adjudication C) ----

    @Test
    fun c_subModePromptFollowsNaturalStyle() {
        val summary = AgentPromptRules.enrichGameContextSummary(
            rawScreenSummary = "شاشة لعبة",
            subModeInstruction = PlaySubMode.COACH.promptInstructionAr
        )
        assertTrue(summary.contains("قاعدة صارمة: لا تضغط أي شيء أبداً"))
        assertTrue(summary.contains("أجب مباشرة بالنتيجة وحدها"))
        assertFalse(summary.contains("ليس لحظياً"))
    }
}
