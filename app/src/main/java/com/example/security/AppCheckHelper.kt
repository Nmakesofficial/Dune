package com.example.security

import android.content.Context
import android.content.Intent
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import kotlinx.coroutines.tasks.await

private const val TAG = "AppCheckInit"

// Firebase App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

/**
 * Configures Firebase App Check before any Compose UI, ViewModel, or Firebase call.
 * MUST be invoked inside MainActivity.onCreate() right after super.onCreate(savedInstanceState)
 * with the launch Intent so debug attestation tokens are persisted synchronously.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() is mandatory so DebugAppCheckProviderFactory reads
                // the exact debug secret immediately without a background write race.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                AppLog.d(TAG, "App Check debug secret configured successfully.")
            } else {
                AppLog.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            AppLog.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
            AppLog.d(TAG, "PlayIntegrityAppCheckProviderFactory installed.")
        }
    } catch (e: Exception) {
        AppLog.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

/**
 * Returns the local Firebase App Check debug secret for this installation.
 * This is intentionally available only in debug builds so a tester can register
 * the token from a phone without ADB/Logcat. Never expose it in release builds.
 */
suspend fun readDebugAppCheckSecret(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return try {
        // Triggers DebugAppCheckProviderFactory to generate and persist its secret.
        FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        context.applicationContext.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        ).getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        AppLog.e(TAG, "Unable to obtain the local App Check debug secret.", e)
        null
    }
}
