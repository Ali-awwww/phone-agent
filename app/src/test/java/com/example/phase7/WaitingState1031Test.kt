package com.example.phase7

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.components.ChatLiveExecutionActions
import com.example.ui.components.ChatLiveExecutionBubble
import com.example.ui.theme.PhoneAgentTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * v1.0.31 (§7.3) — حالة الانتظار: أثناء الانتظار تظهر النقاط
 * المتحركة وحدها؛ صفوف الحالة والمؤقّت والأزرار تظهر فقط عند
 * الإيقاف المؤقت أو تسليم التحكم.
 *
 * CI-only (Robolectric + Compose) — لا يعمل في kotlinc harness.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WaitingState1031Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setBubble(isPaused: Boolean, isHandedOver: Boolean) {
        composeRule.setContent {
            PhoneAgentTheme {
                ChatLiveExecutionBubble(
                    statusText = "يفكر الوكيل ويتحقق من الشاشة...",
                    isPaused = isPaused,
                    isHandedOver = isHandedOver,
                    canPauseOrTakeOver = true,
                    doingNowAr = "أفحص طلبك...",
                    nextStepAr = "عرض الرد",
                    waitingForUserAr = "",
                    elapsedSeconds = 5,
                    timeoutSeconds = 65,
                    actions = ChatLiveExecutionActions(
                        onStop = {},
                        onCancel = {}
                    )
                )
            }
        }
    }

    @Test
    fun c1_waitingBubbleShowsDotsOnly() {
        // v1.0.31 fix round 4 (run #53 hang hunt, D2):
        // c1 is the only test composing the infinite typing-dots animation
        // (ChatLiveExecutionBubble -> AnimatedTypingDots ->
        // rememberInfiniteTransition, ChatBubbles.kt:410-411). Compose
        // 1.7.0 installs an InfiniteAnimationPolicy on the
        // createComposeRule() path that CANCELS infinite animations while
        // mainClock.autoAdvance is true (ui-test-android 1.7.0,
        // AndroidComposeUiTestEnvironment: "Infinite animations are
        // disabled on tests"), so the dots cannot block waitForIdle —
        // D2 is REFUTED as the hang cause. This clock control is kept
        // anyway as a hardening change: it is the documented pattern
        // (developer.android.com/develop/ui/compose/testing/synchronization)
        // and is correct under either policy behaviour — with autoAdvance
        // false the policy lets the animation run and the clock is driven
        // manually below, and idle checks ignore pending animations.
        // Applied to c1 only (not the shared setBubble helper): the other
        // two tests compose the paused / handed-over branches, never the
        // dots, and their synchronisation semantics must not change.
        // The rule instance is fresh per test, so no restore is needed.
        composeRule.mainClock.autoAdvance = false
        setBubble(isPaused = false, isHandedOver = false)
        // Drive the dots a couple of frames (520 ms tweens) so the
        // composed bubble is the animated one, not a frozen first frame.
        composeRule.mainClock.advanceTimeBy(1000L)

        // النقاط المتحركة وحدها هي إشارة الانتظار.
        composeRule.onNodeWithText("جارٍ الكتابة").assertIsDisplayed()
        // لا عنوان ولا مؤقّت ولا صفوف حالة ولا أزرار.
        composeRule.onNodeWithText("الحالة الحية للوكيل").assertDoesNotExist()
        composeRule.onNodeWithTag("live_elapsed_timer").assertDoesNotExist()
        composeRule.onNodeWithText("ماذا أفعل الآن:").assertDoesNotExist()
        composeRule.onNodeWithText("الخطوة التالية:").assertDoesNotExist()
        composeRule.onNodeWithText("ماذا أنتظر منك:").assertDoesNotExist()
        composeRule.onNodeWithTag("stop_task_button").assertDoesNotExist()
        composeRule.onNodeWithTag("pause_resume_task_button").assertDoesNotExist()
        composeRule.onNodeWithTag("user_takeover_button").assertDoesNotExist()
        composeRule.onNodeWithTag("cancel_current_task_button").assertDoesNotExist()
        // لا أثر لنص «ليس لحظياً» في الفقاعة.
        composeRule.onNodeWithText("الوكيل ليس لحظياً — يحتاج بضع ثوانٍ للتفكير والتحقق من الشاشة في كل خطوة، يرجى الانتظار...").assertDoesNotExist()
    }

    @Test
    fun c3_pausedBubbleKeepsRowsAndButtons() {
        setBubble(isPaused = true, isHandedOver = false)

        composeRule.onNodeWithText("متوقف مؤقتاً").assertIsDisplayed()
        composeRule.onNodeWithText("ماذا أفعل الآن:").assertIsDisplayed()
        composeRule.onNodeWithText("الخطوة التالية:").assertIsDisplayed()
        composeRule.onNodeWithText("ماذا أنتظر منك:").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_resume_task_button").assertIsDisplayed()
        composeRule.onNodeWithTag("stop_task_button").assertIsDisplayed()
        composeRule.onNodeWithTag("cancel_current_task_button").assertIsDisplayed()
        // لا نقاط متحركة في حالة الإيقاف المؤقت.
        composeRule.onNodeWithText("جارٍ الكتابة").assertDoesNotExist()
    }

    @Test
    fun c3_handedOverBubbleKeepsResumeButton() {
        setBubble(isPaused = false, isHandedOver = true)

        composeRule.onNodeWithText("سلّمتك التحكم").assertIsDisplayed()
        composeRule.onNodeWithText("ماذا أفعل الآن:").assertIsDisplayed()
        composeRule.onNodeWithTag("resume_agent_button").assertIsDisplayed()
        composeRule.onNodeWithTag("stop_task_button").assertIsDisplayed()
        composeRule.onNodeWithText("جارٍ الكتابة").assertDoesNotExist()
    }
}
