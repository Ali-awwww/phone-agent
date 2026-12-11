package com.example.executor

import com.example.model.AgentPlan
import com.example.model.StepActionType

/**
 * 1.0.85 «تجربة إضافات الفيديو» مكيفة داخل Agent ai:
 *
 * ١) بساطة (Ponytail): النموذج يخطط بأقل خطوات في الموجّه،
 * وهذه السياسة تضغط فقط ما هو عديم الأثر يقينًا من خطته —
 * تكرار حرفي متتالٍ وانتظار/قراءة مكررة بنفس الهدف —
 * فلا تحذف فعلًا ولا تحققًا ولا موافقة أبدًا. النموذج صاحب
 * القرار؛ الضغط إزالة حشو لا إعادة تخطيط.
 *
 * ٢) مراجعة بعين جديدة (Elephant-Goldfish): للمهام المعقدة
 * أو الحساسة فقط تُراجَع الخطة بسياق نظيف (الأمر والخطة
 * فقط، بلا محادثة ولا ذاكرة ولا شاشة) قبل التنفيذ. المراجعة
 * تنبيه لعلي لا تعديل تلقائي ولا بديل عن الموافقات.
 */
object LeanPlanPolicy {

    /** انتظار/قراءة: تكرارها المتتالي بنفس الهدف حشو. */
    private val repeatableTypes = setOf(
        StepActionType.WAIT_AND_VERIFY,
        StepActionType.READ_SCREEN_AND_SUMMARIZE
    )

    data class Result(val plan: AgentPlan, val removedSteps: Int)

    /**
     * ضغط حشو الخطة: دمج تكرار حرفي متتالٍ وانتظار/قراءة متتالية
     * بنفس النوع والهدف في أولها، وإعادة ترقيم. أي خطوة
     * بموافقة أو فعل حقيقي تبقى حرفيًا كما قررها النموذج.
     * خطة بسؤال توضيحي أو فارغة تمر كما هي.
     */
    fun compact(plan: AgentPlan): Result {
        if (plan.steps.isEmpty() || plan.clarification != null) {
            return Result(plan, 0)
        }
        val kept = mutableListOf<com.example.model.AgentPlanStep>()
        for (step in plan.steps) {
            val previous = kept.lastOrNull()
            // تكرار حرفي متتالٍ أو انتظار/قراءة بنفس الهدف:
            // حشو يقيني. أي اختلاف بالهدف أو موافقة يبقيه.
            if (previous != null &&
                !step.requiresApproval &&
                previous.actionType == step.actionType &&
                previous.targetAppName.trim() ==
                step.targetAppName.trim() &&
                previous.targetQueryOrText.trim() ==
                step.targetQueryOrText.trim() &&
                (step.actionType in repeatableTypes ||
                    previous.titleAr.trim() ==
                    step.titleAr.trim())
            ) {
                continue
            }
            kept += step
        }
        if (kept.size == plan.steps.size) return Result(plan, 0)
        val renumbered = kept.mapIndexed { index, step ->
            step.copy(stepNumber = index + 1)
        }
        return Result(
            plan.copy(steps = renumbered),
            plan.steps.size - kept.size
        )
    }

    /** متوسط خطوات خطط — لقياس قبل/بعد المحاكى في الاختبارات. */
    fun averageSteps(plans: List<AgentPlan>): Double =
        if (plans.isEmpty()) 0.0
        else plans.sumOf { it.steps.size }.toDouble() / plans.size
}

/** نتيجة مراجعة العين الجديدة بعد تحقق شكلها. */
data class PlanReview(
    val risksAr: List<String>,
    val suggestedChangeAr: String
) {
    val hasFindings: Boolean
        get() = risksAr.isNotEmpty() ||
            suggestedChangeAr.isNotBlank()

    /** سطر تنبيه واحد لعلي، أو فارغ إن لا ملاحظات. */
    fun noticeAr(): String {
        if (!hasFindings) return ""
        val parts = risksAr + listOfNotNull(
            suggestedChangeAr.takeIf { it.isNotBlank() }
                ?.let { "اقتراح: $it" }
        )
        return "مراجعة بعين جديدة قبل التنفيذ: " +
            parts.joinToString("؛ ") +
            " — الخطة كما هي، والقرار والموافقة لك."
    }
}

object PlanReviewPolicy {

    const val COMPLEX_STEP_COUNT = 5
    const val MAX_RISKS = 3
    const val MAX_RISK_CHARS = 160
    const val MAX_SUGGESTION_CHARS = 200

    /** أفعال حساسة بطبيعتها تستحق عينًا جديدة ولو قصرت الخطة. */
    private val sensitiveTypes = setOf(
        StepActionType.SEND_MESSAGE,
        StepActionType.CHANGE_SETTING,
        StepActionType.CONNECTOR_TOOL
    )

    /**
     * مراجعة فقط إن تعقدت الخطة (٥ خطوات فأكثر) أو مسّت
     * حساسًا (موافقة مطلوبة أو إرسال/تغيير إعداد/أداة
     * موصّل). الأمر البسيط لا يدفع كلفة مراجعة ولا بطأها.
     */
    fun shouldReview(plan: AgentPlan): Boolean {
        if (plan.steps.isEmpty() || plan.clarification != null) {
            return false
        }
        if (plan.steps.size >= COMPLEX_STEP_COUNT) return true
        return plan.steps.any { step ->
            step.requiresApproval ||
                step.actionType in sensitiveTypes
        }
    }

    /** تحقق شكلي لمخرجات المراجع؛ المشوه يُهمل بصمت آمن. */
    fun validate(
        risksAr: List<String>,
        suggestedChangeAr: String?
    ): PlanReview {
        val risks = risksAr.map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= MAX_RISK_CHARS }
            .distinct()
            .take(MAX_RISKS)
        val suggestion = suggestedChangeAr?.trim().orEmpty()
            .takeIf { it.length <= MAX_SUGGESTION_CHARS }
            .orEmpty()
        return PlanReview(risks, suggestion)
    }
}
