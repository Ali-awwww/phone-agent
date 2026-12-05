package com.example.executor

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.example.game.GameAccessGate
import com.example.model.ScreenSnapshot
import com.example.reports.toPromptText
import com.example.service.ForegroundWindow
import com.example.service.GameElementBound
import com.example.service.GameScreenObservation
import com.example.service.selectForegroundWindow
import com.example.tools.MiniChatEmptyOutcome
import com.example.tools.blockedScreenMessage
import com.example.tools.buildScreenshotTreeStats
import com.example.tools.decideMiniChatEmptyTreeOutcome
import com.example.tools.downscaledSize
import com.example.tools.isOwnPackageObservation
import com.example.tools.isUniformDarkLuminances
import com.example.tools.sanitizeScreenSummaryForPrompt
import com.example.tools.shouldCaptureScreenshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.31 — «الوكيل لا يرى الشاشة داخل الألعاب» (RESEARCH-1.0.31 §4).
 *
 * RED-before: written against the UNCHANGED v1.0.30 code — every case
 * that touches a new helper must FAIL to compile here (unresolved
 * reference) until the slice that implements it lands. Pure-Kotlin
 * cases only, so the kotlinc harness runs them; the tree-level G6 case
 * lives in GameObservation1031Test (Robolectric, CI-only).
 */
class Builder1031Test {

    private val ownPackage = "com.aistudio.phoneagent.wakeel"
    private val gamePackage = "com.bandainamcoent.opbrww"

    private fun overlayObservation(): GameScreenObservation {
        val labels = listOf(
            "وكيل الهاتف", "إيقاف مؤقت", "إيقاف", "أكمل بنفسي",
            "إغلاق شريط الدردشة", "تحدث بالصوت", "إرسال"
        )
        return GameScreenObservation(
            snapshot = ScreenSnapshot(
                packageName = ownPackage,
                visibleTexts = labels,
                clickableLabels = labels,
                editableHints = listOf("اكتب أمرك للوكيل…")
            ),
            elements = labels.map { label ->
                // v1.0.31 fix round (QA B1): the real GameElementBound
                // requires centerXRatio/centerYRatio with NO defaults —
                // the harness stub used to supply 0.5f and masked the
                // CI compile failure. Pass them explicitly.
                GameElementBound(label = label, centerXRatio = 0.5f, centerYRatio = 0.5f, isClickable = true)
            }
        )
    }

    private fun emptyGameObservation(): GameScreenObservation {
        return GameScreenObservation(
            snapshot = ScreenSnapshot(packageName = gamePackage),
            elements = emptyList()
        )
    }

    private fun richGameObservation(): GameScreenObservation {
        val labels = (1..10).map { "زر لعبة $it" }
        return GameScreenObservation(
            snapshot = ScreenSnapshot(
                packageName = gamePackage,
                visibleTexts = labels,
                clickableLabels = labels
            ),
            elements = labels.map { label ->
                // v1.0.31 fix round (QA B1): the real GameElementBound
                // requires centerXRatio/centerYRatio with NO defaults —
                // the harness stub used to supply 0.5f and masked the
                // CI compile failure. Pass them explicitly.
                GameElementBound(label = label, centerXRatio = 0.5f, centerYRatio = 0.5f, isClickable = true)
            }
        )
    }

    // R1 — the foreground selector returns the GAME window, never the
    // agent's own overlay window, even when the overlay is focused.
    @Test
    fun `R1 selector skips own overlay and returns the game window`() {
        val windows = listOf(
            ForegroundWindow(packageName = ownPackage, isOverlay = true),
            ForegroundWindow(packageName = gamePackage, isOverlay = false)
        )
        val picked = selectForegroundWindow(windows, ownPackage, preferredPackage = gamePackage)
        assertEquals(gamePackage, picked?.packageName)
    }

    @Test
    fun `R1 selector prefers the last known foreground package over list order`() {
        val windows = listOf(
            ForegroundWindow(packageName = "com.other.app", isOverlay = false),
            ForegroundWindow(packageName = gamePackage, isOverlay = false)
        )
        val picked = selectForegroundWindow(windows, ownPackage, preferredPackage = gamePackage)
        assertEquals(gamePackage, picked?.packageName)
    }

    @Test
    fun `R1 selector returns null when only the own overlay exists`() {
        val windows = listOf(
            ForegroundWindow(packageName = ownPackage, isOverlay = true)
        )
        assertNull(selectForegroundWindow(windows, ownPackage, preferredPackage = null))
    }

