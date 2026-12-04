// التعلّم بالتقليد (teach-by-demonstration) — النواة النقية — v1.0.29.
//
// الخطوة المتعلَّمة هويةٌ دلالية لا سكربت إحداثيات: فعل + هوية
// العقدة (نص / وصف محتوى / معرّف مورد / صنف) + بصمة الشاشة
// قبلها وبعدها. وقت التشغيل تُعاد حلّ العقدة حياً من الشاشة
// الحية (bestMatch) وتُنقَر في موضعها الحالي — فتغيير موضع
// العنصر أو حجمه لا يكسر الإجراء، وتغيير تسميته يعلّمه قديماً.
//
// لا نص حساس يُسجَّل أبداً: المُسجِّل يتوقف على الشاشات الحساسة
// (انظر DemonstrationRecorder)، والتسميات تُمرَّر عبر المنقّي
// في الخدمة قبل التخزين.
//
// JSON عبر org.json (نفس نمط AppReport — الـ harness يوفّر
// بديل JSONObject).
package com.example.teach

import org.json.JSONArray
import org.json.JSONObject

/** فعل خطوة متعلَّمة. النقر والانتظار فقط — لا كتابة نص أبداً. */
enum class LearnedAction {
    CLICK,
    WAIT_FOR_SCREEN
}

enum class ProcedureStatus {
    ACTIVE,
    STALE
}

/** وصف عقدة حية للمطابقة (من GameElementBound وقت التشغيل). */
data class NodeDescriptor(
    val text: String = "",
    val contentDescription: String = "",
    val resourceId: String = "",
    val className: String = ""
)

data class LearnedStep(
    val action: LearnedAction,
    val text: String = "",
    val contentDescription: String = "",
    val resourceId: String = "",
    val className: String = "",
    /** بصمة بنية الشاشة قبل الخطوة (structureHash — بلا تسميات). */
    val screenHashBefore: String = "",
    /** بصمة بنية الشاشة بعد الخطوة. */
    val screenHashAfter: String = ""
) {
    /** التسمية التي تُعرض في التقرير (النص أولاً، ثم الوصف). */
    fun displayLabel(): String = text.ifBlank { contentDescription }.ifBlank { "عنصر بلا تسمية" }

    fun toJson(): JSONObject = JSONObject().apply {
        put("action", action.name)
        put("text", text)
        put("contentDescription", contentDescription)
        put("resourceId", resourceId)
        put("className", className)
        put("screenHashBefore", screenHashBefore)
        put("screenHashAfter", screenHashAfter)
    }

    companion object {
        fun fromJson(obj: JSONObject): LearnedStep = LearnedStep(
            action = runCatching { LearnedAction.valueOf(obj.optString("action")) }
                .getOrDefault(LearnedAction.CLICK),
            text = obj.optString("text"),
            contentDescription = obj.optString("contentDescription"),
            resourceId = obj.optString("resourceId"),
            className = obj.optString("className"),
            screenHashBefore = obj.optString("screenHashBefore"),
            screenHashAfter = obj.optString("screenHashAfter")
        )
    }
}

data class LearnedProcedure(
    val name: String,
    val steps: List<LearnedStep>,
    val createdAtMs: Long,
    /** إصدار Android وقت التعليم (تغيّره يُنبّه قبل التشغيل). */
    val androidVersion: Int,
    val appVersion: String,
    val status: ProcedureStatus = ProcedureStatus.ACTIVE
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("createdAtMs", createdAtMs)
        put("androidVersion", androidVersion)
        put("appVersion", appVersion)
        put("status", status.name)
        put("steps", JSONArray().apply { steps.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(json: String): LearnedProcedure? {
            if (json.isBlank()) return null
            return runCatching {
                val obj = JSONObject(json)
                val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
                val steps = (0 until stepsArr.length()).mapNotNull {
                    stepsArr.optJSONObject(it)?.let { obj -> LearnedStep.fromJson(obj) }
                }
                LearnedProcedure(
                    name = obj.optString("name"),
                    steps = steps,
                    createdAtMs = obj.optLong("createdAtMs"),
                    androidVersion = obj.optInt("androidVersion"),
                    appVersion = obj.optString("appVersion"),
                    status = runCatching {
                        ProcedureStatus.valueOf(obj.optString("status"))
                    }.getOrDefault(ProcedureStatus.ACTIVE)
                )
            }.getOrNull()
        }
    }
}

/**
 * نقاط مطابقة هوية الخطوة بعقدة حية. النص أو الوصف المطابق
 * تماماً يكفي وحده (40)؛ معرّف المورد وحده لا يكفي (20) لأنه
 * يتغير بين إصدارات النظام؛ الصنف وحده لا يكفي (10).
 */
object LearnedStepMatcher {

    const val MIN_MATCH_SCORE = 40

    fun matchScore(step: LearnedStep, node: NodeDescriptor): Int {
        var score = 0
        if (step.text.isNotBlank()) {
            if (step.text == node.text) score += 40
            else if (node.text.contains(step.text)) score += 20
        }
        if (step.contentDescription.isNotBlank()) {
            if (step.contentDescription == node.contentDescription) score += 40
            else if (node.contentDescription.contains(step.contentDescription)) score += 20
        }
        if (step.resourceId.isNotBlank() && step.resourceId == node.resourceId) score += 20
        if (step.className.isNotBlank() && step.className == node.className) score += 10
        return score
    }

    /** أفضل عقدة مطابقة، أو null إن لم تبلغ أي عقدة الحد الأدنى. */
    fun bestMatch(step: LearnedStep, candidates: List<NodeDescriptor>): NodeDescriptor? {
        return candidates
            .map { it to matchScore(step, it) }
            .filter { it.second >= MIN_MATCH_SCORE }
            .maxByOrNull { it.second }
            ?.first
    }

    /**
     * فريد؟ — أكثر من عقدة واحدة بنفس أعلى نتيجة تعني غموضاً:
     * لا نقر صامتاً أبداً، بل يُعلَّم الإجراء قديماً ويُطلب
     * إعادة التعليم.
     */
    fun isUniqueBest(step: LearnedStep, candidates: List<NodeDescriptor>): Boolean {
        val scored = candidates
            .map { matchScore(step, it) }
            .filter { it >= MIN_MATCH_SCORE }
            .sortedDescending()
        return scored.size == 1 ||
            (scored.size > 1 && scored[0] > scored[1])
    }
}

/** سقوف التعلّم (RESEARCH §10). */
object LearnedProcedureLimits {
    /** أقصى عدد خطوات في إجراء واحد. */
    const val MAX_STEPS = 40
    /** أقصى مدة تسجيل واحدة — 5 دقائق. */
    const val MAX_RECORD_MS = 5 * 60 * 1000L
    /** مهلة انتظار شاشة (خطوة WAIT_FOR_SCREEN). */
    const val WAIT_SCREEN_TIMEOUT_MS = 10_000L
    /** مهلة موافقة المستخدم عند حوار موافقة (كمهلة بوابة الموافقة). */
    const val CONFIRM_TIMEOUT_MS = 120_000L
}
