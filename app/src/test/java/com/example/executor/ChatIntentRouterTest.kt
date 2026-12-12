package com.example.executor

import android.media.AudioManager
import com.example.data.local.AgentTaskType
import com.example.game.PlaySubMode
import com.example.modes.AgentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * اختبارات الموجّه (v1.0.20): إصلاح الحارس الميت `\b` في أربعة مواضع —
 * كان `\b` لا يطابق بعد كلمة عربية أبداً (حدود ASCII فقط في Kotlin/Java)،
 * فلم تُستثنَ الأسئلة المعلوماتية ولا «افتح المنبه» من مسارات التنفيذ.
 * الحدود الجديدة `(?:\s|$)` هي نفس نمط إصلاحات v1.0.19.
 * تُستدعى `classifyIntentInternal` مباشرة — وهي ما يستدعيه
 * `ToolRegistry.resolveIntent` (المدخل الحقيقي) دون أي فحص إضافي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatIntentRouterTest {

    private fun route(raw: String) = ChatIntentRouter.classifyIntentInternal(raw)

    // ---- L517: «افتح المنبه» يفتح تطبيق الساعة بدل إنشاء منبه ----

    @Test
    fun `open alarm opens clock app instead of creating alarm`() {
        val intent = route("افتح المنبه")
        assertTrue(intent is ChatRouteIntent.LocalOpenApp)
        assertEquals("المنبه", (intent as ChatRouteIntent.LocalOpenApp).appQuery)
    }

    @Test
    fun `open clock app variants route to open app`() {
        assertTrue(route("شغل الساعة") is ChatRouteIntent.LocalOpenApp)
        assertTrue(route("افتح تطبيق المنبه") is ChatRouteIntent.LocalOpenApp)
        // الحارس يغطيها أيضاً (المنبه ثم وقت): تفتح التطبيق لا تنشئ منبهاً.
        assertTrue(route("افتح المنبه الساعة ٧") is ChatRouteIntent.LocalOpenApp)
    }

    @Test
    fun `real alarm creation still works after open alarm guard fix`() {
        val timed = route("اضبط منبه الساعة ٧") as? ChatRouteIntent.CreateTaskOrReminder
        assertTrue(timed != null)
        assertEquals(AgentTaskType.ALARM, timed?.taskType)
        assertEquals(7, timed?.hour)
        assertEquals(0, timed?.minute)

        val delayed = route("اضبط منبه بعد 10 دقائق") as? ChatRouteIntent.CreateTaskOrReminder
        assertTrue(delayed != null)
        assertEquals(AgentTaskType.ALARM, delayed?.taskType)
        assertEquals(10, delayed?.delayMinutes)
    }

    // ---- L637: سؤال الواي فاي إجابة محادثة لا خطة واي فاي ----

    @Test
    fun `wifi question gets chat answer not wifi plan`() {
        assertTrue(route("ما هو الواي فاي؟") is ChatRouteIntent.ConversationalChat)
        assertTrue(route("ما هو الواي فاي") is ChatRouteIntent.ConversationalChat)
        assertTrue(route("اشرح الواي فاي") is ChatRouteIntent.ConversationalChat)
    }

    @Test
    fun `wifi control commands still work after question guard fix`() {
        val on = route("شغل الواي فاي")
        assertTrue(on is ChatRouteIntent.LocalToggleWifi)
        assertEquals(true, (on as ChatRouteIntent.LocalToggleWifi).enableHint)
        val off = route("اطفئ الواي فاي")
        assertTrue(off is ChatRouteIntent.LocalToggleWifi)
        assertEquals(false, (off as ChatRouteIntent.LocalToggleWifi).enableHint)
    }

    // ---- L269: سؤال وضع الوكيل إجابة محادثة لا تبديل وضع ----

    @Test
    fun `agent mode question gets chat answer not mode switch`() {
        assertTrue(route("ما هو الوضع العادي؟") is ChatRouteIntent.ConversationalChat)
    }

    // ---- v1.0.31 (D3/N8): أوضاع اللعب الفرعية تحل محل أوضاع
    // التعلّم/التنظيف/السفر — «ما هو وضع المدرب؟» سؤال معلوماتي
    // يبقى محادثة، و«بدل للمدرب» يبدّل الوضع الفرعي. ----

    @Test
    fun `play sub-mode question gets chat answer not sub-mode switch`() {
        assertTrue(route("ما هو وضع المدرب؟") is ChatRouteIntent.ConversationalChat)
        assertTrue(route("اشرح وضع المدرب") is ChatRouteIntent.ConversationalChat)
        assertTrue(route("ما هو وضع مساعد اللعبة؟") is ChatRouteIntent.ConversationalChat)
    }

    @Test
    fun `play sub-mode activation routes to SelectPlaySubMode`() {
        val coach = route("بدل للمدرب") as? ChatRouteIntent.SelectPlaySubMode
        assertTrue(coach != null)
        assertEquals(PlaySubMode.COACH, coach?.mode)
        val assistant = route("مساعد اللعبة") as? ChatRouteIntent.SelectPlaySubMode
        assertTrue(assistant != null)
        assertEquals(PlaySubMode.GAME_ASSISTANT, assistant?.mode)
        val slow = route("العب ببطء") as? ChatRouteIntent.SelectPlaySubMode
        assertTrue(slow != null)
        assertEquals(PlaySubMode.SLOW_PLAYER, slow?.mode)
    }

    @Test
    fun `old agent mode activation phrases no longer switch modes`() {
        // «فعّل وضع التعلم» لم يعد يطابق أي وضع — لا تفعيل،
        // والمسار يعود إلى المحادثة (أو إلى قصد آخر) لا إلى
        // ActivateAgentMode بتعلّم/تنظيف/سفر.
        val intent = route("فعل وضع التعلم")
        assertFalse(intent is ChatRouteIntent.ActivateAgentMode)
    }

    // ---- L715: سؤال وضع الرنين إجابة محادثة لا خطة رنين ----

    @Test
    fun `ringer question gets chat answer not ringer plan`() {
        assertTrue(route("ما هو وضع الرنين؟") is ChatRouteIntent.ConversationalChat)
        assertTrue(route("اشرح وضع الرنين") is ChatRouteIntent.ConversationalChat)
    }

    @Test
    fun `ringer control commands still work after question guard fix`() {
        val silent = route("اكتم صوت الهاتف")
        assertTrue(silent is ChatRouteIntent.LocalSetRingerMode)
        assertEquals(
            AudioManager.RINGER_MODE_SILENT,
            (silent as ChatRouteIntent.LocalSetRingerMode).mode
        )
        val normal = route("رجع الصوت عادي")
        assertTrue(normal is ChatRouteIntent.LocalSetRingerMode)
        assertEquals(
            AudioManager.RINGER_MODE_NORMAL,
            (normal as ChatRouteIntent.LocalSetRingerMode).mode
        )
    }

    // ---- انحدارات v1.0.19 تبقى سليمة ----

    @Test
    fun `brightness question still gets chat answer`() {
        assertTrue(route("ما هو السطوع؟") is ChatRouteIntent.ConversationalChat)
    }

    @Test
    fun `open camera settings is not a bogus app info plan`() {
        val intent = route("افتح إعدادات الكاميرا")
        assertFalse(intent is ChatRouteIntent.LocalOpenAppInfo)
        assertTrue(intent is ChatRouteIntent.LocalOpenApp)
    }

    @Test
    fun `open whatsapp still works`() {
        val intent = route("افتح واتساب")
        assertTrue(intent is ChatRouteIntent.LocalOpenApp)
        assertEquals("واتساب", (intent as ChatRouteIntent.LocalOpenApp).appQuery)
    }

    // ---- v1.0.33 (R1a/R3/R6): استخراج اسم اللعبة في الموجّه ----

    @Test
    fun `play request extracts named game query`() {
        val intent = route("العب معي في لعبة ببجي") as? ChatRouteIntent.StartGameplay
        assertTrue(intent != null)
        assertEquals("ببجي", intent?.gameQuery)
    }

    @Test
    fun `bare play request has no game query`() {
        assertEquals(null, (route("العب لعبة") as? ChatRouteIntent.StartGameplay)?.gameQuery)
        assertEquals(null, (route("العب") as? ChatRouteIntent.StartGameplay)?.gameQuery)
        assertEquals(null, (route("تولي اللعب") as? ChatRouteIntent.StartGameplay)?.gameQuery)
    }

    @Test
    fun `play request with full game name extracts it`() {
        assertEquals(
            "سباق المعلومات",
            (route("العب لعبة سباق المعلومات") as? ChatRouteIntent.StartGameplay)?.gameQuery
        )
    }

    @Test
    fun `play requests never route to conversational chat`() {
        listOf("العب", "العب لعبة", "العب معي في لعبة ببجي", "تولي اللعب", "شغل اللعب").forEach {
            assertFalse(route(it) is ChatRouteIntent.ConversationalChat)
            assertTrue(route(it) is ChatRouteIntent.StartGameplay)
        }
    }

    // ---- 1.1.7: التذكير المتكرر للنموذج صاحب القرار ----

    @Test
    fun `recurring reminder routes to model plan not one-off`() {
        assertTrue(route("ذكّرني كل يوم الساعة 8 بالدواء")
            is ChatRouteIntent.ExecuteCommandPlan)
        assertTrue(route("ذكرني كل اثنين وأربعاء الساعة 8 بالرياضة")
            is ChatRouteIntent.ExecuteCommandPlan)
        assertTrue(route("تذكير يوميا الساعة 9 بالماء")
            is ChatRouteIntent.ExecuteCommandPlan)
        assertTrue(route("remind me every monday at 8 to exercise")
            is ChatRouteIntent.ExecuteCommandPlan)
    }

    @Test
    fun `one-off reminder and cancel recurring stay deterministic`() {
        assertTrue(route("ذكّرني غدا الساعة 8 بالدواء")
            is ChatRouteIntent.CreateTaskOrReminder)
        assertTrue(route("الغي التذكير اليومي")
            is ChatRouteIntent.CancelTaskOrReminder)
        assertTrue(route("ما هو التذكير اليومي؟")
            is ChatRouteIntent.ConversationalChat)
    }
}
