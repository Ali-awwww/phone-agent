// سياسة التشغيل المتسامح للإجراءات المتعلَّمة — v1.0.31 (شريحة Learn،
// RESEARCH-1.0.31-LEARN §2.1–§2.2).
//
// نقية (بلا Android) لتُفحص في الـ harness. المُشغِّل نفسه
// (LearnedProcedureRunner) يبقى مرتبطاً بالخدمة؛ هذه السياسة هي
// القرارات القابلة للاختبار: حلّ الخطوة الفريد، وكشف تدفق تقرير
// الأخطاء، وكشف خطوة الشاشة المتغيرة، وصياغة بطاقة الفشل.
package com.example.teach

/** نتيجة حلّ خطوة متعلَّمة ضد عقد حية: وجدت / غموض / لم توجد. */
sealed interface StepResolution {
    data class Found(val node: NodeDescriptor) : StepResolution
    data object Ambiguous : StepResolution
    data object NotFound : StepResolution
}

object LearnedRunPolicy {

    /**
     * حلّ الخطوة: أفضل عقدة مطابقة — فريدة فقط. عقدتان بنفس أعلى
     * نتيجة = غموض (توقف بلا نقر صامت أبداً)؛ لا عقدة تبلغ الحد =
     * لم توجد.
     */
    fun resolveStep(step: LearnedStep, nodes: List<NodeDescriptor>): StepResolution {
        val scored = nodes
            .map { it to LearnedStepMatcher.matchScore(step, it) }
            .filter { it.second >= LearnedStepMatcher.MIN_MATCH_SCORE }
            .sortedByDescending { it.second }
        if (scored.isEmpty()) return StepResolution.NotFound
        if (scored.size > 1 && scored[0].second == scored[1].second) {
            return StepResolution.Ambiguous
        }
        return StepResolution.Found(scored[0].first)
    }

    /** هل يتضمن الإجراء نقرة على إحدى تسميات «أخذ تقرير أخطاء»؟ */
    fun isBugReportFlow(steps: List<LearnedStep>, bugReportLabels: List<String>): Boolean {
        if (steps.isEmpty() || bugReportLabels.isEmpty()) return false
        val normalizedLabels = bugReportLabels.map { normalizeArabicForMatch(it) }
        return steps.any { step ->
            if (step.action != LearnedAction.CLICK) return@any false
            val candidates = listOf(step.text, step.contentDescription)
                .filter { it.isNotBlank() }
                .map { normalizeArabicForMatch(it) }
            candidates.any { candidate ->
                normalizedLabels.any { label ->
                    candidate == label || candidate.contains(label) || label.contains(candidate)
                }
            }
        }
    }

    /** حزمة الإجراء الغالبة (الأكثر تكراراً بين الخطوات المسجّلة). */
    fun dominantPackage(steps: List<LearnedStep>): String {
        return steps
            .map { it.packageName }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key.orEmpty()
    }

    /**
     * خطوة شاشة نظام متغيرة: حزمتها المسجّلة تختلف عن حزمة
     * الإجراء الغالبة (شاشة مشاركة / ستارة إشعارات على XOS).
     * حزمة شاشة المشاركة على XOS غير معروفة من الكود — يجمعها QA
     * على الجهاز؛ والقاعدة الاحتياطية هنا آمنة (اختلاف الحزمة).
     */
    fun isSystemScreenStep(step: LearnedStep, dominantPackage: String): Boolean {
        return step.packageName.isNotBlank() &&
            dominantPackage.isNotBlank() &&
            step.packageName != dominantPackage
    }

    /** عنوان بطاقة الفشل: يسمّي الخطوة الفاشلة والتسمية المطلوبة. */
    fun staleCardTitle(failedStepIndex: Int, totalSteps: Int, soughtLabel: String): String {
        val label = soughtLabel.ifBlank { "عنصر بلا تسمية" }
        return "تعذّر في الخطوة ${failedStepIndex + 1} من $totalSteps — لم أجد «$label»"
    }

    /** جسم بطاقة الفشل حسب السبب (قوالب تُملأ من التشغيل، لا نصوص مكتوبة يدوياً). */
    fun staleCardBody(reason: FailReason, soughtScreenAr: String, soughtLabel: String = ""): String {
        return when (reason) {
            FailReason.NOT_FOUND -> {
                val screen = soughtScreenAr.ifBlank { "الشاشة الحالية" }
                "كنت في شاشة «$screen». قد يكون تغيّر اسم الزر أو مكانه."
            }
            FailReason.SCREEN_CHANGED -> {
                "هذه الخطوة في شاشة تتغيّر كل مرة (شاشة المشاركة) — إعادة التعليم لن تصلحها، لأن الأشخاص والتطبيقات فيها يتبدلون. نفّذ هذه الخطوة بنفسك."
            }
            FailReason.AMBIGUOUS -> {
                val label = soughtLabel.ifBlank { "هذا الاسم" }
                "وجدت زرّين باسم «$label» — لم أنقر أياً منهما. أعد التعليم بنقرة أدق، أو احذف أحدهما من الشاشة."
            }
            FailReason.TIMEOUT -> {
                "انتهت مهلة انتظار الشاشة — قد تكون الشاشة بطيئة أو تغيّرت."
            }
        }
    }
}
