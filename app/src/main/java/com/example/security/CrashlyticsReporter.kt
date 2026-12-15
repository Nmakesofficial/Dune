package com.example.security

import android.content.Context
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Safe wrapper around Firebase Crashlytics.
 * - Never throws if `google-services.json` is missing or Firebase was not initialized.
 * - Disables automatic crash collection in debug builds while keeping release builds active.
 * - Attaches only non-PII diagnostic keys (build type, version); never sets a user id, e-mail or name.
 * - Non-fatal reports carry a sanitized message (no e-mails, tokens or URIs) with the original stack trace.
 */
object CrashlyticsReporter {
    private const val TAG = "CrashlyticsInit"

    fun configure(context: Context) {
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                AppLog.w(TAG, "FirebaseApp not initialized; skipping Crashlytics setup.")
                return
            }
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.isCrashlyticsCollectionEnabled = !BuildConfig.DEBUG
            crashlytics.setCustomKey("build_type", BuildConfig.BUILD_TYPE)
            crashlytics.setCustomKey("app_version", BuildConfig.VERSION_NAME)
            crashlytics.setCustomKey("version_code", BuildConfig.VERSION_CODE)
        } catch (e: Exception) {
            AppLog.w(TAG, "Unable to initialize Firebase Crashlytics", e)
        }
    }

    fun recordNonFatal(sourceTag: String, throwable: Throwable, detail: String? = null) {
        try {
            FirebaseApp.getInstance()
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCustomKey("last_error_source", sourceTag.take(64))
            if (!detail.isNullOrBlank()) {
                crashlytics.log("[$sourceTag] ${LogSanitizer.sanitize(detail, 180)}")
            }
            crashlytics.recordException(LogSanitizer.sanitizedCopy(throwable))
        } catch (_: IllegalStateException) {
            // FirebaseApp is not initialized (e.g., unit tests or missing google-services.json)
        } catch (e: Exception) {
            AppLog.w(TAG, "Unable to record non-fatal error to Crashlytics", e)
        }
    }
}
