package com.example.notifications

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.security.AppLog
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Tracks whether the app UI is genuinely visible to the user so "Answer ready" alerts fire
 * ONLY when the user has left the app (and never falsely during screen rotation).
 */
object AppForegroundTracker : Application.ActivityLifecycleCallbacks {
    private val installed = AtomicBoolean(false)
    private val startedActivities = AtomicInteger(0)

    @Volatile
    private var inForeground: Boolean = false

    val isInForeground: Boolean
        get() = inForeground

    fun install(application: Application) {
        if (installed.compareAndSet(false, true)) {
            application.registerActivityLifecycleCallbacks(this)
        }
    }

    /** Test/helper seam to set visibility deterministically in unit tests. */
    internal fun setForegroundForTesting(foreground: Boolean) {
        inForeground = foreground
        startedActivities.set(if (foreground) 1 else 0)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityStarted(activity: Activity) {
        val count = startedActivities.incrementAndGet()
        inForeground = count > 0
    }

    override fun onActivityResumed(activity: Activity) {
        inForeground = true
    }

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) {
        if (activity.isChangingConfigurations) {
            return
        }
        val count = startedActivities.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        inForeground = count > 0
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}

data class NotificationDeepLink(
    val sessionId: String? = null,
    val promptToOpen: String? = null,
    val externalUrl: String? = null,
    val openNotificationsSettings: Boolean = false
)

/**
 * Central notification dispatcher for Dune:
 * - Answer ready alerts (strictly ONLY when the user is NOT in the app)
 * - Scheduled automation briefings (e.g., daily morning email summary, custom web digests)
 * - Optional updates/offers from the user's connected store or official website (opt-in only)
 */
object AppNotificationManager {
    private const val TAG = "AppNotificationManager"

    const val CHANNEL_ANSWER_READY = "dune_answer_ready"
    const val CHANNEL_AUTOMATIONS = "dune_automations"
    const val CHANNEL_STORE_UPDATES = "dune_store_updates"

    const val EXTRA_OPEN_SESSION_ID = "dune_extra_open_session_id"
    const val EXTRA_OPEN_AUTOMATION_PROMPT = "dune_extra_open_automation_prompt"
    const val EXTRA_OPEN_EXTERNAL_URL = "dune_extra_open_external_url"
    const val EXTRA_OPEN_NOTIFICATIONS_SETTINGS = "dune_extra_open_notif_settings"

    private const val ANSWER_READY_NOTIF_BASE_ID = 5100
    private const val AUTOMATION_NOTIF_BASE_ID = 6100
    private const val STORE_UPDATE_NOTIF_ID = 7101

