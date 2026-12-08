package com.example.executor

import com.example.model.StepActionType
import com.example.model.brightnessPercentToSystem
import com.example.model.brightnessSystemToPercent
import com.example.model.clampBrightnessPercent
import com.example.model.extractAppInfoTarget
import com.example.model.parseBrightnessDelta
import com.example.model.parseBrightnessPercent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * اختبارات النواة دون إنترنت (v1.0.18): محللات السطوع ومعلومات التطبيق،
 * والموجّه المحلي للفعلين الجديدين، والمخطط المحلي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalPlanBuilderTest {

    // ---- parseBrightnessPercent ----

    @Test
    fun `parseBrightnessPercent accepts percent sign and arabic words`() {
        assertEquals(70, parseBrightnessPercent("سطوع 70%"))
        assertEquals(80, parseBrightnessPercent("اضبط السطوع على 80 بالمئة"))
        assertEquals(70, parseBrightnessPercent("سطوع الشاشة 70"))
        assertEquals(70, parseBrightnessPercent("السطوع ٧٠"))
        assertEquals(100, parseBrightnessPercent("سطوع كامل"))
        assertEquals(50, parseBrightnessPercent("السطوع النصف"))
        assertEquals(100, parseBrightnessPercent("brightness 100%"))
    }

    @Test
    fun `parseBrightnessPercent clamps out of range and rejects non commands`() {
        assertEquals(100, parseBrightnessPercent("سطوع 150%"))
        assertEquals(0, parseBrightnessPercent("سطوع 0%"))
        assertNull(parseBrightnessPercent("ما هو السطوع؟"))
        assertNull(parseBrightnessPercent("ارفع مستوى الصوت"))
        assertNull(parseBrightnessPercent("ما هي عاصمة فرنسا؟"))
        assertNull(parseBrightnessPercent("السطوع"))
    }

    @Test
    fun `parseBrightnessDelta handles relative up and down only for brightness`() {
        assertEquals(20, parseBrightnessDelta("ارفع السطوع"))
        assertEquals(20, parseBrightnessDelta("زد سطوع الشاشة"))
        assertEquals(-20, parseBrightnessDelta("خفف السطوع"))
        assertEquals(-20, parseBrightnessDelta("اخفض سطوع الشاشة"))
        assertNull(parseBrightnessDelta("ارفع مستوى الصوت"))
        assertNull(parseBrightnessDelta("اخفض الصوت"))
        assertNull(parseBrightnessDelta("سطوع 70%"))
    }

    @Test
    fun `brightness clamp and conversion are consistent`() {
        assertEquals(5, clampBrightnessPercent(0))
        assertEquals(5, clampBrightnessPercent(-10))
        assertEquals(100, clampBrightnessPercent(150))
        assertEquals(70, clampBrightnessPercent(70))
        assertEquals(255, brightnessPercentToSystem(100))
        assertEquals(0, brightnessPercentToSystem(0))
        assertEquals(127, brightnessPercentToSystem(50))
        assertEquals(100, brightnessSystemToPercent(255))
        assertEquals(0, brightnessSystemToPercent(0))
        assertEquals(49, brightnessSystemToPercent(127))
    }

    // ---- extractAppInfoTarget ----

    @Test
    fun `extractAppInfoTarget finds the app in cache and info phrasings`() {
        assertEquals("واتساب", extractAppInfoTarget("امسح كاش واتساب"))
        assertEquals("فيسبوك", extractAppInfoTarget("امسح ذاكرة التخزين المؤقت لتطبيق فيسبوك"))
        assertEquals("واتساب", extractAppInfoTarget("افتح معلومات تطبيق واتساب"))
        assertEquals("واتساب", extractAppInfoTarget("افتح صفحة تطبيق واتساب"))
        assertEquals("واتساب", extractAppInfoTarget("معلومات تطبيق واتساب"))
        assertEquals("واتساب", extractAppInfoTarget("افتح معلومات واتساب"))
    }

    @Test
    fun `extractAppInfoTarget returns null without a specific app or for general questions`() {
        assertNull(extractAppInfoTarget("امسح الكاش"))
        assertNull(extractAppInfoTarget("تنظيف الكاش"))
        assertNull(extractAppInfoTarget("ما هي ذاكرة التخزين المؤقت؟"))
        assertNull(extractAppInfoTarget("اعرض معلومات عن الذكاء الاصطناعي"))
        assertNull(extractAppInfoTarget("امسح كاش واتساب ثم افتح فيسبوك"))
    }

    // ---- local intent routing ----

    @Test
    fun `brightness commands route to LocalSetBrightness with FLASH tier`() {
        val absolute = ChatIntentRouter.classifyIntent("سطوع 70%")
        assertTrue(absolute is ChatRouteIntent.LocalSetBrightness)
        assertEquals(70, (absolute as ChatRouteIntent.LocalSetBrightness).targetPercent)
        assertNull(absolute.deltaPercent)
        assertEquals(ModelRouteTier.FLASH, ChatIntentRouter.classifyModelTier("سطوع 70%"))

        val relative = ChatIntentRouter.classifyIntent("ارفع السطوع")
        assertTrue(relative is ChatRouteIntent.LocalSetBrightness)
        assertEquals(20, (relative as ChatRouteIntent.LocalSetBrightness).deltaPercent)
        assertNull(relative.targetPercent)

        assertTrue(ChatIntentRouter.classifyIntent("اضبط السطوع على 80 بالمئة") is ChatRouteIntent.LocalSetBrightness)
    }

    @Test
    fun `volume commands and brightness questions do not route to LocalSetBrightness`() {
        assertTrue(ChatIntentRouter.classifyIntent("ارفع مستوى الصوت") !is ChatRouteIntent.LocalSetBrightness)
        assertTrue(ChatIntentRouter.classifyIntent("ما هو السطوع؟") is ChatRouteIntent.ConversationalChat)
    }

    @Test
    fun `app info commands route to LocalOpenAppInfo with FLASH tier`() {
        val cache = ChatIntentRouter.classifyIntent("امسح كاش واتساب")
        assertTrue(cache is ChatRouteIntent.LocalOpenAppInfo)
        assertEquals("واتساب", (cache as ChatRouteIntent.LocalOpenAppInfo).appQuery)
        assertEquals(ModelRouteTier.FLASH, ChatIntentRouter.classifyModelTier("امسح كاش واتساب"))

        val info = ChatIntentRouter.classifyIntent("افتح معلومات تطبيق واتساب")
        assertTrue(info is ChatRouteIntent.LocalOpenAppInfo)
        assertEquals("واتساب", (info as ChatRouteIntent.LocalOpenAppInfo).appQuery)

        // عبارة إدارة الملفات العامة بلا تطبيق محدد تبقى إدارة ملفات.
        assertTrue(ChatIntentRouter.classifyIntent("امسح ذاكرة التخزين المؤقت لتطبيق فيسبوك") is ChatRouteIntent.LocalOpenAppInfo)
        assertTrue(ChatIntentRouter.classifyIntent("تنظيف الكاش") is ChatRouteIntent.FileManagement)
    }

    // ---- local planner ----

    @Test
    fun `buildLocalPlan builds a one step brightness plan`() {
        val plan = LocalPlanBuilder.buildLocalPlan("سطوع الشاشة 70")
        assertNotNull(plan)
        assertEquals(1, plan!!.steps.size)
        val step = plan.steps[0]
        assertEquals(StepActionType.SET_BRIGHTNESS, step.actionType)
        assertTrue(step.targetQueryOrText.contains("70"))
        // v1.0.35 (U-09): the spoken reply is the result only — no «محلية» /
        // «دون الحاجة إلى الشبكة» narration of the process.
        assertTrue(plan.spokenReplyAr.contains("سطوع"))
        assertTrue(plan.spokenReplyAr.contains("70"))
        assertFalse(plan.spokenReplyAr.contains("دون الحاجة إلى الشبكة"))
    }

    @Test
    fun `buildLocalPlan builds a one step app info plan`() {
        val plan = LocalPlanBuilder.buildLocalPlan("امسح كاش واتساب")
        assertNotNull(plan)
        assertEquals(1, plan!!.steps.size)
        val step = plan.steps[0]
        assertEquals(StepActionType.OPEN_APP_INFO, step.actionType)
        assertEquals("واتساب", step.targetAppName)
    }

    @Test
    fun `buildLocalPlan builds a settings panel plan for bluetooth`() {
        val plan = LocalPlanBuilder.buildLocalPlan("افتح إعدادات البلوتوث")
        assertNotNull(plan)
        assertEquals(1, plan!!.steps.size)
        assertEquals(StepActionType.CHANGE_SETTING, plan.steps[0].actionType)
        assertTrue(plan.steps[0].targetQueryOrText.contains("بلوتوث"))
    }

    @Test
    fun `buildLocalPlan returns null for compound general and direct handled commands`() {
        assertNull(LocalPlanBuilder.buildLocalPlan("سطوع 70% ثم افتح واتساب"))
        assertNull(LocalPlanBuilder.buildLocalPlan("ما هي عاصمة فرنسا؟"))
        assertNull(LocalPlanBuilder.buildLocalPlan("افتح واتساب"))
        assertNull(LocalPlanBuilder.buildLocalPlan("افتح الإعدادات"))
        assertNull(LocalPlanBuilder.buildLocalPlan("ما هو السطوع؟"))
        assertNull(LocalPlanBuilder.buildLocalPlan("اكتم صوت الهاتف"))
    }
}