    @Test
    fun `R1 selector skips a non-own overlay window too`() {
        val windows = listOf(
            ForegroundWindow(packageName = "com.example.bubble", isOverlay = true),
            ForegroundWindow(packageName = gamePackage, isOverlay = false)
        )
        val picked = selectForegroundWindow(windows, ownPackage, preferredPackage = null)
        assertEquals(gamePackage, picked?.packageName)
    }

    // R2 — stats built from the overlay tree say "no screenshot"; stats
    // built from the empty foreground tree say "screenshot".
    @Test
    fun `R2 overlay tree stats do not trigger a screenshot`() {
        val stats = buildScreenshotTreeStats(overlayObservation(), isGame = false)
        assertEquals(7, stats.clickableCount)
        assertEquals(7, stats.namedNodeCount)
        assertFalse(stats.isWebViewOrGame)
        assertFalse(shouldCaptureScreenshot(stats, screenshotsUsed = 0, lastStepFailedVerification = false))
    }

    @Test
    fun `R2 empty foreground tree stats trigger a screenshot`() {
        val stats = buildScreenshotTreeStats(emptyGameObservation(), isGame = false)
        assertEquals(0, stats.clickableCount)
        assertEquals(0, stats.namedNodeCount)
        assertTrue(shouldCaptureScreenshot(stats, screenshotsUsed = 0, lastStepFailedVerification = false))
    }

    // R3 — the keyword heuristic misses Bounty Rush; CATEGORY_GAME is
    // the catcher. Guards against a future "fix" leaning on keywords.
    @Test
    fun `R3 keyword heuristic alone misses Bounty Rush`() {
        assertFalse(
            GameAccessGate.matchesGameHeuristic(gamePackage, "ONE PIECE Bounty Rush")
        )
    }

    @Test
    fun `R3 CATEGORY_GAME classifies Bounty Rush as a game`() {
        val fakePm = object : PackageManager() {
            override fun getApplicationInfo(packageName: String, flags: Int): ApplicationInfo {
                return ApplicationInfo(packageName).apply {
                    category = ApplicationInfo.CATEGORY_GAME
                }
            }
        }
        val fakeCtx = object : Context() {
            override val packageManager: PackageManager = fakePm
        }
        assertTrue(GameAccessGate.isGameApp(fakeCtx, gamePackage, "ONE PIECE Bounty Rush"))
    }

    // R4 — empty tree triggers a screenshot; the 5-shot cap still holds.
    @Test
    fun `R4 empty tree triggers screenshot but cap of 5 still holds`() {
        val stats = buildScreenshotTreeStats(emptyGameObservation(), isGame = true)
        assertTrue(shouldCaptureScreenshot(stats, screenshotsUsed = 0, lastStepFailedVerification = false))
        assertFalse(shouldCaptureScreenshot(stats, screenshotsUsed = 5, lastStepFailedVerification = false))
    }

    // R5 — an observation from the own package must never reach a prompt
    // as "the screen": its text is stripped, never quoted.
    @Test
    fun `R5 own-package observation is detected and its text never reaches a prompt`() {
        val summary = "التطبيق الحالي: $ownPackage\nالنصوص الظاهرة: وكيل الهاتف | إرسال\nالأزرار القابلة للنقر: إيقاف مؤقت | إيقاف"
        assertTrue(isOwnPackageObservation(ownPackage, ownPackage))
        assertFalse(isOwnPackageObservation(gamePackage, ownPackage))
        val safe = sanitizeScreenSummaryForPrompt(summary, ownPackage, ownPackage)
        assertFalse(safe.contains("وكيل الهاتف"))
        assertFalse(safe.contains("إرسال"))
        assertFalse(safe.contains("إيقاف مؤقت"))
        assertEquals(summary, sanitizeScreenSummaryForPrompt(summary, gamePackage, ownPackage))
    }

    // R6 — mini-chat with an empty tree and a null screenshot answers
    // with the honest blocked-screen message, never the chat-bar line.
    @Test
    fun `R6 empty tree plus null screenshot means blocked screen`() {
        assertEquals(
            MiniChatEmptyOutcome.SHOW_BLOCKED_SCREEN,
            decideMiniChatEmptyTreeOutcome(screenshotAttempted = true, screenshotAvailable = false)
        )
        val msg = blockedScreenMessage("One Piece Bounty Rush")
        assertTrue(msg.contains("لا أستطيع رؤية"))
        assertFalse(msg.contains("شريط الدردشة"))
    }

