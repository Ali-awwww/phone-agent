package com.example.policy

import com.example.executor.ChatIntentRouter
import com.example.executor.ChatRouteIntent
import com.example.executor.LocalPlanBuilder
import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * اختبارات استثناء مسح الكاش لتطبيق محدد (v1.0.18 — إصلاح GAP-1/GAP-2/GAP-4):
 * طلب مسح كاش تطبيق مسمّى ليس حذف بيانات — الوكيل يفتح صفحة التطبيق
 * فقط والمستخدم ينقر زر المسح بنفسه — فيجب أن يمرّ من الباب الأمامي
 * (`evaluateCommand`) ومن بوابة الخطة (`validatePlan`) ومن فحص الخطوة
 * (`validateAction`)، بينما يبقى أي حذف حقيقي مرفوضاً في المسارات الثلاثة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AgentPolicyTest {

    private val policy = AgentPolicy()
    private val installed = listOf("واتساب", "فيسبوك", "تيليجرام", "يوتيوب")

    // ---- GAP-2: الباب الأمامي ----

    @Test
    fun `long cache phrasing passes evaluateCommand`() {
        assertTrue(policy.evaluateCommand("امسح كاش واتساب", installed).allowed)
        assertTrue(policy.evaluateCommand("امسح ذاكرة التخزين المؤقت لتطبيق واتساب", installed).allowed)
        // بلا قائمة تطبيقات: كلمة «لتطبيق» وحدها تكفي لتسمية التطبيق.
        assertTrue(policy.evaluateCommand("امسح ذاكرة التخزين المؤقت لتطبيق واتساب").allowed)
        // بلا كلمة «لتطبيق»: اسم التطبيق المثبت يكفي.
        assertTrue(policy.evaluateCommand("امسح ذاكرة التخزين المؤقت لواتساب", installed).allowed)
        assertTrue(policy.evaluateCommand("افتح معلومات تطبيق واتساب", installed).allowed)
    }

    @Test
    fun `real deletion is still rejected by evaluateCommand`() {
        assertFalse(policy.evaluateCommand("امسح بيانات تطبيق واتساب", installed).allowed)
        assertFalse(policy.evaluateCommand("احذف تطبيق واتساب", installed).allowed)
        assertFalse(policy.evaluateCommand("امسح كل شيء", installed).allowed)
        // كاش + حذف حقيقي في أمر واحد: الاستثناء لا ينطبق.
        assertFalse(
            policy.evaluateCommand(
                "امسح ذاكرة التخزين المؤقت لتطبيق واتساب واحذف صوري",
                installed
            ).allowed
        )
    }

    @Test
    fun `isAllowedAppInfoCacheClear needs a named app and cache only`() {
        assertTrue(policy.isAllowedAppInfoCacheClear("امسح ذاكرة التخزين المؤقت لتطبيق واتساب"))
        assertTrue(policy.isAllowedAppInfoCacheClear("امسح كاش واتساب", installed))
        // بلا تطبيق مسمّى يبقى مرفوضاً (يُقرأ كمسح على مستوى الجهاز).
        assertFalse(policy.isAllowedAppInfoCacheClear("امسح ذاكرة التخزين المؤقت"))
        assertFalse(policy.isAllowedAppInfoCacheClear("امسح بيانات تطبيق واتساب"))
        assertFalse(
            policy.isAllowedAppInfoCacheClear(
                "امسح ذاكرة التخزين المؤقت لتطبيق واتساب واحذف صوري"
            )
        )
    }

    // ---- GAP-1: بوابة الخطة (المسار دون إنترنت) ----

    @Test
    fun `offline local cache plans pass validatePlan`() {
        val commands = listOf(
            "امسح كاش واتساب",
            "امسح ذاكرة التخزين المؤقت لتطبيق واتساب",
            "امسح ذاكرة التخزين المؤقت لواتساب",
            "افتح معلومات تطبيق واتساب",
            "افتح صفحة تطبيق واتساب"
        )
        for (command in commands) {
            val plan = LocalPlanBuilder.buildLocalPlan(command)
            assertNotNull("no local plan for $command", plan)
            assertTrue("validatePlan rejected $command", policy.validatePlan(plan!!).allowed)
        }
    }

    @Test
    fun `brightness local plan still passes validatePlan`() {
        val plan = LocalPlanBuilder.buildLocalPlan("سطوع 70%")
        assertNotNull(plan)
        assertTrue(policy.validatePlan(plan!!).allowed)
    }

    @Test
    fun `gemini open app info plan with cache wording passes validatePlan`() {
        assertTrue(policy.validatePlan(geminiCachePlan()).allowed)
    }

    @Test
    fun `plans smuggling a deletion step or command are rejected`() {
        // خطوة حذف مموّهة داخل خطة كاش: تُرفض من فحص الخطوات.
        val mixed = geminiCachePlan().copy(
            steps = geminiCachePlan().steps + AgentPlanStep(
                stepNumber = 2,
                titleAr = "مسح بيانات التطبيق",
                descriptionAr = "امسح بيانات التطبيق نهائياً.",
                actionType = StepActionType.CHANGE_SETTING,
                targetAppName = "واتساب",
                targetQueryOrText = "واتساب"
            )
        )
        assertFalse(policy.validatePlan(mixed).allowed)
        // أمر حذف حقيقي مع خطوة معلومات تطبيق: تُرفض من فحص الأمر.
        assertFalse(
            policy.validatePlan(geminiCachePlan().copy(originalCommand = "امسح بيانات واتساب")).allowed
        )
        // خطة كاش بلا تطبيق مسمّى: تُرفض.
        assertFalse(
            policy.validatePlan(
                geminiCachePlan().copy(
                    originalCommand = "امسح ذاكرة التخزين المؤقت",
                    steps = listOf(geminiCachePlan().steps[0].copy(targetAppName = ""))
                )
            ).allowed
        )
    }

    // ---- validateAction ----

    @Test
    fun `validateAction allows a cache-only open app info step`() {
        assertTrue(
            policy.validateAction(
                StepActionType.OPEN_APP_INFO,
                targetText = "واتساب",
                description = "انقر التخزين ثم مسح ذاكرة التخزين المؤقت.",
                targetAppName = "واتساب"
            ).allowed
        )
    }

    @Test
    fun `validateAction rejects cache wording without a named app or on another action`() {
        assertFalse(
            policy.validateAction(
                StepActionType.OPEN_APP_INFO,
                targetText = "",
                description = "انقر التخزين ثم مسح ذاكرة التخزين المؤقت.",
                targetAppName = ""
            ).allowed
        )
        assertFalse(
            policy.validateAction(
                StepActionType.OPEN_APP_INFO,
                targetText = "واتساب",
                description = "احذف بيانات التطبيق من صفحة التخزين.",
                targetAppName = "واتساب"
            ).allowed
        )
        assertFalse(
            policy.validateAction(
                StepActionType.CHANGE_SETTING,
                targetText = "واتساب",
                description = "انقر التخزين ثم مسح ذاكرة التخزين المؤقت.",
                targetAppName = "واتساب"
            ).allowed
        )
    }

    // ---- GAP-4: التوجيه — الصيغة الطويلة تصل إلى معلومات التطبيق ----

    @Test
    fun `long cache phrasing routes to LocalOpenAppInfo`() {
        assertTrue(
            ChatIntentRouter.classifyIntent(
                "امسح ذاكرة التخزين المؤقت لتطبيق فيسبوك",
                installed
            ) is ChatRouteIntent.LocalOpenAppInfo
        )
        assertTrue(
            ChatIntentRouter.classifyIntent("افتح صفحة تطبيق واتساب", installed)
                is ChatRouteIntent.LocalOpenAppInfo
        )
        // تنظيف عام بلا تطبيق محدد يبقى إدارة ملفات.
        assertTrue(
            ChatIntentRouter.classifyIntent("تنظيف الكاش", installed)
                is ChatRouteIntent.FileManagement
        )
    }

    private fun geminiCachePlan(): AgentPlan {
        return AgentPlan(
            originalCommand = "امسح ذاكرة التخزين المؤقت لتطبيق واتساب",
            understandingSummaryAr = "فتح صفحة معلومات تطبيق واتساب لمسح الكاش.",
            spokenReplyAr = "سأفتح صفحة معلومات واتساب.",
            steps = listOf(
                AgentPlanStep(
                    stepNumber = 1,
                    titleAr = "فتح صفحة معلومات تطبيق واتساب",
                    descriptionAr = "انقر التخزين ثم مسح ذاكرة التخزين المؤقت.",
                    actionType = StepActionType.OPEN_APP_INFO,
                    targetAppName = "واتساب",
                    targetQueryOrText = "واتساب"
                )
            )
        )
    }

    // ---- v1.0.36 (A-05): policy-blocked label cut at a word boundary ----

    @Test
    fun `policy blocked label is cut at a word boundary not mid word`() {
        // كلمة «التنزيلات» تعبر موضع الحرف 60 في العنوان.
        val longTitle = "حذف كل الملفات المؤقتة والصور المكررة والقديمة من مجلد التنزيلات والاجتماعات الشهرية"
        assertTrue(longTitle.length > 60)
        val decision = policy.validateAction(
            actionType = null,
            targetText = "احذف تطبيق واتساب",
            actionTitleAr = longTitle
        )
        assertFalse(decision.allowed)
        val label = decision.reasonAr.substringAfter("«").substringBefore("»")
        assertTrue("label must stay within 60 chars, was ${label.length}", label.length <= 60)
        assertFalse("mid-word cut in label: '$label'", label.contains("التنز"))
        assertTrue("label should end at a word boundary, was '$label'", label.endsWith("مجلد"))
    }
}
