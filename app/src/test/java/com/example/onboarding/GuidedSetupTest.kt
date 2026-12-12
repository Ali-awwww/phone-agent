package com.example.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * إعداد أول تشغيل موجَّه (1.0.74): منطق الخطوات النقي —
 * القياس الحقيقي يتقدم على القرار المحفوظ، الاستئناف من
 * حيث توقف، والتقدم بأرقام حقيقية.
 */
class GuidedSetupTest {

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
        backupProviderKeyPresent = true
    )

    @Test
    fun `سبع خطوات بترتيب ثابت والاختياري مصرّح`() {
        assertEquals(7, GuidedSetupPolicy.steps.size)
        assertEquals(
            listOf(
                GuidedSetupStep.WELCOME,
                GuidedSetupStep.ACCESSIBILITY,
                GuidedSetupStep.FIRST_COMMAND,
                GuidedSetupStep.NOTIFICATIONS,
                GuidedSetupStep.BATTERY,
                GuidedSetupStep.PROVIDER,
                GuidedSetupStep.THEME
            ),
            GuidedSetupPolicy.steps
        )
        assertTrue(GuidedSetupStep.PROVIDER.optional)
        assertTrue(GuidedSetupStep.THEME.optional)
        assertFalse(GuidedSetupStep.ACCESSIBILITY.optional)
    }

    @Test
    fun `قياس حقيقي يتقدم على تخطي سابق وإذن مسحوب يعود لاحقًا`() {
        val saved = GuidedSetupSaved(
            skippedSteps = setOf(
                GuidedSetupStep.ACCESSIBILITY,
                GuidedSetupStep.BATTERY
            ),
            doneSteps = setOf(GuidedSetupStep.NOTIFICATIONS)
        )
        // إمكانية الوصول مُنحت خارج المسار: «تم» رغم التخطي.
        // الإشعارات سُحبت بعد إتمامها: «لاحقًا» لا «تم» كاذبة.
        // البطارية غير مستثناة: قياسها الناقص يبقيها لاحقًا.
        val states = GuidedSetupPolicy.states(
            nothingMeasured.copy(accessibilityEnabled = true),
            saved
        )
        assertEquals(
            GuidedStepState.DONE,
            states[GuidedSetupStep.ACCESSIBILITY]
        )
        assertEquals(
            GuidedStepState.PENDING,
            states[GuidedSetupStep.NOTIFICATIONS]
        )
        assertEquals(
            GuidedStepState.PENDING,
            states[GuidedSetupStep.BATTERY]
        )
    }

    @Test
    fun `مزوّد اختياري بلا مفتاح لا يُحسم إلا بقرار ومفتاحه يتمّه`() {
        val skipped = GuidedSetupPolicy.states(
            nothingMeasured,
            GuidedSetupSaved(
                skippedSteps = setOf(GuidedSetupStep.PROVIDER)
            )
        )
        assertEquals(
            GuidedStepState.SKIPPED,
            skipped[GuidedSetupStep.PROVIDER]
        )
        val undecided = GuidedSetupPolicy.states(
            nothingMeasured, GuidedSetupSaved()
        )
        assertEquals(
            GuidedStepState.PENDING,
            undecided[GuidedSetupStep.PROVIDER]
        )
        val withKey = GuidedSetupPolicy.states(
            allMeasured, GuidedSetupSaved()
        )
        assertEquals(
            GuidedStepState.DONE,
            withKey[GuidedSetupStep.PROVIDER]
        )
    }

    @Test
    fun `استئناف من المحفوظة غير المحسومة وإلا أول لاحقًا`() {
        val saved = GuidedSetupSaved(
            started = true,
            later = true,
            currentStep = GuidedSetupStep.BATTERY,
            doneSteps = setOf(GuidedSetupStep.WELCOME)
        )
        val states = GuidedSetupPolicy.states(
            nothingMeasured.copy(
                accessibilityEnabled = true,
                notificationsEnabled = true
            ),
            saved
        )
        assertEquals(
            GuidedSetupStep.BATTERY,
            GuidedSetupPolicy.resumeStep(states, saved)
        )
        // المحفوظة حُسمت بالقياس أثناء الغياب: أول لاحقًا
        // بترتيب 1.0.95 هو أول أمر ناجح قبل الاختياري.
        val resolvedSaved = GuidedSetupPolicy.states(
            allMeasured, saved
        )
        assertEquals(
            GuidedSetupStep.FIRST_COMMAND,
            GuidedSetupPolicy.resumeStep(resolvedSaved, saved)
        )
        // إعادة فتح بعد الإكمال للمراجعة تبدأ من الأولى.
        assertEquals(
            GuidedSetupStep.WELCOME,
            GuidedSetupPolicy.resumeStep(
                resolvedSaved, saved, restart = true
            )
        )
    }

    @Test
    fun `تقدم وعدّ محسوم وسطر حالة بأرقام حقيقية`() {
        assertEquals(
            "خطوة ١ من ٧",
            GuidedSetupPolicy.progressLineAr(
                GuidedSetupStep.WELCOME
            )
        )
        assertEquals(
            "خطوة ٣ من ٧",
            GuidedSetupPolicy.progressLineAr(
                GuidedSetupStep.FIRST_COMMAND
            )
        )
        assertEquals(
            "خطوة ٧ من ٧",
            GuidedSetupPolicy.progressLineAr(
                GuidedSetupStep.THEME
            )
        )
        val saved = GuidedSetupSaved(
            doneSteps = setOf(
                GuidedSetupStep.WELCOME,
                GuidedSetupStep.THEME
            ),
            skippedSteps = setOf(GuidedSetupStep.PROVIDER)
        )
        val states = GuidedSetupPolicy.states(
            nothingMeasured.copy(accessibilityEnabled = true),
            saved
        )
        // ترحيب + وصول مقاس + ثيم + مزوّد متخطى = ٤ محسومة.
        assertEquals(4, GuidedSetupPolicy.resolvedCount(states))
        assertFalse(GuidedSetupPolicy.allResolved(states))
        assertEquals(
            "أُنجز ٤ من ٧ خطوات",
            GuidedSetupPolicy.statusLineAr(states, saved)
        )
        assertEquals(
            "لم يبدأ بعد — ٧ خطوات قصيرة",
            GuidedSetupPolicy.statusLineAr(
                GuidedSetupPolicy.states(
                    nothingMeasured, GuidedSetupSaved()
                ),
                GuidedSetupSaved()
            )
        )
        val doneSaved = saved.copy(
            completed = true,
            doneSteps = setOf(
                GuidedSetupStep.WELCOME,
                GuidedSetupStep.THEME,
                GuidedSetupStep.FIRST_COMMAND
            )
        )
        val doneStates = GuidedSetupPolicy.states(
            allMeasured, doneSaved
        )
        assertTrue(GuidedSetupPolicy.allResolved(doneStates))
        assertEquals(
            "مكتمل — افتح لمراجعته متى شئت",
            GuidedSetupPolicy.statusLineAr(doneStates, doneSaved)
        )
    }

    @Test
    fun `تالية غير محسومة بعد الحالية أو لا شيء`() {
        val states = GuidedSetupPolicy.states(
            allMeasured,
            GuidedSetupSaved(
                doneSteps = setOf(GuidedSetupStep.WELCOME)
            )
        )
        assertEquals(
            GuidedSetupStep.THEME,
            GuidedSetupPolicy.nextPending(
                states, GuidedSetupStep.BATTERY
            )
        )
        val allDone = GuidedSetupPolicy.states(
            allMeasured,
            GuidedSetupSaved(
                doneSteps = setOf(
                    GuidedSetupStep.WELCOME,
                    GuidedSetupStep.THEME,
                    GuidedSetupStep.FIRST_COMMAND
                )
            )
        )
        assertNull(
            GuidedSetupPolicy.nextPending(
                allDone, GuidedSetupStep.FIRST_COMMAND
            )
        )
    }

    @Test
    fun `تسميات حالات عربية صريحة`() {
        assertEquals(
            "تم",
            GuidedSetupPolicy.stateLabelAr(GuidedStepState.DONE)
        )
        assertEquals(
            "تخطي",
            GuidedSetupPolicy.stateLabelAr(
                GuidedStepState.SKIPPED
            )
        )
        assertEquals(
            "لاحقًا",
            GuidedSetupPolicy.stateLabelAr(
                GuidedStepState.PENDING
            )
        )
    }

    // 1.1.16: عدّ نقرات المسار الكامل قبل/بعد — قبل:
    // دخول١ مثال١ خطة١ إذن١ فتح١ موافقة١ نظام٤ تالية١
    // مسودة١ إرسال١ إشعارات٢ تالية١ بطارية٢ تالية١
    // تخطي مزوّد١ إبقاء ثيم١ إنهاء١ = ٢٣. بعد: مثال
    // مملوء وتقدّم تلقائي عند القياس وإنهاء مبكر = ١٦.
    @Test
    fun `إنهاء مبكر عند اكتمال الأساسي فقط`() {
        val coreDone = GuidedSetupPolicy.states(
            allMeasured.copy(backupProviderKeyPresent = false),
            GuidedSetupSaved(
                doneSteps = setOf(
                    GuidedSetupStep.WELCOME,
                    GuidedSetupStep.FIRST_COMMAND
                )
            )
        )
        assertTrue(GuidedSetupPolicy.canFinishEarly(coreDone))
        val corePending = GuidedSetupPolicy.states(
            nothingMeasured,
            GuidedSetupSaved(
                doneSteps = setOf(GuidedSetupStep.WELCOME)
            )
        )
        assertFalse(
            GuidedSetupPolicy.canFinishEarly(corePending)
        )
        val allDone = GuidedSetupPolicy.states(
            allMeasured,
            GuidedSetupSaved(
                doneSteps = setOf(
                    GuidedSetupStep.WELCOME,
                    GuidedSetupStep.FIRST_COMMAND,
                    GuidedSetupStep.THEME
                )
            )
        )
        assertFalse(GuidedSetupPolicy.canFinishEarly(allDone))
    }

    @Test
    fun `تقدّم تلقائي عند انتقال القياس فقط`() {
        assertTrue(
            GuidedSetupPolicy.measuredTransitionDone(
                GuidedSetupStep.ACCESSIBILITY,
                nothingMeasured,
                nothingMeasured.copy(
                    accessibilityEnabled = true
                )
            )
        )
        // مفعّلة أصلًا عند الفتح للمراجعة: لا قفز.
        assertFalse(
            GuidedSetupPolicy.measuredTransitionDone(
                GuidedSetupStep.ACCESSIBILITY,
                allMeasured, allMeasured
            )
        )
        assertFalse(
            GuidedSetupPolicy.measuredTransitionDone(
                GuidedSetupStep.WELCOME,
                nothingMeasured, allMeasured
            )
        )
    }
}
