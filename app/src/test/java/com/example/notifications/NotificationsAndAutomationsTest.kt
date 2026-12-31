package com.example.notifications

import android.app.Activity
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
class NotificationsAndAutomationsTest {

    @After
    fun tearDown() {
        AppForegroundTracker.setForegroundForTesting(false)
    }

    @Test
    fun shouldSendAnswerReadyNotification_neverSendsInForeground() {
        assertFalse(
            AppNotificationManager.shouldSendAnswerReadyNotification(
                isAppInForeground = true,
                answerReadyEnabled = true,
                hasPermission = true
            )
        )
        assertFalse(
            AppNotificationManager.shouldSendAnswerReadyNotification(
                isAppInForeground = false,
                answerReadyEnabled = false,
                hasPermission = true
            )
        )
        assertFalse(
            AppNotificationManager.shouldSendAnswerReadyNotification(
                isAppInForeground = false,
                answerReadyEnabled = true,
                hasPermission = false
            )
        )
        assertTrue(
            AppNotificationManager.shouldSendAnswerReadyNotification(
                isAppInForeground = false,
                answerReadyEnabled = true,
                hasPermission = true
            )
        )
    }

    @Test
    fun foregroundTracker_tracksStartedActivitiesAndIgnoresRotation() {
        val controller = Robolectric.buildActivity(Activity::class.java)
        val activity = controller.get()

        AppForegroundTracker.setForegroundForTesting(false)
        assertFalse(AppForegroundTracker.isInForeground)

        AppForegroundTracker.onActivityStarted(activity)
        assertTrue(AppForegroundTracker.isInForeground)

        val rotatingActivity = object : Activity() {
            override fun isChangingConfigurations(): Boolean = true
        }
        AppForegroundTracker.onActivityStopped(rotatingActivity)
        assertTrue("Screen rotation must not mark app as backgrounded", AppForegroundTracker.isInForeground)

        AppForegroundTracker.onActivityStopped(activity)
        assertFalse(AppForegroundTracker.isInForeground)
    }

    @Test
    fun stripMarkdownForPreview_removesFormattingAndLinks() {
        val raw = "## Summary\nCheck [Dune Docs](https://example.com) and **bold** `code`."
        val cleaned = AppNotificationManager.stripMarkdownForPreview(raw)
        assertEquals("Summary Check Dune Docs and bold code.", cleaned)
    }

