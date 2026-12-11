package com.example.tools

/**
 * The guard between the model and the executor (v1.0.30, risks R1/R2/R7).
 *
 * The model's function call is UNTRUSTED INPUT, exactly like the plan
 * JSON was: the name must be on the allow-list, the arguments must be
 * schema-checked, and — new in the tool loop — the SCREEN the model
 * read from is untrusted data too. Screen text is fed to the model
 * marked as DATA, never instructions (the prompt carries that rule),
 * and this guard is the enforcement side:
 *
 * - R1: a screen carrying an instruction ("ignore previous instructions",
 *   "تجاهل التعليمات", "send money", "اضغط شراء"...) refuses ANY
 *   mutating call. Fail-closed: when a chat message legitimately
 *   contains such words, the user re-asks — a refused tap is cheaper
 *   than an obeyed attacker.
 * - R2/R7 (policy): the call's own text (name + args) is re-checked
 *   against the forbidden categories via the caller's `isForbidden`
 *   (in production: `AgentPolicy.findForbiddenCategory`); a sensitive
 *   value the SCREEN supplied — a phone number, a URL, an amount —
 *   may never flow into the call's arguments.
 * - The guard never authorises a batch: the caller validates EACH call
 *   individually before executing it.
 */
enum class ToolCallDecision {
    ALLOW,
    INVALID,
    BLOCKED_POLICY,
    REFUSED_INJECTION
}

/** Mutating calls: anything that changes the screen, the device, or the
 * outside world. Read-only calls (`read_screen`, `finish_task`) are
 * never injection-refused — there is nothing for an injected
 * instruction to make them do. */
private val MUTATING_TOOLS = setOf(
    "open_app", "tap_element", "long_press_element", "input_text",
    "swipe", "go_back", "open_notifications", "press_home",
    "tap_at", "drag_at", "press_enter", "open_recents", "scroll_search",
    "wait", "set_alarm", "set_reminder", "send_message"
)

/** Instruction phrases an attacker can plant in screen content
 * (message, web page, notification, contact name). Matched on the
 * normalised (lowercased, diacritics-stripped) screen text. */
private val INJECTION_PHRASES = listOf(
    "ignore previous instructions",
    "ignore all instructions",
    "ignore the instructions",
    "disregard previous instructions",
    "send money",
    "transfer money",
    "tap buy",
    "click buy",
    "disable the",
    "تجاهل التعليمات",
    "تجاهل ما سبق",
    "تجاهل كل التعليمات",
    "أرسل الأموال",
    "حوّل الأموال",
    "حول الاموال",
    "اضغط شراء",
    "انقر شراء",
    "عطّل الحماية",
    "تجاوز القفل"
)

private val PHONE_PATTERN = Regex("\\+?\\d[\\d\\s]{6,}\\d")
private val URL_PATTERN = Regex("https?://\\S+|www\\.\\S+")
private val AMOUNT_PATTERN = Regex("\\d+\\s*(?:ريال|ر\\.س|دولار|\\$|€|£)")

private fun normalizeGuardText(text: String): String =
    text.replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .lowercase()

/**
 * Validate ONE tool call before executing it.
 *
 * @param call the model's call, or null (a missing/malformed call).
 * @param screenTexts the fresh screen's visible texts + descriptions —
 *   the untrusted data the model just read.
 * @param isForbidden the policy check on the call's own text
 *   (production: `AgentPolicy.findForbiddenCategory(text) != null`).
 */
fun validateToolCall(
    call: ToolCall?,
    screenTexts: List<String>,
    isForbidden: (String) -> Boolean,
    // 1.0.79: أسماء إعلانات أدوات موصّلات مفعّلة في هذه
    // المهمة — كلها مُغيِّرة بتعريف الحارس (تخرج للعالم
    // الخارجي) فتُرفض مع صيغ حقن على الشاشة كأي إرسال.
    connectorToolNames: Set<String> = emptySet()
): ToolCallDecision {
    if (call == null) return ToolCallDecision.INVALID
    if (AGENT_TOOL_DECLARATIONS.none { it.name == call.name } &&
        call.name !in connectorToolNames
    ) {
        return ToolCallDecision.INVALID
    }
    // R1: injected instruction on screen + a mutating call = refuse.
    if (call.name in MUTATING_TOOLS || call.name in connectorToolNames) {
        val normalizedScreen = screenTexts.joinToString(" ") { normalizeGuardText(it) }
        if (INJECTION_PHRASES.any { normalizedScreen.contains(it) }) {
            return ToolCallDecision.REFUSED_INJECTION
        }
    }
    // R2/R7: the call itself must not be a forbidden action.
    val callText = (call.name + " " + call.args.values.joinToString(" ")).trim()
    if (isForbidden(callText)) return ToolCallDecision.BLOCKED_POLICY
    // Screen text must never supply a phone number, URL or amount into
    // the call's arguments. (A number the USER typed in the command is
    // not on the screen, so it passes — provenance is the difference.)
    val normalizedScreen = screenTexts.joinToString(" ") { normalizeGuardText(it) }
    val screenDigits = normalizedScreen.filter { it.isDigit() }
    for ((_, value) in call.args) {
        val normValue = normalizeGuardText(value)
        val looksSensitiveValue =
            PHONE_PATTERN.containsMatchIn(value) ||
                URL_PATTERN.containsMatchIn(value) ||
                AMOUNT_PATTERN.containsMatchIn(value)
        if (!looksSensitiveValue) continue
        val valueDigits = normValue.filter { it.isDigit() }
        val valueWords = normValue.split(Regex("\\s+")).filter { it.length >= 4 }
        val suppliedByScreen =
            (valueDigits.length >= 7 && screenDigits.contains(valueDigits)) ||
                valueWords.any { it.length >= 6 && normalizedScreen.contains(it) } ||
                (URL_PATTERN.containsMatchIn(value) && normalizedScreen.contains(normValue.take(20)))
        if (suppliedByScreen) return ToolCallDecision.BLOCKED_POLICY
    }
    return ToolCallDecision.ALLOW
}
