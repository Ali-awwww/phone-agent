package com.example.security

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug variant: install the App Check debug provider. This file (and the
 * firebase-appcheck-debug dependency) exists only in debug builds; the
 * release source set installs Play Integrity instead.
 */
internal fun installVariantAppCheckProvider() {
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance()
    )
    safeLogD("AppCheckInit", "DebugAppCheckProviderFactory installed.")
}
