package com.example.onboarding

import com.example.diagnostics.ReliabilityItemId
import com.example.model.AgentPlan
import com.example.model.AgentPlanStep
import com.example.model.StepActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * «أول خمس دقائق» (1.0.80): منطق نقي — إبهار بلا حجب
 * (النموذج صاحب القرار، المعاينة عرض فقط)، تنبيه موت
 * خدمة مرة باليوم كحد أقصى، وبطاقة صباح مرة باليوم.
 */
class FirstMinutesTest {

    private val nothingMeasured = GuidedSetupMeasured(
        accessibilityEnabled = false,
        notificationsEnabled = false,
        batteryExempt = false,
        backupProviderKeyPresent = false
    )

    private val allMeasured = GuidedSetupMeasured(
        accessibilityEnabled = true,
        notificationsEnabled = true,
        batteryExempt = true,
        backupProviderKeyPresent = false
    )

    private fun plan(stepCount: Int): AgentPlan = AgentPlan(
        originalCommand = "افتح يوتيوب وابحث عن دروس خط",
        understandingSummaryAr = "فتح يوتيوب والبحث عن دروس خط",
        spokenReplyAr = "حاضر",
        steps = (1..stepCount).map { i ->
            AgentPlanStep(
                stepNumber = i,
                titleAr = "خطوة $i",
                descriptionAr = "وصف $i",
                actionType = StepActionType.OPEN_APP,
                requiresApproval = i == stepCount
            )
        }
    )

    @Test
    fun `إبهار بلا حجب - أمر فارغ أو تحميل يمنع الطلب فقط`() {
        assertFalse(WowPolicy.canRequest("", loading = false))
        assertFalse(WowPolicy.canRequest("  ", loading = false))
        assertFalse(
            WowPolicy.canRequest("افتح يوتيوب", loading = true)
        )
        assertTrue(
            WowPolicy.canRequest("افتح يوتيوب", loading = false)
        )
        // بلا خطة أصلًا لا يُطلب أي إذن ولا يُحجب شيء:
        // الأذونات تُحسب من القياس وحده عند عرض الخطة.
        assertNotNull(WowPolicy.nextNeeded(nothingMeasured))
    }

    @Test
    fun `معاينة الخطة من النموذج كما هي وبلا قص صامت`() {
        val preview = WowPolicy.previewFromPlan(plan(8))
        assertEquals("افتح يوتيوب وابحث عن دروس خط", preview.command)
        assertEquals(8, preview.steps.size)
        assertTrue(preview.steps.last().requiresApproval)
        val (visible, rest) = WowPolicy.visibleSteps(preview)
        assertEquals(WowPolicy.MAX_PREVIEW_STEPS, visible.size)
        assertEquals(2, rest)
        val (allVisible, noRest) = WowPolicy.visibleSteps(
            WowPolicy.previewFromPlan(plan(3))
        )
        assertEquals(3, allVisible.size)
        assertEquals(0, noRest)
    }

    @Test
    fun `الأذونات واحدة واحدة بترتيب الحاجة ومع سببها`() {
        val needed = WowPolicy.neededPermissions(nothingMeasured)
        assertEquals(
            listOf(
                GuidedSetupStep.ACCESSIBILITY,
                GuidedSetupStep.NOTIFICATIONS,
                GuidedSetupStep.BATTERY
            ),
            needed.map { it.step }
        )
        assertTrue(needed.all { it.reasonAr.isNotBlank() })
        assertEquals(
            GuidedSetupStep.ACCESSIBILITY,
            WowPolicy.nextNeeded(nothingMeasured)?.step
        )
        // منحت إمكانية الوصول: التالية الإشعارات وحدها.
        val afterAccessibility = nothingMeasured.copy(
            accessibilityEnabled = true
        )
        assertEquals(
            GuidedSetupStep.NOTIFICATIONS,
            WowPolicy.nextNeeded(afterAccessibility)?.step
        )
        // اكتملت الحاجة: لا طلب آخر أبدًا.
        assertNull(WowPolicy.nextNeeded(allMeasured))
        assertTrue(
            WowPolicy.neededPermissions(allMeasured).isEmpty()
        )
    }

    @Test
    fun `ثقة مرئية - بشوف وما بشوف بلغة بسيطة`() {
        assertTrue(TrustVisibility.sees.isNotEmpty())
        assertTrue(TrustVisibility.doesNotSee.isNotEmpty())
        assertTrue(
            TrustVisibility.doesNotSee.any {
                it.titleAr.contains("كلمات مرور")
            }
        )
        assertTrue(
            TrustVisibility.LOG_AND_STOP_AR.contains("السجل")
        )
        assertTrue(
            TrustVisibility.LOG_AND_STOP_AR.contains("الإيقاف")
        )
    }

