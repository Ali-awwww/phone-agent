package com.example.executor

import com.example.model.AgentPlan
import com.example.model.Clarification

/**
 * 1.0.83 «سؤال توضيحي ذكي عند الغموض»: النموذج نفسه يقرر أن
 * الأمر غامض فعلًا (هدف غير محدد، تطبيقان متشابهان، مرجع بلا
 * سياق، فعل ناقص) فيعيد سؤالًا واحدًا قصيرًا مع خيارات بدل
 * خطة تخمينية. هذه السياسة النقية تحقق شكل السؤال فقط —
 * لا تقرر الغموض أبدًا (ذاك قرار النموذج) ولا تنفذ شيئًا:
 * جواب علي يعيد المهمة الأصلية إلى مسار الأوامر الكامل
 * (سياسة + خطة + موافقات حساسة كما هي)، فلا تجاوز موافقة
 * عبر سؤال أبدًا.
 */
object ClarificationPolicy {

    const val MAX_QUESTION_CHARS = 160
    const val MAX_OPTION_CHARS = 60
    const val MIN_OPTIONS = 2
    const val MAX_OPTIONS = 4

    /**
     * تحقق شكلي: سؤال غير فارغ وخيارات ٢-٤ مميزة قصيرة.
     * أي خلل = لا سؤال (الخطة تسلك مسارها المعتاد)، حتى لا
     * يعرض الوكيل سؤالًا مشوهًا من مخرجات نموذج ناقصة.
     */
    fun validate(questionAr: String?, optionsAr: List<String>): Clarification? {
        val question = questionAr?.trim().orEmpty()
        if (question.isEmpty() || question.length > MAX_QUESTION_CHARS) return null
        val options = optionsAr.map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= MAX_OPTION_CHARS }
            .distinct()
        if (options.size !in MIN_OPTIONS..MAX_OPTIONS) return null
        return Clarification(questionAr = question, optionsAr = options)
    }

    /** سؤال واحد كحد أقصى لكل مهمة؛ بعده يقرر النموذج. */
    fun shouldAsk(plan: AgentPlan, alreadyAsked: Boolean): Boolean =
        !alreadyAsked && plan.clarification != null

    /**
     * الجواب (خيار مضغوط أو نص حر) يُلصق بالمهمة الأصلية
     * كتوضيح من علي، لا كأمر جديد منفصل — فيعيد التخطيط
     * فهم المهمة نفسها بلا فقدان سياقها.
     */
    fun combinedCommand(originalCommand: String, answerAr: String): String =
        "${originalCommand.trim()} — توضيح مني: ${answerAr.trim()}"
}
