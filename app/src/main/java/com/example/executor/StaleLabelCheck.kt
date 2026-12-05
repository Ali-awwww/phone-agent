package com.example.executor

import java.text.Normalizer

/**
 * Stale-label check for index-based gestures (v1.0.30 fix round, F2).
 *
 * The model taps by INDEX, and the executor resolves that index against
 * a FRESH tree. `targetLabelAr` carries the label the model saw; the
 * fresh element's label must still be the same label, or the screen
 * changed under the model and the gesture is refused.
 *
 * v1.0.30 shipped a substring check (`contains` either way). That
 * cannot tell a renamed-to-opposite label from a near-match: expected
 * «تثبيت» matched fresh «إلغاء التثبيت» and would have tapped the
 * opposite action. This check is exact / word-boundary instead:
 *
 * - Labels are normalised (NFKC, tatweel/zero-width/diacritics stripped,
 *   alef/yeh unified, lowercase) and split into whole-word tokens.
 * - A match means one token list is a contiguous subsequence of the
 *   other — exact equality, or the expected label as whole words
 *   inside a longer fresh label («إرسال» in «إرسال الرسالة»), or a
 *   shorter fresh label carrying the same whole word.
 * - «تثبيت» does NOT match «إلغاء التثبيت»: the fresh tokens are
 *   «إلغاء» + «التثبيت», and «تثبيت» is not a whole word there.
 * - A BLANK label on either side FAILS CLOSED (returns false): a
 *   missing expected label used to skip the check entirely and tap
 *   blind on the index. Never tap without a label to check against.
 *
 * Pure (no Android imports) so the harness can test the real function.
 */
fun staleLabelMatches(expectedLabel: String, freshLabel: String): Boolean {
    val expected = normalizeLabelTokens(expectedLabel)
    val fresh = normalizeLabelTokens(freshLabel)
    if (expected.isEmpty() || fresh.isEmpty()) return false
    return expected.containsTokenSequence(fresh) || fresh.containsTokenSequence(expected)
}

private fun normalizeLabelTokens(label: String): List<String> {
    val cleaned = Normalizer.normalize(label, Normalizer.Form.NFKC)
        .replace("\u0640", "")
        .replace(Regex("[\u200B\u200C\u200D\uFEFF]"), "")
        .replace(Regex("[\u064B-\u065F\u0670]"), "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .lowercase()
    return cleaned.split(Regex("\\s+"))
        .map { it.trim('«', '»', '"', '\'', '.', ',', ':', ';', '!', '?', '(', ')', '[', ']') }
        .filter { it.isNotEmpty() }
}

private fun List<String>.containsTokenSequence(other: List<String>): Boolean {
    if (other.isEmpty() || other.size > size) return false
    for (i in 0..size - other.size) {
        if (subList(i, i + other.size) == other) return true
    }
    return false
}
