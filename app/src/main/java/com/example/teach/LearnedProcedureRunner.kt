// التعلّم بالتقليد — مُشغِّل الإجراء المتعلَّم — v1.0.29 (teach).
//
// طبقة فوق BugReportDriver لا بديل عنه: الخطوات المتعلَّمة
// تُعاد حلّها حياً (هوية دلالية → عقدة حية → نقر في موضعها
// الحالي)، وكل خطوة تُتحقق قبلها/بعدها.
//
// v1.0.31 (تشغيل متسامح، RESEARCH-1.0.31-LEARN §2.1): سلّم النقر
//  (1) حلّ مباشر مع إعادة استطلاع 3 ثوانٍ (كل 500ms)؛
//  (2) تمرير حقيقي وإعادة محاولة ≤3 (700ms استقرار بعد كل تمرير)؛
//  (3) findAndClickHumanLike كمحاولة أخيرة (مع حارس الغموض)؛
//  (4) الفشل يُسمّي الخطوة والتسمية والشاشة والسبب — لا «قديم»
//      عام بعد اليوم. خطوات الانتظار تُتخطّى وتُكمل (لا تُفشل
//      التشغيل)؛ خطوات النقر لا تُتخطّى أبداً. لا نقر أعمى، ولا
//      نقر بالإحداثيات المخزَّنة (لا إحداثيات مخزَّنة أصلاً).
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
        val stepsExecuted: Int = 0,
        /** فهرس الخطوة الفاشلة (صفري) — ‎-1 عند النجاح. */
        val failedStepIndex: Int = -1,
        /** التسمية المطلوبة التي لم تُوجد (أو كانت غامضة). */
        val soughtLabel: String = "",
        /** الشاشة التي كنّا فيها عند الفشل (أول نص ظاهر / الحزمة). */
        val soughtScreenAr: String = "",
        /** سبب الفشل — null عند النجاح أو رفض الموافقة. */
        val reason: FailReason? = null,
        /** فهارس خطوات الانتظار التي تُخطّيت (أُكمل بعدها بنجاح). */
        val skippedWaits: List<Int> = emptyList()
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
        val skippedWaits = mutableListOf<Int>()
        val dominantPackage = LearnedRunPolicy.dominantPackage(procedure.steps)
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
                        stepsExecuted = executed,
                        failedStepIndex = index,
                        soughtLabel = step.displayLabel(),
                        skippedWaits = skippedWaits
                    )
                }
            }

            when (step.action) {
                LearnedAction.WAIT_FOR_SCREEN -> {
                    if (step.screenHashAfter.isNotBlank() &&
                        !waitForScreen(service, step.screenHashAfter)
                    ) {
                        // v1.0.31 (P0-1): الانتظار يُتخطّى ويُكمل —
                        // الشاشة قد تكون بطيئة أو تغيّرت قليلاً؛
                        // الخطوة التالية هي الحكم الحقيقي.
                        skippedWaits.add(index)
                        onProgress?.invoke(
                            "تخطيت انتظار الشاشة في الخطوة ${index + 1} — أكملت بعدها بنجاح."
                        )
                    }
                }
                LearnedAction.CLICK -> {
                    when (val outcome = executeClickStep(service, step)) {
                        is ClickOutcome.Success -> executed++
                        is ClickOutcome.Failed -> {
                            val reason = when {
                                outcome.ambiguous -> FailReason.AMBIGUOUS
                                LearnedRunPolicy.isSystemScreenStep(step, dominantPackage) ->
                                    FailReason.SCREEN_CHANGED
                                else -> FailReason.NOT_FOUND
                            }
                            val label = step.displayLabel()
                            return RunResult(
                                success = false,
                                failedStepAr = "لم أجد «$label» على الشاشة في $stepAr — الواجهة تغيّرت على ما يبدو.",
                                // الغموض لا يُعتّق الإجراء: لا شيء
                                // تغيّر — نحتاج تعليماً أدق فقط.
                                stale = reason != FailReason.AMBIGUOUS,
                                stepsExecuted = executed,
                                failedStepIndex = index,
                                soughtLabel = label,
                                soughtScreenAr = currentScreenAr(service),
                                reason = reason,
                                skippedWaits = skippedWaits
                            )
                        }
                    }
                }
            }
        }
        return RunResult(success = true, stepsExecuted = executed, skippedWaits = skippedWaits)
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

    private sealed interface ClickOutcome {
        data object Success : ClickOutcome
        data class Failed(val ambiguous: Boolean) : ClickOutcome
    }

    /**
     * سلّم النقر (v1.0.31): (1) إعادة استطلاع 3 ثوانٍ (كل 500ms)
     * مع حلّ فريد في كل نبضة؛ (2) تمرير حقيقي وإعادة محاولة ≤3
     * (700ms استقرار بعد كل تمرير)؛ (3) findAndClickHumanLike
     * كمحاولة أخيرة. الغموض (عقدتان بنفس النتيجة) يفشل فوراً —
     * لا نقر صامتاً أبداً. بصمة «بعد» غير المتطابقة لا تُفشل
     * وحدها (إشعار عابر قد يغيّر البنية) — الفشل الحقيقي هو
     * غياب عقدة الخطوة التالية.
     */
    private suspend fun executeClickStep(
        service: PhoneAgentAccessibilityService,
        step: LearnedStep
    ): ClickOutcome {
        // (1) إعادة استطلاع 3 ثوانٍ — العنصر قد يظهر متأخراً
        // (شاشة بطيئة، تحميل، رسوم متحركة).
        val pollDeadline = System.currentTimeMillis() + 3_000L
        while (System.currentTimeMillis() < pollDeadline) {
            when (val resolved = resolveLiveBound(service, step)) {
                is BoundResolution.Found -> {
                    if (service.performTapAt(resolved.bound.centerXRatio, resolved.bound.centerYRatio)) {
                        delay(800L)
                        return ClickOutcome.Success
                    }
                    // النقر فشل تقنياً — أعد الاستطلاع حتى انتهاء المهلة.
                }
                is BoundResolution.Ambiguous -> return ClickOutcome.Failed(ambiguous = true)
                is BoundResolution.NotFound -> { /* أعد الاستطلاع */ }
            }
            delay(500L)
        }
        // (2) تمرير حقيقي وإعادة محاولة ≤3.
        repeat(3) {
            service.scrollForward()
            delay(700L)
            when (val resolved = resolveLiveBound(service, step)) {
                is BoundResolution.Found -> {
                    if (service.performTapAt(resolved.bound.centerXRatio, resolved.bound.centerYRatio)) {
                        delay(800L)
                        return ClickOutcome.Success
                    }
                }
                is BoundResolution.Ambiguous -> return ClickOutcome.Failed(ambiguous = true)
                is BoundResolution.NotFound -> { /* تمرير آخر */ }
            }
        }
        // (3) محاولة أخيرة عبر findAndClickHumanLike (مع حارس الغموض
        // في الخدمة — تعادل أعلى نتيجتين يمنع النقر).
        val label = step.text.ifBlank { step.contentDescription }
        if (label.isNotBlank() && service.findAndClickHumanLike(label)) {
            delay(800L)
            return ClickOutcome.Success
        }
        return ClickOutcome.Failed(ambiguous = false)
    }

    /** حلّ الخطوة ضد لقطة طازجة — يعيد العنصر الحي الفريد أو سبب الفشل. */
    private fun resolveLiveBound(
        service: PhoneAgentAccessibilityService,
        step: LearnedStep
    ): BoundResolution {
        val observation = service.captureDetailedScreenForGame() ?: return BoundResolution.NotFound
        val nodes = observation.elements.map { element ->
            NodeDescriptor(
                text = element.label,
                contentDescription = element.contentDescription,
                resourceId = element.resourceId,
                className = element.className
            )
        }
        return when (val resolved = LearnedRunPolicy.resolveStep(step, nodes)) {
            // القائمتان متوازيتان: فهرس العقدة هو فهرس العنصر.
            is StepResolution.Found -> BoundResolution.Found(
                observation.elements[nodes.indexOf(resolved.node)]
            )
            is StepResolution.Ambiguous -> BoundResolution.Ambiguous
            is StepResolution.NotFound -> BoundResolution.NotFound
        }
    }

    private sealed interface BoundResolution {
        data class Found(val bound: GameElementBound) : BoundResolution
        data object Ambiguous : BoundResolution
        data object NotFound : BoundResolution
    }

    /** الشاشة الحالية عند الفشل: أول نص ظاهر، وإلا الحزمة. */
    private fun currentScreenAr(service: PhoneAgentAccessibilityService): String {
        val snapshot = service.captureCurrentScreen()
        val firstText = snapshot?.visibleTexts?.firstOrNull { it.isNotBlank() }
        if (!firstText.isNullOrBlank()) return firstText
        val pkg = service.captureDetailedScreenForGame()?.snapshot?.packageName
        return pkg.orEmpty()
    }
}
