package com.example.data

import android.content.Context
import android.os.Bundle
import com.example.model.ReplyMode
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Consent-gated, content-free product analytics.
 *
 * - Nothing is collected until the user opts in ([setConsent]); the manifest keeps Firebase Analytics
 *   disabled by default and every event is dropped locally while consent is missing.
 * - The API only accepts enums ([ReplyMode], [AppError]); there is no way to attach message text,
 *   prompts, search queries, file names, e-mail addresses or user ids to an event.
 */
object AppAnalytics {
    const val EVENT_FEATURE_USED = "feature_used"
    const val EVENT_WEB_SEARCH_USED = "web_search_used"
    const val EVENT_APP_ERROR = "app_error"
    const val PARAM_MODE = "mode"
    const val PARAM_ERROR_TYPE = "error_type"

    /** The only parameter names that may ever be sent. */
    val allowedParams: Set<String> = setOf(PARAM_MODE, PARAM_ERROR_TYPE)

    interface Sink {
        fun setCollectionEnabled(enabled: Boolean)
        fun log(event: String, params: Map<String, String>)
        fun resetData()
    }

    @Volatile private var sink: Sink? = null
    @Volatile var hasConsent: Boolean = false
        private set

    fun init(context: Context) {
        val appContext = context.applicationContext ?: context
        val hasFirebase = runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)
        if (!hasFirebase) {
            install(null)
            return
        }
        install(FirebaseSink(appContext))
    }

    internal fun install(newSink: Sink?) {
        sink = newSink
        hasConsent = false
        newSink?.setCollectionEnabled(false)
    }

    fun setConsent(granted: Boolean) {
        if (granted == hasConsent) return
        hasConsent = granted
        sink?.setCollectionEnabled(granted)
    }

    /** Wipes analytics identifiers on this device (used by account deletion). */
    fun resetData() {
        hasConsent = false
        sink?.setCollectionEnabled(false)
        sink?.resetData()
    }

    fun featureUsed(mode: ReplyMode) = emit(EVENT_FEATURE_USED, mapOf(PARAM_MODE to mode.name.lowercase()))

    fun webSearchUsed() = emit(EVENT_WEB_SEARCH_USED, emptyMap())

    fun errorOccurred(type: AppError) = emit(EVENT_APP_ERROR, mapOf(PARAM_ERROR_TYPE to type.name.lowercase()))

    private fun emit(event: String, params: Map<String, String>) {
        if (!hasConsent) return
        val target = sink ?: return
        require(params.keys.all { it in allowedParams }) { "Analytics parameter not allowed" }
        runCatching { target.log(event, params) }
    }

    private class FirebaseSink(context: Context) : Sink {
        private val analytics: FirebaseAnalytics? = runCatching { FirebaseAnalytics.getInstance(context) }.getOrNull()

        override fun setCollectionEnabled(enabled: Boolean) {
            runCatching {
                analytics?.setAnalyticsCollectionEnabled(enabled)
                analytics?.setConsent(
                    mapOf(
                        FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE to
                            if (enabled) FirebaseAnalytics.ConsentStatus.GRANTED else FirebaseAnalytics.ConsentStatus.DENIED,
                        FirebaseAnalytics.ConsentType.AD_STORAGE to FirebaseAnalytics.ConsentStatus.DENIED,
                        FirebaseAnalytics.ConsentType.AD_USER_DATA to FirebaseAnalytics.ConsentStatus.DENIED,
                        FirebaseAnalytics.ConsentType.AD_PERSONALIZATION to FirebaseAnalytics.ConsentStatus.DENIED
                    )
                )
            }
        }

        override fun log(event: String, params: Map<String, String>) {
            val bundle = Bundle().apply { params.forEach { (k, v) -> putString(k, v) } }
            analytics?.logEvent(event, bundle)
        }

        override fun resetData() {
            runCatching { analytics?.resetAnalyticsData() }
        }
    }
}