    @Test
    fun `تنبيه موت الخدمة مرة باليوم كحد أقصى`() {
        val missing = listOf(ReliabilityItemId.ACCESSIBILITY)
        val alert = ServiceAlertPolicy.decide(
            criticalMissing = missing,
            agentWasWorking = true,
            optedOut = false,
            lastAlertDayKey = 20261210,
            todayKey = 20261211
        )
        assertNotNull(alert)
        assertEquals(
            ReliabilityItemId.ACCESSIBILITY,
            alert?.fixTarget
        )
        assertTrue(alert!!.messageAr.contains("إمكانية الوصول"))
        // نُبّه اليوم: صمت حتى الغد.
        assertNull(
            ServiceAlertPolicy.decide(
                missing, true, false, 20261211, 20261211
            )
        )
        // «لا تنبهني»: صمت نهائي.
        assertNull(
            ServiceAlertPolicy.decide(
                missing, true, true, 0, 20261211
            )
        )
        // وكيل لم يعمل بعد: لا إزعاج لمستخدم جديد.
        assertNull(
            ServiceAlertPolicy.decide(
                missing, false, false, 0, 20261211
            )
        )
        // لا نقص حرج: لا تنبيه.
        assertNull(
            ServiceAlertPolicy.decide(
                emptyList(), true, false, 0, 20261211
            )
        )
        // البطارية وحدها: الهدف صفحتها هي.
        val batteryAlert = ServiceAlertPolicy.decide(
            listOf(ReliabilityItemId.BATTERY),
            true, false, 0, 20261211
        )
        assertEquals(
            ReliabilityItemId.BATTERY,
            batteryAlert?.fixTarget
        )
        assertTrue(batteryAlert!!.messageAr.contains("البطارية"))
    }

    @Test
    fun `بطاقة الصباح مرة باليوم وبموافقة علي فقط`() {
        // مفعّل + صباح + لم تُغلق اليوم: تظهر.
        assertTrue(
            MorningCardPolicy.shouldShow(
                routineEnabledByUser = true,
                hourOfDay = 8,
                dismissedDayKey = 20261210,
                todayKey = 20261211
            )
        )
        // أُغلقت اليوم: لا تعود اليوم.
        assertFalse(
            MorningCardPolicy.shouldShow(
                true, 8, 20261211, 20261211
            )
        )
        // لم يفعّل الروتين: لا بطاقة مفاجئة أبدًا.
        assertFalse(
            MorningCardPolicy.shouldShow(
                false, 8, 0, 20261211
            )
        )
        // خارج نافذة الصباح: لا تظهر.
        assertFalse(
            MorningCardPolicy.shouldShow(
                true, 3, 0, 20261211
            )
        )
        assertFalse(
            MorningCardPolicy.shouldShow(
                true, 13, 0, 20261211
            )
        )
        assertTrue(
            MorningCardPolicy.shouldShow(
                true, 5, 0, 20261211
            )
        )
    }

    @Test
    fun `موجز الصباح من بيانات موجودة فقط وبلا قص صامت`() {
        val empty = MorningCardPolicy.brief(
            pendingTaskTitles = emptyList(),
            agentReady = true
        )
        assertEquals(1, empty.linesAr.size)
        assertTrue(empty.linesAr[0].contains("لا مهام"))
        assertTrue(empty.statusAr.contains("جاهز"))

        val many = MorningCardPolicy.brief(
            pendingTaskTitles = listOf(
                "اتصال بأمي", "دواء", "اجتماع", "شراء خبز",
                "رياضة"
            ),
            agentReady = false
        )
        assertEquals(
            MorningCardPolicy.MAX_NAMED_TASKS + 1,
            many.linesAr.size
        )
        assertTrue(many.linesAr.last().contains("2"))
        assertTrue(many.statusAr.contains("بند حرج"))
    }

    @Test
    fun `مفتاح اليوم ثابت داخل اليوم ويتغير عبره`() {
        val morning = java.util.Calendar.getInstance().apply {
            set(2026, 11, 11, 6, 0, 0)
        }.timeInMillis
        val night = java.util.Calendar.getInstance().apply {
            set(2026, 11, 11, 23, 0, 0)
        }.timeInMillis
        val nextDay = java.util.Calendar.getInstance().apply {
            set(2026, 11, 12, 6, 0, 0)
        }.timeInMillis
        assertEquals(DayKey.of(morning), DayKey.of(night))
        assertEquals(20261211, DayKey.of(morning))
        assertTrue(DayKey.of(nextDay) != DayKey.of(morning))
    }
}
