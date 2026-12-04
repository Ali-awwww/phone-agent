// التعلّم بالتقليد — مُشغِّل الإجراء المتعلَّم — v1.0.29 (teach).
//
// طبقة فوق BugReportDriver لا بديل عنه: الخطوات المتعلَّمة
// تُعاد حلّها حياً (هوية دلالية → عقدة حية → نقر في موضعها
// الحالي)، وكل خطوة تُتحقق قبلها/بعدها. سلّم الاسترداد:
//  (1) حلّ مباشر + نقر؛
//  (2) تمرير وإعادة المحاولة (findAndClickHumanLike)؛
//  (3) إن غابت العقدة بعدها → الإجراء «قديم» ويتوقف التشغيل،
//      مع اسم الخطوة التي كسرته وعرض إعادة التعليم — لا نقر أعمى
//      أبداً، ولا نقر بالإحداثيات المخزَّنة (لا إحداثيات مخزَّنة
//      أصلاً).
//
// الموافقة: إن ظهر حوار تأكيد تقرير الأخطاء أثناء التشغيل،
// يتوقف المُشغِّل ويسأل علي (عبر onNeedsUserConfirmation،
// بمهلة 120 ثانية ثم رفض) — فلا يُنقَر زر الموافقة إلا بموافقة
// جديدة في هذا التشغيل نفسه. اختيار الشخص في شاشة المشاركة
// يدوي دائماً (كما في BugReportDriver اليوم) — لا يُسجَّل ولا
// يُعاد تشغيله صامتاً.
package com.example.teach

import com.example.reports.structureHash
import com.example.service.GameElementBound
import com.example.service.PhoneAgentAccessibilityService
import com.example.testloop.BugReportDriver
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

class LearnedProcedureRunner {

    data class RunResult(
        val success: Boolean,
        /** الخطوة الفاشلة بالعربية (فارغة عند النجاح). */
        val failedStepAr: String = "",
        /** صار الإجراء قديماً (تغيّرت الواجهة) — يُقترح إعادة التعليم. */
        val stale: Boolean = false,
        val stepsExecuted: Int = 0
    )

    /**
     * يشغّل الإجراء المتعلَّم كاملاً.
     *
     * @param onNeedsUserConfirmation يُستدعى بنص السؤال عند حوار
     *   موافقة؛ يعيد true للمتابعة أو false للرفض (مهلة 120ث).
     */
    suspend fun run(
        procedure: LearnedProcedure,
        service: PhoneAgentAccessibilityService,
        onProgress: ((String) -> Unit)? = null,
        onNeedsUserConfirmation: suspend (String) -> Boolean
    ): RunResult {
        var executed = 0
        for ((index, step) in procedure.steps.withIndex()) {
            val stepAr = "الخطوة ${index + 1}/${procedure.steps.size}: ${step.displayLabel()}"
            onProgress?.invoke(stepAr)

            // حوار موافقة قبل كل خطوة: لا موافقة تلقائية أبداً.
            if (isConsentDialogOnScreen(service)) {
                val agreed = withTimeoutOrNull(LearnedProcedureLimits.CONFIRM_TIMEOUT_MS) {
                    onNeedsUserConfirmation(
                        "ظهر حوار تأكيد تقرير الأخطاء — أوافق على المتابعة؟"
                    )
                } ?: false
                if (!agreed) {
                    return RunResult(
                        success = false,
                        failedStepAr = "رفضتَ تأكيد تقرير الأخطاء (أو انتهت المهلة) — توقفت عند $stepAr.",
                        stepsExecuted = executed
                    )
                }
            }

            when (step.action) {
                LearnedAction.WAIT_FOR_SCREEN -> {
                    if (step.screenHashAfter.isNotBlank() &&
                        !waitForScreen(service, step.screenHashAfter)
                    ) {
                        return RunResult(
                            success = false,
                            failedStepAr = "لم تظهر الشاشة المتوقعة بعد $stepAr — الواجهة تغيّرت على ما يبدو.",
                            stale = true,
                            stepsExecuted = executed
                        )
                    }
                }
                LearnedAction.CLICK -> {
                    if (!executeClickStep(service, step)) {
                        return RunResult(
                            success = false,
                            failedStepAr = "لم أجد «${step.displayLabel()}» على الشاشة في $stepAr — الواجهة تغيّرت على ما يبدو.",
                            stale = true,
                            stepsExecuted = executed
                        )
                    }
                    executed++
                }
            }
        }
        return RunResult(success = true, stepsExecuted = executed)
    }

    /** حوار نوع التقرير + زر تأكيد ظاهران معاً = حوار موافقة. */
    private fun isConsentDialogOnScreen(service: PhoneAgentAccessibilityService): Boolean {
        val texts = service.captureCurrentScreen()?.visibleTexts.orEmpty()
        if (texts.isEmpty()) return false
        val joined = texts.joinToString(" ")
        val hasTypeDialog = BugReportDriver.REPORT_TYPE_DIALOG_LABELS.any { joined.contains(it) }
        val hasConfirm = BugReportDriver.CONFIRM_REPORT_LABELS.any { joined.contains(it) }
        return hasTypeDialog && hasConfirm
    }

    private suspend fun waitForScreen(
        service: PhoneAgentAccessibilityService,
        expectedHash: String
    ): Boolean {
        val deadline = System.currentTimeMillis() + LearnedProcedureLimits.WAIT_SCREEN_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            val observation = service.captureDetailedScreenForGame()
            if (observation != null && structureHash(observation.elements) == expectedHash) {
                return true
            }
            delay(500L)
        }
        return false
    }

    /**
     * سلّم النقر: (1) حلّ مباشر من العناصر الحية + نقر بموضعها
     * الحالي؛ (2) تمرير وإعادة المحاولة؛ (3) فشل = قديم.
     * بصمة «بعد» غير المتطابقة لا تُفشل وحدها (إشعار عابر قد
     * يغيّر البنية) — الفشل الحقيقي هو غياب عقدة الخطوة التالية.
     */
    private suspend fun executeClickStep(
        service: PhoneAgentAccessibilityService,
        step: LearnedStep
    ): Boolean {
        // (1) الحلّ المباشر.
        val direct = findLiveElement(service, step)
        if (direct != null) {
            if (service.performTapAt(direct.centerXRatio, direct.centerYRatio)) {
                delay(800L)
                return true
            }
        }
        // (2) التمرير وإعادة المحاولة (يطابق بالنص/الوصف وينقر).
        val label = step.text.ifBlank { step.contentDescription }
        if (label.isNotBlank() && service.findAndClickHumanLike(label)) {
            delay(800L)
            return true
        }
        return false
    }

    /** أفضل عنصر حي مطابق للخطوة — فريد فقط، وإلا null (غموض = توقف). */
    private fun findLiveElement(
        service: PhoneAgentAccessibilityService,
        step: LearnedStep
    ): GameElementBound? {
        val observation = service.captureDetailedScreenForGame() ?: return null
        val scored = observation.elements.mapIndexed { index, element ->
            index to LearnedStepMatcher.matchScore(
                step,
                NodeDescriptor(
                    text = element.label,
                    contentDescription = element.contentDescription,
                    resourceId = element.resourceId,
                    className = element.className
                )
            )
        }.filter { it.second >= LearnedStepMatcher.MIN_MATCH_SCORE }
            .sortedByDescending { it.second }
        if (scored.isEmpty()) return null
        // عقدتان بنفس أعلى نتيجة = غموض — لا نقر صامتاً أبداً.
        if (scored.size > 1 && scored[0].second == scored[1].second) return null
        return observation.elements[scored[0].first]
    }
}
