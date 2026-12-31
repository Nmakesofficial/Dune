package com.example.browser

import com.example.browser.fetch.HostResolutionPolicy
import com.example.browser.fetch.PageFetcher
import com.example.browser.fetch.RedirectValidator
import com.example.browser.models.ProviderSearchOutcome
import com.example.browser.models.SearchResult
import com.example.browser.research.SourceRanker
import com.example.browser.search.ArxivProvider
import com.example.browser.search.HackerNewsProvider
import com.example.browser.search.SearchClassifier
import com.example.browser.search.SearchCoordinator
import com.example.browser.search.SearchIntentKind
import com.example.browser.search.SearchProvider
import com.example.browser.search.SourceReliability
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.net.InetAddress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SearchIntelligenceTest {

    private lateinit var server: MockWebServer
    private lateinit var fetcher: PageFetcher

    private val loopbackTestPolicy = object : HostResolutionPolicy {
        override fun resolveAndValidate(host: String): List<InetAddress> =
            listOf(InetAddress.getByName("127.0.0.1"))
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val validator = RedirectValidator(hostPolicy = loopbackTestPolicy, allowHttpScheme = true)
        fetcher = PageFetcher(redirectValidator = validator, respectRobotsTxt = false)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun searchClassifier_classifiesAllSevenIntents() {
        assertEquals(SearchIntentKind.CONVERSATIONAL, SearchClassifier.classify("Hello!"))
        assertEquals(SearchIntentKind.CONVERSATIONAL, SearchClassifier.classify("شكراً"))
        assertEquals(SearchIntentKind.LOCAL_SEARCH, SearchClassifier.classify("What is the closest river to me?"))
        assertEquals(SearchIntentKind.LOCAL_SEARCH, SearchClassifier.classify("أقرب صيدلية من موقعي"))
        assertEquals(SearchIntentKind.REAL_TIME, SearchClassifier.classify("What is the live score right now?"))
        assertEquals(SearchIntentKind.ACADEMIC_RESEARCH, SearchClassifier.classify("Find recent arxiv research paper on quantum error correction"))
        assertEquals(SearchIntentKind.TECHNICAL_DOCS, SearchClassifier.classify("Kotlin Compose migration guide documentation"))
        assertEquals(SearchIntentKind.RECENT_NEWS, SearchClassifier.classify("Has Avengers: Doomsday had its first test screening?"))
        assertEquals(SearchIntentKind.GENERAL_RESEARCH, SearchClassifier.classify("Explain the history of the Silk Road"))
    }

    @Test
    fun searchClassifier_assessesReliabilityAndParsesDates() {
        assertEquals(
            SourceReliability.OFFICIAL,
            SearchClassifier.assessReliability("https://developer.android.com/jetpack", "developer.android.com", "BingRSS")
        )
        assertEquals(
            SourceReliability.HIGH_AUTHORITY,
            SearchClassifier.assessReliability("https://arxiv.org/abs/2612.00001", "arxiv.org", "arXiv")
        )
        assertEquals(
            SourceReliability.MAJOR_NEWS,
            SearchClassifier.assessReliability("https://www.reuters.com/world/story", "Reuters", "RSS")
        )
        assertEquals(
            SourceReliability.REFERENCE,
            SearchClassifier.assessReliability("https://en.wikipedia.org/wiki/Jetpack", "Wikipedia", "Wikipedia")
        )
        assertEquals(
            SourceReliability.LOW_SIGNAL,
            SearchClassifier.assessReliability("https://www.pinterest.com/pin/123", "pinterest.com", "BingRSS")
        )

        assertNotNull(SearchClassifier.parseDateEpochMillis("Wed, 30 Dec 2026 08:36:46 GMT"))
        assertNotNull(SearchClassifier.parseDateEpochMillis("2026-12-29T18:55:38Z"))
        assertNotNull(SearchClassifier.parseDateEpochMillis("2026-12-28"))
        assertNull(SearchClassifier.parseDateEpochMillis("not-a-date"))
    }

    @Test
    fun hackerNewsProvider_parsesStoriesAndDropsCommentHitsWithoutTitles() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(
                """
                {
                  "hits": [
                    {
                      "objectID": "101",
                      "title": "New AI Compiler Released",
                      "url": "https://example.org/ai-compiler",
                      "created_at": "2026-12-29T10:00:00Z",
                      "points": 312,
                      "num_comments": 88
                    },
                    {
                      "objectID": "102",
                      "title": null,
                      "url": "https://example.org/comment"
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        val provider = HackerNewsProvider(fetcher, baseUrl = server.url("/hn").toString())
        val outcome = provider.search("AI compiler", isArabic = false, maxResults = 5, languageCode = "en")
        assertTrue(outcome.isSuccess)
        assertEquals(1, outcome.results.size)
        val story = outcome.results.first()
        assertEquals("New AI Compiler Released", story.title)
        assertEquals("https://example.org/ai-compiler", story.url)
        assertEquals("2026-12-29T10:00:00Z", story.publishedDate)
        assertTrue(story.snippet.contains("312 pts"))
        assertTrue(story.reliability.isNotBlank())
    }

    @Test
    fun arxivProvider_parsesAtomEntriesWithHighAuthorityReliability() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setHeader("Content-Type", "application/atom+xml").setBody(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <feed xmlns="http://www.w3.org/2005/Atom">
                  <entry>
                    <id>http://arxiv.org/abs/2612.12345v1</id>
                    <published>2026-12-29T18:55:38Z</published>
                    <title>Efficient Multimodal Reasoning</title>
                    <summary>We present a faster reasoning approach for mobile devices.</summary>
                    <author><name>Ada Lovelace</name></author>
                    <author><name>Alan Turing</name></author>
                  </entry>
                </feed>
                """.trimIndent()
            )
        )
        val provider = ArxivProvider(fetcher, baseUrl = server.url("/arxiv").toString())
        val outcome = provider.search("multimodal reasoning", isArabic = false, maxResults = 4, languageCode = "en")
        assertTrue(outcome.isSuccess)
        assertEquals(1, outcome.results.size)
        val paper = outcome.results.first()
        assertEquals("https://arxiv.org/abs/2612.12345v1", paper.url)
        assertEquals("2026-12-29T18:55:38Z", paper.publishedDate)
        assertEquals(SourceReliability.HIGH_AUTHORITY.label, paper.reliability)
        assertTrue(paper.snippet.contains("Ada Lovelace, Alan Turing"))
    }

    @Test
    fun sourceRanker_prefersRecentResultsOverStaleWhenTimeSensitive() {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val now = System.currentTimeMillis()
        val recentDate = fmt.format(Date(now - 2L * 24L * 60L * 60L * 1000L))
        val staleDate = fmt.format(Date(now - 1200L * 24L * 60L * 60L * 1000L))

        val stale = SearchResult(
            title = "Avengers Doomsday Test Screening Update",
            url = "https://example.com/old-article",
            snippet = "Early speculation about Avengers Doomsday test screening.",
            siteName = "example.com",
            providerName = "BingRSS",
            publishedDate = staleDate
        )
        val recent = SearchResult(
            title = "Avengers Doomsday Test Screening Update",
            url = "https://variety.com/new-article",
            snippet = "Latest confirmed report on Avengers Doomsday test screening.",
            siteName = "variety.com",
            providerName = "RSS",
            publishedDate = recentDate
        )

        val ranked = SourceRanker.rankAndSelect(
            query = "Avengers Doomsday test screening",
            results = listOf(stale, recent),
            maxSelect = 2,
            timeSensitive = true
        )
        assertEquals("https://variety.com/new-article", ranked.first().url)
    }

    @Test
    fun searchCoordinator_deduplicatesSamePublisherTitleButPreservesDistinctPublishers() = runTest {
        val p1 = object : SearchProvider {
            override val name = "RSS"
            override suspend fun search(query: String, isArabic: Boolean, maxResults: Int, languageCode: String): ProviderSearchOutcome =
                ProviderSearchOutcome(
                    name,
                    listOf(
                        SearchResult("Doomsday Holds First Screening", "https://news.google.com/articles/1", "Report A", "Variety", "RSS"),
                        SearchResult("Doomsday Holds First Screening", "https://news.google.com/articles/2", "Duplicate Variety", "Variety", "RSS"),
                        SearchResult("Doomsday Holds First Screening", "https://news.google.com/articles/3", "Independent confirmation", "The Hollywood Reporter", "RSS")
                    )
                )
        }
        val coordinator = SearchCoordinator(providers = listOf(p1), useConfiguredProxy = false)
        val response = coordinator.search("Avengers Doomsday test screening", isArabic = false, maxResults = 5)
        assertEquals(SearchIntentKind.RECENT_NEWS, response.intent)
        assertEquals(2, response.results.size)
        val sites = response.results.map { it.siteName }.toSet()
        assertEquals(setOf("Variety", "The Hollywood Reporter"), sites)
        assertTrue(response.results.all { it.reliability.isNotBlank() })
    }
}
