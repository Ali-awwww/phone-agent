package com.example.tools

/**
 * v1.0.31 — screen-observation policy (P0-4 / P0-5). Pure Kotlin, so
 * the harness tests the real rules.
 *
 * P0-4 (defence in depth): the agent's own overlay tree must NEVER
 * reach Gemini as "the screen". Every path that builds a prompt from
 * an observation checks the snapshot's package first: when it is the
 * agent's own applicationId (`com.aistudio.phoneagent.wakeel` — the
 * `applicationId`, never the `com.example` code namespace), the
 * observation is treated as an EMPTY foreground — its text is dropped,
 * not quoted. Filtering is by package, never by label text (a game
 * could contain the same words, and a renamed button would break a
 * label filter).
 *
 * P0-5 (honest blocked-screen message): when the foreground tree is
 * empty AND a screenshot was attempted but came back null (uniform-
 * dark / FLAG_SECURE stop signal, or a takeScreenshot failure), the
 * agent stops and says so plainly — it never loops, never re-takes a
 * black frame, and never blames the chat bar. The wording is finalised
 * here: it does NOT promise "describe the button and I'll tap it",
 * because pixel-grounded taps are NOT in this cycle (F9) — promising
 * a tap the agent cannot perform would be a lie.
 */

/** True when this observation is the agent's own overlay, not the app. */
fun isOwnPackageObservation(packageName: String, ownPackageName: String): Boolean =
    packageName.isNotBlank() && packageName == ownPackageName

/**
 * The screen summary that may go into a prompt: the summary unchanged
 * for any other app, "" (empty foreground) for the agent's own package.
 * Callers treat "" as "no readable screen" and take the screenshot /
 * honest-stop path instead of quoting overlay labels.
 */
fun sanitizeScreenSummaryForPrompt(
    screenSummary: String,
    packageName: String,
    ownPackageName: String
): String {
    return if (isOwnPackageObservation(packageName, ownPackageName)) "" else screenSummary
}

/**
 * The honest blocked-screen message (P0-5). Same register as the
 * accepted banking-screen exception: plain Arabic, first person, no
 * technical terms, ends with what Ali can do instead. Never mentions
 * the chat bar — the bar is not the problem.
 */
fun blockedScreenMessage(appLabel: String): String {
    val label = appLabel.trim()
    val screen = if (label.isBlank()) "شاشة هذه اللعبة" else "شاشة «$label»"
    return "لا أستطيع رؤية $screen — اللعبة تمنع قراءة محتوى هذه الشاشة " +
        "(حماية ضد لقطات الشاشة)، لذلك لا أستطيع الضغط على أزرارها بنفسي. " +
        "جرّب شاشة أخرى داخل اللعبة، أو قل لي ماذا تريد وسأحاول من شاشة أستطيع قراءتها."
}

/** What the mini-chat path does when the foreground tree is empty. */
enum class MiniChatEmptyOutcome {
    /** A screenshot is available — send it to Gemini as the screen. */
    PROCEED_WITH_SCREENSHOT,
    /** A screenshot was attempted and came back null — blocked screen. */
    SHOW_BLOCKED_SCREEN,
    /** No screenshot was attempted (budget spent / not triggered) —
     * fall back to asking Ali to describe the button's place. */
    ASK_USER_TO_DESCRIBE
}

/**
 * Mini-chat empty-tree decision (P0-3 / P0-5). Only called when the
 * foreground tree is (near-)empty — the tree itself is never the
 * question here, only what the screenshot attempt returned.
 */
fun decideMiniChatEmptyTreeOutcome(
    screenshotAttempted: Boolean,
    screenshotAvailable: Boolean
): MiniChatEmptyOutcome {
    return when {
        screenshotAvailable -> MiniChatEmptyOutcome.PROCEED_WITH_SCREENSHOT
        screenshotAttempted -> MiniChatEmptyOutcome.SHOW_BLOCKED_SCREEN
        else -> MiniChatEmptyOutcome.ASK_USER_TO_DESCRIBE
    }
}

/**
 * v1.0.31 fix round (QA B2) — the mini-chat reply line. MUST be called
 * with the EFFECTIVE shouldAct, i.e. after the COACH forcing
 * (`directive.copy(shouldAct = false)`), never the raw directive's:
 * in COACH mode the model may return shouldAct=true with a blank
 * replyOneLineAr, and the raw value would publish «تم تنفيذ توجيهك على
 * الشاشة.» although the COACH gate executed NOTHING — a false success
 * claim. The reply text itself is unchanged (the effective directive
 * is a copy that differs only in shouldAct), only the gate value is.
 */
fun resolveMiniChatReplyLine(replyOneLineAr: String, effectiveShouldAct: Boolean): String =
    replyOneLineAr.ifBlank {
        if (effectiveShouldAct) "تم تنفيذ توجيهك على الشاشة." else "لم أستطع تنفيذ الضغط"
    }

/**
 * v1.0.31 fix round (QA B2) — parse failure uses the same effective
 * gate: a blank reply is only a parse failure when no action was
 * (effectively) requested. With the raw shouldAct, a COACH turn with
 * shouldAct=true + blank reply would be classified as a success
 * instead of a failure.
 */
fun isMiniChatParseFailure(effectiveShouldAct: Boolean, replyLine: String): Boolean =
    !effectiveShouldAct && replyLine == "لم أستطع تنفيذ الضغط"