    @Test
    fun `R6 empty tree without a screenshot attempt asks the user to describe`() {
        assertEquals(
            MiniChatEmptyOutcome.ASK_USER_TO_DESCRIBE,
            decideMiniChatEmptyTreeOutcome(screenshotAttempted = false, screenshotAvailable = false)
        )
    }

    @Test
    fun `R6 empty tree with a screenshot proceeds with the screenshot`() {
        assertEquals(
            MiniChatEmptyOutcome.PROCEED_WITH_SCREENSHOT,
            decideMiniChatEmptyTreeOutcome(screenshotAttempted = true, screenshotAvailable = true)
        )
    }

    // R7 — isWebViewOrGame is computed, not hardcoded: a game with a
    // rich tree still triggers a screenshot.
    @Test
    fun `R7 game flag with a rich tree still triggers a screenshot`() {
        val stats = buildScreenshotTreeStats(richGameObservation(), isGame = true)
        assertTrue(stats.isWebViewOrGame)
        assertEquals(10, stats.clickableCount)
        assertTrue(shouldCaptureScreenshot(stats, screenshotsUsed = 0, lastStepFailedVerification = false))
    }

    // G1 — uniform-dark (FLAG_SECURE black frame) still detected.
    @Test
    fun `G1 all-zero luminances are uniform dark`() {
        assertTrue(isUniformDarkLuminances(List(36) { 0 }))
        assertTrue(isUniformDarkLuminances(List(36) { 7 }))
    }

    // G2 — an ordinary dark-mode screen (lum ~15) is NOT a secure frame.
    @Test
    fun `G2 dark-mode luminances around 15 are not uniform dark`() {
        assertFalse(isUniformDarkLuminances(List(36) { 15 }))
    }

    // G3 — an empty luminance sample fails closed.
    @Test
    fun `G3 empty luminance list fails closed to uniform dark`() {
        assertTrue(isUniformDarkLuminances(emptyList()))
    }

    // G4 — the sensitive refusal outranks everything, even an empty
    // tree after a failed step.
    @Test
    fun `G4 sensitive screen never takes a screenshot`() {
        val stats = buildScreenshotTreeStats(emptyGameObservation(), isGame = true)
            .copy(hasSensitiveField = true)
        assertFalse(shouldCaptureScreenshot(stats, screenshotsUsed = 0, lastStepFailedVerification = true))
    }

    // G5 — downscale caps width at 768, aspect kept; narrow passes through.
    @Test
    fun `G5 downscaled size caps width at 768 and keeps aspect`() {
        assertEquals(768 to 1707, downscaledSize(1080, 2400))
        assertEquals(540 to 1200, downscaledSize(540, 1200))
    }

    // G7 — the near-empty guard itself is untouched: it fires on a
    // genuinely empty tree and does NOT fire on the overlay tree.
    @Test
    fun `G7 near-empty guard fires on empty tree only`() {
        assertTrue(emptyGameObservation().isNearEmptyTree())
        assertFalse(overlayObservation().isNearEmptyTree())
    }

    // P0-6 — the report says "game": the prompt text carries the game
    // line, and the flag round-trips through JSON (old stored reports
    // without the field decode as not-a-game).
    @Test
    fun `P0-6 game report prompt text says the screens are graphic`() {
        val report = com.example.reports.AppReport(
            packageName = gamePackage,
            versionCode = 1L,
            versionName = "1.0",
            screens = listOf(
                com.example.reports.ReportScreen(
                    structureHash = "abc",
                    title = "",
                    purposeAr = "شاشة بلا عنوان",
                    terminalRule = "EMPTY_TREE"
                )
            ),
            isGame = true,
            partial = true
        )
        val text = report.toPromptText("One Piece Bounty Rush")
        assertTrue(text.contains("هذه لعبة"))
        assertTrue(text.contains("اعتمد على لقطة الشاشة"))
        assertTrue(text.contains("EMPTY_TREE"))
    }

    @Test
    fun `P0-6 isGame survives a JSON round trip and defaults false`() {
        val report = com.example.reports.AppReport(
            packageName = gamePackage,
            versionCode = 1L,
            versionName = "1.0",
            isGame = true
        )
        val decoded = com.example.reports.AppReport.fromJson(report.toJson())
        assertEquals(true, decoded?.isGame)
        val legacy = com.example.reports.AppReport.fromJson(
            """{"packageName":"com.other","versionCode":1,"screens":[],"edges":[]}"""
        )
        assertEquals(false, legacy?.isGame)
    }
}
