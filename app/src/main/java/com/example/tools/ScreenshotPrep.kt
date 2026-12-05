package com.example.tools

import kotlin.math.roundToInt

/**
 * Text-first screenshot policy (v1.0.30, decision D2, research §2.4/§4).
 *
 * The tree is the primary observation; a screenshot is a second,
 * OPTIONAL channel, sent only on evidence of need. This is the 2G
 * protection: a downscaled screenshot is 60–120 KB of uplink, i.e.
 * 15–60 s of pure transfer per 3-step task at 100 kbps — screenshot
 * every turn would triple to 10× the task's network time and look to
 * Ali like the agent "hanging".
 *
 * Rules (recorded in code, not in the prompt):
 * - NEVER on a sensitive screen (`hasSensitiveSecurityField`) or a
 *   `FLAG_SECURE` window (black frame = stop signal, not "empty screen").
 * - NEVER more than [MAX_SCREENSHOTS_PER_TASK] per task.
 * - ONLY when the tree cannot ground a decision: empty tree, sparse
 *   tree (<3 clickable), WebView/game (no named nodes), or after a
 *   verification failure.
 * - Never stored, never logged, never in the app-report store (reports
 *   are text-only by design, item 159).
 * - Image economics (Gemini tokenisation): ≤384 px a side = 258 tokens;
 *   larger images tile at 768 px. Downscaling to max width 768 keeps a
 *   phone screen at ~516 tokens (540×1200 → 1×2 tiles) with legible text.
 */
const val MAX_SCREENSHOTS_PER_TASK = 5
// v1.0.31 (F11c): SCREENSHOT_JPEG_QUALITY = 70 DELETED — it was defined
// but never used anywhere (the Firebase model client sends the bitmap
// via `content { image(bitmap); text(prompt) }` and encodes it by its
// own rules; no JPEG encoding exists in code). Keeping the constant
// would keep citing "70" as a fact it never was.
const val SCREENSHOT_MAX_WIDTH_PX = 768
const val SCREENSHOT_MIN_CLICKABLE_FOR_TEXT_ONLY = 3

data class ScreenshotTreeStats(
    val clickableCount: Int,
    val namedNodeCount: Int,
    val visibleTextCount: Int,
    val hasSensitiveField: Boolean,
    val isWebViewOrGame: Boolean
)

/**
 * v1.0.31 (P0-2): the ONE place `ScreenshotTreeStats` is built. Callers
 * pass the live observation plus whether the foreground is a game; the
 * counts are computed here and nowhere else — the hardcoded
 * `isWebViewOrGame = false` at the old single construction site is
 * gone. `isGame` is the caller's job (GameAccessGate, or a tree with
 * zero named nodes, or a stored report with an EMPTY_TREE screen);
 * this helper only records it, so the policy in
 * `shouldCaptureScreenshot` needs no change — with a genuinely empty
 * foreground tree its existing rules already fire.
 */
fun buildScreenshotTreeStats(
    observation: com.example.service.GameScreenObservation,
    isGame: Boolean
): ScreenshotTreeStats {
    return ScreenshotTreeStats(
        clickableCount = observation.elements.count { it.isClickable },
        namedNodeCount = observation.indexedElements().size,
        visibleTextCount = observation.snapshot.visibleTexts.size,
        hasSensitiveField = observation.snapshot.hasSensitiveSecurityField,
        isWebViewOrGame = isGame
    )
}

/**
 * Should this turn send a screenshot to the model?
 *
 * @param stats the freshly captured tree, summarised.
 * @param screenshotsUsed screenshots already sent in this task.
 * @param lastStepFailedVerification the previous step could not be
 *   verified from the tree — pixels may disambiguate.
 */
fun shouldCaptureScreenshot(
    stats: ScreenshotTreeStats,
    screenshotsUsed: Int,
    lastStepFailedVerification: Boolean
): Boolean {
    if (stats.hasSensitiveField) return false
    if (screenshotsUsed >= MAX_SCREENSHOTS_PER_TASK) return false
    if (lastStepFailedVerification) return true
    if (stats.isWebViewOrGame) return true
    if (stats.clickableCount == 0 && stats.namedNodeCount == 0) return true
    if (stats.clickableCount < SCREENSHOT_MIN_CLICKABLE_FOR_TEXT_ONLY) return true
    return false
}

/** Downscale dimensions for the model: max width 768 px, aspect kept.
 * Already-narrow images pass through unchanged. */
fun downscaledSize(width: Int, height: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return 0 to 0
    if (width <= SCREENSHOT_MAX_WIDTH_PX) return width to height
    val scale = SCREENSHOT_MAX_WIDTH_PX.toDouble() / width.toDouble()
    return SCREENSHOT_MAX_WIDTH_PX to (height * scale).roundToInt().coerceAtLeast(1)
}

/**
 * Uniform-dark test for a FLAG_SECURE black frame (v1.0.30 fix round,
 * F3). Pure over sampled luminances so the harness can test the real
 * rule; the service samples the bitmap and delegates here.
 *
 * v1.0.30 shipped `avg < 24`, which misread an ordinary dark-mode
 * screen (uniform lum ~15) as a secure black frame and silently lost
 * the screenshot channel on dark screens. A genuinely black frame is
 * near-zero (lum 0–7), so the bar is now `avg < 8` with a tight
 * range (`< 12`): near-black AND uniform. An empty sample fails
 * closed (treated as secure — no screenshot) rather than guessing.
 */
const val UNIFORM_DARK_MAX_AVG_LUMINANCE = 8
const val UNIFORM_DARK_MAX_LUMINANCE_RANGE = 12

fun isUniformDarkLuminances(luminances: List<Int>): Boolean {
    if (luminances.isEmpty()) return true
    val minLum = luminances.minOrNull() ?: return true
    val maxLum = luminances.maxOrNull() ?: return true
    val avgLum = luminances.sum() / luminances.size
    return (maxLum - minLum) < UNIFORM_DARK_MAX_LUMINANCE_RANGE &&
        avgLum < UNIFORM_DARK_MAX_AVG_LUMINANCE
}