    fun init(context: Context) {
        val appCtx = context.applicationContext
        if (appCtx is Application) {
            AppForegroundTracker.install(appCtx)
        }
        ensureChannels(appCtx)
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return

        if (mgr.getNotificationChannel(CHANNEL_ANSWER_READY) == null) {
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ANSWER_READY,
                    "Answer ready",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when an AI reply finishes while you're outside the app"
                    setShowBadge(true)
                }
            )
        }
        if (mgr.getNotificationChannel(CHANNEL_AUTOMATIONS) == null) {
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_AUTOMATIONS,
                    "Scheduled automations",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Daily email summaries and automated briefings you schedule"
                    setShowBadge(true)
                }
            )
        }
        if (mgr.getNotificationChannel(CHANNEL_STORE_UPDATES) == null) {
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_STORE_UPDATES,
                    "Store & website updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Optional offers and announcements from a store or website you provide"
                    setShowBadge(false)
                }
            )
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeOk && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Pure rule helper verified by unit tests: NEVER notify while user is in the app. */
    fun shouldSendAnswerReadyNotification(
        isAppInForeground: Boolean,
        answerReadyEnabled: Boolean,
        hasPermission: Boolean
    ): Boolean = !isAppInForeground && answerReadyEnabled && hasPermission

    fun notifyAnswerReady(
        context: Context,
        sessionId: String?,
        previewText: String,
        isArabic: Boolean,
        isGhost: Boolean = false
    ): Boolean {
        val appCtx = context.applicationContext ?: context
        val prefs = NotificationAutomationStore(appCtx).loadPreferences()
        val hasPerm = hasNotificationPermission(appCtx)
        if (!shouldSendAnswerReadyNotification(
                isAppInForeground = AppForegroundTracker.isInForeground,
                answerReadyEnabled = prefs.answerReadyEnabled,
                hasPermission = hasPerm
            )
        ) {
            return false
        }

        ensureChannels(appCtx)
        val cleanPreview = stripMarkdownForPreview(previewText).ifBlank {
            if (isArabic) "إجابتك جاهزة في Dune." else "Your answer is ready in Dune."
        }
        val title = if (isArabic) "إجابتك جاهزة" else "Your answer is ready"
        val intent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!isGhost && !sessionId.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_SESSION_ID, sessionId)
            }
        }
        val notifId = ANSWER_READY_NOTIF_BASE_ID + ((sessionId?.hashCode() ?: 0) and 0xFF)
        val pending = PendingIntent.getActivity(
            appCtx,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appCtx, CHANNEL_ANSWER_READY)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(cleanPreview.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(cleanPreview.take(500)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        return safeNotify(appCtx, notifId, notification)
    }

    fun notifyAutomationBriefing(
        context: Context,
        automationId: String,
        title: String,
        body: String,
        promptToOpen: String? = null,
        externalUrl: String? = null
    ): Boolean {
        val appCtx = context.applicationContext ?: context
        if (!hasNotificationPermission(appCtx)) return false
        ensureChannels(appCtx)

        val notifId = AUTOMATION_NOTIF_BASE_ID + (automationId.hashCode() and 0x3FF)
        val intent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!promptToOpen.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_AUTOMATION_PROMPT, promptToOpen)
            }
            if (!externalUrl.isNullOrBlank()) {
                putExtra(EXTRA_OPEN_EXTERNAL_URL, externalUrl)
            }
        }
        val pending = PendingIntent.getActivity(
            appCtx,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cleanBody = body.trim().ifBlank { "Tap to view your latest briefing in Dune." }
        val notification = NotificationCompat.Builder(appCtx, CHANNEL_AUTOMATIONS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.take(80))
            .setContentText(cleanBody.take(140))
            .setStyle(NotificationCompat.BigTextStyle().bigText(cleanBody.take(800)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        return safeNotify(appCtx, notifId, notification)
    }

    fun notifyStoreAnnouncement(
        context: Context,
        sourceName: String,
        headline: String,
        summary: String,
        articleUrl: String?
    ): Boolean {
        val appCtx = context.applicationContext ?: context
        if (!hasNotificationPermission(appCtx)) return false
        ensureChannels(appCtx)

        val safeUrl = articleUrl?.trim()?.takeIf { it.startsWith("https://") }
        val intent = if (safeUrl != null) {
            Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else {
            Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_NOTIFICATIONS_SETTINGS, true)
            }
        }
        val pending = PendingIntent.getActivity(
            appCtx,
            STORE_UPDATE_NOTIF_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayTitle = if (sourceName.isNotBlank()) "$sourceName: ${headline.take(60)}" else headline.take(80)
        val body = summary.trim().ifBlank { headline }.take(600)
        val notification = NotificationCompat.Builder(appCtx, CHANNEL_STORE_UPDATES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(displayTitle)
            .setContentText(body.take(140))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_PROMO)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        return safeNotify(appCtx, STORE_UPDATE_NOTIF_ID, notification)
    }

    fun extractDeepLink(intent: Intent?): NotificationDeepLink? {
        if (intent == null) return null
        val sessionId = intent.getStringExtra(EXTRA_OPEN_SESSION_ID)?.takeIf { it.isNotBlank() }
        val prompt = intent.getStringExtra(EXTRA_OPEN_AUTOMATION_PROMPT)?.takeIf { it.isNotBlank() }
        val url = intent.getStringExtra(EXTRA_OPEN_EXTERNAL_URL)?.takeIf { it.startsWith("https://") }
        val openSettings = intent.getBooleanExtra(EXTRA_OPEN_NOTIFICATIONS_SETTINGS, false)
        if (sessionId == null && prompt == null && url == null && !openSettings) return null
        return NotificationDeepLink(
            sessionId = sessionId,
            promptToOpen = prompt,
            externalUrl = url,
            openNotificationsSettings = openSettings
        )
    }

    fun stripMarkdownForPreview(raw: String): String = raw
        .replace(Regex("```[\\s\\S]*?```"), " [Code block] ")
        .replace(Regex("`([^`]*)`"), "$1")
        .replace(Regex("!\\[[^\\]]*\\]\\([^)]*\\)"), "")
        .replace(Regex("\\[([^\\]]*)\\]\\([^)]*\\)"), "$1")
        .replace(Regex("^>\\s*\\[![A-Z]+\\]\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("^[#>*\\-]+\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("[*_~]{1,3}"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun safeNotify(context: Context, id: Int, notification: android.app.Notification): Boolean =
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        } catch (se: SecurityException) {
            AppLog.w(TAG, "POST_NOTIFICATIONS denied at notify time")
            false
        } catch (e: Exception) {
            AppLog.w(TAG, "Failed to post notification: ${e.javaClass.simpleName}")
            false
        }
}
