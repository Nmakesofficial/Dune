package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.browser.cache.BrowserCacheStore
import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.search.ArxivProvider
import com.example.browser.search.BingRssProvider
import com.example.browser.search.DuckDuckGoProvider
import com.example.browser.search.HackerNewsProvider
import com.example.browser.search.RssProvider
import com.example.browser.search.SearchCoordinator
import com.example.browser.search.WikipediaProvider
import com.example.data.ConnectorTokenVault
import com.example.data.GoogleWorkspaceAuthManager
import com.example.data.GoogleWorkspaceTaskService
import com.example.data.OutboundUrlGuard
import com.example.security.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object NotificationAutomationScheduler {
    private const val TAG = "NotifAutoScheduler"
    private const val STORE_FEED_WORK_NAME = "dune_store_updates_feed"
    private const val STORE_FEED_NOW_WORK_NAME = "dune_store_updates_feed_now"
    const val INPUT_AUTOMATION_ID = "automation_id"
    const val INPUT_IS_MANUAL_RUN = "is_manual_run"
    const val INPUT_IS_STORE_PREFS = "is_store_prefs"

    private const val STORE_FEED_INTERVAL_HOURS = 12L

    private fun workName(automationId: String): String = "dune_automation_$automationId"

    /**
     * Computes milliseconds until the next local occurrence of [hourOfDay]:[minute].
     * If that wall-clock time has already passed (or is within the next 60s), schedules for tomorrow.
     */
    fun computeInitialDelayMillis(
        hourOfDay: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val target = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= nowMillis + 60_000L) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return (target.timeInMillis - nowMillis).coerceAtLeast(60_000L)
    }

    fun schedule(context: Context, automation: NotificationAutomation) {
        if (!automation.enabled) {
            cancel(context, automation.id)
            return
        }
        runCatching {
            val delayMs = computeInitialDelayMillis(automation.hourOfDay, automation.minute)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val input = Data.Builder()
                .putString(INPUT_AUTOMATION_ID, automation.id)
                .putBoolean(INPUT_IS_MANUAL_RUN, false)
                .build()
            val request = PeriodicWorkRequestBuilder<NotificationAutomationWorker>(
                automation.frequency.intervalHours,
                TimeUnit.HOURS
            )
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .setInputData(input)
                .addTag("dune_automation")
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                workName(automation.id),
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }.onFailure {
            AppLog.w(TAG, "Failed to schedule automation ${automation.id}: ${it.javaClass.simpleName}")
        }
    }

    fun cancel(context: Context, automationId: String) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(workName(automationId))
        }
    }

    fun scheduleStoreUpdates(context: Context, prefs: NotificationPreferences) {
        val url = prefs.storeFeedUrl.trim()
        if (!prefs.storeUpdatesEnabled || !url.startsWith("https://")) {
            cancelStoreUpdates(context)
            return
        }
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val input = Data.Builder()
                .putBoolean(INPUT_IS_STORE_PREFS, true)
                .putBoolean(INPUT_IS_MANUAL_RUN, false)
                .build()
            val request = PeriodicWorkRequestBuilder<NotificationAutomationWorker>(
                STORE_FEED_INTERVAL_HOURS,
                TimeUnit.HOURS
            )
                .setInitialDelay(15L, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setInputData(input)
                .addTag("dune_store_updates")
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                STORE_FEED_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }.onFailure {
            AppLog.w(TAG, "Failed to schedule store feed polling: ${it.javaClass.simpleName}")
        }
    }

    fun cancelStoreUpdates(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(STORE_FEED_WORK_NAME)
        }
    }

    fun scheduleAllEnabled(context: Context) {
        val store = NotificationAutomationStore(context)
        scheduleStoreUpdates(context, store.loadPreferences())
        store.loadAutomations().forEach { automation ->
            if (automation.enabled) {
                schedule(context, automation)
            } else {
                cancel(context, automation.id)
            }
        }
    }

    fun runNow(context: Context, automationId: String) {
        runCatching {
            val input = Data.Builder()
                .putString(INPUT_AUTOMATION_ID, automationId)
                .putBoolean(INPUT_IS_MANUAL_RUN, true)
                .build()
            val request = OneTimeWorkRequestBuilder<NotificationAutomationWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .setInputData(input)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "${workName(automationId)}_now",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }.onFailure {
            AppLog.w(TAG, "Failed to enqueue manual run for $automationId: ${it.javaClass.simpleName}")
        }
    }

    fun checkStoreFeedNow(context: Context) {
        runCatching {
            val input = Data.Builder()
                .putBoolean(INPUT_IS_STORE_PREFS, true)
                .putBoolean(INPUT_IS_MANUAL_RUN, true)
                .build()
            val request = OneTimeWorkRequestBuilder<NotificationAutomationWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .setInputData(input)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                STORE_FEED_NOW_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }.onFailure {
            AppLog.w(TAG, "Failed to enqueue manual store feed check: ${it.javaClass.simpleName}")
        }
    }
}

