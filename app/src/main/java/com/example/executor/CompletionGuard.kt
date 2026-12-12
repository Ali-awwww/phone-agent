package com.example.executor

import com.example.model.AgentPlanStep
import com.example.model.StepActionType

/**
 * 1.1.11 — حارس انتهاء صارم وسقف خطوات معلن.
 *
 * الدافع موثّق من شكاوى مستخدمي المنافسين (مقارنة v1):
 * وكيل حذف صورة كما طُلب ثم تابع حذف صور أخرى لأنه لم
 * يتعرف على الانتهاء، وآخر تجاوز 500 خطوة. الحارس هنا
 * يضيف توقفًا وتصريحًا فقط — لا يلغي أي موافقة، ولا
 * يقرر بدل النموذج: النموذج يختار الخطوة، والحارس يمنع
 * تكرار إجراء مدمر/متكرر مشابه إن لم يصرّح هدف علي
 * نفسه بتعدد، ويوقف الحلقة بدل الدوران.
 */
object CompletionGuard {

    /**
     * سقف الخطوات المنفذة لمهمة واحدة. اختيار موثق:
     * خطة معروضة (عادة ≤10) + قرارات شاشة حية (12) +
     * إعادة تخطيط (3) لا تحتاج أكثر من 20 تنفيذًا؛
     * أبعد من ذلك دوران لا تقدم، فيتوقف الوكيل بتقرير
     * استرداد صادق ويسأل علي بدل تجاوز صامت.
     */
    const val MAX_TASK_STEPS: Int = 20

    enum class RepeatableKind(val titleAr: String) {
        DELETE("حذف"),
        SEND("إرسال"),
        PUBLISH("نشر"),
        CLOSE("إغلاق")
    }

    data class GuardDecision(
        val allowed: Boolean,
        val reasonAr: String = ""
    )

    private val DELETE_WORDS = listOf(
        "حذف", "احذف", "ازالة", "ازل", "مسح", "امسح",
        "delete", "remove", "erase", "uninstall", "wipe"
    )
    private val SEND_WORDS = listOf(
        "ارسال", "ارسل", "send", "submit"
    )
    private val PUBLISH_WORDS = listOf(
        "نشر", "انشر", "post", "publish", "share", "مشاركة"
    )
    private val CLOSE_WORDS = listOf(
        "اغلاق", "اغلق", "close"
    )

    /**
     * تصنيف إجراء مدمر/متكرر بطبيعته. الكتابة وحدها لا
     * تُصنّف (نص الرسالة قد يحوي «حذف» كلمةً)، والفتح/
     * البحث/التمرير لا تُصنّف — الحارس للإجراءات التي
     * تكرارها الأعمى يغيّر العالم كل مرة.
     */
    fun classify(step: AgentPlanStep): RepeatableKind? {
        if (step.actionType == StepActionType.SEND_MESSAGE) {
            return RepeatableKind.SEND
        }
        val tappable = step.actionType in setOf(
            StepActionType.TAP_ELEMENT,
            StepActionType.LONG_PRESS,
            StepActionType.TAP_AT,
            StepActionType.CONNECTOR_TOOL
        )
        if (!tappable) return null
        val text = normalizeForTaskMatch(
            listOf(
                step.targetQueryOrText, step.targetLabelAr,
                step.titleAr, step.connectorToolName
            ).joinToString(" ")
        )
        if (text.isBlank()) return null
        fun has(words: List<String>): Boolean = words.any { word ->
            val w = normalizeForTaskMatch(word)
            w.isNotBlank() && text.split(Regex("\\s+")).any {
                it == w || it == "ال$w"
            }
        }
        return when {
            has(DELETE_WORDS) -> RepeatableKind.DELETE
            has(SEND_WORDS) -> RepeatableKind.SEND
            has(PUBLISH_WORDS) -> RepeatableKind.PUBLISH
            has(CLOSE_WORDS) -> RepeatableKind.CLOSE
            else -> null
        }
    }

    /**
     * مفتاح تشابه: النوع + الهدف المطبّع. «حذف» ثم
     * «تأكيد الحذف» هدفان مختلفان (خطوتا عملية واحدة)،
     * أما «حذف» ثانية على الهدف نفسه فتكرار مشابه.
     */
    fun similarityKey(step: AgentPlanStep): String? {
        val kind = classify(step) ?: return null
        val target = normalizeForTaskMatch(
            step.targetQueryOrText.ifBlank {
                step.targetLabelAr.ifBlank { step.titleAr }
            }
        )
        return "${kind.name}:$target"
    }

