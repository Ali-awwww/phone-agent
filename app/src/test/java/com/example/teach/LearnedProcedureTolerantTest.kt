package com.example.teach

import com.example.testloop.BugReportDriver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.31 Phase 2b — Learn slice (RESEARCH-1.0.31-LEARN §3.1 R1–R6).
 *
 * RED-before: written against the v1.0.30 matcher/JSON. R1/R2 must
 * FAIL on the old scoring (prefix 20, no Arabic normalisation);
 * R5/R6 must FAIL to compile (no packageName / isBugReportFlow
 * fields yet) until the slice lands. Pure-Kotlin, kotlinc harness.
 */
class LearnedProcedureTolerantTest {

    @Test
    fun r1_prefixPlusClassMatches() {
        val step = LearnedStep(
            action = LearnedAction.CLICK,
            text = "تثبيت",
            className = "android.widget.Button"
        )
        val node = NodeDescriptor(text = "تثبيت التطبيق الآن", className = "android.widget.Button")
        assertEquals(40, LearnedStepMatcher.matchScore(step, node))
        assertNotNull(LearnedStepMatcher.bestMatch(step, listOf(node)))
    }

    @Test
    fun r2_arabicNormalisationMatches() {
        val step = LearnedStep(action = LearnedAction.CLICK, text = "أخذ تقرير أخطاء")
        val node = NodeDescriptor(text = "اخذ تقرير اخطاء")
        assertEquals(40, LearnedStepMatcher.matchScore(step, node))
        assertNotNull(LearnedStepMatcher.bestMatch(step, listOf(node)))
    }

    @Test
    fun r3_containsAloneStillDoesNotMatch() {
        // تصحيح بناء (تناقض في البحث نفسه): §3.1 R3 يقول «يبقى 20»
        // لنفس زوج النصوص الذي يسجّله R1 بادئة 30 (30+صنف 10 = 40) —
        // فالبادئة 30 هي الصحيحة (الأثر المحسوب في §2.1ج)، والنتيجة
        // الأمنية نفسها: 30 < 40 فلا مطابقة ولا نقر.
        val step = LearnedStep(action = LearnedAction.CLICK, text = "تثبيت")
        val node = NodeDescriptor(text = "تثبيت التطبيق الآن")
        assertEquals(30, LearnedStepMatcher.matchScore(step, node))
        assertNull(LearnedStepMatcher.bestMatch(step, listOf(node)))
    }

    @Test
    fun r4_containsPlusResourceIdMatches() {
        val step = LearnedStep(
            action = LearnedAction.CLICK,
            text = "تثبيت",
            resourceId = "com.example:id/title"
        )
        val node = NodeDescriptor(text = "تثبيت التطبيق", resourceId = "com.example:id/title")
        // «تثبيت التطبيق» بادئة ممتدة لـ«تثبيت» (30) + معرّف مورد (20) = 50:
        // البحث يقول «يحتوي+معرّف = 40» لأنه يحسب البادئة احتواءً (20)؛
        // النتيجة نفسها (يطابق) — والعدد الصحيح مع بادئة 30 هو 50.
        assertEquals(50, LearnedStepMatcher.matchScore(step, node))
        assertNotNull(LearnedStepMatcher.bestMatch(step, listOf(node)))
    }

    @Test
    fun r5_legacyJsonWithoutPackageNameReadsEmpty() {
        val step = LearnedStep(action = LearnedAction.CLICK, text = "تثبيت")
        val restored = LearnedStep.fromJson(
            org.json.JSONObject(
                "{\"action\":\"CLICK\",\"text\":\"تثبيت\",\"contentDescription\":\"\"," +
                    "\"resourceId\":\"\",\"className\":\"\",\"screenHashBefore\":\"\"," +
                    "\"screenHashAfter\":\"\"}"
            )
        )
        assertEquals("", restored.packageName)
        assertEquals(step.text, restored.text)
    }