/**
 * Executes real background automations without fabricating data:
 * - [AutomationType.GMAIL_DAILY_SUMMARY]: queries the user's real Gmail inbox via OAuth token
 * - [AutomationType.STORE_WEBSITE_UPDATES]: polls a user-provided HTTPS RSS/Atom/JSON feed
 * - [AutomationType.CUSTOM_WEB_BRIEFING]: runs a multi-source real internet search via [SearchCoordinator]
 */
class NotificationAutomationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val store = NotificationAutomationStore(appContext)
    private val storeFeedPrefs = appContext.getSharedPreferences(STORE_STATE_PREFS, Context.MODE_PRIVATE)

    override suspend fun doWork(): Result {
        val isManual = inputData.getBoolean(NotificationAutomationScheduler.INPUT_IS_MANUAL_RUN, false)
        val isStorePrefs = inputData.getBoolean(NotificationAutomationScheduler.INPUT_IS_STORE_PREFS, false)

        if (isStorePrefs) {
            return runStorePrefsCheck(isManual)
        }

        val automationId = inputData.getString(NotificationAutomationScheduler.INPUT_AUTOMATION_ID)
            ?.takeIf { it.isNotBlank() } ?: return Result.failure()
        val automation = store.loadAutomations().firstOrNull { it.id == automationId }
            ?: return Result.success()
        if (!automation.enabled && !isManual) {
            return Result.success()
        }

        return try {
            when (automation.type) {
                AutomationType.GMAIL_DAILY_SUMMARY -> runGmailSummary(automation)
                AutomationType.STORE_WEBSITE_UPDATES -> runStoreAutomation(automation, isManual)
                AutomationType.CUSTOM_WEB_BRIEFING -> runCustomWebBriefing(automation)
            }
            Result.success()
        } catch (e: Exception) {
            AppLog.w(TAG, "Automation ${automation.type.id} failed: ${e.javaClass.simpleName}")
            store.recordRunResult(
                automationId = automation.id,
                summary = "Last check failed: ${e.message?.take(120) ?: e.javaClass.simpleName}"
            )
            Result.retry()
        }
    }

    private suspend fun runGmailSummary(automation: NotificationAutomation) {
        val isArabic = automation.title.any { it in '\u0600'..'\u06FF' } ||
            automation.promptOrUrl.any { it in '\u0600'..'\u06FF' }

        runCatching {
            ConnectorTokenVault.init(applicationContext)
            GoogleWorkspaceAuthManager.hydrateFromVault()
        }
        val token = GoogleWorkspaceAuthManager.getValidCachedTaskToken()
            ?: GoogleWorkspaceAuthManager.getValidCachedToken()

        if (token.isNullOrBlank()) {
            val reconnectMsg = if (isArabic) {
                "انتهت جلسة Gmail. افتح Dune لإعادة ربط البريد وتلقي الملخص الصباحي."
            } else {
                "Gmail session expired. Open Dune to reconnect Gmail for your morning summary."
            }
            store.recordRunResult(automation.id, reconnectMsg)
            AppNotificationManager.notifyAutomationBriefing(
                context = applicationContext,
                automationId = automation.id,
                title = automation.title,
                body = reconnectMsg,
                promptToOpen = "Connect Gmail"
            )
            return
        }

        val emails = try {
            GoogleWorkspaceTaskService().listRecentEmails(
                accessToken = token,
                query = "",
                maxResults = 6
            )
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (msg.contains("401") || msg.contains("403") || msg.contains("unauth", ignoreCase = true)) {
                val reconnectMsg = if (isArabic) {
                    "يتطلب Gmail إعادة تسجيل الدخول. افتح Dune لتحديث الإذن."
                } else {
                    "Gmail needs re-authorization. Open Dune to refresh access."
                }
                store.recordRunResult(automation.id, reconnectMsg)
                AppNotificationManager.notifyAutomationBriefing(
                    context = applicationContext,
                    automationId = automation.id,
                    title = automation.title,
                    body = reconnectMsg,
                    promptToOpen = "Reconnect Gmail"
                )
                return
            }
            throw e
        }

        val body = if (emails.isEmpty()) {
            if (isArabic) "لا توجد رسائل حديثة في بريدك." else "No recent messages found in your inbox."
        } else {
            val header = if (isArabic) {
                "آخر ${emails.size} رسائل:"
            } else {
                "Latest ${emails.size} emails:"
            }
            val lines = emails.take(4).map { email ->
                val sender = email.from.substringBefore("<").trim().ifBlank { email.from }
                "• $sender — ${email.subject.take(60)}"
            }
            (listOf(header) + lines).joinToString("\n")
        }

        store.recordRunResult(automation.id, body)
        AppNotificationManager.notifyAutomationBriefing(
            context = applicationContext,
            automationId = automation.id,
            title = automation.title,
            body = body,
            promptToOpen = if (isArabic) {
                "لخّص آخر رسائل بريدي الإلكتروني في Gmail."
            } else {
                "Summarize my latest emails from Gmail."
            }
        )
    }

    private suspend fun runStoreAutomation(automation: NotificationAutomation, isManual: Boolean) {
        val prefs = store.loadPreferences()
        val feedUrl = automation.promptOrUrl.trim().ifBlank { prefs.storeFeedUrl.trim() }
        if (!feedUrl.startsWith("https://")) {
            val msg = "Add a valid HTTPS RSS, Atom, or JSON feed URL for your store or website."
            store.recordRunResult(automation.id, msg)
            if (isManual) {
                AppNotificationManager.notifyAutomationBriefing(
                    context = applicationContext,
                    automationId = automation.id,
                    title = automation.title,
                    body = msg
                )
            }
            return
        }

        val items = fetchFeedAnnouncements(feedUrl)
        val latest = items.firstOrNull()
        if (latest == null) {
            val msg = "No announcements found at the provided feed."
            store.recordRunResult(automation.id, msg)
            if (isManual) {
                AppNotificationManager.notifyAutomationBriefing(
                    context = applicationContext,
                    automationId = automation.id,
                    title = automation.title,
                    body = msg
                )
            }
            return
        }

        val isNew = latest.id != automation.lastSeenItemId
        val sourceName = prefs.storeFeedName.ifBlank { automation.title }
        store.recordRunResult(
            automationId = automation.id,
            summary = "${latest.title}${if (isNew) "" else " (already notified)"}",
            lastSeenItemId = latest.id
        )
        if (isNew || isManual) {
            AppNotificationManager.notifyStoreAnnouncement(
                context = applicationContext,
                sourceName = sourceName,
                headline = latest.title,
                summary = latest.summary,
                articleUrl = latest.link
            )
        }
    }

    private suspend fun runStorePrefsCheck(isManual: Boolean): Result {
        val prefs = store.loadPreferences()
        val feedUrl = prefs.storeFeedUrl.trim()
        if ((!prefs.storeUpdatesEnabled && !isManual) || !feedUrl.startsWith("https://")) {
            return Result.success()
        }
        return try {
            val items = fetchFeedAnnouncements(feedUrl)
            val latest = items.firstOrNull() ?: return Result.success()
            val lastSeen = storeFeedPrefs.getString(KEY_LAST_STORE_ITEM_ID, "").orEmpty()
            val isNew = latest.id != lastSeen
            storeFeedPrefs.edit()
                .putString(KEY_LAST_STORE_ITEM_ID, latest.id)
                .putLong(KEY_LAST_STORE_CHECK_MS, System.currentTimeMillis())
                .putString(KEY_LAST_STORE_SUMMARY, latest.title.take(200))
                .apply()
            if (isNew || isManual) {
                AppNotificationManager.notifyStoreAnnouncement(
                    context = applicationContext,
                    sourceName = prefs.storeFeedName.ifBlank { "Store update" },
                    headline = latest.title,
                    summary = latest.summary,
                    articleUrl = latest.link
                )
            }
            Result.success()
        } catch (e: Exception) {
            AppLog.w(TAG, "Store feed poll failed: ${e.javaClass.simpleName}")
            if (isManual) Result.failure() else Result.retry()
        }
    }

    private suspend fun runCustomWebBriefing(automation: NotificationAutomation) {
        val query = automation.promptOrUrl.trim().ifBlank { automation.title }
        val isArabic = query.any { it in '\u0600'..'\u06FF' }
        val cacheStore = BrowserCacheStore(applicationContext)
        val fetcher = PageFetcher(
            redirectValidator = RedirectValidator(),
            cacheStore = cacheStore
        )
        val coordinator = SearchCoordinator(
            providers = listOf(
                RssProvider(fetcher),
                BingRssProvider(fetcher),
                WikipediaProvider(fetcher),
                HackerNewsProvider(fetcher),
                ArxivProvider(fetcher),
                DuckDuckGoProvider(fetcher)
            )
        )
        val response = coordinator.search(
            query = query,
            isArabic = isArabic,
            maxResults = 4,
            minDesiredResults = 2
        )
        val topResults = response.results.take(3)
        val body = if (topResults.isEmpty()) {
            if (isArabic) {
                "لم يتم العثور على تحديثات جديدة حول: $query"
            } else {
                "No fresh updates found for: $query"
            }
        } else {
            topResults.joinToString("\n") { result ->
                val site = result.siteName.ifBlank { "Web" }
                "• ${result.title.take(72)} ($site)"
            }
        }

        store.recordRunResult(automation.id, body)
        AppNotificationManager.notifyAutomationBriefing(
            context = applicationContext,
            automationId = automation.id,
            title = automation.title,
            body = body,
            promptToOpen = query,
            externalUrl = topResults.firstOrNull()?.url?.takeIf { it.startsWith("https://") }
        )
    }

    private suspend fun fetchFeedAnnouncements(rawUrl: String): List<FeedAnnouncementItem> =
        withContext(Dispatchers.IO) {
            var currentUrl = rawUrl.trim()
            val client = OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()

            repeat(4) {
                val uri = URI(currentUrl)
                if (!uri.scheme.equals("https", ignoreCase = true)) {
                    throw IllegalArgumentException("Only HTTPS feed URLs are allowed.")
                }
                val host = uri.host?.takeIf { it.isNotBlank() }
                    ?: throw IllegalArgumentException("Invalid feed URL host.")
                OutboundUrlGuard.assertPublicHost(host)

                val request = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "DuneAssistant/1.0 (+FeedNotifier)")
                    .header("Accept", "application/rss+xml, application/atom+xml, application/json, application/xml;q=0.9, */*;q=0.5")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.code in 300..399) {
                        val loc = response.header("Location")
                            ?: throw IllegalStateException("Redirect missing Location header.")
                        currentUrl = uri.resolve(loc).toString()
                        return@use
                    }
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Feed returned HTTP ${response.code}")
                    }
                    val contentType = response.header("Content-Type").orEmpty()
                    val body = response.body?.string().orEmpty().take(MAX_FEED_BYTES)
                    return@withContext FeedAnnouncementParser.parse(body, contentType)
                }
            }
            emptyList()
        }

    companion object {
        private const val TAG = "NotifAutoWorker"
        private const val MAX_FEED_BYTES = 512_000
        const val STORE_STATE_PREFS = "dune_store_feed_state"
        const val KEY_LAST_STORE_ITEM_ID = "last_store_item_id"
        const val KEY_LAST_STORE_CHECK_MS = "last_store_check_ms"
        const val KEY_LAST_STORE_SUMMARY = "last_store_summary"
    }
}