    /** عدد صريح في الهدف (أرقام عربية/هندية أو كلمات عدد) أو null. */
    fun explicitCount(goalAr: String): Int? {
        val ascii = buildString {
            goalAr.forEach { ch ->
                append(
                    when (ch) {
                        in '٠'..'٩' -> ('0' + (ch - '٠'))
                        in '۰'..'۹' -> ('0' + (ch - '۰'))
                        else -> ch
                    }
                )
            }
        }
        Regex("\\d+").findAll(ascii)
            .mapNotNull { it.value.toIntOrNull() }
            .firstOrNull { it in 2..MAX_TASK_STEPS }
            ?.let { return it }
        val text = normalizeForTaskMatch(goalAr)
        val words = mapOf(
            "اثنين" to 2, "اثنتين" to 2, "صورتين" to 2,
            "رسالتين" to 2, "ثلاث" to 3, "ثلاثة" to 3,
            "اربع" to 4, "اربعة" to 4, "خمس" to 5,
            "خمسة" to 5, "عشر" to 10, "عشرة" to 10,
            "two" to 2, "three" to 3, "four" to 4, "five" to 5
        )
        return words.entries.firstOrNull { (word, _) ->
            text.split(Regex("\\s+")).any { it == normalizeForTaskMatch(word) }
        }?.value
    }

    /**
     * هل صرّح الهدف نفسه بتعدد؟ جمع صريح (صور/رسائل/
     * ملفات...) أو «كل/جميع» أو عدد ≥2. المفرد أو
     * المبهم لا يأذن بتكرار مدمر.
     */
    fun goalAllowsRepeat(goalAr: String): Boolean {
        if (explicitCount(goalAr) != null) return true
        val text = normalizeForTaskMatch(goalAr)
        val tokens = text.split(Regex("\\s+")).toSet()
        val plural = listOf(
            "كل", "جميع", "كافة", "عدة", "صور", "رسائل",
            "ملفات", "محادثات", "تطبيقات", "فيديوهات",
            "جهات", "عناصر", "اشياء",
            "all", "every", "photos", "messages", "files",
            "both", "multiple"
        )
        return plural.any { word ->
            val w = normalizeForTaskMatch(word)
            tokens.any { it == w || it == "ال$w" }
        }
    }

    /**
     * قرار الحارس قبل تنفيذ خطوة: تكرار مشابه لمدمر
     * نُفّذ فعلًا في هذه المهمة يُوقف ويسأل علي، إلا
     * إن صرّح الهدف بتعدد ولم يُبلغ العدد الصريح.
     */
    fun decide(
        goalAr: String,
        executedRepeatableKeys: List<String>,
        nextStep: AgentPlanStep
    ): GuardDecision {
        val key = similarityKey(nextStep) ?: return GuardDecision(true)
        val previous = executedRepeatableKeys.count { it == key }
        if (previous == 0) return GuardDecision(true)
        val kind = classify(nextStep)
        val count = explicitCount(goalAr)
        if (count != null && previous < count) {
            return GuardDecision(true)
        }
        if (count == null && goalAllowsRepeat(goalAr)) {
            return GuardDecision(true)
        }
        return GuardDecision(
            allowed = false,
            reasonAr = "حارس الانتهاء: نُفّذ إجراء ${kind?.titleAr ?: "متكرر"} " +
                "مشابه فعلًا في هذه المهمة، وهدفك كما صغتَه لا يصرّح " +
                "بتكراره — توقفت قبل أي تكرار وسألتك بدل الاستمرار. " +
                "إن أردت المزيد قل العدد أو «كل» صراحة."
        )
    }

    /** تعليمة إعادة تحقق تُحقن في قرار النموذج بعد مدمر. */
    fun goalRecheckPromptAr(goalAr: String, executedTitleAr: String): String =
        "حارس الانتهاء: نُفّذ للتو إجراء مدمر/متكرر «$executedTitleAr». " +
            "تحقق أولًا من الشاشة الحية: هل تحقق الهدف الأصلي كما " +
            "صاغه علي («$goalAr»)؟ إن تحقق فاستدعِ finish_task فورًا " +
            "ولا تكرر إجراءً مشابهًا. وإن لم يتحقق فلا تكرار أعمى — " +
            "اختر خطوة مختلفة مبررة من الشاشة، أو finish_task " +
            "بملخص صادق يسأل علي."
}
