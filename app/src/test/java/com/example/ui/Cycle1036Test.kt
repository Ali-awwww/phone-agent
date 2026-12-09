package com.example.ui

import android.content.Context
import android.os.Looper
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.game.gameLoopDoneSummary
import com.example.game.gameLoopEndSummary
import com.example.overlay.AgentFloatingControlManager
import com.example.overlay.FloatingControlCallbacks
import com.example.ui.components.PlayWithAgentPromoCard
import com.example.ui.screens.QUICK_PRESET_COMMANDS
import com.example.ui.theme.PhoneAgentTheme
import com.example.ui.viewmodel.CommandsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

/**
 * v1.0.36 (cycle 2, UI only): اختبارات العناصر التسعة A-01..A-09.
 * - A-01: الرد المصغّر يعود مطوياً (6 أسطر) مع كل رد جديد.
 * - A-02/A-03/A-04: الردود المختصرة نصاً فقط، مع بقاء ضمانات الأمان حرفياً.
 * - A-05/A-06: اقتطاع عند حدّ كلمة (تُفحص منطقياً في AgentPolicyTest
 *   وHabitLearningEngineTest).
 * - A-07: تلميح الإدخال بلا مثال معلّب.
 * - A-08: 4 أوامر جاهزة فقط وبالترتيب المقرر.
 * - A-09: بطاقة «العب مع الوكيل» قابلة للإغلاق نهائياً.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Cycle1036Test {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // ---- A-01: mini-bar reply resets to 6 lines on every new reply ----
    // ملاحظة: showMiniChatReply معلّقة على Dispatchers.Main، وLooper
    // الرئيسي في Robolectric متوقف افتراضياً — runBlocking يعلّق إذن
    // (المنشور على Main لا يُنفَّذ أبداً). لذا تُشغَّل الاستدعاءات
    // المعلّقة من Default وتُضخّ حلقة Main يدوياً حتى تكتمل.

    private fun pumpUntil(job: Job, timeoutMs: Long = 15_000) {
        val looper = Shadows.shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!job.isCompleted && System.currentTimeMillis() < deadline) {
            looper.idle()
            Thread.sleep(20)
        }
        assertTrue("timed out waiting for overlay coroutine", job.isCompleted)
    }

    @Test
    fun `mini bar reply collapses to 6 lines when a short reply arrives after expanding`() {
        ShadowSettings.setCanDrawOverlays(true)
        val manager = AgentFloatingControlManager(context)
        val callbacks = object : FloatingControlCallbacks {
            override fun onStopImmediately() {}
            override fun onTogglePause() {}
            override fun onTakeOverByUser() {}
        }
        val scope = CoroutineScope(Dispatchers.Default)
        var shown = false
        val setupJob = scope.launch {
            shown = manager.show("يفكر", false, callbacks)
            manager.showMiniChat()
            val longReply = "سطر طويل من الرد. ".repeat(30)
            manager.showMiniChatReply(longReply)
        }
        pumpUntil(setupJob)
        assertTrue("overlay host should show under Robolectric", shown)
        val bubble = manager.miniReplyBubbleForTest()
        assertTrue("mini reply bubble must exist", bubble != null)
        // وسّع الرد الطويل بالضغط عليه كما يفعل علي.
        bubble!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Int.MAX_VALUE, bubble.maxLines)
        // رد قصير جديد يصل: يجب أن يعود مطوياً إلى 6 أسطر بلا تلميح.
        val replyJob = scope.launch { manager.showMiniChatReply("تم.") }
        pumpUntil(replyJob)
        assertEquals(6, bubble.maxLines)
        assertEquals(View.GONE, manager.miniExpandHintVisibilityForTest())
    }

    // ---- A-02: morning-routine approval is two short lines ----

    @Test
    fun `morning routine approval prompt keeps both guarantees in two short lines`() {
        val prompt = CommandsViewModel.morningRoutineApprovalPrompt()
        assertTrue(prompt.contains("موافقة واحدة"))
        assertTrue(prompt.contains("دون تنفيذ أي إجراء محظور"))
        assertFalse(prompt.contains("يرجى تأكيد الموافقة لمرة واحدة فقط"))
        assertTrue("prompt should be short, was ${prompt.length}", prompt.length <= 140)
    }

    // ---- A-03: store replies report the result only ----

    @Test
    fun `store already installed reply is result only`() {
        val reply = CommandsViewModel.storeAlreadyInstalledReply("واتساب")
        assertTrue(reply.contains("مثبّت أصلاً"))
        assertTrue(reply.contains("افتح واتساب"))
        assertFalse(reply.contains("لا حاجة لتنزيله"))
    }

    @Test
    fun `store search failed reply is result only`() {
        val reply = CommandsViewModel.storeSearchFailedReply("واتساب")
        assertTrue(reply.contains("تعذّر فتح بحث المتجر"))
    }

    @Test
    fun `store unreadable results reply keeps the install instruction without narration`() {
        val reply = CommandsViewModel.storeResultsUnreadableReply("واتساب")
        assertTrue(reply.contains("افتح صفحته ثم قل «ثبّت هذا التطبيق»"))
        assertFalse(reply.contains("لم أستطع قراءة"))
    }

    @Test
    fun `store results reply keeps the safety guarantee verbatim`() {
        val reply = CommandsViewModel.storeResultsFoundReply("واتساب", "1. واتساب")
        assertTrue(reply.contains("وجدت في المتجر"))
        assertTrue(reply.contains("اختر التطبيق الصحيح"))
        assertTrue(reply.contains("لن أثبّت أول نتيجة تلقائياً أبداً"))
    }

    // ---- A-04: game end-of-round summaries are result only ----

    @Test
    fun `game loop done summary is one short sentence with the move count`() {
        val summary = gameLoopDoneSummary(7)
        assertTrue(summary.contains("7"))
        assertTrue(summary.contains("انتهت الجولة"))
        assertFalse(summary.contains("حلقة المراقبة"))
        assertFalse(summary.contains("أنهيت جولة المساعدة"))
    }

    @Test
    fun `game loop end summary keeps the count and the next step pointer`() {
        val summary = gameLoopEndSummary(12)
        assertTrue(summary.contains("12"))
        assertTrue(summary.contains("تولّي اللعب"))
        assertFalse(summary.contains("حلقة المراقبة والتنفيذ"))
    }

    // ---- A-07: input hint carries no canned example ----

    @Test
    fun `command input hint has no canned example`() {
        val hint = context.getString(R.string.command_input_hint)
        assertFalse(hint.contains("مثال:"))
        assertFalse(hint.contains("واتساب"))
        assertTrue(hint.startsWith("اكتب أمرك بالعربية"))
    }

    // ---- A-08: quick presets are exactly the four kept commands ----

    @Test
    fun `quick presets are exactly four in the decided order`() {
        assertEquals(
            listOf("الروتين الصباحي", "لخّص يومي", "ذكّرني", "اعرض مهامي"),
            QUICK_PRESET_COMMANDS
        )
    }

    // ---- A-09: promo card dismissible forever ----

    @Test
    fun `play promo card is hidden once dismissed`() {
        assertTrue(ChatUiPolicy.shouldShowPlayPromoCard(dismissed = false))
        assertFalse(ChatUiPolicy.shouldShowPlayPromoCard(dismissed = true))
    }

    @Test
    fun `play promo dismissal persists in preferences`() {
        val prefs = ChatUiPreferences(context)
        assertFalse(prefs.isPlayPromoDismissed())
        prefs.markPlayPromoDismissed()
        assertTrue(prefs.isPlayPromoDismissed())
        assertFalse(ChatUiPolicy.shouldShowPlayPromoCard(prefs.isPlayPromoDismissed()))
    }

    @Test
    fun `play promo card shows a dismiss control with a test tag`() {
        var dismissed = false
        composeRule.setContent {
            PhoneAgentTheme {
                PlayWithAgentPromoCard(
                    onTakeOverPlayClick = {},
                    onExplainFeatureClick = {},
                    onDismissClick = { dismissed = true }
                )
            }
        }
        composeRule.onNodeWithTag("play_promo_dismiss").assertIsDisplayed()
        composeRule.onNodeWithTag("play_promo_dismiss").performClick()
        assertTrue(dismissed)
    }
}
