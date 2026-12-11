// Assistant role helper — v1.0.29 (item 32, Ali 2026-12-04 «نعم ولما لا»).
//
// The phone agent can become the DEFAULT ASSISTANT (long-press home
// opens it). HONEST LIMIT, recorded in BUILD-1.0.29.md: the app CANNOT
// grant itself the role. The user must pick it ONCE in system settings
// (Settings → Apps → Default apps → Digital assistant app). This helper
// only (a) checks whether the role is available / already held, (b)
// builds the system request intent (RoleManager.createRequestRoleIntent
// on Android 10+), and (c) opens the default-apps settings screen as
// a fallback. It never pretends to self-grant.
//
// Requires the ACTION_ASSIST intent-filter on MainActivity (manifest)
// — that is what qualifies the app for ROLE_ASSISTANT. Without it,
// RoleManager.isRoleAvailable(ROLE_ASSISTANT) returns false.
package com.example.assistant

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

object AssistantRoleHelper {

    /** True on Android 10+ when the system offers the assistant role. */
    fun isRoleAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
        return roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)
    }

    /** True when the user has already picked this app as the assistant. */
    fun isRoleHeld(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
        return roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
    }

    /**
     * The system request intent: shows the system dialog asking the
     * user to pick the assistant. Returns null when the role is not
     * available on this device / Android version.
     */
    fun createRequestRoleIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        if (!isRoleAvailable(context)) return null
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
        return roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
    }

    /** Fallback: open the system "Default apps" settings screen. */
    fun createDefaultAppsSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)

    /** Human-readable on-device path, for the guided steps in the UI. */
    const val SETTINGS_PATH_AR: String =
        "الإعدادات ← التطبيقات ← التطبيقات الافتراضية ← تطبيق المساعد الرقمي"
}