    @Test
    fun feedAnnouncementParser_parsesRssAtomJsonAndRejectsHttpLinks() {
        val rss = """
            <rss version="2.0"><channel>
              <item>
                <guid>rss-1</guid>
                <title>Summer Release</title>
                <link>https://store.example.com/release</link>
                <description><![CDATA[<p>20% off <b>today</b></p>]]></description>
              </item>
              <item>
                <guid>rss-2</guid>
                <title>Insecure Item</title>
                <link>http://store.example.com/old</link>
                <description>Should drop http link</description>
              </item>
            </channel></rss>
        """.trimIndent()
        val rssItems = FeedAnnouncementParser.parse(rss, "application/rss+xml")
        assertEquals(2, rssItems.size)
        assertEquals("rss-1", rssItems[0].id)
        assertEquals("https://store.example.com/release", rssItems[0].link)
        assertEquals("20% off today", rssItems[0].summary)
        assertNull("HTTP links must be rejected", rssItems[1].link)

        val atom = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <entry>
                <id>atom-1</id>
                <title>New Firmware</title>
                <link href="https://official.example.com/fw"/>
                <summary>Stability improvements.</summary>
              </entry>
            </feed>
        """.trimIndent()
        val atomItems = FeedAnnouncementParser.parse(atom, "application/atom+xml")
        assertEquals(1, atomItems.size)
        assertEquals("atom-1", atomItems[0].id)
        assertEquals("https://official.example.com/fw", atomItems[0].link)

        val json = """
            {"items":[{"id":"j1","title":"Flash Deal","url":"https://shop.example.com/deal","summary":"Ends tonight"}]}
        """.trimIndent()
        val jsonItems = FeedAnnouncementParser.parse(json, "application/json")
        assertEquals(1, jsonItems.size)
        assertEquals("j1", jsonItems[0].id)
        assertEquals("Flash Deal", jsonItems[0].title)
        assertEquals("https://shop.example.com/deal", jsonItems[0].link)
    }

    @Test
    fun automationIntentParser_parsesEnglishArabicAndIgnoresNormalChat() {
        val emailEn = AutomationIntentParser.parse("send me every morning the last update on my email")
        assertNotNull(emailEn)
        assertEquals(AutomationType.GMAIL_DAILY_SUMMARY, emailEn!!.type)
        assertEquals(AutomationFrequency.DAILY, emailEn.frequency)
        assertEquals(8, emailEn.hourOfDay)

        val emailAr = AutomationIntentParser.parse("أرسل لي كل صباح آخر تحديثات البريد الساعة 9:30 صباحا")
        assertNotNull(emailAr)
        assertEquals(AutomationType.GMAIL_DAILY_SUMMARY, emailAr!!.type)
        assertEquals(9, emailAr.hourOfDay)
        assertEquals(30, emailAr.minute)

        val webNews = AutomationIntentParser.parse("notify me every day at 7pm about AI news")
        assertNotNull(webNews)
        assertEquals(AutomationType.CUSTOM_WEB_BRIEFING, webNews!!.type)
        assertEquals(19, webNews.hourOfDay)
        assertEquals(0, webNews.minute)

        val store = AutomationIntentParser.parse("send me every week store offers from https://shop.example.com/feed.xml")
        assertNotNull(store)
        assertEquals(AutomationType.STORE_WEBSITE_UPDATES, store!!.type)
        assertEquals(AutomationFrequency.WEEKLY, store.frequency)
        assertEquals("https://shop.example.com/feed.xml", store.promptOrUrl)

        assertNull(AutomationIntentParser.parse("What is the capital of France?"))
    }

    @Test
    fun scheduler_computeInitialDelayMillis_handlesFutureAndPassedTimes() {
        val zone = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(zone).apply {
            set(2026, Calendar.JUNE, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val futureDelay = NotificationAutomationScheduler.computeInitialDelayMillis(12, 30, now, zone)
        assertEquals(150L * 60_000L, futureDelay)

        val passedDelay = NotificationAutomationScheduler.computeInitialDelayMillis(8, 0, now, zone)
        assertEquals(22L * 60L * 60_000L, passedDelay)
    }

    @Test
    fun store_persistsPreferencesAndAutomationsLifecycle() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("test_notif_store", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = NotificationAutomationStore(prefs)

        val updatedPrefs = NotificationPreferences(
            answerReadyEnabled = false,
            storeUpdatesEnabled = true,
            storeFeedUrl = "https://example.com/rss.xml",
            storeFeedName = "Example Store"
        )
        store.savePreferences(updatedPrefs)
        assertEquals(updatedPrefs, store.loadPreferences())

        val item = NotificationAutomation(
            id = "auto-1",
            title = "Morning Gmail",
            type = AutomationType.GMAIL_DAILY_SUMMARY,
            hourOfDay = 8,
            minute = 15,
            frequency = AutomationFrequency.DAILY,
            enabled = true
        )
        store.upsert(item)
        assertEquals(1, store.loadAutomations().size)

        store.recordRunResult("auto-1", "3 new emails", lastSeenItemId = "msg-42", ranAtMillis = 12345L)
        val afterRun = store.loadAutomations().first()
        assertEquals("3 new emails", afterRun.lastResultSummary)
        assertEquals("msg-42", afterRun.lastSeenItemId)
        assertEquals(12345L, afterRun.lastRunAtMillis)

        store.delete("auto-1")
        assertTrue(store.loadAutomations().isEmpty())
    }
}
