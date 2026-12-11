package com.example.tools

/**
 * Slice 1 (update plan): screen-stability fingerprint — pure and
 * unit-testable. Two captures of an unchanged screen produce the
 * same fingerprint; any visible text/label/package change alters
 * it. Used by `awaitScreenStable` instead of fixed sleeps: poll
 * until the fingerprint repeats, then verify/act.
 *
 * Deliberately coarse (texts + labels + element count): a blinking
 * cursor or a clock ticking in a label can keep it "unstable" —
 * callers cap the wait with a timeout and proceed anyway.
 */
fun screenFingerprint(
    packageName: String,
    visibleTexts: List<String>,
    clickableLabels: List<String>,
    elementCount: Int
): String {
    val joined = buildString {
        append(packageName)
        append('|')
        append(elementCount)
        append('|')
        append(visibleTexts.joinToString(""))
        append('|')
        append(clickableLabels.joinToString(""))
    }
    return joined.hashCode().toString(16) + ":" + joined.length
}

/**
 * Slice 1: is the tree too sparse to ground a decision by index?
 * This is the tap_at gate: coordinate taps are allowed ONLY when a
 * screenshot was sent AND this returns true (Canvas game, WebView
 * without labels, icon-only surface). On a labelled screen the
 * model must use tap_element — coordinates there are guessing.
 */
fun isSparseTree(clickableCount: Int, namedNodeCount: Int, isGame: Boolean): Boolean =
    isGame || namedNodeCount == 0 || clickableCount < SCREENSHOT_MIN_CLICKABLE_FOR_TEXT_ONLY