    @Test
    fun r6_jsonRoundTripKeepsPackageNameAndBugReportFlow() {
        val procedure = LearnedProcedure(
            name = "تقرير الأخطاء",
            steps = listOf(
                LearnedStep(
                    action = LearnedAction.CLICK,
                    text = "أخذ تقرير أخطاء",
                    packageName = "com.android.settings",
                    className = "android.widget.TextView"
                )
            ),
            createdAtMs = 1700000000000L,
            androidVersion = 34,
            appVersion = "1.0.31",
            isBugReportFlow = true
        )
        val restored = LearnedProcedure.fromJson(procedure.toJson().toString())
        assertNotNull(restored)
        restored!!
        assertEquals("com.android.settings", restored.steps[0].packageName)
        assertTrue(restored.isBugReportFlow)
    }

    @Test
    fun policy_resolveStepFindsUniqueBest() {
        val step = LearnedStep(action = LearnedAction.CLICK, text = "تثبيت")
        val nodes = listOf(
            NodeDescriptor(text = "تثبيت التطبيق الآن"),
            NodeDescriptor(text = "تثبيت", className = "android.widget.Button"),
            NodeDescriptor(text = "إلغاء")
        )
        val resolved = LearnedRunPolicy.resolveStep(step, nodes)
        assertTrue(resolved is StepResolution.Found)
        assertEquals("تثبيت", (resolved as StepResolution.Found).node.text)
    }

    @Test
    fun policy_resolveStepTieIsAmbiguousNeverSilentClick() {
        val step = LearnedStep(action = LearnedAction.CLICK, text = "موافق")
        val nodes = listOf(
            NodeDescriptor(text = "موافق"),
            NodeDescriptor(text = "موافق")
        )
        assertEquals(StepResolution.Ambiguous, LearnedRunPolicy.resolveStep(step, nodes))
    }

    @Test
    fun policy_resolveStepNoMatchIsNotFound() {
        val step = LearnedStep(action = LearnedAction.CLICK, text = "تثبيت")
        val nodes = listOf(NodeDescriptor(text = "إلغاء"))
        assertEquals(StepResolution.NotFound, LearnedRunPolicy.resolveStep(step, nodes))
    }

    @Test
    fun policy_isBugReportFlowDetectsTakeBugReportLabel() {
        val steps = listOf(
            LearnedStep(action = LearnedAction.CLICK, text = "أخذ تقرير أخطاء"),
            LearnedStep(action = LearnedAction.CLICK, text = "تقرير تفاعلي")
        )
        assertTrue(
            LearnedRunPolicy.isBugReportFlow(steps, BugReportDriver.TAKE_BUG_REPORT_LABELS)
        )
        val other = listOf(
            LearnedStep(action = LearnedAction.CLICK, text = "فتح الإعدادات")
        )
        assertFalse(
            LearnedRunPolicy.isBugReportFlow(other, BugReportDriver.TAKE_BUG_REPORT_LABELS)
        )
    }

    @Test
    fun policy_systemScreenStepDiffersFromDominantPackage() {
        val steps = listOf(
            LearnedStep(action = LearnedAction.CLICK, text = "أخذ تقرير أخطاء", packageName = "com.android.settings"),
            LearnedStep(action = LearnedAction.CLICK, text = "مشاركة", packageName = "com.android.intentshare")
        )
        assertEquals("com.android.settings", LearnedRunPolicy.dominantPackage(steps))
        assertFalse(LearnedRunPolicy.isSystemScreenStep(steps[0], "com.android.settings"))
        assertTrue(LearnedRunPolicy.isSystemScreenStep(steps[1], "com.android.settings"))
    }

    @Test
    fun policy_staleCardNamesFailedStep() {
        val title = LearnedRunPolicy.staleCardTitle(
            failedStepIndex = 2, totalSteps = 7, soughtLabel = "تقرير تفاعلي"
        )
        assertTrue(title.contains("3 من 7"))
        assertTrue(title.contains("تقرير تفاعلي"))
        val body = LearnedRunPolicy.staleCardBody(
            reason = FailReason.NOT_FOUND, soughtScreenAr = "خيارات المطوّر"
        )
        assertTrue(body.contains("خيارات المطوّر"))
    }
}
