package com.example.security

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Release variant: install the Play Integrity App Check provider with
 * token auto-refresh. The debug provider (and its dependency) never
 * ships in release builds.
 */
internal fun installVariantAppCheckProvider() {
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        PlayIntegrityAppCheckProviderFactory.getInstance()
    )
    FirebaseAppCheck.getInstance().setTokenAutoRefreshEnabled(true)
    safeLogD("AppCheckInit", "PlayIntegrityAppCheckProviderFactory installed.")
}
