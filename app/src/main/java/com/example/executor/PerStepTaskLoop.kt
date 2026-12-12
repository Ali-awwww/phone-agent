package com.example.executor

import com.example.model.ScreenSnapshot

/**
 * Slice 2 (update plan): per-step decision loop state + deterministic
 * verification. Pure Kotlin — unit-testable, no Android imports.
 *
 * Before slice 2 the agent wrote a full plan blind, executed it, and
 * only consulted the model as a verifier / rescue after failure.
 * Now the primary path for screen tasks is:
 *   observe -> decide ONE tool call -> act -> deterministic verify
 *   -> observe again ... until finish_task or a budget cap.
 * The pre-written plan stays as a user-visible checklist / subgoal
 * list and as the fallback when a model decision is unavailable or
 * refused — never as a script executed blind.
 */

/** Structured task state carried across every decision turn. */
data class TaskLoopState(
    val goalAr: String,
    /** Plan steps as subgoals/checklist (display + fallback), not a script. */
    val subgoalsAr: List<String> = emptyList(),
    val completedAr: List<String> = emptyList(),
    /** Values read from screens (read_screen results, visible facts). */
    val readValuesAr: List<String> = emptyList(),
    /** action+screen fingerprints, for loop detection. */
    val actionFingerprints: List<String> = emptyList(),
    val decisionsUsed: Int = 0,
    val maxDecisions: Int = DEFAULT_MAX_DECISIONS,
    /** 1.1.11: إعادة تحقق هدف واجبة بعد مدمر/متكرر. */
    val pendingGoalRecheckAr: String = ""
) {
    fun recordCompleted(stepAr: String): TaskLoopState =
        copy(completedAr = (completedAr + stepAr).takeLast(MAX_HISTORY))

    fun recordRead(valueAr: String): TaskLoopState =
        if (valueAr.isBlank()) this
        else copy(readValuesAr = (readValuesAr + valueAr.trim()).takeLast(MAX_HISTORY))

    fun recordDecision(fingerprint: String): TaskLoopState = copy(
        actionFingerprints = (actionFingerprints + fingerprint).takeLast(MAX_HISTORY),
        decisionsUsed = decisionsUsed + 1
    )

    /** Same action on the same screen twice in a row = a loop. */
    fun isLooping(fingerprint: String): Boolean =
        actionFingerprints.lastOrNull() == fingerprint ||
            actionFingerprints.count { it == fingerprint } >= 2

    val budgetExhausted: Boolean get() = decisionsUsed >= maxDecisions

    /** Prompt block: goal + checklist + done + read values. */
    fun toPromptText(): String = buildString {
        appendLine("حالة المهمة:")
        appendLine("- الهدف: $goalAr")
        if (subgoalsAr.isNotEmpty()) {
            appendLine("- قائمة تحقق (إرشادية، ليست نص تنفيذ): ${subgoalsAr.joinToString("؛ ")}")
        }
        if (completedAr.isNotEmpty()) {
            appendLine("- أُنجز فعلاً: ${completedAr.joinToString("؛ ")}")
        }
        if (readValuesAr.isNotEmpty()) {
            appendLine("- قيم قُرئت من الشاشات: ${readValuesAr.joinToString("؛ ")}")
        }
        appendLine("- قرارات مستخدمة: $decisionsUsed/$maxDecisions")
        if (pendingGoalRecheckAr.isNotBlank()) {
            appendLine("- $pendingGoalRecheckAr")
        }
    }.trim()

    companion object {
        const val DEFAULT_MAX_DECISIONS = 12
        const val MAX_HISTORY = 20
    }
}

/** Stable fingerprint of a screen for before/after comparison. */
fun screenFingerprint(snapshot: ScreenSnapshot?): String {
    if (snapshot == null) return "none"
    val texts = (snapshot.visibleTexts + snapshot.clickableLabels)
        .map { it.trim() }.filter { it.isNotEmpty() }.sorted()
    return snapshot.packageName + "|" + texts.hashCode().toString(16) + "|" + texts.size
}

/** Fingerprint of one decided action on one screen (loop detection). */
fun actionFingerprint(actionKey: String, snapshot: ScreenSnapshot?): String =
    actionKey.trim().lowercase() + "@" + screenFingerprint(snapshot)

