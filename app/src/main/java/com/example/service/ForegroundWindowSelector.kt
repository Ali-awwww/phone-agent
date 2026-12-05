package com.example.service

/**
 * v1.0.31 (P0-1) — observe the FOREGROUND app, not the focused window.
 *
 * In MINI_CHAT mode the agent's own overlay takes input focus, so
 * `rootInActiveWindow` IS the overlay root and the game window is never
 * traversed. The selector below is the pure, harness-testable half of
 * the fix: given the live windows (package + overlay flag, in the
 * order `AccessibilityService.getWindows()` returns them — topmost
 * first), pick the window that is actually the foreground app.
 *
 * Rules (in order):
 * 1. Drop the agent's own windows (package == the applicationId
 *    `com.aistudio.phoneagent.wakeel` — NOT the `com.example` code
 *    namespace) and every `TYPE_APPLICATION_OVERLAY` window.
 * 2. Prefer the window whose package matches the last known foreground
 *    package (tracked from window-state events by the service).
 * 3. Otherwise take the first remaining window (topmost).
 * 4. Nothing qualifies → null, and the caller falls back to today's
 *    `rootInActiveWindow` behaviour.
 *
 * No node is ever filtered here — filtering happens at the ROOT only;
 * `traverse()` is untouched (see G6).
 */
data class ForegroundWindow(
    val packageName: String,
    val isOverlay: Boolean
)

fun selectForegroundWindow(
    windows: List<ForegroundWindow>,
    ownPackage: String,
    preferredPackage: String?
): ForegroundWindow? {
    val candidates = windows.filter { window ->
        window.packageName.isNotBlank() &&
            window.packageName != ownPackage &&
            !window.isOverlay
    }
    if (candidates.isEmpty()) return null
    if (!preferredPackage.isNullOrBlank()) {
        candidates.firstOrNull { it.packageName == preferredPackage }?.let { return it }
    }
    return candidates.first()
}
