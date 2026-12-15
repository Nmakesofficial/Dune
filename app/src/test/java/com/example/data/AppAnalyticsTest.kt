package com.example.data

import com.example.model.ReplyMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppAnalyticsTest {

    private class RecordingSink : AppAnalytics.Sink {
        val events = mutableListOf<Pair<String, Map<String, String>>>()
        var collectionEnabled: Boolean? = null
        var resets = 0
        override fun setCollectionEnabled(enabled: Boolean) { collectionEnabled = enabled }
        override fun log(event: String, params: Map<String, String>) { events += event to params }
        override fun resetData() { resets++ }
    }

    private lateinit var sink: RecordingSink

    @Before
    fun setUp() {
        sink = RecordingSink()
        AppAnalytics.install(sink)
    }

    @After
    fun tearDown() = AppAnalytics.install(null)

    @Test
    fun installingDisablesCollectionAndDropsEventsUntilConsent() {
        assertEquals(false, sink.collectionEnabled)
        AppAnalytics.featureUsed(ReplyMode.CHAT)
        AppAnalytics.webSearchUsed()
        AppAnalytics.errorOccurred(AppError.TIMEOUT)
        assertTrue(sink.events.isEmpty())
    }

    @Test
    fun consentEnablesCollectionAndEventsCarryOnlyEnumNames() {
        AppAnalytics.setConsent(true)
        assertEquals(true, sink.collectionEnabled)

        AppAnalytics.featureUsed(ReplyMode.IMAGE_GEN)
        AppAnalytics.webSearchUsed()
        AppAnalytics.errorOccurred(AppError.RATE_LIMITED)

        assertEquals(
            listOf(
                "feature_used" to mapOf("mode" to "image_gen"),
                "web_search_used" to emptyMap<String, String>(),
                "app_error" to mapOf("error_type" to "rate_limited")
            ),
            sink.events
        )
    }

    @Test
    fun revokingConsentStopsEventsImmediately() {
        AppAnalytics.setConsent(true)
        AppAnalytics.featureUsed(ReplyMode.CHAT)
        AppAnalytics.setConsent(false)
        AppAnalytics.featureUsed(ReplyMode.CHAT)

        assertEquals(1, sink.events.size)
        assertEquals(false, sink.collectionEnabled)
    }

    @Test
    fun everyPossibleEventUsesAllowListedParametersAndSafeValues() {
        AppAnalytics.setConsent(true)
        ReplyMode.entries.forEach { AppAnalytics.featureUsed(it) }
        AppError.entries.forEach { AppAnalytics.errorOccurred(it) }
        AppAnalytics.webSearchUsed()

        assertTrue(sink.events.isNotEmpty())
        sink.events.forEach { (_, params) ->
            assertTrue(AppAnalytics.allowedParams.containsAll(params.keys))
            params.values.forEach { assertTrue("unsafe value: $it", Regex("[a-z_]{1,40}").matches(it)) }
        }
    }

    @Test
    fun resetDataRevokesConsentAndWipesSink() {
        AppAnalytics.setConsent(true)
        AppAnalytics.resetData()
        AppAnalytics.featureUsed(ReplyMode.CHAT)

        assertFalse(AppAnalytics.hasConsent)
        assertEquals(1, sink.resets)
        assertTrue(sink.events.isEmpty())
    }
}