enum class DeterministicVerdict {
    /** Screen changed in a way consistent with progress (package or texts). */
    CHANGED,
    /** Identical screen: the action had no visible effect. */
    NO_CHANGE,
    /** Cannot decide deterministically — model verifier may judge. */
    AMBIGUOUS
}

data class DeterministicVerification(
    val verdict: DeterministicVerdict,
    val explanationAr: String,
    val appearedTexts: List<String> = emptyList(),
    val disappearedTexts: List<String> = emptyList()
)

/**
 * Deterministic before/after verification — no model call.
 * Resolves most steps: a package change or a meaningful text-set
 * change after an action is progress; an identical fingerprint is
 * no-effect. Only truly ambiguous cases (missing snapshot, tiny
 * churn like a clock) fall through to the model verifier.
 */
fun verifyDeterministically(
    before: ScreenSnapshot?,
    after: ScreenSnapshot?,
    expectedHintAr: String = ""
): DeterministicVerification {
    if (before == null || after == null) {
        return DeterministicVerification(
            DeterministicVerdict.AMBIGUOUS,
            "تعذّرت المقارنة الحتمية (لقطة مفقودة) — يُترك الحكم للمحقّق."
        )
    }
    val beforeTexts = (before.visibleTexts + before.clickableLabels)
        .map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val afterTexts = (after.visibleTexts + after.clickableLabels)
        .map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val appeared = (afterTexts - beforeTexts).sorted()
    val disappeared = (beforeTexts - afterTexts).sorted()

    if (expectedHintAr.isNotBlank()) {
        val hint = expectedHintAr.trim()
        if (afterTexts.any { it.contains(hint) || hint.contains(it) }) {
            return DeterministicVerification(
                DeterministicVerdict.CHANGED,
                "ظهر التلميح المتوقع «$hint» على الشاشة بعد الخطوة.",
                appeared, disappeared
            )
        }
    }
    if (before.packageName != after.packageName &&
        after.packageName.isNotBlank()
    ) {
        return DeterministicVerification(
            DeterministicVerdict.CHANGED,
            "تغيّر التطبيق الأمامي من ${before.packageName} إلى ${after.packageName}.",
            appeared, disappeared
        )
    }
    if (screenFingerprint(before) == screenFingerprint(after)) {
        return DeterministicVerification(
            DeterministicVerdict.NO_CHANGE,
            "الشاشة مطابقة قبل الخطوة وبعدها — لا أثر مرئي للفعل."
        )
    }
    val churn = appeared.size + disappeared.size
    val base = maxOf(beforeTexts.size, 1)
    return if (churn * 4 >= base) { // >=25% of visible texts changed
        DeterministicVerification(
            DeterministicVerdict.CHANGED,
            "تغيّرت الشاشة فعليًا (${appeared.size} نص ظهر، ${disappeared.size} اختفى).",
            appeared, disappeared
        )
    } else {
        DeterministicVerification(
            DeterministicVerdict.AMBIGUOUS,
            "تغيّر طفيف فقط على الشاشة — يُترك الحكم للمحقّق.",
            appeared, disappeared
        )
    }
}

/** Screen-interaction actions use the per-step decision loop as the
 * primary path. Deterministic local actions (alarm, reminder,
 * brightness, ringer) keep executing directly — no model call. */
fun isScreenLoopAction(actionName: String): Boolean = actionName.uppercase() in setOf(
    "OPEN_APP", "SEARCH_IN_APP", "OPEN_APP_INFO", "TAP_ELEMENT", "INPUT_TEXT",
    "SCROLL_SCREEN", "READ_SCREEN_AND_SUMMARIZE", "WAIT_AND_VERIFY",
    "LONG_PRESS", "SWIPE", "OPEN_NOTIFICATIONS", "PRESS_HOME", "PRESS_BACK",
    "TAP_AT", "DRAG_AT", "PRESS_ENTER", "OPEN_RECENTS", "SCROLL_SEARCH",
    "CHANGE_SETTING", "SEND_MESSAGE", "CONNECTOR_TOOL"
)
