package com.example.executor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * وكيل الهاتف v1.0.23 — اختبارات كاشفي المنفّذ العام في الموجّه.
 * تُستدعى `classifyIntentInternal` مباشرة — وهي ما يستدعيه
 * `ToolRegistry.resolveIntent` (المدخل الحقيقي) دون أي فحص إضافي.
 * (تُشغَّل في CI عبر Robolectric؛ وتُتحقق محلياً عبر harness الـ kotlinc
 * نفسه بلا مشغّل Robolectric — انظر BUILD-REPORT-1.0.23.md.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatIntentRouterInstallTest {

    private fun route(raw: String) = ChatIntentRouter.classifyIntentInternal(raw)

    // ---- أمر «نزّل وثبّت تطبيق X» ----

    @Test
    fun `install app by name routes to LocalInstallApp`() {
        val intent = route("نزّل تطبيق واتساب")
        assertTrue(intent is ChatRouteIntent.LocalInstallApp)
        val install = intent as ChatRouteIntent.LocalInstallApp
        assertEquals("واتساب", install.appQuery)
        assertEquals(null, install.packageName)
        assertFalse(install.installThisOpenApp)
    }

    @Test
    fun `install verb variants route to LocalInstallApp`() {
        assertTrue(route("ثبّت تطبيق تيليجرام") is ChatRouteIntent.LocalInstallApp)
        assertTrue(route("حمّل تطبيق فيسبوك") is ChatRouteIntent.LocalInstallApp)
        assertTrue(route("نزّل واتساب") is ChatRouteIntent.LocalInstallApp)
        assertTrue(route("ثبّت لي تطبيق زوم") is ChatRouteIntent.LocalInstallApp)
        assertTrue(route("حمّل تطبيق تيليجرام من المتجر") is ChatRouteIntent.LocalInstallApp)
    }

    @Test
    fun `explicit package is used directly`() {
        val intent = route("ثبّت com.whatsapp") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("com.whatsapp", intent?.packageName)
        assertEquals("com.whatsapp", intent?.appQuery)
    }

    @Test
    fun `install this app routes to open store page path`() {
        val intent = route("ثبّت هذا التطبيق") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertTrue(intent?.installThisOpenApp == true)
        assertEquals(null, intent?.packageName)
    }

    @Test
    fun `install updates is not an install app command`() {
        val intent = route("ثبّت تحديثات التطبيقات")
        assertFalse(intent is ChatRouteIntent.LocalInstallApp)
    }

    @Test
    fun `informational question about install is conversational`() {
        assertTrue(route("ما هو التثبيت؟") is ChatRouteIntent.ConversationalChat)
    }

    @Test
    fun `compound install command falls through to gemini path`() {
        // «... ثم افتح ...» مركّب — يُترك لمسار Gemini لا للخطة الحتمية.
        assertFalse(route("نزّل واتساب ثم افتحه") is ChatRouteIntent.LocalInstallApp)
    }

    // ---- أمر «اضغط زر X في لعبة Y» ----

    @Test
    fun `tap named button in game routes to LocalGameTask`() {
        val intent = route("اضغط زر ابدأ في لعبة سباق المعلومات")
        assertTrue(intent is ChatRouteIntent.LocalGameTask)
        val task = intent as ChatRouteIntent.LocalGameTask
        assertEquals("ابدأ", task.buttonLabel)
        assertEquals("سباق المعلومات", task.gameQuery)
    }

    @Test
    fun `game task verb and wording variants`() {
        val tapped = route("انقر زر اجمع في لعبة ستيك وار") as? ChatRouteIntent.LocalGameTask
        assertTrue(tapped != null)
        assertEquals("اجمع", tapped?.buttonLabel)
        val noZir = route("اضغط ابدأ في لعبة سباق المعلومات") as? ChatRouteIntent.LocalGameTask
        assertTrue(noZir != null)
        assertEquals("ابدأ", noZir?.buttonLabel)
    }

    @Test
    fun `bare play command still routes to gameplay not game task`() {
        assertTrue(route("العب اللعبة") is ChatRouteIntent.StartGameplay)
        assertFalse(route("العب اللعبة") is ChatRouteIntent.LocalGameTask)
    }

    // ---- عدم كسر المسارات القديمة ----

    @Test
    fun `open app still routes to LocalOpenApp`() {
        assertTrue(route("افتح تطبيق واتساب") is ChatRouteIntent.LocalOpenApp)
    }

    @Test
    fun `install and game task are FLASH tier`() {
        assertEquals(
            ModelRouteTier.FLASH,
            ChatIntentRouter.classifyModelTier("نزّل تطبيق واتساب")
        )
        assertEquals(
            ModelRouteTier.FLASH,
            ChatIntentRouter.classifyModelTier("اضغط زر ابدأ في لعبة سباق المعلومات")
        )
    }

    // ---- سجل الأدوات يعرف الأداتين الجديدتين (لا UNKNOWN) ----

    @Test
    fun `tool registry resolves install_app`() {
        val resolution = ToolRegistry.resolveIntent("نزّل تطبيق واتساب")
        assertEquals("install_app", resolution.toolName)
        assertTrue(resolution.intent is ChatRouteIntent.LocalInstallApp)
    }

    @Test
    fun `tool registry resolves game_task`() {
        val resolution = ToolRegistry.resolveIntent("اضغط زر ابدأ في لعبة سباق المعلومات")
        assertEquals("game_task", resolution.toolName)
        assertTrue(resolution.intent is ChatRouteIntent.LocalGameTask)
    }

    // ---- FIX ROUND 1 — اختبارات انحدار لعيوب QA (D1–D7) ----
    // كُتبت أولاً على الكود غير المُصلح (فشل متوقع)، ثم أُصلح الكود حتى نجحت.

    // D1: «لي» البادئة تُحذف من الاسم («نزل لي واتساب» → «واتساب»).
    @Test
    fun `fix d1 nazzil li whatsapp extracts whatsapp`() {
        val intent = route("نزل لي واتساب") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("واتساب", intent?.appQuery)
        assertEquals(null, intent?.packageName)
    }

    @Test
    fun `fix d1 thabbit li whatsapp extracts whatsapp`() {
        val intent = route("ثبّت لي واتساب") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("واتساب", intent?.appQuery)
    }

    @Test
    fun `fix d1 hammil li facebook extracts facebook`() {
        val intent = route("حمّل لي تطبيق فيسبوك") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("فيسبوك", intent?.appQuery)
    }

    @Test
    fun `fix d1 rakkib extracts name`() {
        val intent = route("ركّب تطبيق سباق المعلومات") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("سباق المعلومات", intent?.appQuery)
    }

    // D2: صيغ «ال» («التطبيق الفلاني») ضجيج لا جزء من الاسم.
    @Test
    fun `fix d2 nazzil li alfulani extracts alfulani`() {
        val intent = route("نزل لي التطبيق الفلاني") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("الفلاني", intent?.appQuery)
    }

    @Test
    fun `fix d2 nazzil altatbiq alfulani extracts alfulani`() {
        val intent = route("نزل التطبيق الفلاني") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("الفلاني", intent?.appQuery)
    }

    // D3: أدب الطلب اللاحق («من فضلك»، «لو سمحت»، «رجاءً») يُحذف من الاسم.
    @Test
    fun `fix d3 trailing min fadlik stripped`() {
        val intent = route("نزل لي واتساب من فضلك") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("واتساب", intent?.appQuery)
    }

    @Test
    fun `fix d3 trailing law samaht stripped`() {
        val intent = route("نزل واتساب لو سمحت") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("واتساب", intent?.appQuery)
    }

    @Test
    fun `fix d3 trailing rajaa stripped`() {
        val intent = route("ثبّت واتساب رجاءً") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("واتساب", intent?.appQuery)
    }

    // D4: علامتا التنصيص «» (و"") تُحذفان من الاسم والزر.
    @Test
    fun `fix d4 quoted app name strips quotes`() {
        val intent = route("نزل تطبيق «واتساب»") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("واتساب", intent?.appQuery)
    }

    @Test
    fun `fix d4 english double quotes stripped from app name`() {
        val intent = route("نزل تطبيق \"واتساب\"") as? ChatRouteIntent.LocalInstallApp
        assertTrue(intent != null)
        assertEquals("واتساب", intent?.appQuery)
    }

    @Test
    fun `fix d4 quoted button strips quotes`() {
        val intent = route("اضغط زر «ابدأ» في لعبة سباق المعلومات") as? ChatRouteIntent.LocalGameTask
        assertTrue(intent != null)
        assertEquals("ابدأ", intent?.buttonLabel)
        assertEquals("سباق المعلومات", intent?.gameQuery)
    }

    // D5: أمر بلا هدف حقيقي لا يُوجَّه للتثبيت — بل سؤال «أي تطبيق؟» صريح.
    @Test
    fun `fix d5 thabbit altatbiq asks which app`() {
        val intent = route("ثبت التطبيق")
        assertFalse(intent is ChatRouteIntent.LocalInstallApp)
        assertTrue(intent is ChatRouteIntent.ConversationalChat)
        assertTrue((intent as ChatRouteIntent.ConversationalChat).message.contains("أي تطبيق"))
    }

    @Test
    fun `fix d5 thabbit li asks which app`() {
        val intent = route("ثبت لي")
        assertFalse(intent is ChatRouteIntent.LocalInstallApp)
        assertTrue(intent is ChatRouteIntent.ConversationalChat)
        assertTrue((intent as ChatRouteIntent.ConversationalChat).message.contains("أي تطبيق"))
    }

    @Test
    fun `fix d5 nazzil li altatbiq asks which app`() {
        val intent = route("نزل لي التطبيق")
        assertFalse(intent is ChatRouteIntent.LocalInstallApp)
        assertTrue(intent is ChatRouteIntent.ConversationalChat)
        assertTrue((intent as ChatRouteIntent.ConversationalChat).message.contains("أي تطبيق"))
    }

    @Test
    fun `fix d5 nazzil li asks which app`() {
        val intent = route("نزل لي")
        assertFalse(intent is ChatRouteIntent.LocalInstallApp)
        assertTrue(intent is ChatRouteIntent.ConversationalChat)
        assertTrue((intent as ChatRouteIntent.ConversationalChat).message.contains("أي تطبيق"))
    }

    // D6: «لعبة» وحدها ليست اسم لعبة — سؤال «في أي لعبة؟».
    @Test
    fun `fix d6 missing game name asks which game`() {
        val intent = route("اضغط زر ابدأ في لعبة")
        assertFalse(intent is ChatRouteIntent.LocalGameTask)
        assertTrue(intent is ChatRouteIntent.ConversationalChat)
        assertTrue((intent as ChatRouteIntent.ConversationalChat).message.contains("أي لعبة"))
    }

    // D7: «زر» وحده ليس زراً — سؤال «أي زر؟».
    @Test
    fun `fix d7 missing button asks which button`() {
        val intent = route("اضغط زر في لعبة سباق المعلومات")
        assertFalse(intent is ChatRouteIntent.LocalGameTask)
        assertTrue(intent is ChatRouteIntent.ConversationalChat)
        assertTrue((intent as ChatRouteIntent.ConversationalChat).message.contains("أي زر"))
    }

    // D8: زر «شراء» يُوجَّه كمهمة لعبة (ليُرفض عند التنفيذ بقائمة الحظر
    // لا بصمت) — والحظر نفسه يُختبر في GenericTaskEngineTest.
    @Test
    fun `fix d8 purchase button is blocked by the blocklist`() {
        val intent = route("اضغط زر شراء في لعبة ستيك وار") as? ChatRouteIntent.LocalGameTask
        assertTrue(intent != null)
        assertEquals("شراء", intent?.buttonLabel)
        assertTrue(isBlockedGameButtonLabel(intent?.buttonLabel ?: ""))
        assertTrue(isBlockedGameButtonLabel("اشترِ"))
        assertTrue(isBlockedGameButtonLabel("ادفع الآن"))
    }
}
